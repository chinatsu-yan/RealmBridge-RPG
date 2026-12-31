package com.realmbridge.rpg.common.network;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S request to execute the next hit in the 3-step basic attack combo.
 */
public record C2S_BasicAttackPacket(float aimYaw, float aimPitch) implements CustomPacketPayload {
    public static final Type<C2S_BasicAttackPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_basic_attack"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_BasicAttackPacket> STREAM_CODEC =
        StreamCodec.composite(
            ByteBufCodecs.FLOAT, C2S_BasicAttackPacket::aimYaw,
            ByteBufCodecs.FLOAT, C2S_BasicAttackPacket::aimPitch,
            C2S_BasicAttackPacket::new
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
