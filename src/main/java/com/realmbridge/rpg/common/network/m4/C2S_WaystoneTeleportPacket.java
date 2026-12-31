package com.realmbridge.rpg.common.network.m4;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S payload requesting fast-travel to an unlocked waystone or city recall to Starwave Nexus.
 */
public record C2S_WaystoneTeleportPacket(
    String waystoneId,
    boolean recallToCity
) implements CustomPacketPayload {
    public static final Type<C2S_WaystoneTeleportPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_waystone_teleport"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_WaystoneTeleportPacket> STREAM_CODEC =
        StreamCodec.of(
            (buf, pkt) -> {
                buf.writeUtf(pkt.waystoneId() == null ? "" : pkt.waystoneId());
                buf.writeBoolean(pkt.recallToCity());
            },
            buf -> new C2S_WaystoneTeleportPacket(buf.readUtf(), buf.readBoolean())
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
