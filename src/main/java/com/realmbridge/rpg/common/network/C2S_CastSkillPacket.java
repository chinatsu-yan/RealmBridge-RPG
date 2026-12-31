package com.realmbridge.rpg.common.network;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S request to cast a skill from slot 0..3 (Z/X/C/V) or slot 4 (R ultimate).
 */
public record C2S_CastSkillPacket(int slotIndex, float aimYaw, float aimPitch, int targetEntityId)
    implements CustomPacketPayload {
    public static final Type<C2S_CastSkillPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_cast_skill"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_CastSkillPacket> STREAM_CODEC =
        StreamCodec.composite(
            ByteBufCodecs.VAR_INT, C2S_CastSkillPacket::slotIndex,
            ByteBufCodecs.FLOAT, C2S_CastSkillPacket::aimYaw,
            ByteBufCodecs.FLOAT, C2S_CastSkillPacket::aimPitch,
            ByteBufCodecs.VAR_INT, C2S_CastSkillPacket::targetEntityId,
            C2S_CastSkillPacket::new
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
