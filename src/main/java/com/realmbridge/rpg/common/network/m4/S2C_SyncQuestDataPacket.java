package com.realmbridge.rpg.common.network.m4;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.QuestView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.WaystoneView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C payload synchronizing NPC overhead quest markers, full quest journal views,
 * unlocked/available waystones, and current region banner metadata for SP/LAN/Dedicated parity.
 */
public record S2C_SyncQuestDataPacket(
    String currentRegionId,
    String currentRegionNameKey,
    boolean singleplayerWorld,
    Map<String, NpcQuestMarker> npcMarkers,
    List<QuestView> quests,
    List<WaystoneView> waystones
) implements CustomPacketPayload {
    public static final Type<S2C_SyncQuestDataPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "s2c_sync_quest_data"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2C_SyncQuestDataPacket> STREAM_CODEC =
        StreamCodec.of(S2C_SyncQuestDataPacket::encode, S2C_SyncQuestDataPacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, S2C_SyncQuestDataPacket pkt) {
        buf.writeUtf(pkt.currentRegionId());
        buf.writeUtf(pkt.currentRegionNameKey());
        buf.writeBoolean(pkt.singleplayerWorld());
        buf.writeVarInt(pkt.npcMarkers().size());
        for (Map.Entry<String, NpcQuestMarker> entry : pkt.npcMarkers().entrySet()) {
            buf.writeUtf(entry.getKey());
            buf.writeVarInt(entry.getValue().ordinal());
        }
        buf.writeVarInt(pkt.quests().size());
        for (QuestView q : pkt.quests()) {
            q.write(buf);
        }
        buf.writeVarInt(pkt.waystones().size());
        for (WaystoneView w : pkt.waystones()) {
            w.write(buf);
        }
    }

    private static S2C_SyncQuestDataPacket decode(RegistryFriendlyByteBuf buf) {
        String regionId = buf.readUtf();
        String regionNameKey = buf.readUtf();
        boolean singleplayer = buf.readBoolean();
        int markerCount = buf.readVarInt();
        Map<String, NpcQuestMarker> markers = new LinkedHashMap<>(markerCount);
        for (int i = 0; i < markerCount; i++) {
            markers.put(buf.readUtf(), NpcQuestMarker.fromOrdinal(buf.readVarInt()));
        }
        int questCount = buf.readVarInt();
        List<QuestView> quests = new ArrayList<>(questCount);
        for (int i = 0; i < questCount; i++) {
            quests.add(QuestView.read(buf));
        }
        int wsCount = buf.readVarInt();
        List<WaystoneView> waystones = new ArrayList<>(wsCount);
        for (int i = 0; i < wsCount; i++) {
            waystones.add(WaystoneView.read(buf));
        }
        return new S2C_SyncQuestDataPacket(
            regionId, regionNameKey, singleplayer,
            Map.copyOf(markers), List.copyOf(quests), List.copyOf(waystones)
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
