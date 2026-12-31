package com.realmbridge.rpg.common.network.m2;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S Blacksmith / Alchemy Pavilion 4-tab action packet:
 * enhance, lossless inherit, reforge preview/confirm, gem socket/unsocket/3-to-1 synthesis, and batch salvage.
 */
public record C2S_ForgeActionPacket(
    Action action,
    int primarySlot,
    int secondarySlot,
    int auxIndex,
    String stringParam
) implements CustomPacketPayload {
    public enum Action {
        ENHANCE,
        INHERIT,
        REFORGE_PREVIEW,
        REFORGE_CONFIRM_REPLACE,
        REFORGE_CONFIRM_KEEP,
        SOCKET_GEM,
        UNSOCKET_GEM,
        SYNTHESIZE_GEM,
        BATCH_SALVAGE
    }

    public static final Type<C2S_ForgeActionPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_forge_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_ForgeActionPacket> STREAM_CODEC =
        StreamCodec.of(C2S_ForgeActionPacket::encode, C2S_ForgeActionPacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, C2S_ForgeActionPacket pkt) {
        buf.writeEnum(pkt.action());
        buf.writeVarInt(pkt.primarySlot());
        buf.writeVarInt(pkt.secondarySlot());
        buf.writeVarInt(pkt.auxIndex());
        buf.writeUtf(pkt.stringParam() == null ? "" : pkt.stringParam());
    }

    private static C2S_ForgeActionPacket decode(RegistryFriendlyByteBuf buf) {
        return new C2S_ForgeActionPacket(
            buf.readEnum(Action.class),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readUtf()
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
