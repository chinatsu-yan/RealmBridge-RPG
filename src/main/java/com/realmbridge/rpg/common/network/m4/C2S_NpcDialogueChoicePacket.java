package com.realmbridge.rpg.common.network.m4;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S payload sent when a player clicks a dialogue branch option in {@code NpcDialogueShopScreen}.
 */
public record C2S_NpcDialogueChoicePacket(
    String npcId,
    String nodeId,
    String optionId
) implements CustomPacketPayload {
    public static final Type<C2S_NpcDialogueChoicePacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_npc_dialogue_choice"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_NpcDialogueChoicePacket> STREAM_CODEC =
        StreamCodec.of(
            (buf, pkt) -> {
                buf.writeUtf(pkt.npcId());
                buf.writeUtf(pkt.nodeId());
                buf.writeUtf(pkt.optionId());
            },
            buf -> new C2S_NpcDialogueChoicePacket(buf.readUtf(), buf.readUtf(), buf.readUtf())
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
