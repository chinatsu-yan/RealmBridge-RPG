package com.realmbridge.rpg.common.network.m4;

import com.realmbridge.rpg.common.network.m4.M4PacketViews.QuestView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.WaystoneView;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Dedicated-server-safe client data cache for M4 NPC dialogues, overhead quest markers,
 * quest journal views, and waystone network.
 * Contains ZERO {@code net.minecraft.client.*} imports so common payload handlers stay server-safe.
 */
public final class ClientM4State {
    private static volatile S2C_OpenNpcDialoguePacket activeDialogue = null;
    private static volatile String currentRegionId = "";
    private static volatile String currentRegionNameKey = "";
    private static volatile boolean singleplayerWorld = true;
    private static volatile List<QuestView> quests = List.of();
    private static volatile List<WaystoneView> waystones = List.of();

    private static final Map<String, NpcQuestMarker> NPC_MARKERS = new ConcurrentHashMap<>();

    private static volatile Consumer<S2C_OpenNpcDialoguePacket> dialogueOpenListener = null;
    private static volatile BiConsumer<String, String> clientActionListener = null;

    private ClientM4State() {}

    public static void setDialogueOpenListener(Consumer<S2C_OpenNpcDialoguePacket> listener) {
        dialogueOpenListener = listener;
    }

    public static void setClientActionListener(BiConsumer<String, String> listener) {
        clientActionListener = listener;
    }

    public static void handleOpenDialogue(S2C_OpenNpcDialoguePacket packet) {
        activeDialogue = packet;
        Consumer<S2C_OpenNpcDialoguePacket> listener = dialogueOpenListener;
        if (listener != null) {
            listener.accept(packet);
        }
    }

    public static void handleSyncQuestData(S2C_SyncQuestDataPacket packet) {
        currentRegionId = packet.currentRegionId();
        currentRegionNameKey = packet.currentRegionNameKey();
        singleplayerWorld = packet.singleplayerWorld();
        NPC_MARKERS.clear();
        NPC_MARKERS.putAll(packet.npcMarkers());
        quests = packet.quests();
        waystones = packet.waystones();
    }

    public static void handleClientAction(S2C_M4ClientActionPacket packet) {
        BiConsumer<String, String> listener = clientActionListener;
        if (listener != null) {
            listener.accept(packet.action(), packet.target());
        }
    }

    public static void clear() {
        activeDialogue = null;
        currentRegionId = "";
        currentRegionNameKey = "";
        singleplayerWorld = true;
        NPC_MARKERS.clear();
        quests = List.of();
        waystones = List.of();
    }

    public static S2C_OpenNpcDialoguePacket getActiveDialogue() {
        return activeDialogue;
    }

    public static String getCurrentRegionId() {
        return currentRegionId;
    }

    public static String getCurrentRegionNameKey() {
        return currentRegionNameKey;
    }

    public static boolean isSingleplayerWorld() {
        return singleplayerWorld;
    }

    public static NpcQuestMarker getNpcMarker(String npcId) {
        if (npcId == null || npcId.isBlank()) {
            return NpcQuestMarker.NONE;
        }
        return NPC_MARKERS.getOrDefault(npcId, NpcQuestMarker.NONE);
    }

    public static Map<String, NpcQuestMarker> getAllNpcMarkers() {
        return Map.copyOf(NPC_MARKERS);
    }

    public static List<QuestView> getQuests() {
        return quests;
    }

    public static Optional<QuestView> findQuest(String questId) {
        if (questId == null || questId.isBlank()) {
            return Optional.empty();
        }
        for (QuestView q : quests) {
            if (questId.equals(q.questId())) {
                return Optional.of(q);
            }
        }
        return Optional.empty();
    }

    public static List<WaystoneView> getWaystones() {
        return waystones;
    }
}
