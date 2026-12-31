package com.realmbridge.rpg.server.dungeon;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Runtime state container for one active dungeon instance occupying a dedicated 1024x1024 slot
 * in {@code realmbridge:dungeon_pool}. All timestamps strictly use World Ticks.
 */
public final class DungeonInstance {
    public static final int MULTIPLAYER_DOWNED_DURATION_TICKS = 600; // 30 seconds
    public static final int SOLO_RESPAWN_INVULN_TICKS = 60;          // 3 seconds
    public static final int AUTO_RETURN_DELAY_TICKS = 1200;          // 60 seconds after clear
    public static final int DISCONNECT_RECONNECT_GRACE_TICKS = 6000; // 5 minutes

    public enum State {
        BUILDING,
        IN_PROGRESS,
        CLEARED,
        FAILED,
        CLOSING
    }

    public record ReturnLocation(
        ResourceKey<Level> dimension,
        double x,
        double y,
        double z,
        float yaw,
        float pitch
    ) {}

    public static final class MemberTelemetry {
        public final UUID playerUuid;
        public String playerName;
        public String branchId = "";
        public double damageDealt = 0.0;
        public double damageTaken = 0.0;
        public double healingDone = 0.0;
        public int perfectDodges = 0;
        public int deaths = 0;

        public MemberTelemetry(UUID playerUuid, String playerName) {
            this.playerUuid = playerUuid;
            this.playerName = playerName;
        }
    }

    private final String instanceId;
    private final DungeonSlotAllocator.AllocatedSlot slot;
    private final String dungeonId;
    private final String difficulty;
    private final int initialPartySize;
    private final int maxRevives;

    private final Set<UUID> memberUuids = new LinkedHashSet<>();
    private final Map<UUID, ReturnLocation> returnLocations = new ConcurrentHashMap<>();
    private final Map<UUID, MemberTelemetry> telemetryByPlayer = new LinkedHashMap<>();
    private final Map<UUID, Long> downedExpireTickByPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, Long> disconnectedGraceExpireTick = new ConcurrentHashMap<>();

    private State state = State.BUILDING;
    private DungeonArenaBuilder.BuildJob activeBuildJob;

    private long startTick = 0L;
    private long clearTick = 0L;
    private long closeAtTick = 0L;
    private int remainingRevives;
    private int totalDeaths = 0;
    private int bossStaggerCount = 0;

    private int currentRoomIndex = 0;
    private int currentWaveIndex = 0;
    private long nextWaveSpawnTick = 0L;
    private long nextHazardPulseTick = 0L;
    private int roomMechanicProgress = 0;
    private int unlockedCheckpointIndex = 0;

    private final Set<UUID> activeWaveMobs = ConcurrentHashMap.newKeySet();
    private UUID activeBossUuid = null;
    private boolean bossSpawned = false;

    public DungeonInstance(
        String instanceId,
        DungeonSlotAllocator.AllocatedSlot slot,
        String dungeonId,
        String difficulty,
        int initialPartySize,
        int maxRevives
    ) {
        this.instanceId = instanceId;
        this.slot = slot;
        this.dungeonId = dungeonId;
        this.difficulty = difficulty;
        this.initialPartySize = Math.max(1, Math.min(4, initialPartySize));
        this.maxRevives = Math.max(1, maxRevives);
        this.remainingRevives = this.maxRevives;
    }

    public String getInstanceId() {
        return this.instanceId;
    }

    public DungeonSlotAllocator.AllocatedSlot getSlot() {
        return this.slot;
    }

    public int getOriginX() {
        return this.slot.originX();
    }

    public int getOriginZ() {
        return this.slot.originZ();
    }

    public String getDungeonId() {
        return this.dungeonId;
    }

    public String getDifficulty() {
        return this.difficulty;
    }

    public int getInitialPartySize() {
        return this.initialPartySize;
    }

    public boolean isSoloRun() {
        return this.memberUuids.size() <= 1;
    }

    public void addMember(UUID playerUuid, String playerName, ReturnLocation returnLoc) {
        this.memberUuids.add(playerUuid);
        if (returnLoc != null) {
            this.returnLocations.putIfAbsent(playerUuid, returnLoc);
        }
        this.telemetryByPlayer.computeIfAbsent(playerUuid, id -> new MemberTelemetry(id, playerName));
    }

    public void removeMember(UUID playerUuid) {
        this.memberUuids.remove(playerUuid);
        this.downedExpireTickByPlayer.remove(playerUuid);
        this.disconnectedGraceExpireTick.remove(playerUuid);
    }

    public boolean hasMember(UUID playerUuid) {
        return this.memberUuids.contains(playerUuid);
    }

    public List<UUID> getMemberUuids() {
        return List.copyOf(this.memberUuids);
    }

    public ReturnLocation getReturnLocation(UUID playerUuid) {
        return this.returnLocations.get(playerUuid);
    }

