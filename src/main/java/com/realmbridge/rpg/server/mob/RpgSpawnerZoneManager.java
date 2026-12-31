package com.realmbridge.rpg.server.mob;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgWorldModels;
import com.realmbridge.rpg.common.entity.BossAlkasEntity;
import com.realmbridge.rpg.common.entity.HolyFlamePillarEntity;
import com.realmbridge.rpg.common.entity.mob.BaguaNodeEntity;
import com.realmbridge.rpg.common.entity.mob.RpgM3Entities;
import com.realmbridge.rpg.common.entity.mob.RpgMobEntity;
import com.realmbridge.rpg.server.dungeon.DungeonPoolManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Manages open-world ecological mob spawning across all V1 adventure regions
 * (Lv.1-10 Twilight Wilds, Lv.11-20 Qinglan Bamboo, Lv.21-30 Rift Wasteland, plus Dev Sandbox)
 * and suppresses vanilla nocturnal hostile spawns (zombies, creepers, skeletons, etc.)
 * inside RPG adventure regions and the {@code realmbridge:dungeon_pool} dimension.
 */
public final class RpgSpawnerZoneManager {
    private static final int TICK_INTERVAL = 20;
    private static final double PLAYER_ACTIVATION_RADIUS = 72.0;

    private static final RpgSpawnerZoneManager INSTANCE = new RpgSpawnerZoneManager();

    public record SpawnEntry(String mobId, int weight, int minLevel, int maxLevel) {}

    public record SpawnerZoneConfig(
        String regionId,
        String dimensionId,
        String zoneId,
        double centerX,
        double centerY,
        double centerZ,
        double radius,
        int maxActive,
        int respawnTicks,
        double eliteUpgradeChance,
        List<SpawnEntry> entries
    ) {}

    public record RegionBoundsRule(
        String regionId,
        String dimensionId,
        int minX,
        int minY,
        int minZ,
        int maxX,
        int maxY,
        int maxZ,
        boolean allowNaturalVanillaSpawns
    ) {
        public boolean contains(String dimId, double x, double y, double z) {
            return this.dimensionId.equals(dimId)
                && x >= this.minX && x <= this.maxX
                && y >= this.minY && y <= this.maxY
                && z >= this.minZ && z <= this.maxZ;
        }
    }

    public record WorldBossAltarConfig(
        String regionId,
        String dimensionId,
        String bossId,
        double x,
        double y,
        double z,
        int respawnTicks,
        String summonItemId,
        double announceRadius
    ) {}

    private static final class ZoneRuntime {
        final Set<UUID> aliveMobs = ConcurrentHashMap.newKeySet();
        long nextSpawnTick = 0L;
    }

    private static final class AltarRuntime {
        UUID activeBossUuid;
        long nextAutoSpawnTick = 0L;
    }

    private volatile List<SpawnerZoneConfig> spawnerZones = List.of();
    private volatile List<RegionBoundsRule> regionRules = List.of();
    private volatile List<WorldBossAltarConfig> worldBossAltars = List.of();

    private final Map<String, ZoneRuntime> zoneStates = new ConcurrentHashMap<>();
    private final Map<String, AltarRuntime> altarStates = new ConcurrentHashMap<>();

    private RpgSpawnerZoneManager() {}

    public static RpgSpawnerZoneManager getInstance() {
        return INSTANCE;
    }

