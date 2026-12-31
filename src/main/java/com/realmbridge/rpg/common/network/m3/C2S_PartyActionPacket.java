package com.realmbridge.rpg.common.network.m3;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S payload for all 1-4 player Party & Recruitment Board actions.
 */
public record C2S_PartyActionPacket(
    Action action,
    String targetUuid,
    String targetName,
    String dungeonId,
    String difficulty,
    String note
) implements CustomPacketPayload {
    public enum Action {
        CREATE,
        INVITE,
        ACCEPT_INVITE,
        DECLINE_INVITE,
        JOIN_RECRUIT,
        LEAVE,
        KICK,
        TRANSFER_LEADER,
        PUBLISH_RECRUIT,
        CANCEL_RECRUIT,
        REQUEST_SYNC
    }

    public static final Type<C2S_PartyActionPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_m3_party_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_PartyActionPacket> STREAM_CODEC =
        StreamCodec.of(C2S_PartyActionPacket::encode, C2S_PartyActionPacket::decode);

    public static C2S_PartyActionPacket simple(Action action) {
        return new C2S_PartyActionPacket(action, "", "", "", "normal", "");
    }

    public static C2S_PartyActionPacket withTargetUuid(Action action, String uuid) {
        return new C2S_PartyActionPacket(action, uuid == null ? "" : uuid, "", "", "normal", "");
    }

    public static C2S_PartyActionPacket inviteByName(String playerName) {
        return new C2S_PartyActionPacket(Action.INVITE, "", playerName == null ? "" : playerName, "", "normal", "");
    }

    public static C2S_PartyActionPacket publishRecruit(String dungeonId, String difficulty, String note) {
        return new C2S_PartyActionPacket(
            Action.PUBLISH_RECRUIT,
            "",
            "",
            dungeonId == null ? "ashen_sanctum" : dungeonId,
            difficulty == null ? "normal" : difficulty,
            note == null ? "" : note
        );
    }

    private static void encode(RegistryFriendlyByteBuf buf, C2S_PartyActionPacket pkt) {
        buf.writeEnum(pkt.action());
        buf.writeUtf(pkt.targetUuid() == null ? "" : pkt.targetUuid(), 64);
        buf.writeUtf(pkt.targetName() == null ? "" : pkt.targetName(), 32);
        buf.writeUtf(pkt.dungeonId() == null ? "" : pkt.dungeonId(), 64);
        buf.writeUtf(pkt.difficulty() == null ? "normal" : pkt.difficulty(), 16);
        buf.writeUtf(pkt.note() == null ? "" : pkt.note(), 64);
    }

    private static C2S_PartyActionPacket decode(RegistryFriendlyByteBuf buf) {
        return new C2S_PartyActionPacket(
            buf.readEnum(Action.class),
            buf.readUtf(64),
            buf.readUtf(32),
            buf.readUtf(64),
            buf.readUtf(16),
            buf.readUtf(64)
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
