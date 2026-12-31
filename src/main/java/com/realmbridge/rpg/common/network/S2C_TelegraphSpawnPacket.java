package com.realmbridge.rpg.common.network;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C ground telegraph spawn packet for the 5 standard ARPG telegraph shapes (docs/03 §3.1 & docs/06 §4).
 */
public record S2C_TelegraphSpawnPacket(
    int telegraphId,
    String shape,
    String style,
    String dangerLevel,
    double originX,
    double originY,
    double originZ,
    float yaw,
    float radius,
    float innerRadius,
    float width,
    float length,
    float angleDeg,
    long startWorldTick,
    int durationTicks,
    int lockTicksBeforeEnd,
    int trackingTargetEntityId
) implements CustomPacketPayload {
    public static final Type<S2C_TelegraphSpawnPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "s2c_telegraph_spawn"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2C_TelegraphSpawnPacket> STREAM_CODEC =
        StreamCodec.of(S2C_TelegraphSpawnPacket::encode, S2C_TelegraphSpawnPacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, S2C_TelegraphSpawnPacket pkt) {
        buf.writeVarInt(pkt.telegraphId());
        buf.writeUtf(pkt.shape());
        buf.writeUtf(pkt.style());
        buf.writeUtf(pkt.dangerLevel());
        buf.writeDouble(pkt.originX());
        buf.writeDouble(pkt.originY());
        buf.writeDouble(pkt.originZ());
        buf.writeFloat(pkt.yaw());
        buf.writeFloat(pkt.radius());
        buf.writeFloat(pkt.innerRadius());
        buf.writeFloat(pkt.width());
        buf.writeFloat(pkt.length());
        buf.writeFloat(pkt.angleDeg());
        buf.writeVarLong(pkt.startWorldTick());
        buf.writeVarInt(pkt.durationTicks());
        buf.writeVarInt(pkt.lockTicksBeforeEnd());
        buf.writeVarInt(pkt.trackingTargetEntityId());
    }

    private static S2C_TelegraphSpawnPacket decode(RegistryFriendlyByteBuf buf) {
        return new S2C_TelegraphSpawnPacket(
            buf.readVarInt(),
            buf.readUtf(),
            buf.readUtf(),
            buf.readUtf(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readVarLong(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt()
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
