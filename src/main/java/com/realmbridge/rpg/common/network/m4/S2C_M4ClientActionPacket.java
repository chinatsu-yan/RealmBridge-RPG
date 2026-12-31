package com.realmbridge.rpg.common.network.m4;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C lightweight client UI action signal (e.g. open forge/class/dungeon screen, close NPC screen, or show status toast).
 */
public record S2C_M4ClientActionPacket(
    String action,
    String target
) implements CustomPacketPayload {
    public static final String ACTION_OPEN_SCREEN = "open_screen";
    public static final String ACTION_CLOSE_SCREEN = "close_screen";
    public static final String ACTION_OPEN_WAYSTONES = "open_waystones";

    public static final Type<S2C_M4ClientActionPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "s2c_m4_client_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2C_M4ClientActionPacket> STREAM_CODEC =
        StreamCodec.of(
            (buf, pkt) -> {
                buf.writeUtf(pkt.action());
                buf.writeUtf(pkt.target());
            },
            buf -> new S2C_M4ClientActionPacket(buf.readUtf(), buf.readUtf())
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
