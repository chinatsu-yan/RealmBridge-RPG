package com.realmbridge.rpg.common.network.m4;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S payload for quest lifecycle actions from QuestLogScreen or NPC dialogue:
 * ACCEPT, COMPLETE, TOGGLE_PIN, ABANDON, or REFRESH_BOUNTIES.
 */
public record C2S_QuestActionPacket(
    Action action,
    String questId
) implements CustomPacketPayload {
    public enum Action {
        ACCEPT,
        COMPLETE,
        TOGGLE_PIN,
        ABANDON,
        REFRESH_BOUNTIES;

        public static Action fromOrdinal(int ord) {
            Action[] vals = values();
            return (ord >= 0 && ord < vals.length) ? vals[ord] : TOGGLE_PIN;
        }
    }

    public static final Type<C2S_QuestActionPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_quest_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_QuestActionPacket> STREAM_CODEC =
        StreamCodec.of(
            (buf, pkt) -> {
                buf.writeVarInt(pkt.action().ordinal());
                buf.writeUtf(pkt.questId() == null ? "" : pkt.questId());
            },
            buf -> new C2S_QuestActionPacket(Action.fromOrdinal(buf.readVarInt()), buf.readUtf())
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
