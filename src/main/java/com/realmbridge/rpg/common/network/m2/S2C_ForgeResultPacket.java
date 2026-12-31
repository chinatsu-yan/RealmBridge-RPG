package com.realmbridge.rpg.common.network.m2;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C result packet for Forge/Alchemy operations (success/fail, new enhance level,
 * blessing pity progress, reforge preview affixes, gold delta, and feedback message key).
 */
public record S2C_ForgeResultPacket(
    String actionType,
    boolean success,
    String messageKey,
    String messageDetail,
    int newEnhanceLevel,
    int blessProgress,
    int targetSlot,
    List<RpgEquipmentData.AffixInstance> previewAffixes,
    long goldDelta,
    int itemsProcessed
) implements CustomPacketPayload {
    public static final Type<S2C_ForgeResultPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "s2c_forge_result"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2C_ForgeResultPacket> STREAM_CODEC =
        StreamCodec.of(S2C_ForgeResultPacket::encode, S2C_ForgeResultPacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, S2C_ForgeResultPacket pkt) {
        buf.writeUtf(pkt.actionType() == null ? "" : pkt.actionType());
        buf.writeBoolean(pkt.success());
        buf.writeUtf(pkt.messageKey() == null ? "" : pkt.messageKey());
        buf.writeUtf(pkt.messageDetail() == null ? "" : pkt.messageDetail());
        buf.writeVarInt(pkt.newEnhanceLevel());
        buf.writeVarInt(pkt.blessProgress());
        buf.writeVarInt(pkt.targetSlot());

        List<RpgEquipmentData.AffixInstance> list = pkt.previewAffixes() == null ? List.of() : pkt.previewAffixes();
        buf.writeVarInt(list.size());
        for (RpgEquipmentData.AffixInstance affix : list) {
            buf.writeUtf(affix.affixId());
            buf.writeUtf(affix.statKey());
            buf.writeUtf(affix.operation());
            buf.writeVarInt(affix.tier());
            buf.writeDouble(affix.value());
        }

        buf.writeVarLong(pkt.goldDelta());
        buf.writeVarInt(pkt.itemsProcessed());
    }

    private static S2C_ForgeResultPacket decode(RegistryFriendlyByteBuf buf) {
        String actionType = buf.readUtf();
        boolean success = buf.readBoolean();
        String messageKey = buf.readUtf();
        String messageDetail = buf.readUtf();
        int newEnhance = buf.readVarInt();
        int bless = buf.readVarInt();
        int targetSlot = buf.readVarInt();

        int count = Math.max(0, Math.min(16, buf.readVarInt()));
        List<RpgEquipmentData.AffixInstance> affixes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            affixes.add(new RpgEquipmentData.AffixInstance(
                buf.readUtf(),
                buf.readUtf(),
                buf.readUtf(),
                buf.readVarInt(),
                buf.readDouble()
            ));
        }

        long goldDelta = buf.readVarLong();
        int processed = buf.readVarInt();
        return new S2C_ForgeResultPacket(
            actionType, success, messageKey, messageDetail,
            newEnhance, bless, targetSlot, List.copyOf(affixes), goldDelta, processed
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
