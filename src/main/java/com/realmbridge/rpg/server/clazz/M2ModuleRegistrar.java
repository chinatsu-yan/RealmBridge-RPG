package com.realmbridge.rpg.server.clazz;

import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.m2.M2NetworkRegistrar;
import com.realmbridge.rpg.common.network.m2.S2C_M2CatalogSyncPacket;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.item.ForgeAlchemyService;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Single server-side integration entrypoint for M2 Class Progression, Skill Execution,
 * Equipment Generation, Accessory Slots, Forge/Alchemy, and Set Bonuses.
 *
 * <p>Integration points for {@code @m0-engine}:
 * <ol>
 *   <li>In {@code RpgNetwork.onRegisterPayloadHandlers}: call {@link #registerPayloadHandlers(PayloadRegistrar)}.</li>
 *   <li>In {@code RpgMod} constructor: call {@link #registerGameBus(IEventBus)} with {@code NeoForge.EVENT_BUS}.</li>
 *   <li>(Optional) In {@code RpgCombatManager.handleCastSkill}: delegate to {@link #executeSkillHook(ServerPlayer, int, float, float)}.</li>
 * </ol>
 */
public final class M2ModuleRegistrar {
    private static volatile MinecraftServer activeServer;
    private static volatile boolean reloadCallbackRegistered = false;

    private M2ModuleRegistrar() {}

    public static void registerPayloadHandlers(PayloadRegistrar registrar) {
        M2NetworkRegistrar.register(registrar);
    }

    public static void registerGameBus(IEventBus gameBus) {
        gameBus.addListener(M2ModuleRegistrar::onServerStarted);
        gameBus.addListener(M2ModuleRegistrar::onServerStopping);
        gameBus.addListener(M2ModuleRegistrar::onServerTick);
        gameBus.addListener(M2ModuleRegistrar::onPlayerLoggedIn);
        gameBus.addListener(M2ModuleRegistrar::onPlayerLoggedOut);

        if (!reloadCallbackRegistered) {
            reloadCallbackRegistered = true;
            RpgDataManager.addReloadCallback(M2ModuleRegistrar::broadcastCatalogToAllPlayers);
        }
    }

    /**
     * Static skill execution hook for {@code RpgCombatManager#handleCastSkill}.
     */
    public static boolean executeSkillHook(ServerPlayer player, int slotIndex, float aimYaw, float aimPitch) {
        return SkillExecutionEngine.executePlayerSkill(player, slotIndex, aimYaw, aimPitch);
    }

    private static void onServerStarted(ServerStartedEvent event) {
        activeServer = event.getServer();
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        activeServer = null;
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        SkillExecutionEngine.onServerTick(event);
    }

    private static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        // 1. Push compact M2 datapack catalog for dedicated-server UI & Tooltip parity
        RpgNetwork.sendToPlayer(player, S2C_M2CatalogSyncPacket.fromRegistry(registry));

        // 2. Reapply unlocked specialization talent stat modifiers and resync
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerRpgProfile profile = combatMgr.getProfileRepository().load(player);
        ClassProgressionService.applyTalentModifiersToPlayer(player, profile, registry);
        combatMgr.rebuildAndSyncProfile(player);
    }

    private static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ForgeAlchemyService.getInstance().evictPlayerSession(player.getUUID());
        }
    }

    private static void broadcastCatalogToAllPlayers(RpgDataRegistry registry) {
        MinecraftServer server = activeServer;
        if (server == null || registry == null) {
            return;
        }
        S2C_M2CatalogSyncPacket packet = S2C_M2CatalogSyncPacket.fromRegistry(registry);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            RpgNetwork.sendToPlayer(player, packet);
        }
    }
}
