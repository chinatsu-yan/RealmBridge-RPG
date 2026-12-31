package com.realmbridge.rpg.common.network.m2;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S 4-slot RPG accessory management and loot-overflow claim packet (docs/06 §4).
 */
public record C2S_EquipAccessoryPacket(
    Action action,
    int accessorySlot,
    int sourceSlot
) implements CustomPacketPayload {
    public enum Action {
        EQUIP_FROM_INVENTORY,
        UNEQUIP_TO_INVENTORY,
        CLAIM_OVERFLOW_ONE,
        CLAIM_OVERFLOW_ALL
    }

    public static final Type<C2S_EquipAccessoryPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_equip_accessory"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_EquipAccessoryPacket> STREAM_CODEC =
        StreamCodec.of(C2S_EquipAccessoryPacket::encode, C2S_EquipAccessoryPacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, C2S_EquipAccessoryPacket pkt) {
        buf.writeEnum(pkt.action());
        buf.writeVarInt(pkt.accessorySlot());
        buf.writeVarInt(pkt.sourceSlot());
    }

    private static C2S_EquipAccessoryPacket decode(RegistryFriendlyByteBuf buf) {
        return new C2S_EquipAccessoryPacket(buf.readEnum(Action.class), buf.readVarInt(), buf.readVarInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
