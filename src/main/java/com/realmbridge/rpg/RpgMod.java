package com.realmbridge.rpg;

import com.mojang.logging.LogUtils;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.registry.RpgRegistries;
import com.realmbridge.rpg.server.clazz.ClassProgressionService;
import com.realmbridge.rpg.server.clazz.M2ModuleRegistrar;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.command.RpgCommand;
import com.realmbridge.rpg.server.item.RpgEquipmentGenerator;
import com.realmbridge.rpg.server.mob.M3ModuleRegistrar;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import com.realmbridge.rpg.server.world.M4ModuleRegistrar;
import java.util.Random;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * RealmBridge RPG Mod Entrypoint (Minecraft 26.1.2 + NeoForge 26.1.2, Java 25).
 * Unified singleplayer (Integrated Server), LAN, and Dedicated Server architecture.
 */
@Mod(RpgMod.MOD_ID)
public class RpgMod {
    public static final String MOD_ID = "realmbridge";
    public static final Logger LOGGER = LogUtils.getLogger();

    public RpgMod(IEventBus modEventBus, ModContainer modContainer) {
        // 1. Mod-bus registries & network protocol
        RpgRegistries.registerAll(modEventBus);
        M3ModuleRegistrar.registerModBus(modEventBus);
        M4ModuleRegistrar.registerModBus(modEventBus);
        modEventBus.addListener(RpgNetwork::onRegisterPayloadHandlers);

        // 2. Game-bus server datapack reloader, commands, M1 combat kernel, and Wave 2 modules
        NeoForge.EVENT_BUS.addListener(RpgDataManager::onAddServerReloadListeners);
        NeoForge.EVENT_BUS.addListener(RpgCommand::onRegisterCommands);
        NeoForge.EVENT_BUS.register(RpgCombatManager.getInstance());
        M2ModuleRegistrar.registerGameBus(NeoForge.EVENT_BUS);
        M3ModuleRegistrar.registerGameBus(NeoForge.EVENT_BUS);
        M4ModuleRegistrar.registerGameBus(NeoForge.EVENT_BUS);

        // 3. Cross-module M2 <-> M3 <-> M4 decoupled bridges
        M4ModuleRegistrar.setXpGrantHandler((player, profile, xp) ->
            ClassProgressionService.getInstance().grantXp(profile, xp).updatedProfile()
        );
        M4ModuleRegistrar.setRewardItemSpawner((player, itemId, count, registry) ->
            createRpgItemStack(itemId, null, 0, count, registry, new Random())
        );

        M3ModuleRegistrar.setItemFactory((templateId, rarityId, itemLevel, count, random) -> {
            RpgRarity rarity = (rarityId == null || rarityId.isBlank()) ? null : RpgRarity.fromId(rarityId);
            Random javaRng = random != null ? new Random(random.nextLong()) : new Random();
            return createRpgItemStack(templateId, rarity, itemLevel, count, RpgDataManager.getCurrent(), javaRng);
        });
        M3ModuleRegistrar.addXpGrantListener((player, xp) -> {
            RpgCombatManager combat = RpgCombatManager.getInstance();
            PlayerRpgProfile current = combat.getProfileRepository().load(player);
            var xpResult = ClassProgressionService.getInstance().grantXp(current, xp);
            combat.getProfileRepository().save(player, xpResult.updatedProfile());
            combat.rebuildAndSyncProfile(player);
        });
        M3ModuleRegistrar.addMobKilledListener((player, mobId, tier, xp) ->
            M4ModuleRegistrar.onMobKilled(player, mobId)
        );
        M3ModuleRegistrar.addDungeonClearedListener((player, dungeonId, difficulty, grade) ->
            M4ModuleRegistrar.onDungeonCleared(player, dungeonId, difficulty)
        );

        LOGGER.info("RealmBridge RPG initialized (mod_id={})", MOD_ID);
    }

    private static ItemStack createRpgItemStack(
        String templateId,
        RpgRarity rarityOverride,
        int itemLevelOverride,
        int count,
        RpgDataRegistry registry,
        Random rng
    ) {
        if (registry == null || templateId == null || templateId.isBlank()) {
            return ItemStack.EMPTY;
        }
        if (registry.findGem(templateId).isPresent()) {
            return RpgEquipmentGenerator.createGemStack(templateId, count, registry);
        }
        var tplOpt = registry.findItemTemplate(templateId);
        if (tplOpt.isPresent() && RpgEquipmentGenerator.isGearCategory(tplOpt.get().category())) {
            return RpgEquipmentGenerator.createEquipmentStack(templateId, rarityOverride, itemLevelOverride, registry, rng);
        }
        return RpgEquipmentGenerator.createMaterialStack(templateId, count, registry);
    }
}
