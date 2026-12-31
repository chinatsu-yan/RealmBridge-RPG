package com.realmbridge.rpg.common.network;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C floating combat text, critical/stagger/perfect-dodge feedback, and compact VFX trigger packet (docs/06 §4 & docs/08 §5.2).
 */
public record S2C_CombatFeedbackPacket(
    FeedbackType feedbackType,
    double x,
    double y,
    double z,
    float amount,
    String elementId,
    String vfxId,
    int targetEntityId
) implements CustomPacketPayload {
    public enum FeedbackType {
        DAMAGE_PHYSICAL,
        DAMAGE_MAGICAL,
        DAMAGE_CRIT,
        HEAL,
        DODGE_IFRAME,
        PERFECT_DODGE,
        STAGGER_BREAK,
        IMMUNE,
        VFX_TRIGGER
    }

    public static final Type<S2C_CombatFeedbackPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "s2c_combat_feedback"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2C_CombatFeedbackPacket> STREAM_CODEC =
        StreamCodec.of(S2C_CombatFeedbackPacket::encode, S2C_CombatFeedbackPacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, S2C_CombatFeedbackPacket pkt) {
        buf.writeEnum(pkt.feedbackType());
        buf.writeDouble(pkt.x());
        buf.writeDouble(pkt.y());
        buf.writeDouble(pkt.z());
        buf.writeFloat(pkt.amount());
        buf.writeUtf(pkt.elementId());
        buf.writeUtf(pkt.vfxId());
        buf.writeVarInt(pkt.targetEntityId());
    }

    private static S2C_CombatFeedbackPacket decode(RegistryFriendlyByteBuf buf) {
        return new S2C_CombatFeedbackPacket(
            buf.readEnum(FeedbackType.class),
            buf.readDouble(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readFloat(),
            buf.readUtf(),
            buf.readUtf(),
            buf.readVarInt()
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
