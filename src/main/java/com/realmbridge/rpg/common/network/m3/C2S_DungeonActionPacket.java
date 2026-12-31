package com.realmbridge.rpg.common.network.m3;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S payload for dungeon entry, exit, checkpoint retry, revive, ally rescue, and mechanic interaction.
 */
public record C2S_DungeonActionPacket(
    Action action,
    String dungeonId,
    String difficulty,
    String targetUuid
) implements CustomPacketPayload {
    public enum Action {
        ENTER_DUNGEON,
        LEAVE_DUNGEON,
        RETRY_CHECKPOINT,
        SELF_REVIVE,
        RESCUE_ALLY,
        INTERACT_MECHANIC
    }

    public static final Type<C2S_DungeonActionPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_m3_dungeon_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_DungeonActionPacket> STREAM_CODEC =
        StreamCodec.of(C2S_DungeonActionPacket::encode, C2S_DungeonActionPacket::decode);

    public static C2S_DungeonActionPacket enter(String dungeonId, String difficulty) {
        return new C2S_DungeonActionPacket(
            Action.ENTER_DUNGEON,
            dungeonId == null ? "ashen_sanctum" : dungeonId,
            difficulty == null ? "normal" : difficulty,
            ""
        );
    }

    public static C2S_DungeonActionPacket simple(Action action) {
        return new C2S_DungeonActionPacket(action, "", "normal", "");
    }

    private static void encode(RegistryFriendlyByteBuf buf, C2S_DungeonActionPacket pkt) {
        buf.writeEnum(pkt.action());
        buf.writeUtf(pkt.dungeonId() == null ? "" : pkt.dungeonId(), 64);
        buf.writeUtf(pkt.difficulty() == null ? "normal" : pkt.difficulty(), 16);
        buf.writeUtf(pkt.targetUuid() == null ? "" : pkt.targetUuid(), 64);
    }

    private static C2S_DungeonActionPacket decode(RegistryFriendlyByteBuf buf) {
        return new C2S_DungeonActionPacket(
            buf.readEnum(Action.class),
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