    public void reloadFromRegistry(RpgDataRegistry registry) {
        List<SpawnerZoneConfig> nextZones = new ArrayList<>();
        List<RegionBoundsRule> nextRules = new ArrayList<>();
        List<WorldBossAltarConfig> nextAltars = new ArrayList<>();

        for (RpgWorldModels.RegionData region : registry.regions().values()) {
            JsonObject raw = region.rawJson();
            if (raw == null) {
                continue;
            }
            String dim = region.dimension();
            boolean allowVanilla = true;
            if (raw.has("rules") && raw.get("rules").isJsonObject()) {
                JsonObject rules = raw.getAsJsonObject("rules");
                if (rules.has("natural_vanilla_spawns")) {
                    allowVanilla = rules.get("natural_vanilla_spawns").getAsBoolean();
                }
            }
            if (raw.has("bounds") && raw.get("bounds").isJsonObject()) {
                JsonObject b = raw.getAsJsonObject("bounds");
                nextRules.add(new RegionBoundsRule(
                    region.id(),
                    dim,
                    b.has("min_x") ? b.get("min_x").getAsInt() : Integer.MIN_VALUE,
                    b.has("min_y") ? b.get("min_y").getAsInt() : -64,
                    b.has("min_z") ? b.get("min_z").getAsInt() : Integer.MIN_VALUE,
                    b.has("max_x") ? b.get("max_x").getAsInt() : Integer.MAX_VALUE,
                    b.has("max_y") ? b.get("max_y").getAsInt() : 320,
                    b.has("max_z") ? b.get("max_z").getAsInt() : Integer.MAX_VALUE,
                    allowVanilla
                ));
            }

            if (raw.has("spawner_zones") && raw.get("spawner_zones").isJsonArray()) {
                for (JsonElement zEl : raw.getAsJsonArray("spawner_zones")) {
                    if (!zEl.isJsonObject()) {
                        continue;
                    }
                    JsonObject zObj = zEl.getAsJsonObject();
                    String zoneId = zObj.has("zone_id") ? zObj.get("zone_id").getAsString() : "";
                    if (zoneId.isBlank()) {
                        continue;
                    }
                    double[] center = readVec3(zObj, "center");
                    double radius = zObj.has("radius") ? zObj.get("radius").getAsDouble() : 24.0;
                    int maxActive = zObj.has("max_active") ? zObj.get("max_active").getAsInt() : 6;
                    int respawnTicks = zObj.has("respawn_ticks") ? zObj.get("respawn_ticks").getAsInt() : 300;
                    double eliteChance = zObj.has("elite_upgrade_chance") ? zObj.get("elite_upgrade_chance").getAsDouble() : 0.08;

                    List<SpawnEntry> entries = new ArrayList<>();
                    if (zObj.has("entries") && zObj.get("entries").isJsonArray()) {
                        for (JsonElement eEl : zObj.getAsJsonArray("entries")) {
                            if (!eEl.isJsonObject()) {
                                continue;
                            }
                            JsonObject eObj = eEl.getAsJsonObject();
                            entries.add(new SpawnEntry(
                                eObj.has("mob_id") ? eObj.get("mob_id").getAsString() : "",
                                eObj.has("weight") ? Math.max(1, eObj.get("weight").getAsInt()) : 10,
                                eObj.has("min_level") ? eObj.get("min_level").getAsInt() : region.minLevel(),
                                eObj.has("max_level") ? eObj.get("max_level").getAsInt() : region.maxLevel()
                            ));
                        }
                    }
                    if (!entries.isEmpty()) {
                        nextZones.add(new SpawnerZoneConfig(
                            region.id(), dim, zoneId, center[0], center[1], center[2],
                            radius, maxActive, respawnTicks, eliteChance, List.copyOf(entries)
                        ));
                    }
                }
            }

            if (raw.has("world_boss_altar") && raw.get("world_boss_altar").isJsonObject()) {
                JsonObject altar = raw.getAsJsonObject("world_boss_altar");
                double[] pos = readVec3(altar, "pos");
                nextAltars.add(new WorldBossAltarConfig(
                    region.id(),
                    dim,
                    altar.has("boss_id") ? altar.get("boss_id").getAsString() : "boss_mingyan",
                    pos[0], pos[1], pos[2],
                    altar.has("respawn_ticks") ? altar.get("respawn_ticks").getAsInt() : 36000,
                    altar.has("summon_item_id") ? altar.get("summon_item_id").getAsString() : "",
                    altar.has("announce_radius") ? altar.get("announce_radius").getAsDouble() : 200.0
                ));
            }
        }

        this.spawnerZones = List.copyOf(nextZones);
        this.regionRules = List.copyOf(nextRules);
        this.worldBossAltars = List.copyOf(nextAltars);
    }

    public List<SpawnerZoneConfig> getSpawnerZones() {
        return this.spawnerZones;
    }

    public List<RegionBoundsRule> getRegionRules() {
        return this.regionRules;
    }