    public MemberTelemetry getOrCreateTelemetry(UUID playerUuid, String name) {
        return this.telemetryByPlayer.computeIfAbsent(playerUuid, id -> new MemberTelemetry(id, name));
    }

    public List<MemberTelemetry> getAllTelemetry() {
        return new ArrayList<>(this.telemetryByPlayer.values());
    }

    public State getState() {
        return this.state;
    }

    public void setState(State state) {
        this.state = state;
    }

    public DungeonArenaBuilder.BuildJob getActiveBuildJob() {
        return this.activeBuildJob;
    }

    public void setActiveBuildJob(DungeonArenaBuilder.BuildJob job) {
        this.activeBuildJob = job;
    }

    public long getStartTick() {
        return this.startTick;
    }

    public void setStartTick(long startTick) {
        this.startTick = startTick;
    }

    public long getClearTick() {
        return this.clearTick;
    }

    public void setClearTick(long clearTick) {
        this.clearTick = clearTick;
    }

    public long getCloseAtTick() {
        return this.closeAtTick;
    }

    public void setCloseAtTick(long closeAtTick) {
        this.closeAtTick = closeAtTick;
    }

    public int getRemainingRevives() {
        return this.remainingRevives;
    }

    public int getMaxRevives() {
        return this.maxRevives;
    }

    public boolean consumeRevive() {
        if (this.remainingRevives <= 0) {
            return false;
        }
        this.remainingRevives--;
        return true;
    }

    public void resetRevivesForRetry() {
        this.remainingRevives = this.maxRevives;
        this.downedExpireTickByPlayer.clear();
    }

    public int getTotalDeaths() {
        return this.totalDeaths;
    }

    public void recordDeath(UUID playerUuid, String playerName) {
        this.totalDeaths++;
        getOrCreateTelemetry(playerUuid, playerName).deaths++;
    }

    public int getBossStaggerCount() {
        return this.bossStaggerCount;
    }

    public void incrementBossStaggerCount() {
        this.bossStaggerCount++;
    }

    public void markDowned(UUID playerUuid, long expireTick) {
        this.downedExpireTickByPlayer.put(playerUuid, expireTick);
    }

    public void clearDowned(UUID playerUuid) {
        this.downedExpireTickByPlayer.remove(playerUuid);
    }

    public boolean isPlayerDowned(UUID playerUuid) {
        return this.downedExpireTickByPlayer.containsKey(playerUuid);
    }

    public int getDownedRemainingTicks(UUID playerUuid, long nowTick) {
        Long exp = this.downedExpireTickByPlayer.get(playerUuid);
        if (exp == null) {
            return 0;
        }
        return (int) Math.max(0L, exp - nowTick);
    }

    public Map<UUID, Long> getDownedMap() {
        return this.downedExpireTickByPlayer;
    }

    public void markDisconnected(UUID playerUuid, long nowTick) {
        this.disconnectedGraceExpireTick.put(playerUuid, nowTick + DISCONNECT_RECONNECT_GRACE_TICKS);
    }

    public void clearDisconnected(UUID playerUuid) {
        this.disconnectedGraceExpireTick.remove(playerUuid);
    }

    public Map<UUID, Long> getDisconnectedGraceMap() {
        return this.disconnectedGraceExpireTick;
    }

    public int getCurrentRoomIndex() {
        return this.currentRoomIndex;
    }

    public void setCurrentRoomIndex(int idx) {
        this.currentRoomIndex = idx;
    }

    public int getCurrentWaveIndex() {
        return this.currentWaveIndex;
    }

    public void setCurrentWaveIndex(int idx) {
        this.currentWaveIndex = idx;
    }

    public long getNextWaveSpawnTick() {
        return this.nextWaveSpawnTick;
    }

    public void setNextWaveSpawnTick(long tick) {
        this.nextWaveSpawnTick = tick;
    }

    public long getNextHazardPulseTick() {
        return this.nextHazardPulseTick;
    }

    public void setNextHazardPulseTick(long tick) {
        this.nextHazardPulseTick = tick;
    }

    public int getRoomMechanicProgress() {
        return this.roomMechanicProgress;
    }

    public void setRoomMechanicProgress(int progress) {
        this.roomMechanicProgress = progress;
    }

    public int getUnlockedCheckpointIndex() {
        return this.unlockedCheckpointIndex;
    }

    public void setUnlockedCheckpointIndex(int idx) {
        this.unlockedCheckpointIndex = Math.max(this.unlockedCheckpointIndex, idx);
    }

    public Set<UUID> getActiveWaveMobs() {
        return this.activeWaveMobs;
    }

    public UUID getActiveBossUuid() {
        return this.activeBossUuid;
    }

    public void setActiveBossUuid(UUID bossUuid) {
        this.activeBossUuid = bossUuid;
    }

    public boolean isBossSpawned() {
        return this.bossSpawned;
    }

    public void setBossSpawned(boolean spawned) {
        this.bossSpawned = spawned;
    }
}
