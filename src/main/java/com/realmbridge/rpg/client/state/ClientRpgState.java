package com.realmbridge.rpg.client.state;

import com.realmbridge.rpg.common.network.S2C_BossBarSyncPacket;
import com.realmbridge.rpg.common.network.S2C_CombatFeedbackPacket;
import com.realmbridge.rpg.common.network.S2C_CombatStatePacket;
import com.realmbridge.rpg.common.network.S2C_SyncPlayerProfilePacket;
import com.realmbridge.rpg.common.network.S2C_TelegraphSpawnPacket;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure data-holder client RPG state cache populated by S2C payloads.
 * Deliberately free of {@code net.minecraft.client.*} imports so it is safe to reference from common network handlers.
 * Wave 2 HUD, Telegraph Renderer, Floating Combat Text, and GUI screens read directly from this cache.
 */
public final class ClientRpgState {
    private static final int MAX_FEEDBACK_QUEUE = 100;
    private static final int MAX_TELEGRAPHS = 24;
    private static final long BOSS_BAR_STALE_TICKS = 40L;

    private static volatile PlayerRpgProfile profile = PlayerRpgProfile.DEFAULT;
    private static volatile Map<String, Double> computedStats = Map.of();
    private static volatile S2C_CombatStatePacket combatState = null;

    private static final Map<Integer, S2C_TelegraphSpawnPacket> ACTIVE_TELEGRAPHS =
        Collections.synchronizedMap(new LinkedHashMap<>());
    private static final Map<Integer, S2C_BossBarSyncPacket> ACTIVE_BOSS_BARS =
        Collections.synchronizedMap(new LinkedHashMap<>());
    private static final Map<Integer, Long> BOSS_BAR_LAST_SEEN_TICK =
        Collections.synchronizedMap(new LinkedHashMap<>());
    private static volatile long lastClientWorldTick = 0L;
    private static volatile String lastDimensionKey = "";
    private static final Deque<S2C_CombatFeedbackPacket> RECENT_FEEDBACK = new ArrayDeque<>();

    private ClientRpgState() {}

    public static void handleProfileSync(S2C_SyncPlayerProfilePacket packet) {
        profile = packet.profile();
        computedStats = packet.computedStats();
    }

    public static void handleCombatState(S2C_CombatStatePacket packet) {
        combatState = packet;
    }

    public static void handleCombatFeedback(S2C_CombatFeedbackPacket packet) {
        synchronized (RECENT_FEEDBACK) {
            while (RECENT_FEEDBACK.size() >= MAX_FEEDBACK_QUEUE) {
                RECENT_FEEDBACK.pollFirst();
            }
            RECENT_FEEDBACK.addLast(packet);
        }
    }

    public static void handleTelegraphSpawn(S2C_TelegraphSpawnPacket packet) {
        synchronized (ACTIVE_TELEGRAPHS) {
            if (ACTIVE_TELEGRAPHS.size() >= MAX_TELEGRAPHS) {
                var iter = ACTIVE_TELEGRAPHS.keySet().iterator();
                if (iter.hasNext()) {
                    iter.next();
                    iter.remove();
                }
            }
            ACTIVE_TELEGRAPHS.put(packet.telegraphId(), packet);
        }
    }

    public static void handleBossBarSync(S2C_BossBarSyncPacket packet) {
        synchronized (ACTIVE_BOSS_BARS) {
            if (!packet.active()) {
                ACTIVE_BOSS_BARS.remove(packet.bossEntityId());
                BOSS_BAR_LAST_SEEN_TICK.remove(packet.bossEntityId());
            } else {
                ACTIVE_BOSS_BARS.put(packet.bossEntityId(), packet);
                BOSS_BAR_LAST_SEEN_TICK.put(packet.bossEntityId(), lastClientWorldTick);
            }
        }
    }

    public static void pruneStaleBossBars(long currentWorldTick, String dimensionKey) {
        lastClientWorldTick = currentWorldTick;
        String safeDim = dimensionKey == null ? "" : dimensionKey;
        synchronized (ACTIVE_BOSS_BARS) {
            if (!safeDim.equals(lastDimensionKey)) {
                lastDimensionKey = safeDim;
                ACTIVE_BOSS_BARS.clear();
                BOSS_BAR_LAST_SEEN_TICK.clear();
                ACTIVE_TELEGRAPHS.clear();
                return;
            }
            if (ACTIVE_BOSS_BARS.isEmpty()) {
                return;
            }
            var it = ACTIVE_BOSS_BARS.keySet().iterator();
            while (it.hasNext()) {
                Integer id = it.next();
                long lastSeen = BOSS_BAR_LAST_SEEN_TICK.getOrDefault(id, currentWorldTick);
                if (currentWorldTick - lastSeen > BOSS_BAR_STALE_TICKS || currentWorldTick < lastSeen - 20L) {
                    it.remove();
                    BOSS_BAR_LAST_SEEN_TICK.remove(id);
                }
            }
        }
    }

    public static void pruneExpiredTelegraphs(long currentWorldTick) {
        synchronized (ACTIVE_TELEGRAPHS) {
            ACTIVE_TELEGRAPHS.values().removeIf(t -> currentWorldTick >= t.startWorldTick() + t.durationTicks());
        }
    }

    public static void clear() {
        profile = PlayerRpgProfile.DEFAULT;
        computedStats = Map.of();
        combatState = null;
        lastClientWorldTick = 0L;
        lastDimensionKey = "";
        ACTIVE_TELEGRAPHS.clear();
        synchronized (ACTIVE_BOSS_BARS) {
            ACTIVE_BOSS_BARS.clear();
            BOSS_BAR_LAST_SEEN_TICK.clear();
        }
        synchronized (RECENT_FEEDBACK) {
            RECENT_FEEDBACK.clear();
        }
    }

    public static PlayerRpgProfile getProfile() {
        return profile;
    }

    public static Map<String, Double> getComputedStats() {
        return computedStats;
    }

    public static S2C_CombatStatePacket getCombatState() {
        return combatState;
    }

    public static Collection<S2C_TelegraphSpawnPacket> getActiveTelegraphs() {
        synchronized (ACTIVE_TELEGRAPHS) {
            return java.util.List.copyOf(ACTIVE_TELEGRAPHS.values());
        }
    }

    public static Collection<S2C_BossBarSyncPacket> getActiveBossBars() {
        synchronized (ACTIVE_BOSS_BARS) {
            return java.util.List.copyOf(ACTIVE_BOSS_BARS.values());
        }
    }

    public static S2C_CombatFeedbackPacket pollFeedback() {
        synchronized (RECENT_FEEDBACK) {
            return RECENT_FEEDBACK.pollFirst();
        }
    }
}
