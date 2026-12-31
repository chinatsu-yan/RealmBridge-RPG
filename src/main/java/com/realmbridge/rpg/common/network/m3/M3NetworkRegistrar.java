package com.realmbridge.rpg.common.network.m3;

import com.realmbridge.rpg.server.dungeon.DungeonPoolManager;
import com.realmbridge.rpg.server.party.PartyManager;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers all M3 C2S and S2C payloads on {@link PayloadRegistrar}.
 * Called by {@code @m0-engine} inside {@code RpgNetwork.onRegisterPayloadHandlers(event)}.
 */
public final class M3NetworkRegistrar {
    private M3NetworkRegistrar() {}

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(
            C2S_PartyActionPacket.TYPE,
            C2S_PartyActionPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) {
                    handlePartyAction(player, payload);
                }
            })
        );

        registrar.playToServer(
            C2S_DungeonActionPacket.TYPE,
            C2S_DungeonActionPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) {
                    handleDungeonAction(player, payload);
                }
            })
        );

        registrar.playToClient(
            S2C_PartySyncPacket.TYPE,
            S2C_PartySyncPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> ClientM3State.handlePartySync(payload))
        );

        registrar.playToClient(
            S2C_DungeonResultPacket.TYPE,
            S2C_DungeonResultPacket.STREAM_CODEC,
            (payload, context) -> context.enqueueWork(() -> ClientM3State.handleDungeonResult(payload))
        );
    }

    private static void handlePartyAction(ServerPlayer player, C2S_PartyActionPacket pkt) {
        PartyManager pm = PartyManager.getInstance();
        MinecraftServer server = player.level().getServer();
        long nowTick = server.overworld().getGameTime();
        String playerName = player.getGameProfile().name();

        PartyManager.ActionResult result = switch (pkt.action()) {
            case REQUEST_SYNC -> PartyManager.ActionResult.ok("synced");
            case CREATE -> pm.createParty(player.getUUID(), playerName);
            case INVITE -> {
                ServerPlayer target = findPlayerByUuidOrName(server, pkt.targetUuid(), pkt.targetName());
                if (target == null) {
                    yield PartyManager.ActionResult.fail("player_not_found");
                }
                PartyManager.ActionResult invRes = pm.invitePlayer(player.getUUID(), playerName, target.getUUID(), nowTick);
                if (invRes.success()) {
                    pm.notifyPlayer(target, playerName + " invited you to their party! Press 'O' to accept.");
                    pm.syncToPlayer(target);
                }
                yield invRes;
            }
            case ACCEPT_INVITE -> {
                UUID partyId = parseUuid(pkt.targetUuid());
                PartyManager.ActionResult res = pm.acceptInvite(player.getUUID(), playerName, partyId, nowTick);
                if (res.success()) {
                    pm.getPartyOf(player.getUUID()).ifPresent(p -> pm.syncPartyMembers(server, p));
                }
                yield res;
            }
            case DECLINE_INVITE -> pm.declineInvite(player.getUUID(), parseUuid(pkt.targetUuid()));
            case JOIN_RECRUIT -> {
                PartyManager.ActionResult res = pm.joinRecruitingParty(player.getUUID(), playerName, parseUuid(pkt.targetUuid()));
                if (res.success()) {
                    pm.getPartyOf(player.getUUID()).ifPresent(p -> pm.syncPartyMembers(server, p));
                }
                yield res;
            }
            case LEAVE -> {
                var oldParty = pm.getPartyOf(player.getUUID());
                PartyManager.ActionResult res = pm.leaveParty(player.getUUID());
                oldParty.ifPresent(p -> pm.syncPartyMembers(server, p));
                yield res;
            }
            case KICK -> {
                UUID targetId = parseUuid(pkt.targetUuid());
                PartyManager.ActionResult res = pm.kickMember(player.getUUID(), targetId);
                if (res.success() && targetId != null) {
                    ServerPlayer kicked = server.getPlayerList().getPlayer(targetId);
                    if (kicked != null) {
                        pm.notifyPlayer(kicked, "You were removed from the party.");
                        pm.syncToPlayer(kicked);
                    }
                    pm.getPartyOf(player.getUUID()).ifPresent(p -> pm.syncPartyMembers(server, p));
                }
                yield res;
            }
            case TRANSFER_LEADER -> {
                PartyManager.ActionResult res = pm.transferLeader(player.getUUID(), parseUuid(pkt.targetUuid()));
                if (res.success()) {
                    pm.getPartyOf(player.getUUID()).ifPresent(p -> pm.syncPartyMembers(server, p));
                }
                yield res;
            }
            case PUBLISH_RECRUIT -> pm.publishRecruitment(
                player.getUUID(), playerName, pkt.dungeonId(), pkt.difficulty(), pkt.note()
            );
            case CANCEL_RECRUIT -> pm.cancelRecruitment(player.getUUID());
        };

        if (!result.success()) {
            pm.notifyPlayer(player, "Action failed: " + result.message());
        }
        pm.syncToPlayer(player);
    }

    private static void handleDungeonAction(ServerPlayer player, C2S_DungeonActionPacket pkt) {
        DungeonPoolManager dm = DungeonPoolManager.getInstance();
        PartyManager pm = PartyManager.getInstance();
        switch (pkt.action()) {
            case ENTER_DUNGEON -> {
                PartyManager.ActionResult res = dm.startDungeon(player, pkt.dungeonId(), pkt.difficulty());
                if (!res.success()) {
                    pm.notifyPlayer(player, "Cannot enter dungeon: " + res.message());
                }
            }
            case LEAVE_DUNGEON -> dm.leaveDungeon(player);
            case RETRY_CHECKPOINT -> dm.retryFromCheckpoint(player);
            case SELF_REVIVE -> dm.trySelfRevive(player);
            case RESCUE_ALLY -> dm.tryRescueDownedAlly(player, parseUuid(pkt.targetUuid()));
            case INTERACT_MECHANIC -> dm.tryInteractMechanic(player);
        }
        pm.syncToPlayer(player);
    }

    private static ServerPlayer findPlayerByUuidOrName(MinecraftServer server, String uuidStr, String name) {
        UUID id = parseUuid(uuidStr);
        if (id != null) {
            ServerPlayer byId = server.getPlayerList().getPlayer(id);
            if (byId != null) {
                return byId;
            }
        }
        if (name != null && !name.isBlank()) {
            return server.getPlayerList().getPlayerByName(name.trim());
        }
        return null;
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
