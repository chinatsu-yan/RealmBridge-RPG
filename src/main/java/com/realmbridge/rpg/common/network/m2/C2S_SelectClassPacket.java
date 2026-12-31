package com.realmbridge.rpg.common.network.m2;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S class progression intent: select Lv.1 archetype, Lv.10 branch, Lv.20 specialization,
 * unlock specialization talent node, or respec talents/specialization/branch.
 */
public record C2S_SelectClassPacket(
    Action action,
    String targetId
) implements CustomPacketPayload {
    public enum Action {
        SELECT_ARCHETYPE,
        SELECT_BRANCH,
        SELECT_SPECIALIZATION,
        UNLOCK_TALENT,
        RESPEC_TALENTS,
        RESPEC_SPECIALIZATION,
        RESPEC_BRANCH
    }

    public static final Type<C2S_SelectClassPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_select_class"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_SelectClassPacket> STREAM_CODEC =
        StreamCodec.of(C2S_SelectClassPacket::encode, C2S_SelectClassPacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, C2S_SelectClassPacket pkt) {
        buf.writeEnum(pkt.action());
        buf.writeUtf(pkt.targetId() == null ? "" : pkt.targetId());
    }

    private static C2S_SelectClassPacket decode(RegistryFriendlyByteBuf buf) {
        return new C2S_SelectClassPacket(buf.readEnum(Action.class), buf.readUtf());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
