package com.realmbridge.rpg.server.world;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.entity.npc.RpgNpcEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Single integration entrypoint for M4 (World Protection, Waystones, Sample World Generator,
 * 9 Core NPCs, Dialogue/Shop/Pity Exchange, and 6-Objective Quest Engine).
 *
 * {@code @m0-engine} wires this in 3 lines:
 * 1) {@code M4ModuleRegistrar.registerModBus(modEventBus)} in {@code RpgMod}
 * 2) {@code M4ModuleRegistrar.registerGameBus(NeoForge.EVENT_BUS)} in {@code RpgMod}
 * 3) {@code M4NetworkRegistrar.register(registrar)} in {@code RpgNetwork}
 */
public final class M4ModuleRegistrar {
    private M4ModuleRegistrar() {}

    public static final DeferredRegister.Entities M4_ENTITIES =
        DeferredRegister.createEntities(RpgMod.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<RpgNpcEntity>> RPG_NPC =
        M4_ENTITIES.registerEntityType(
            RpgNpcEntity.ENTITY_ID,
            RpgNpcEntity::new,
            MobCategory.CREATURE,
            builder -> builder
                .sized(0.6F, 1.95F)
                .fireImmune()
                .clientTrackingRange(10)
                .updateInterval(3)
        );

    public static void registerModBus(IEventBus modEventBus) {
        M4_ENTITIES.register(modEventBus);
        modEventBus.addListener(M4ModuleRegistrar::onRegisterAttributes);
    }

    public static void registerGameBus(IEventBus gameEventBus) {
        RpgNpcEntity.setInteractionHandler(NpcDialogueService.getInstance()::openNpcInteraction);
        RpgDataManager.addReloadCallback(RpgRegionManager.getInstance()::reloadFromRegistry);

        gameEventBus.register(RpgRegionManager.getInstance());
        gameEventBus.register(SampleWorldGenerator.getInstance());
        gameEventBus.register(QuestManager.getInstance());
    }

    private static void onRegisterAttributes(EntityAttributeCreationEvent event) {
        event.put(RPG_NPC.get(), RpgNpcEntity.createAttributes().build());
    }

    // -------------------------------------------------------------------------
    // Cross-Module Decoupled Hooks for @m0-engine / M2 / M3
    // -------------------------------------------------------------------------

    public static void setRewardItemSpawner(QuestManager.RewardItemSpawner spawner) {
        QuestManager.getInstance().setRewardItemSpawner(spawner);
    }

    public static void setXpGrantHandler(QuestManager.XpGrantHandler handler) {
        QuestManager.getInstance().setXpGrantHandler(handler);
    }

    public static void onMobKilled(ServerPlayer player, String mobId) {
        QuestManager.getInstance().onMobKilled(player, mobId);
    }

    public static void onItemCollected(ServerPlayer player, String itemTemplateId, int amount) {
        QuestManager.getInstance().onItemCollected(player, itemTemplateId, amount);
    }

    public static void onDungeonCleared(ServerPlayer player, String dungeonId, String difficulty) {
        QuestManager.getInstance().onDungeonCleared(player, dungeonId, difficulty);
    }

    public static void onItemEnhanced(ServerPlayer player) {
        QuestManager.getInstance().onItemEnhanced(player);
    }

    public static void onActionTutorial(ServerPlayer player, String actionId) {
        QuestManager.getInstance().onActionCompleted(player, actionId);
    }

    public static int bootstrapSampleWorld(ServerLevel level, BlockPos origin) {
        return SampleWorldGenerator.bootstrapSampleWorld(level, origin);
    }
}
