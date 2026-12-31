package com.realmbridge.rpg.common.network;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S request to drink from the rechargeable healing flask / spiritual elixir (default key G).
 */
public record C2S_UseFlaskPacket() implements CustomPacketPayload {
    public static final C2S_UseFlaskPacket INSTANCE = new C2S_UseFlaskPacket();

    public static final Type<C2S_UseFlaskPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_use_flask"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_UseFlaskPacket> STREAM_CODEC =
        StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
