package com.realmbridge.rpg.common.network.m4;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.DialogueOptionView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.ShopOfferView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C payload delivering a complete NPC dialogue node + optional shop & pity-token exchange catalog.
 */
public record S2C_OpenNpcDialoguePacket(
    String npcId,
    String npcNameKey,
    String npcTitleKey,
    String system,
    String role,
    String nodeId,
    String speakerKey,
    String textKey,
    String fallbackText,
    boolean openShopTab,
    List<DialogueOptionView> options,
    List<ShopOfferView> shopOffers
) implements CustomPacketPayload {
    public static final Type<S2C_OpenNpcDialoguePacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "s2c_open_npc_dialogue"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2C_OpenNpcDialoguePacket> STREAM_CODEC =
        StreamCodec.of(S2C_OpenNpcDialoguePacket::encode, S2C_OpenNpcDialoguePacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, S2C_OpenNpcDialoguePacket pkt) {
        buf.writeUtf(pkt.npcId());
        buf.writeUtf(pkt.npcNameKey());
        buf.writeUtf(pkt.npcTitleKey());
        buf.writeUtf(pkt.system());
        buf.writeUtf(pkt.role());
        buf.writeUtf(pkt.nodeId());
        buf.writeUtf(pkt.speakerKey());
        buf.writeUtf(pkt.textKey());
        buf.writeUtf(pkt.fallbackText());
        buf.writeBoolean(pkt.openShopTab());
        buf.writeVarInt(pkt.options().size());
        for (DialogueOptionView opt : pkt.options()) {
            opt.write(buf);
        }
        buf.writeVarInt(pkt.shopOffers().size());
        for (ShopOfferView offer : pkt.shopOffers()) {
            offer.write(buf);
        }
    }

    private static S2C_OpenNpcDialoguePacket decode(RegistryFriendlyByteBuf buf) {
        String npcId = buf.readUtf();
        String npcNameKey = buf.readUtf();
        String npcTitleKey = buf.readUtf();
        String system = buf.readUtf();
        String role = buf.readUtf();
        String nodeId = buf.readUtf();
        String speakerKey = buf.readUtf();
        String textKey = buf.readUtf();
        String fallbackText = buf.readUtf();
        boolean openShopTab = buf.readBoolean();
        int optCount = buf.readVarInt();
        List<DialogueOptionView> options = new ArrayList<>(optCount);
        for (int i = 0; i < optCount; i++) {
            options.add(DialogueOptionView.read(buf));
        }
        int offerCount = buf.readVarInt();
        List<ShopOfferView> offers = new ArrayList<>(offerCount);
        for (int i = 0; i < offerCount; i++) {
            offers.add(ShopOfferView.read(buf));
        }
        return new S2C_OpenNpcDialoguePacket(
            npcId, npcNameKey, npcTitleKey, system, role, nodeId,
            speakerKey, textKey, fallbackText, openShopTab,
            List.copyOf(options), List.copyOf(offers)
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
