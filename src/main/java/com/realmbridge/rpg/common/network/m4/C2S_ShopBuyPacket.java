package com.realmbridge.rpg.common.network.m4;

import com.realmbridge.rpg.RpgMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * C2S payload sent when purchasing an item from an NPC gold shop or pity-token exchange.
 */
public record C2S_ShopBuyPacket(
    String npcId,
    String offerId
) implements CustomPacketPayload {
    public static final Type<C2S_ShopBuyPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "c2s_shop_buy"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2S_ShopBuyPacket> STREAM_CODEC =
        StreamCodec.of(
            (buf, pkt) -> {
                buf.writeUtf(pkt.npcId());
                buf.writeUtf(pkt.offerId());
            },
            buf -> new C2S_ShopBuyPacket(buf.readUtf(), buf.readUtf())
        );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