    public boolean shouldBlockVanillaSpawn(String dimensionId, double x, double y, double z, EntitySpawnReason reason) {
        if (reason != EntitySpawnReason.NATURAL
            && reason != EntitySpawnReason.CHUNK_GENERATION
            && reason != EntitySpawnReason.PATROL
            && reason != EntitySpawnReason.REINFORCEMENT) {
            return false;
        }
        if (DungeonPoolManager.DUNGEON_POOL_DIMENSION_ID.equals(dimensionId)) {
            return true;
        }
        for (RegionBoundsRule rule : this.regionRules) {
            if (!rule.allowNaturalVanillaSpawns() && rule.contains(dimensionId, x, y, z)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public void onSpawnPlacementCheck(MobSpawnEvent.SpawnPlacementCheck event) {
        if (event.getEntityType().getCategory() != MobCategory.MONSTER) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        String dimId = serverLevel.dimension().identifier().toString();
        BlockPos pos = event.getPos();
        if (shouldBlockVanillaSpawn(dimId, pos.getX(), pos.getY(), pos.getZ(), event.getSpawnType())) {
            event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
        }
    }

    @SubscribeEvent
    public void onFinalizeSpawn(FinalizeSpawnEvent event) {
        Mob mob = event.getEntity();
        if (isRpgManagedEntity(mob)) {
            return;
        }
        if (mob.getType().getCategory() != MobCategory.MONSTER) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        String dimId = serverLevel.dimension().identifier().toString();
        if (shouldBlockVanillaSpawn(dimId, event.getX(), event.getY(), event.getZ(), event.getSpawnType())) {
            event.setSpawnCancelled(true);
        }
    }

    @SubscribeEvent
    public void onLevelTickPost(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        long nowTick = serverLevel.getGameTime();
        if (nowTick % TICK_INTERVAL != 0L) {
            return;
        }
        if (this.spawnerZones.isEmpty() && !RpgDataManager.getCurrent().regions().isEmpty()) {
            reloadFromRegistry(RpgDataManager.getCurrent());
        }
        String dimId = serverLevel.dimension().identifier().toString();
        List<ServerPlayer> players = serverLevel.players();
        if (players.isEmpty()) {
            return;
        }

        for (SpawnerZoneConfig zone : this.spawnerZones) {
            if (!zone.dimensionId().equals(dimId)) {
                continue;
            }
            if (!isAnyPlayerNear(players, zone.centerX(), zone.centerZ(), PLAYER_ACTIVATION_RADIUS)) {
                continue;
            }
            tickSpawnerZone(serverLevel, zone, nowTick);
        }

        for (WorldBossAltarConfig altar : this.worldBossAltars) {
            if (!altar.dimensionId().equals(dimId)) {
                continue;
            }
            tickWorldBossAltar(serverLevel, altar, players, nowTick);
        }
    }

    private void tickSpawnerZone(ServerLevel level, SpawnerZoneConfig zone, long nowTick) {
        ZoneRuntime runtime = this.zoneStates.computeIfAbsent(zone.zoneId(), k -> new ZoneRuntime());

        // Prune dead or unloaded mobs from active set
        Iterator<UUID> it = runtime.aliveMobs.iterator();
        while (it.hasNext()) {
            Entity ent = level.getEntity(it.next());
            if (ent == null || !ent.isAlive()) {
                it.remove();
            }
        }

        if (runtime.aliveMobs.size() >= zone.maxActive()) {
            return;
        }
        if (nowTick < runtime.nextSpawnTick) {
            return;
        }

        RpgMobEntity spawned = spawnZoneMob(level, zone, nowTick);
        if (spawned != null) {
            runtime.aliveMobs.add(spawned.getUUID());
            int stepDelay = Math.max(40, zone.respawnTicks() / Math.max(1, zone.maxActive()));
            runtime.nextSpawnTick = nowTick + stepDelay;
        } else {
            runtime.nextSpawnTick = nowTick + 60L;
        }
    }

    private RpgMobEntity spawnZoneMob(ServerLevel level, SpawnerZoneConfig zone, long nowTick) {
        RandomSource rand = level.getRandom();
        SpawnEntry entry = pickWeightedEntry(zone.entries(), rand);
        if (entry == null) {
            return null;
        }
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgWorldModels.MobData mobData = registry.mobEntities().get(entry.mobId());
        if (mobData == null) {
            return null;
        }

        double angle = rand.nextDouble() * Math.PI * 2.0;
        double dist = Math.sqrt(rand.nextDouble()) * zone.radius();
        double sx = zone.centerX() + Math.cos(angle) * dist;
        double sz = zone.centerZ() + Math.sin(angle) * dist;
        int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(sx), (int) Math.floor(sz));
        double sy = surfaceY > level.getMinY() + 1 ? surfaceY : zone.centerY();

        RpgMobEntity mob = RpgM3Entities.RPG_MOB.get().create(level, EntitySpawnReason.EVENT);
        if (mob == null) {
            return null;
        }
        int rolledLevel = entry.maxLevel() > entry.minLevel()
            ? entry.minLevel() + rand.nextInt(entry.maxLevel() - entry.minLevel() + 1)
            : entry.minLevel();

        boolean upgradeElite = !"elite".equalsIgnoreCase(mobData.tier())
            && rand.nextDouble() < zone.eliteUpgradeChance();
        List<String> affixes = resolveAffixesForMob(mobData, registry, upgradeElite, 0, rand);

        mob.snapTo(sx, sy, sz, rand.nextFloat() * 360.0F, 0.0F);
        mob.initializeFromData(mobData, rolledLevel, affixes, 1.0, 1.0, 1.0, upgradeElite);
        mob.setHomePosition(sx, sy, sz);
        mob.setSpawnerZoneId(zone.zoneId());
        level.addFreshEntity(mob);
        return mob;
    }

    /**
     * Spawns a configured {@link RpgMobEntity} at exact coordinates (shared by dungeons and admin commands).
     */
    public RpgMobEntity spawnConfiguredMob(
        ServerLevel level,
        String mobId,
        double x,
        double y,
        double z,
        int targetLevel,
        double hpMult,
        double atkMult,
        double toughnessMult,
        int extraRandomAffixes,
        String dungeonInstanceId
    ) {
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgWorldModels.MobData mobData = registry.mobEntities().get(mobId);
        if (mobData == null) {
            return null;
        }
        RpgMobEntity mob = RpgM3Entities.RPG_MOB.get().create(level, EntitySpawnReason.EVENT);
        if (mob == null) {
            return null;
        }
        List<String> affixes = resolveAffixesForMob(mobData, registry, false, extraRandomAffixes, level.getRandom());
        mob.snapTo(x, y, z, level.getRandom().nextFloat() * 360.0F, 0.0F);
        mob.initializeFromData(mobData, targetLevel, affixes, hpMult, atkMult, toughnessMult, false);
        mob.setHomePosition(x, y, z);
        mob.setDungeonInstanceId(dungeonInstanceId);
        level.addFreshEntity(mob);
        return mob;
    }

    private void tickWorldBossAltar(
        ServerLevel level,
        WorldBossAltarConfig altar,
        List<ServerPlayer> players,
        long nowTick
    ) {
        AltarRuntime runtime = this.altarStates.computeIfAbsent(altar.regionId() + ":" + altar.bossId(), k -> new AltarRuntime());
        if (runtime.activeBossUuid != null) {
            Entity existing = level.getEntity(runtime.activeBossUuid);
            if (existing != null && existing.isAlive()) {
                return;
            }
            runtime.activeBossUuid = null;
            runtime.nextAutoSpawnTick = nowTick + altar.respawnTicks();
        }
        if (runtime.nextAutoSpawnTick == 0L) {
            runtime.nextAutoSpawnTick = nowTick + 200L; // First spawn shortly after players visit
        }
        if (nowTick < runtime.nextAutoSpawnTick) {
            return;
        }
        if (!isAnyPlayerNear(players, altar.x(), altar.z(), Math.min(96.0, altar.announceRadius()))) {
            return;
        }
        summonWorldBossAtAltar(level, altar, runtime, nowTick);
    }

    public boolean tryManualSummonWorldBoss(ServerLevel level, ServerPlayer summoner, String regionId) {
        for (WorldBossAltarConfig altar : this.worldBossAltars) {
            if (!altar.regionId().equals(regionId)) {
                continue;
            }
            AltarRuntime runtime = this.altarStates.computeIfAbsent(altar.regionId() + ":" + altar.bossId(), k -> new AltarRuntime());
            if (runtime.activeBossUuid != null) {
                Entity existing = level.getEntity(runtime.activeBossUuid);
                if (existing != null && existing.isAlive()) {
                    return false;
                }
            }
            summonWorldBossAtAltar(level, altar, runtime, level.getGameTime());
            return true;
        }
        return false;
    }

    private void summonWorldBossAtAltar(
        ServerLevel level,
        WorldBossAltarConfig altar,
        AltarRuntime runtime,
        long nowTick
    ) {
        Mob boss = BossFightController.getInstance().spawnBossEncounter(
            level, altar.bossId(), "world", 1, altar.x(), altar.y(), altar.z(), ""
        );
        if (boss == null) {
            runtime.nextAutoSpawnTick = nowTick + 600L;
            return;
        }
        runtime.activeBossUuid = boss.getUUID();
        Component msg = Component.literal("[RealmBridge] World Boss awakened: ")
            .append(Component.translatable("realmbridge.boss." + altar.bossId() + ".name"));
        for (ServerPlayer player : level.players()) {
            double dx = player.getX() - altar.x();
            double dz = player.getZ() - altar.z();
            if (dx * dx + dz * dz <= altar.announceRadius() * altar.announceRadius()) {
                player.sendSystemMessage(msg);
            }
        }
    }

    public void notifyZoneMobKilled(String zoneId, UUID mobUuid) {
        if (zoneId == null || zoneId.isBlank() || mobUuid == null) {
            return;
        }
        ZoneRuntime runtime = this.zoneStates.get(zoneId);
        if (runtime != null) {
            runtime.aliveMobs.remove(mobUuid);
        }
    }

    public static List<String> resolveAffixesForMob(
        RpgWorldModels.MobData data,
        RpgDataRegistry registry,
        boolean upgradedToElite,
        int extraRandomAffixes,
        RandomSource rand
    ) {
        Map<String, Boolean> chosen = new LinkedHashMap<>();
        if (data != null && data.fixedAffixes() != null) {
            for (String fixed : data.fixedAffixes()) {
                if (fixed != null && !fixed.isBlank()) {
                    chosen.put(fixed, Boolean.TRUE);
                }
            }
        }

        int randMin = 0;
        int randMax = 0;
        if (data != null && data.rawJson() != null
            && data.rawJson().has("random_affix_count")
            && data.rawJson().get("random_affix_count").isJsonObject()) {
            JsonObject rc = data.rawJson().getAsJsonObject("random_affix_count");
            randMin = rc.has("min") ? rc.get("min").getAsInt() : 0;
            randMax = rc.has("max") ? rc.get("max").getAsInt() : randMin;
        }

        int toRoll = randMax > randMin ? (randMin + rand.nextInt(randMax - randMin + 1)) : randMin;
        if (upgradedToElite) {
            toRoll = Math.max(toRoll, 1 + rand.nextInt(2)); // 1..2 affixes on elite upgrade
        }
        toRoll += Math.max(0, extraRandomAffixes);

        if (toRoll > 0 && registry != null && !registry.mobAffixes().isEmpty()) {
            List<String> pool = new ArrayList<>(registry.mobAffixes().keySet());
            Collections.shuffle(pool, new java.util.Random(rand.nextLong()));
            for (String candidate : pool) {
                if (toRoll <= 0) {
                    break;
                }
                if (chosen.putIfAbsent(candidate, Boolean.TRUE) == null) {
                    toRoll--;
                }
            }
        }
        return List.copyOf(chosen.keySet());
    }

    private static SpawnEntry pickWeightedEntry(List<SpawnEntry> entries, RandomSource rand) {
        int total = 0;
        for (SpawnEntry e : entries) {
            total += Math.max(1, e.weight());
        }
        if (total <= 0) {
            return null;
        }
        int roll = rand.nextInt(total);
        int cursor = 0;
        for (SpawnEntry e : entries) {
            cursor += Math.max(1, e.weight());
            if (roll < cursor) {
                return e;
            }
        }
        return entries.get(entries.size() - 1);
    }

    private static boolean isAnyPlayerNear(List<ServerPlayer> players, double cx, double cz, double radius) {
        double rSq = radius * radius;
        for (ServerPlayer p : players) {
            if (p.isSpectator()) {
                continue;
            }
            double dx = p.getX() - cx;
            double dz = p.getZ() - cz;
            if (dx * dx + dz * dz <= rSq) {
                return true;
            }
        }
        return false;
    }

    private static boolean isRpgManagedEntity(Mob mob) {
        return mob instanceof RpgMobEntity
            || mob instanceof BossAlkasEntity
            || mob instanceof HolyFlamePillarEntity
            || mob instanceof BaguaNodeEntity
            || mob.getType().builtInRegistryHolder().key().identifier().getNamespace().equals(RpgMod.MOD_ID);
    }

    private static double[] readVec3(JsonObject obj, String field) {
        if (obj != null && obj.has(field) && obj.get(field).isJsonArray()) {
            JsonArray arr = obj.getAsJsonArray(field);
            if (arr.size() >= 3) {
                return new double[]{arr.get(0).getAsDouble(), arr.get(1).getAsDouble(), arr.get(2).getAsDouble()};
            }
        }
        return new double[]{0.0, 64.0, 0.0};
    }
}
