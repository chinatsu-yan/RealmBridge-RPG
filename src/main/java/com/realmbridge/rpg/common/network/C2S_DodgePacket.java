package com.realmbridge.rpg.common.network;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S request to perform an ARPG dodge roll along the player's desired XZ input vector.
 */
public record C2S_DodgePacket(float moveX, float moveZ, float yaw) implements CustomPacketPayload {
    public static final Type<C2S_DodgePacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_dodge"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_DodgePacket> STREAM_CODEC =
        StreamCodec.composite(
            ByteBufCodecs.FLOAT, C2S_DodgePacket::moveX,
            ByteBufCodecs.FLOAT, C2S_DodgePacket::moveZ,
            ByteBufCodecs.FLOAT, C2S_DodgePacket::yaw,
            C2S_DodgePacket::new
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
