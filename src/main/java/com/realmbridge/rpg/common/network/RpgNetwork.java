package com.realmbridge.rpg.common.network;

import com.realmbridge.rpg.client.state.ClientRpgState;
import com.realmbridge.rpg.common.network.m3.M3NetworkRegistrar;
import com.realmbridge.rpg.common.network.m4.M4NetworkRegistrar;
import com.realmbridge.rpg.server.clazz.M2ModuleRegistrar;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers all C2S and S2C strongly-typed {@link CustomPacketPayload} channels for RealmBridge RPG.
 */
public final class RpgNetwork {
    public static final String PROTOCOL_VERSION = "1";

    private RpgNetwork() {}

    public static void onRegisterPayloadHandlers(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);

        // C2S: Client Intent -> Server Authoritative Handlers
        registrar.playToServer(
            C2S_BasicAttackPacket.TYPE,
            C2S_BasicAttackPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer serverPlayer) {
                    RpgCombatManager.getInstance().handleBasicAttack(serverPlayer, payload);
                }
            })
        );

        registrar.playToServer(
            C2S_CastSkillPacket.TYPE,
            C2S_CastSkillPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer serverPlayer) {
                    RpgCombatManager.getInstance().handleCastSkill(serverPlayer, payload);
                }
            })
        );

        registrar.playToServer(
            C2S_DodgePacket.TYPE,
            C2S_DodgePacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer serverPlayer) {
                    RpgCombatManager.getInstance().handleDodge(serverPlayer, payload);
                }
            })
        );

        registrar.playToServer(
            C2S_UseFlaskPacket.TYPE,
            C2S_UseFlaskPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer serverPlayer) {
                    RpgCombatManager.getInstance().handleUseFlask(serverPlayer);
                }
            })
        );

        // S2C: Server Authoritative State -> Client Cache
        registrar.playToClient(
            S2C_SyncPlayerProfilePacket.TYPE,
            S2C_SyncPlayerProfilePacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> ClientRpgState.handleProfileSync(payload))
        );

        registrar.playToClient(
            S2C_CombatStatePacket.TYPE,
            S2C_CombatStatePacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> ClientRpgState.handleCombatState(payload))
        );

        registrar.playToClient(
            S2C_CombatFeedbackPacket.TYPE,
            S2C_CombatFeedbackPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> ClientRpgState.handleCombatFeedback(payload))
        );

        registrar.playToClient(
            S2C_TelegraphSpawnPacket.TYPE,
            S2C_TelegraphSpawnPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> ClientRpgState.handleTelegraphSpawn(payload))
        );

        registrar.playToClient(
            S2C_BossBarSyncPacket.TYPE,
            S2C_BossBarSyncPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> ClientRpgState.handleBossBarSync(payload))
        );

        // Wave 2 Module Network Channels
        M2ModuleRegistrar.registerPayloadHandlers(registrar);
        M3NetworkRegistrar.register(registrar);
        M4NetworkRegistrar.register(registrar);
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }

    public static void sendToTrackingAndSelf(Entity entity, CustomPacketPayload payload) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, payload);
    }

    public static void sendToPlayersNear(
        ServerLevel level,
        double x,
        double y,
        double z,
        double radius,
        CustomPacketPayload payload
    ) {
        PacketDistributor.sendToPlayersNear(level, null, x, y, z, radius, payload);
    }
}
