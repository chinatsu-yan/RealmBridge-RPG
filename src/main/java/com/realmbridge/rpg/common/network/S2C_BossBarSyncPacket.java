package com.realmbridge.rpg.common.network;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C boss bar sync packet carrying HP, phase, toughness bar, and stagger countdown (docs/06 §3.1 & §4).
 */
public record S2C_BossBarSyncPacket(
    int bossEntityId,
    String bossId,
    String nameKey,
    int level,
    int phase,
    double hp,
    double maxHp,
    double toughness,
    double maxToughness,
    boolean staggered,
    int staggerRemainingTicks,
    boolean active
) implements CustomPacketPayload {
    public static final Type<S2C_BossBarSyncPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "s2c_boss_bar_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2C_BossBarSyncPacket> STREAM_CODEC =
        StreamCodec.of(S2C_BossBarSyncPacket::encode, S2C_BossBarSyncPacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, S2C_BossBarSyncPacket pkt) {
        buf.writeVarInt(pkt.bossEntityId());
        buf.writeUtf(pkt.bossId());
        buf.writeUtf(pkt.nameKey());
        buf.writeVarInt(pkt.level());
        buf.writeVarInt(pkt.phase());
        buf.writeDouble(pkt.hp());
        buf.writeDouble(pkt.maxHp());
        buf.writeDouble(pkt.toughness());
        buf.writeDouble(pkt.maxToughness());
        buf.writeBoolean(pkt.staggered());
        buf.writeVarInt(pkt.staggerRemainingTicks());
        buf.writeBoolean(pkt.active());
    }

    private static S2C_BossBarSyncPacket decode(RegistryFriendlyByteBuf buf) {
        return new S2C_BossBarSyncPacket(
            buf.readVarInt(),
            buf.readUtf(),
            buf.readUtf(),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readBoolean(),
            buf.readVarInt(),
            buf.readBoolean()
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
