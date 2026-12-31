package com.realmbridge.rpg.common.network;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C full profile and computed stat panel sync packet (docs/06 §4).
 */
public record S2C_SyncPlayerProfilePacket(
    PlayerRpgProfile profile,
    Map<String, Double> computedStats
) implements CustomPacketPayload {
    public static final Type<S2C_SyncPlayerProfilePacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "s2c_sync_player_profile"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2C_SyncPlayerProfilePacket> STREAM_CODEC =
        StreamCodec.of(S2C_SyncPlayerProfilePacket::encode, S2C_SyncPlayerProfilePacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, S2C_SyncPlayerProfilePacket pkt) {
        PlayerRpgProfile.STREAM_CODEC.encode(buf, pkt.profile());
        buf.writeVarInt(pkt.computedStats().size());
        for (Map.Entry<String, Double> entry : pkt.computedStats().entrySet()) {
            buf.writeUtf(entry.getKey());
            buf.writeDouble(entry.getValue());
        }
    }

    private static S2C_SyncPlayerProfilePacket decode(RegistryFriendlyByteBuf buf) {
        PlayerRpgProfile profile = PlayerRpgProfile.STREAM_CODEC.decode(buf);
        int size = buf.readVarInt();
        Map<String, Double> stats = new LinkedHashMap<>(size);
        for (int i = 0; i < size; i++) {
            stats.put(buf.readUtf(), buf.readDouble());
        }
        return new S2C_SyncPlayerProfilePacket(profile, Map.copyOf(stats));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
