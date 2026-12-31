package com.realmbridge.rpg.server.mob;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgSkillData;
import com.realmbridge.rpg.common.data.RpgWorldModels;
import com.realmbridge.rpg.common.entity.BossAlkasEntity;
import com.realmbridge.rpg.common.entity.BossMingyanEntity;
import com.realmbridge.rpg.common.entity.BossXuanxiaoEntity;
import com.realmbridge.rpg.common.entity.FlyingSwordProjEntity;
import com.realmbridge.rpg.common.entity.HolyFlamePillarEntity;
import com.realmbridge.rpg.common.entity.mob.BaguaNodeEntity;
import com.realmbridge.rpg.common.entity.mob.BossWeakpointPart;
import com.realmbridge.rpg.common.entity.mob.RpgM3Entities;
import com.realmbridge.rpg.common.entity.mob.RpgMobEntity;
import com.realmbridge.rpg.common.math.TelegraphGeometry;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.S2C_BossBarSyncPacket;
import com.realmbridge.rpg.common.network.S2C_CombatFeedbackPacket;
import com.realmbridge.rpg.common.network.S2C_TelegraphSpawnPacket;
import com.realmbridge.rpg.common.registry.RpgEntities;
import com.realmbridge.rpg.common.registry.RpgSoundEvents;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Unified World-Tick multi-phase Boss Fight Controller for all 3 V1 Core Bosses:
 * - Boss 1: {@code boss_alkas} (Ashen Feather Lord, Alkas) — P1 Cleave/Slam/Charge -> P2 Holy Flame Pillars DR Shield -> P3 Ashen Storm & Stagger Burst
 * - Boss 2: {@code boss_mingyan} (Rift Dual-Phase Beast, Mingyan) — Dynamic Participant Scaling, Western Crimson/Eastern Azure Stance Shift, Polarity Split, Multipart Weakpoints
 * - Boss 3: {@code boss_xuanxiao} (Taixu Sword Spirit, Xuanxiao) — P1 Sword Pierce/Triple Blink/Blade Storm -> P2 Xuanming Bagua Life-Gate Nodes -> P3 Wanjian Guizong Interrupt & Execute Window
 *
 * All timers strictly use {@code ServerLevel.getGameTime()}. Syncs {@link S2C_BossBarSyncPacket} every 4 ticks.
 */
public final class BossFightController {
    public static final int BOSS_BAR_SYNC_INTERVAL_TICKS = 4;
    private static final double BOSS_BAR_SYNC_RADIUS = 64.0;
    private static final AtomicInteger BOSS_TELEGRAPH_SEQ = new AtomicInteger(50_000);

    private static final BossFightController INSTANCE = new BossFightController();

    @FunctionalInterface
    public interface BossSpawnFactory {
        Mob spawn(ServerLevel level, String bossId, double x, double y, double z);
    }

    @FunctionalInterface
    public interface BossLifecycleListener {
        void onBossDefeated(ServerLevel level, BossEncounter encounter, Mob bossEntity, ServerPlayer killer);
    }

    @FunctionalInterface
    public interface BossStaggerListener {
        void onBossStaggered(ServerLevel level, BossEncounter encounter, Mob bossEntity);
    }

    public record ScheduledTelegraph(
        int telegraphId,
        String skillId,
        String shape,
        String style,
        String dangerLevel,
        double originX,
        double originY,
        double originZ,
        float yaw,
        double radius,
        double innerRadius,
        double width,
        double length,
        double angleDeg,
        double damageMultiplier,
        boolean soloAdaptiveSoak,
        boolean riftPolarityCheck,
        boolean interruptibleChannel,
        long resolveTick,
        long lockTick,
        int trackingEntityId
    ) {}

    public static final class BossEncounter {
        public final UUID bossUuid;
        public final String bossId;
        public final String difficulty;
        public final String dungeonInstanceId;
        public final double arenaCenterX;
        public final double arenaCenterY;
        public final double arenaCenterZ;

        public int bossLevel;
        public double baseMaxHp;
        public double baseAtk;
        public double baseToughness;
        public int staggerDurationTicks = 90;
        public double staggerDamageMult = 1.35;
        public String lootTableId = "";
        public int xpReward = 1800;
        public boolean dynamicParticipantScaling = false;

        public int participantCount;
        public MobScalingRules.PartyScale activeScale;
        public double rpgHp;
        public double rpgMaxHp;
        public double toughness;
        public double maxToughness;
        public boolean staggered = false;
        public long staggerEndTick = 0L;
        public int staggerBreakCount = 0;

        public int currentPhase = 1;
        public boolean phase2Triggered = false;
        public boolean phase3Triggered = false;

        // Boss-specific runtime mechanics
        public double damageReduction = 0.0;        // Alkas P2 pillar DR shield
        public boolean invulnerablePhase = false;   // Xuanxiao P2 Bagua Ascend shield
        public long baguaExpireTick = 0L;
        public int mingyanStanceMode = 0;           // 0=crimson_demon, 1=azure_specter, 2=rift_rampage
        public long nextStanceShiftTick = 0L;
        public final Map<UUID, String> playerPolarities = new HashMap<>(); // "crimson" or "azure"
        public boolean channelingWanjian = false;
        public long wanjianResolveTick = 0L;
        public double wanjianInterruptToughness = 140.0;

        public long lastBarSyncTick = 0L;
        public long nextSkillCastTick = 0L;
        public long globalCooldownEndTick = 0L;
        public final Map<String, Long> skillCooldowns = new HashMap<>();
        public final List<ScheduledTelegraph> pendingTelegraphs = new ArrayList<>();
        public final List<UUID> activePropUuids = new ArrayList<>();
        public final Set<UUID> participantUuids = ConcurrentHashMap.newKeySet();

        public BossEncounter(
            UUID bossUuid,
            String bossId,
            String difficulty,
            String dungeonInstanceId,
            double arenaCenterX,
            double arenaCenterY,
            double arenaCenterZ,
            int initialPartySize
        ) {
            this.bossUuid = bossUuid;
            this.bossId = bossId;
            this.difficulty = difficulty;
            this.dungeonInstanceId = dungeonInstanceId == null ? "" : dungeonInstanceId;
            this.arenaCenterX = arenaCenterX;
            this.arenaCenterY = arenaCenterY;
            this.arenaCenterZ = arenaCenterZ;
            this.participantCount = Math.max(1, initialPartySize);
            this.activeScale = MobScalingRules.partyScaleForCount(this.participantCount);
        }

        public double hpFraction() {
            return this.rpgMaxHp > 0.0 ? Math.max(0.0, Math.min(1.0, this.rpgHp / this.rpgMaxHp)) : 0.0;
        }
    }

    private final Map<UUID, BossEncounter> encounters = new ConcurrentHashMap<>();
    private final Map<String, BossSpawnFactory> customBossFactories = new ConcurrentHashMap<>();
    private final List<BossLifecycleListener> lifecycleListeners = new ArrayList<>();
    private final List<BossStaggerListener> staggerListeners = new ArrayList<>();

    private BossFightController() {}

    public static BossFightController getInstance() {
        return INSTANCE;
    }

    /**
     * Allows {@code @m0-engine} to register concrete entity spawners for Boss 2 ({@code boss_mingyan})
     * and Boss 3 ({@code boss_xuanxiao}) once their entity classes are integrated.
     */
    public void registerBossFactory(String bossId, BossSpawnFactory factory) {
        if (bossId != null && factory != null) {
            this.customBossFactories.put(bossId, factory);
        }
    }

    public void addLifecycleListener(BossLifecycleListener listener) {
        if (listener != null) {
            this.lifecycleListeners.add(listener);
        }
    }

    public void addStaggerListener(BossStaggerListener listener) {
        if (listener != null) {
            this.staggerListeners.add(listener);
        }
    }

    public Optional<BossEncounter> getEncounter(UUID bossUuid) {
        return Optional.ofNullable(this.encounters.get(bossUuid));
    }

    /**
     * Spawns and attaches a Boss encounter for any of the 3 V1 Bosses.
     * Automatically locates concrete registered {@code EntityType} (e.g. {@code realmbridge:boss_alkas},
     * {@code realmbridge:boss_mingyan}, {@code realmbridge:boss_xuanxiao}) and safely falls back to a
     * boss-configured {@link RpgMobEntity} if a Boss 2/3 concrete entity type isn't registered yet.
     */
    public Mob spawnBossEncounter(
        ServerLevel level,
        String bossId,
        String difficulty,
        int partySize,
        double x,
        double y,
        double z,
        String dungeonInstanceId
    ) {
        Mob boss = createBossEntity(level, bossId, x, y, z);
        if (boss == null) {
            return null;
        }
        level.addFreshEntity(boss);
        attachEncounter(level, boss, bossId, difficulty, partySize, x, y, z, dungeonInstanceId);
        return boss;
    }

    public BossEncounter attachEncounter(
        ServerLevel level,
        Mob boss,
        String bossId,
        String difficulty,
        int partySize,
        double arenaX,
        double arenaY,
        double arenaZ,
        String dungeonInstanceId
    ) {
        BossEncounter enc = new BossEncounter(
            boss.getUUID(), bossId, difficulty, dungeonInstanceId, arenaX, arenaY, arenaZ, partySize
        );
        configureFromBossData(enc, RpgDataManager.getCurrent().findBoss(bossId).orElse(null), level.getGameTime());

        var maxHpAttr = boss.getAttribute(Attributes.MAX_HEALTH);
        if (maxHpAttr != null) {
            double vanillaMax = Math.max(100.0, Math.min(2048.0, enc.rpgMaxHp / 10.0));
            maxHpAttr.setBaseValue(vanillaMax);
            boss.setHealth((float) vanillaMax);
        }
        boss.setCustomName(Component.literal("[Lv." + enc.bossLevel + "] ")
            .withStyle(ChatFormatting.GOLD)
            .append(Component.translatable("realmbridge.boss." + bossId + ".name").withStyle(ChatFormatting.RED)));
        boss.setCustomNameVisible(true);
        syncBossEntityStates(boss, enc);
        this.encounters.put(boss.getUUID(), enc);
        return enc;
    }

    private Mob createBossEntity(ServerLevel level, String bossId, double x, double y, double z) {
        BossSpawnFactory factory = this.customBossFactories.get(bossId);
        if (factory != null) {
            return factory.spawn(level, bossId, x, y, z);
        }
        if ("boss_alkas".equals(bossId)) {
            BossAlkasEntity alkas = RpgEntities.BOSS_ALKAS.get().create(level, EntitySpawnReason.EVENT);
            if (alkas != null) {
                alkas.snapTo(x, y, z, 0.0F, 0.0F);
                return alkas;
            }
        } else if ("boss_mingyan".equals(bossId)) {
            BossMingyanEntity mingyan = RpgEntities.BOSS_MINGYAN.get().create(level, EntitySpawnReason.EVENT);
            if (mingyan != null) {
                mingyan.snapTo(x, y, z, 0.0F, 0.0F);
                return mingyan;
            }
        } else if ("boss_xuanxiao".equals(bossId)) {
            BossXuanxiaoEntity xuanxiao = RpgEntities.BOSS_XUANXIAO.get().create(level, EntitySpawnReason.EVENT);
            if (xuanxiao != null) {
                xuanxiao.snapTo(x, y, z, 0.0F, 0.0F);
                return xuanxiao;
            }
        }
        // Check dynamically if Boss 2 / Boss 3 EntityType is already registered under realmbridge:<bossId>
        Identifier entityId = Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, bossId);
        var typeOpt = BuiltInRegistries.ENTITY_TYPE.getOptional(entityId);
        if (typeOpt.isPresent()) {
            Entity created = typeOpt.get().create(level, EntitySpawnReason.EVENT);
            if (created instanceof Mob mob) {
                mob.snapTo(x, y, z, 0.0F, 0.0F);
                return mob;
            }
        }
        // Safe universal fallback: host Boss script on RpgMobEntity
        RpgMobEntity fallback = RpgM3Entities.RPG_MOB.get().create(level, EntitySpawnReason.EVENT);
        if (fallback != null) {
            fallback.snapTo(x, y, z, 0.0F, 0.0F);
            fallback.setMobId(bossId);
            fallback.setTier("elite");
            fallback.setArchetypeId("humanoid");
            fallback.setHomePosition(x, y, z);
            fallback.setLeashRadius(48.0);
        }
        return fallback;
    }

    private static void configureFromBossData(BossEncounter enc, RpgWorldModels.BossData data, long nowTick) {
        enc.bossLevel = "hard".equalsIgnoreCase(enc.difficulty) ? 22 : ("world".equalsIgnoreCase(enc.difficulty) ? 20 : 15);
        enc.baseMaxHp = 12_000.0;
        enc.baseAtk = 115.0;
        enc.baseToughness = 450.0;
        enc.staggerDurationTicks = 90;
        enc.staggerDamageMult = 1.35;
        enc.lootTableId = "loot_" + enc.bossId + "_" + enc.difficulty;

        if (data != null && data.rawJson() != null) {
            enc.xpReward = data.xpReward();
            enc.dynamicParticipantScaling = data.dynamicParticipantScaling();
            JsonObject raw = data.rawJson();
            enc.activeScale = MobScalingRules.resolvePartyScale(raw, enc.participantCount);
            if (raw.has("difficulties") && raw.get("difficulties").isJsonObject()) {
                JsonObject diffs = raw.getAsJsonObject("difficulties");
                JsonObject diffObj = diffs.has(enc.difficulty) && diffs.get(enc.difficulty).isJsonObject()
                    ? diffs.getAsJsonObject(enc.difficulty)
                    : firstObjectChild(diffs);
                if (diffObj != null) {
                    enc.bossLevel = diffObj.has("level") ? diffObj.get("level").getAsInt() : enc.bossLevel;
                    enc.staggerDurationTicks = diffObj.has("stagger_duration_ticks") ? diffObj.get("stagger_duration_ticks").getAsInt() : 90;
                    enc.staggerDamageMult = diffObj.has("stagger_damage_mult") ? diffObj.get("stagger_damage_mult").getAsDouble() : 1.35;
                    if (diffObj.has("loot_table_id")) {
                        enc.lootTableId = diffObj.get("loot_table_id").getAsString();
                    }
                    if (diffObj.has("base_stats") && diffObj.get("base_stats").isJsonObject()) {
                        JsonObject bs = diffObj.getAsJsonObject("base_stats");
                        enc.baseMaxHp = bs.has("max_hp") ? bs.get("max_hp").getAsDouble() : enc.baseMaxHp;
                        double pAtk = bs.has("phys_atk") ? bs.get("phys_atk").getAsDouble() : 115.0;
                        double mAtk = bs.has("magic_atk") ? bs.get("magic_atk").getAsDouble() : pAtk;
                        enc.baseAtk = Math.max(pAtk, mAtk);
                        enc.baseToughness = bs.has("toughness") ? bs.get("toughness").getAsDouble() : enc.baseToughness;
                    }
                }
            }
        }

        enc.rpgMaxHp = enc.baseMaxHp * enc.activeScale.hpMult();
        enc.rpgHp = enc.rpgMaxHp;
        enc.maxToughness = enc.baseToughness * enc.activeScale.toughnessMult();
        enc.toughness = enc.maxToughness;
        enc.nextSkillCastTick = nowTick + 40L;
        enc.nextStanceShiftTick = nowTick + 400L;
    }

    /**
     * Resets an encounter to full HP and clears props/telegraphs (used on party wipe before retry).
     */
    public void resetEncounter(ServerLevel level, UUID bossUuid, long nowTick) {
        BossEncounter enc = this.encounters.get(bossUuid);
        if (enc == null) {
            return;
        }
        cleanupProps(level, enc);
        enc.pendingTelegraphs.clear();
        enc.skillCooldowns.clear();
        enc.currentPhase = 1;
        enc.phase2Triggered = false;
        enc.phase3Triggered = false;
        enc.damageReduction = 0.0;
        enc.invulnerablePhase = false;
        enc.channelingWanjian = false;
        enc.staggered = false;
        enc.rpgHp = enc.rpgMaxHp;
        enc.toughness = enc.maxToughness;
        enc.mingyanStanceMode = 0;
        enc.nextSkillCastTick = nowTick + 50L;

        Entity ent = level.getEntity(bossUuid);
        if (ent instanceof Mob boss) {
            boss.snapTo(enc.arenaCenterX, enc.arenaCenterY, enc.arenaCenterZ, 0.0F, 0.0F);
            boss.setHealth(boss.getMaxHealth());
            boss.setTarget(null);
            clearBossActionState(boss);
            syncBossEntityStates(boss, enc);
        }
    }

    public void discardEncounter(ServerLevel level, UUID bossUuid) {
        BossEncounter enc = this.encounters.remove(bossUuid);
        if (enc == null) {
            return;
        }
        cleanupProps(level, enc);
        Entity ent = level.getEntity(bossUuid);
        if (ent != null) {
            sendBossBar(level, enc, ent.getId(), ent.getX(), ent.getY(), ent.getZ(), false, level.getGameTime());
            ent.discard();
        }
    }

    /**
     * Handles multipart weakpoint hits forwarded from {@link BossWeakpointPart}.
     */
    public boolean handleWeakpointPartHit(
        ServerLevel level,
        Mob boss,
        BossWeakpointPart<?> part,
        DamageSource source,
        float amount
    ) {
        float scaled = (float) (amount * part.getDamageMultiplier());
        BossEncounter enc = this.encounters.get(boss.getUUID());
        if (enc != null && part.isWeakpoint()) {
            applyBossStaggerDamage(level, enc, boss, 12.0 * part.getStaggerMultiplier(), level.getGameTime());
            RpgNetwork.sendToTrackingAndSelf(part, new S2C_CombatFeedbackPacket(
                S2C_CombatFeedbackPacket.FeedbackType.DAMAGE_CRIT,
                part.getX(), part.getY() + 0.6, part.getZ(),
                scaled * 10.0F, "physical", "vfx_stagger_break", boss.getId()
            ));
        }
        return boss.hurtServer(level, source, scaled);
    }

    @SubscribeEvent
    public void onLevelTickPost(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || this.encounters.isEmpty()) {
            return;
        }
        long nowTick = level.getGameTime();
        Iterator<Map.Entry<UUID, BossEncounter>> it = this.encounters.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, BossEncounter> entry = it.next();
            BossEncounter enc = entry.getValue();
            Entity rawEntity = level.getEntity(enc.bossUuid);
            if (!(rawEntity instanceof Mob boss)) {
                continue; // Chunk unloaded temporarily; wait
            }
            if (!boss.isAlive()) {
                cleanupProps(level, enc);
                sendBossBar(level, enc, boss.getId(), boss.getX(), boss.getY(), boss.getZ(), false, nowTick);
                it.remove();
                continue;
            }
            tickBossEncounter(level, enc, boss, nowTick);
        }
    }

    private void tickBossEncounter(ServerLevel level, BossEncounter enc, Mob boss, long nowTick) {
        // 1. Dynamic World Boss participant scaling (Boss 2 Mingyan)
        List<ServerPlayer> nearbyPlayers = findNearbyCombatPlayers(level, boss, 42.0);
        if (enc.dynamicParticipantScaling && !nearbyPlayers.isEmpty()) {
            for (ServerPlayer p : nearbyPlayers) {
                enc.participantUuids.add(p.getUUID());
            }
            int activeCount = Math.max(1, enc.participantUuids.size());
            if (activeCount > enc.participantCount) {
                MobScalingRules.PartyScale oldScale = enc.activeScale;
                MobScalingRules.PartyScale newScale = MobScalingRules.partyScaleForCount(activeCount);
                double[] rescaled = MobScalingRules.rescaleRemainingHp(enc.rpgHp, enc.baseMaxHp, oldScale, newScale);
                enc.participantCount = activeCount;
                enc.activeScale = newScale;
                enc.rpgHp = rescaled[0];
                enc.rpgMaxHp = rescaled[1];
                double toughRatio = enc.maxToughness > 0.0 ? enc.toughness / enc.maxToughness : 1.0;
                enc.maxToughness = enc.baseToughness * newScale.toughnessMult();
                enc.toughness = enc.maxToughness * toughRatio;
            }
        }

        // 2. Sync Boss Bar every 4 World Ticks (strictly matching M3 spec)
        if (nowTick - enc.lastBarSyncTick >= BOSS_BAR_SYNC_INTERVAL_TICKS) {
            enc.lastBarSyncTick = nowTick;
            sendBossBar(level, enc, boss.getId(), boss.getX(), boss.getY(), boss.getZ(), true, nowTick);
        }

        // 3. Stagger recovery
        if (enc.staggered) {
            boss.getNavigation().stop();
            if (nowTick >= enc.staggerEndTick) {
                enc.staggered = false;
                enc.toughness = enc.maxToughness;
                syncBossEntityStates(boss, enc);
            }
            return;
        }

        // 4. Resolve pending ground telegraphs
        tickPendingTelegraphs(level, enc, boss, nowTick);

        if (nearbyPlayers.isEmpty()) {
            return;
        }

        // 5. Boss-specific phase transitions & mechanics
        switch (enc.bossId) {
            case "boss_alkas" -> tickAlkasMechanics(level, enc, boss, nearbyPlayers, nowTick);
            case "boss_mingyan" -> tickMingyanMechanics(level, enc, boss, nearbyPlayers, nowTick);
            case "boss_xuanxiao" -> tickXuanxiaoMechanics(level, enc, boss, nearbyPlayers, nowTick);
            default -> {
            }
        }

        // 6. Rotation skill casting (if not invulnerable/channeling)
        if (!enc.invulnerablePhase && !enc.channelingWanjian && nowTick >= enc.nextSkillCastTick && nowTick >= enc.globalCooldownEndTick) {
            castNextBossSkill(level, enc, boss, nearbyPlayers, nowTick);
        }
    }

    // ==================== Boss 1: Ashen Feather Lord, Alkas ====================

    private void tickAlkasMechanics(
        ServerLevel level,
        BossEncounter enc,
        Mob boss,
        List<ServerPlayer> players,
        long nowTick
    ) {
        double hpPct = enc.hpFraction();

        // Update pillar DR shield status
        if (!enc.activePropUuids.isEmpty()) {
            int alivePillars = 0;
            Iterator<UUID> it = enc.activePropUuids.iterator();
            while (it.hasNext()) {
                Entity prop = level.getEntity(it.next());
                if (prop instanceof HolyFlamePillarEntity pillar && pillar.isAlive() && !pillar.isShattered()) {
                    alivePillars++;
                } else {
                    it.remove();
                    // Breaking a Holy Flame Pillar chunks Alkas toughness by 35% and amplifies burst window
                    applyBossStaggerDamage(level, enc, boss, enc.maxToughness * 0.35, nowTick);
                }
            }
            enc.damageReduction = alivePillars > 0 ? 0.65 : 0.0;
        } else {
            enc.damageReduction = 0.0;
        }

        // Phase 2 transition (<= 55% HP from boss_alkas.json, spawns 2-4 pillars scaled by party size)
        double p2Threshold = readPhaseTriggerHp(enc.bossId, 1, 0.55);
        if (!enc.phase2Triggered && hpPct <= p2Threshold) {
            enc.phase2Triggered = true;
            enc.currentPhase = 2;
            syncBossEntityStates(boss, enc);
            if (boss instanceof BossAlkasEntity alkas) {
                alkas.triggerAction(BossAlkasEntity.ACTION_PHASE2_IGNITE, nowTick, 40);
            }
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(),
                RpgSoundEvents.BOSS_ALKAS_IGNITE.get(), SoundSource.HOSTILE, 1.5F, 0.92F);
            broadcastCombatMessage(players, Component.translatableWithFallback(
                "realmbridge.boss.alkas.phase2_announce",
                "【烬羽领主·阿尔卡斯】圣火燃堂！击破圣火符文柱可破除减伤护盾！"
            ).withStyle(ChatFormatting.GOLD));
            spawnAlkasHolyFlamePillars(level, enc, boss);
            triggerNamedSkill(level, enc, boss, players.get(0), "boss_alkas_phase2_ignite", nowTick);
        }

        // Phase 3 Climax (<= 35% HP: Ashen Feather Storm + stagger burst window)
        if (!enc.phase3Triggered && hpPct <= 0.35) {
            enc.phase3Triggered = true;
            enc.currentPhase = 3;
            syncBossEntityStates(boss, enc);
            broadcastCombatMessage(players, Component.translatableWithFallback(
                "realmbridge.boss.alkas.phase3_announce",
                "【烬羽领主·阿尔卡斯】进入终极阶段「烬羽风暴」！小心陨石红圈并抓住破韧窗口！"
            ).withStyle(ChatFormatting.RED));
            for (int i = 0; i < Math.min(3, players.size()); i++) {
                triggerNamedSkill(level, enc, boss, players.get(i), "boss_alkas_meteor_rain", nowTick + i * 10L);
            }
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(),
                RpgSoundEvents.BOSS_ALKAS_IGNITE.get(), SoundSource.HOSTILE, 1.5F, 0.85F);
        }
    }

    private void spawnAlkasHolyFlamePillars(ServerLevel level, BossEncounter enc, Mob boss) {
        // Solo: 2 pillars (low HP 0.7x so solo players clear smoothly); 2-4p: 3-4 pillars
        int count = enc.participantCount <= 1 ? 2 : Math.min(4, enc.participantCount + 1);
        double pillarHp = enc.participantCount <= 1 ? 56.0 : 80.0;

        for (int i = 0; i < count; i++) {
            HolyFlamePillarEntity pillar = RpgEntities.PROP_HOLY_FLAME_PILLAR.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (pillar == null) {
                continue;
            }
            double angle = (Math.PI * 2.0 * i) / count;
            double px = enc.arenaCenterX + Math.cos(angle) * 9.5;
            double pz = enc.arenaCenterZ + Math.sin(angle) * 9.5;
            pillar.snapTo(px, enc.arenaCenterY, pz, 0.0F, 0.0F);
            var hpAttr = pillar.getAttribute(Attributes.MAX_HEALTH);
            if (hpAttr != null) {
                hpAttr.setBaseValue(pillarHp);
                pillar.setHealth((float) pillarHp);
            }
            pillar.setEmpowered(true);
            level.addFreshEntity(pillar);
            enc.activePropUuids.add(pillar.getUUID());
        }
        enc.damageReduction = 0.65;
    }

    // ==================== Boss 2: Rift Dual-Phase Beast, Mingyan ====================

    private void tickMingyanMechanics(
        ServerLevel level,
        BossEncounter enc,
        Mob boss,
        List<ServerPlayer> players,
        long nowTick
    ) {
        double hpPct = enc.hpFraction();

        // Phase 2 Rift Rampage at <= 50% HP
        double p2Threshold = readPhaseTriggerHp(enc.bossId, 1, 0.50);
        if (!enc.phase2Triggered && hpPct <= p2Threshold) {
            enc.phase2Triggered = true;
            enc.currentPhase = 2;
            enc.mingyanStanceMode = BossMingyanEntity.PHASE_RIFT_RAMPAGE; // Dual Full Power
            syncBossEntityStates(boss, enc);
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(),
                RpgSoundEvents.BOSS_ALKAS_IGNITE.get(), SoundSource.HOSTILE, 1.5F, 0.78F);
            assignRiftPolarities(players, enc, level);
            triggerNamedSkill(level, enc, boss, players.get(0), "boss_mingyan_rift_rampage", nowTick);
            return;
        }

        // Phase 1 alternating Western Crimson Demon (0) <-> Eastern Azure Specter (1) every 400 ticks
        if (!enc.phase2Triggered && nowTick >= enc.nextStanceShiftTick) {
            enc.nextStanceShiftTick = nowTick + 400L;
            enc.mingyanStanceMode = enc.mingyanStanceMode == BossMingyanEntity.PHASE_PYRO_DEMON
                ? BossMingyanEntity.PHASE_YIN_SPECTER
                : BossMingyanEntity.PHASE_PYRO_DEMON;
            syncBossEntityStates(boss, enc);
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(),
                RpgSoundEvents.SKILL_ARCANE_CAST.get(), SoundSource.HOSTILE, 1.3F, enc.mingyanStanceMode == 0 ? 0.85F : 1.15F);
            triggerNamedSkill(level, enc, boss, players.get(0), "boss_mingyan_phase_shift", nowTick);
            Component stanceMsg = enc.mingyanStanceMode == BossMingyanEntity.PHASE_PYRO_DEMON
                ? Component.translatableWithFallback(
                    "realmbridge.boss.mingyan.stance_crimson",
                    "【溟炎魔尊】切换至「西幻炽魔相」· 炽焰拍击与熔岩横扫强化！"
                ).withStyle(ChatFormatting.RED)
                : Component.translatableWithFallback(
                    "realmbridge.boss.mingyan.stance_azure",
                    "【溟炎魔尊】切换至「东方幽煞相」· 阴煞灵环与追踪魂箭来袭！"
                ).withStyle(ChatFormatting.AQUA);
            broadcastCombatMessage(players, stanceMsg);
        }
    }

    private void assignRiftPolarities(List<ServerPlayer> players, BossEncounter enc, ServerLevel level) {
        enc.playerPolarities.clear();
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            String color = (i % 2 == 0) ? "crimson" : "azure";
            enc.playerPolarities.put(p.getUUID(), color);
            Component polarityLabel = "crimson".equals(color)
                ? Component.translatableWithFallback("realmbridge.boss.mingyan.polarity_crimson", "炽红印记 (+X 半场)")
                    .withStyle(ChatFormatting.RED)
                : Component.translatableWithFallback("realmbridge.boss.mingyan.polarity_azure", "幽青印记 (-X 半场)")
                    .withStyle(ChatFormatting.AQUA);
            p.sendSystemMessage(Component.translatableWithFallback(
                "realmbridge.boss.mingyan.rift_polarity_announce",
                "【溟炎·裂界暴走】你的灵魔印记为 %s — 请立于同色安全半场或极限闪避规避！",
                polarityLabel
            ).withStyle(ChatFormatting.GOLD));
        }
    }

    // ==================== Boss 3: Taixu Sword Spirit, Xuanxiao ====================

    private void tickXuanxiaoMechanics(
        ServerLevel level,
        BossEncounter enc,
        Mob boss,
        List<ServerPlayer> players,
        long nowTick
    ) {
        double hpPct = enc.hpFraction();

        // Check active Bagua Array nodes during P2 ascend
        if (enc.invulnerablePhase && !enc.activePropUuids.isEmpty()) {
            int remainingDormant = 0;
            for (UUID propId : enc.activePropUuids) {
                Entity prop = level.getEntity(propId);
                if (prop instanceof BaguaNodeEntity node && node.isAlive() && !node.isActivated()) {
                    remainingDormant++;
                }
            }
            if (remainingDormant == 0) {
                // All life-gate nodes cleared! Break invulnerability and trigger Stagger vulnerability window!
                enc.invulnerablePhase = false;
                cleanupProps(level, enc);
                broadcastCombatMessage(players, Component.translatableWithFallback(
                    "realmbridge.boss.xuanxiao.bagua_broken",
                    "【玄冥八卦阵破！】太虚剑灵玄霄护体崩散，陷入破防虚弱！"
                ).withStyle(ChatFormatting.AQUA));
                forceBossStagger(level, enc, boss, 100, nowTick);
                return;
            }
            if (nowTick >= enc.baguaExpireTick) {
                // Failed to clear nodes in time -> unleash lethal Sword Rain and end invulnerability
                enc.invulnerablePhase = false;
                cleanupProps(level, enc);
                broadcastCombatMessage(players, Component.translatableWithFallback(
                    "realmbridge.boss.xuanxiao.bagua_failed",
                    "【八卦阵未破！】太虚剑雨倾泻而下，注意翻滚规避！"
                ).withStyle(ChatFormatting.RED));
                for (ServerPlayer p : players) {
                    triggerNamedSkill(level, enc, boss, p, "boss_xuanxiao_sword_rain", nowTick);
                }
                return;
            }
        }

        // Check P3 Wanjian Guizong channel completion
        if (enc.channelingWanjian && nowTick >= enc.wanjianResolveTick) {
            enc.channelingWanjian = false;
            // Channel completed un-interrupted -> Pending telegraph detonates automatically
        }

        // Phase 2 Bagua Ascend at <= 60% HP (from boss_xuanxiao.json)
        double p2Threshold = readPhaseTriggerHp(enc.bossId, 1, 0.60);
        if (!enc.phase2Triggered && hpPct <= p2Threshold) {
            enc.phase2Triggered = true;
            enc.currentPhase = 2;
            enc.invulnerablePhase = true;
            enc.baguaExpireTick = nowTick + 360L; // 18 seconds
            syncBossEntityStates(boss, enc);
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(),
                RpgSoundEvents.SKILL_SWORD_QI.get(), SoundSource.HOSTILE, 1.5F, 0.88F);
            broadcastCombatMessage(players, Component.translatableWithFallback(
                "realmbridge.boss.xuanxiao.phase2_announce",
                "【太虚镇岳剑灵·玄霄】御剑升空展开「玄冥八卦剑阵」！依次踩亮或击破所有生门阵眼即可破除无敌！"
            ).withStyle(ChatFormatting.AQUA));
            spawnXuanxiaoBaguaNodes(level, enc, boss);
            triggerNamedSkill(level, enc, boss, players.get(0), "boss_xuanxiao_bagua_ascend", nowTick);
            return;
        }

        // Phase 3 Wanjian Guizong at <= 30% HP (or <= 25% Hard per JSON)
        double p3Threshold = "hard".equalsIgnoreCase(enc.difficulty)
            ? readPhaseTriggerHp(enc.bossId, 2, 0.25)
            : 0.30;
        if (!enc.phase3Triggered && !enc.invulnerablePhase && hpPct <= p3Threshold) {
            enc.phase3Triggered = true;
            enc.currentPhase = 3;
            enc.channelingWanjian = true;
            enc.wanjianResolveTick = nowTick + 160L;
            // Solo-safe 1.0x interrupt threshold so solo player can reliably stagger-break Wanjian!
            enc.wanjianInterruptToughness = 140.0 * enc.activeScale.toughnessMult();
            enc.toughness = Math.min(enc.toughness, enc.wanjianInterruptToughness);
            syncBossEntityStates(boss, enc);
            level.playSound(null, boss.getX(), boss.getY(), boss.getZ(),
                RpgSoundEvents.SKILL_SWORD_QI.get(), SoundSource.HOSTILE, 1.6F, 1.18F);
            triggerNamedSkill(level, enc, boss, players.get(0), "boss_xuanxiao_wanjian", nowTick);
            broadcastCombatMessage(players, Component.translatableWithFallback(
                "realmbridge.boss.xuanxiao.phase3_announce",
                "【太虚镇岳剑灵·玄霄】蓄力释放「万剑归宗」！立即倾泻破韧技打断以开启超长斩杀窗口！"
            ).withStyle(ChatFormatting.GOLD));
        }
    }

    private void spawnXuanxiaoBaguaNodes(ServerLevel level, BossEncounter enc, Mob boss) {
        // Solo: 3 (or 2 from JSON) reachable life-gate nodes; 2p: 3; 3-4p: 4
        int count = switch (enc.participantCount) {
            case 1 -> 3;
            case 2 -> 3;
            default -> 4;
        };
        for (int i = 0; i < count; i++) {
            BaguaNodeEntity node = RpgM3Entities.PROP_BAGUA_NODE.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (node == null) {
                continue;
            }
            double angle = (Math.PI * 2.0 * i) / count;
            double nx = enc.arenaCenterX + Math.cos(angle) * 8.5;
            double nz = enc.arenaCenterZ + Math.sin(angle) * 8.5;
            node.snapTo(nx, enc.arenaCenterY, nz, 0.0F, 0.0F);
            node.configure(boss.getUUID(), i);
            level.addFreshEntity(node);
            enc.activePropUuids.add(node.getUUID());
        }
    }

    // ==================== Skill Rotation & Telegraph Execution ====================

    private void castNextBossSkill(
        ServerLevel level,
        BossEncounter enc,
        Mob boss,
        List<ServerPlayer> players,
        long nowTick
    ) {
        RpgWorldModels.BossData bossData = RpgDataManager.getCurrent().findBoss(enc.bossId).orElse(null);
        List<String> candidateSkills = resolvePhaseRotation(enc, bossData, nowTick);
        if (candidateSkills.isEmpty()) {
            enc.nextSkillCastTick = nowTick + 40L;
            return;
        }
        String skillId = candidateSkills.get(level.getRandom().nextInt(candidateSkills.size()));
        ServerPlayer target = selectTargetAvoidingSoloDeadlock(enc, boss, players, level);
        if (target == null) {
            return;
        }
        triggerNamedSkill(level, enc, boss, target, skillId, nowTick);
        enc.skillCooldowns.put(skillId, nowTick + 120L);
        enc.globalCooldownEndTick = nowTick + 55L;
        enc.nextSkillCastTick = nowTick + 70L;
    }

    private List<String> resolvePhaseRotation(BossEncounter enc, RpgWorldModels.BossData data, long nowTick) {
        List<String> ready = new ArrayList<>();
        if (data != null && data.rawJson() != null && data.rawJson().has("phases") && data.rawJson().get("phases").isJsonArray()) {
            JsonArray phases = data.rawJson().getAsJsonArray("phases");
            int phaseIdx = Math.max(0, Math.min(enc.currentPhase - 1, phases.size() - 1));
            JsonObject pObj = phases.get(phaseIdx).getAsJsonObject();
            if (pObj.has("skill_rotation") && pObj.get("skill_rotation").isJsonArray()) {
                for (JsonElement sEl : pObj.getAsJsonArray("skill_rotation")) {
                    if (!sEl.isJsonObject()) {
                        continue;
                    }
                    JsonObject sObj = sEl.getAsJsonObject();
                    boolean hardOnly = sObj.has("hard_only") && sObj.get("hard_only").getAsBoolean();
                    if (hardOnly && !"hard".equalsIgnoreCase(enc.difficulty)) {
                        continue;
                    }
                    String sid = sObj.has("skill_id") ? sObj.get("skill_id").getAsString() : "";
                    if (sid.isBlank()) {
                        continue;
                    }
                    // Mingyan P1 stance preference filter
                    if ("boss_mingyan".equals(enc.bossId) && !enc.phase2Triggered) {
                        if (enc.mingyanStanceMode == 0 && (sid.contains("specter") || sid.contains("soul_barrage"))) {
                            continue;
                        }
                        if (enc.mingyanStanceMode == 1 && (sid.contains("flame_slam") || sid.contains("magma_sweep"))) {
                            continue;
                        }
                    }
                    long readyTick = enc.skillCooldowns.getOrDefault(sid, 0L);
                    if (nowTick >= readyTick) {
                        ready.add(sid);
                    }
                }
            }
        }
        return ready;
    }

    private void triggerNamedSkill(
        ServerLevel level,
        BossEncounter enc,
        Mob boss,
        ServerPlayer target,
        String skillId,
        long nowTick
    ) {
        RpgSkillData skill = RpgDataManager.getCurrent().findSkill(skillId).orElse(null);
        if (skill == null) {
            return;
        }
        double dx = target.getX() - boss.getX();
        double dz = target.getZ() - boss.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        boss.setYRot(yaw);
        boss.yBodyRot = yaw;

        // Trigger Boss 1 / Boss 2 / Boss 3 animation clips cleanly
        int animDuration = Math.max(22, skill.windupTicks() + 14);
        if (boss instanceof BossAlkasEntity alkas) {
            int animAction = switch (skillId) {
                case "boss_alkas_slash_cleave" -> BossAlkasEntity.ACTION_SLASH_CLEAVE;
                case "boss_alkas_charge_rush" -> BossAlkasEntity.ACTION_CHARGE_RUSH;
                case "boss_alkas_shield_slam", "boss_alkas_holy_judgment" -> BossAlkasEntity.ACTION_SHIELD_SLAM;
                case "boss_alkas_phase2_ignite", "boss_alkas_meteor_rain" -> BossAlkasEntity.ACTION_PHASE2_IGNITE;
                default -> BossAlkasEntity.ACTION_NONE;
            };
            if (animAction != BossAlkasEntity.ACTION_NONE) {
                alkas.triggerAction(animAction, nowTick, animDuration);
            }
        } else if (boss instanceof BossMingyanEntity mingyan) {
            int animAction = switch (skillId) {
                case "boss_mingyan_flame_slam" -> BossMingyanEntity.ACTION_FLAME_SLAM;
                case "boss_mingyan_magma_sweep" -> BossMingyanEntity.ACTION_MAGMA_SWEEP;
                case "boss_mingyan_specter_ring" -> BossMingyanEntity.ACTION_SPECTER_RING;
                case "boss_mingyan_soul_barrage" -> BossMingyanEntity.ACTION_SOUL_BARRAGE;
                case "boss_mingyan_phase_shift" -> BossMingyanEntity.ACTION_PHASE_SHIFT;
                case "boss_mingyan_rift_rampage" -> BossMingyanEntity.ACTION_RIFT_RAMPAGE;
                default -> BossMingyanEntity.ACTION_NONE;
            };
            if (animAction != BossMingyanEntity.ACTION_NONE) {
                mingyan.triggerAction(animAction, nowTick, animDuration);
            }
        } else if (boss instanceof BossXuanxiaoEntity xuanxiao) {
            int animAction = switch (skillId) {
                case "boss_xuanxiao_sword_pierce" -> BossXuanxiaoEntity.ACTION_SWORD_PIERCE;
                case "boss_xuanxiao_triple_blink" -> BossXuanxiaoEntity.ACTION_TRIPLE_BLINK;
                case "boss_xuanxiao_blade_storm" -> BossXuanxiaoEntity.ACTION_BLADE_STORM;
                case "boss_xuanxiao_bagua_ascend", "boss_xuanxiao_sword_rain" -> BossXuanxiaoEntity.ACTION_PHASE2_BAGUA;
                case "boss_xuanxiao_wanjian" -> BossXuanxiaoEntity.ACTION_PHASE3_WANJIAN;
                default -> BossXuanxiaoEntity.ACTION_NONE;
            };
            if (animAction != BossXuanxiaoEntity.ACTION_NONE) {
                xuanxiao.triggerAction(animAction, nowTick, animDuration);
            }
        }

        // Play crisp cast audio cue matched to boss theme
        playBossCastSound(level, boss, skillId);

        // Launch real FlyingSwordProjEntity volleys for Boss 3 Xuanxiao's signature sword skills
        if ("boss_xuanxiao".equals(enc.bossId)) {
            spawnXuanxiaoFlyingSwordVolley(level, enc, boss, target, skillId, yaw);
        }

        RpgSkillData.HitboxDef hb = skill.hitbox();
        RpgSkillData.TelegraphDef tg = skill.telegraph();
        int windup = Math.max(14, tg != null ? tg.durationTicks() : (skill.windupTicks() > 0 ? skill.windupTicks() : 24));
        int lockBefore = tg != null ? tg.lockTicksBeforeEnd() : 0;
        String shape = tg != null ? tg.shape() : hb.shape();
        String style = tg != null ? tg.style() : ("eastern".equalsIgnoreCase(skill.system()) ? "eastern_bagua" : "western_rune");
        String danger = tg != null ? tg.dangerLevel() : "high";

        boolean tracking = "tracking_circle".equalsIgnoreCase(shape) || "targeted_circle".equalsIgnoreCase(hb.shape());
        double ox = tracking ? target.getX() : boss.getX();
        double oy = tracking ? target.getY() : boss.getY();
        double oz = tracking ? target.getZ() : boss.getZ();

        int tgId = BOSS_TELEGRAPH_SEQ.incrementAndGet();
        if (tg != null) {
            RpgNetwork.sendToPlayersNear(level, ox, oy, oz, BOSS_BAR_SYNC_RADIUS,
                new S2C_TelegraphSpawnPacket(
                    tgId, shape, style, danger, ox, oy, oz, yaw,
                    (float) Math.max(2.0, hb.radius()),
                    (float) hb.innerRadius(),
                    (float) Math.max(1.8, hb.width()),
                    (float) Math.max(3.0, hb.range()),
                    (float) (hb.angleDeg() > 0.0 ? hb.angleDeg() : 140.0),
                    nowTick, windup, lockBefore,
                    tracking ? target.getId() : -1
                ));
        }

        boolean soloSoak = "boss_alkas_holy_judgment".equals(skillId);
        boolean riftPolarity = "boss_mingyan_rift_rampage".equals(skillId);
        boolean interruptible = "boss_xuanxiao_wanjian".equals(skillId);

        enc.pendingTelegraphs.add(new ScheduledTelegraph(
            tgId, skillId, shape, style, danger, ox, oy, oz, yaw,
            Math.max(2.0, hb.radius()), hb.innerRadius(), Math.max(1.8, hb.width()),
            Math.max(3.0, hb.range()), hb.angleDeg() > 0.0 ? hb.angleDeg() : 140.0,
            Math.max(0.5, skill.damageMultiplier()),
            soloSoak, riftPolarity, interruptible,
            nowTick + windup,
            nowTick + Math.max(1, windup - lockBefore),
            tracking ? target.getId() : -1
        ));
    }

    private void tickPendingTelegraphs(ServerLevel level, BossEncounter enc, Mob boss, long nowTick) {
        if (enc.pendingTelegraphs.isEmpty()) {
            return;
        }
        List<ScheduledTelegraph> refreshed = new ArrayList<>();
        Iterator<ScheduledTelegraph> it = enc.pendingTelegraphs.iterator();
        while (it.hasNext()) {
            ScheduledTelegraph tg = it.next();
            if (tg.trackingEntityId() >= 0 && nowTick < tg.lockTick()) {
                Entity tracked = level.getEntity(tg.trackingEntityId());
                if (tracked != null && tracked.isAlive()) {
                    it.remove();
                    refreshed.add(new ScheduledTelegraph(
                        tg.telegraphId(), tg.skillId(), tg.shape(), tg.style(), tg.dangerLevel(),
                        tracked.getX(), tracked.getY(), tracked.getZ(), tg.yaw(),
                        tg.radius(), tg.innerRadius(), tg.width(), tg.length(), tg.angleDeg(),
                        tg.damageMultiplier(), tg.soloAdaptiveSoak(), tg.riftPolarityCheck(),
                        tg.interruptibleChannel(), tg.resolveTick(), tg.lockTick(), tg.trackingEntityId()
                    ));
                    continue;
                }
            }
            if (nowTick < tg.resolveTick()) {
                continue;
            }
            it.remove();
            resolveBossTelegraph(level, enc, boss, tg);
        }
        enc.pendingTelegraphs.addAll(refreshed);
    }

    private void resolveBossTelegraph(ServerLevel level, BossEncounter enc, Mob boss, ScheduledTelegraph tg) {
        if (tg.interruptibleChannel() && enc.staggered) {
            return; // Successfully interrupted!
        }
        // Charge/blink movement execution
        if ("boss_alkas_charge_rush".equals(tg.skillId()) || "boss_xuanxiao_triple_blink".equals(tg.skillId())) {
            double[] fwd = TelegraphGeometry.forwardXZ(tg.yaw());
            double dist = Math.min(8.0, tg.length() * 0.5);
            boss.setDeltaMovement(fwd[0] * 1.1, 0.08, fwd[1] * 1.1);
            boss.hurtMarked = true;
        }

        double r = Math.max(tg.radius(), tg.length()) + 2.0;
        AABB box = new AABB(tg.originX() - r, tg.originY() - 3.0, tg.originZ() - r,
            tg.originX() + r, tg.originY() + 4.5, tg.originZ() + r);
        List<ServerPlayer> candidates = level.getEntitiesOfClass(ServerPlayer.class, box, p -> p.isAlive() && !p.isSpectator());
        List<ServerPlayer> inside = new ArrayList<>();
        for (ServerPlayer player : candidates) {
            if (isInsideTelegraph(tg, player)) {
                inside.add(player);
            }
        }

        double baseRpgDmg = enc.baseAtk * enc.activeScale.atkMult() * tg.damageMultiplier();
        if (tg.soloAdaptiveSoak()) {
            // Solo players get 0.65x dodgeable damage; multiplayer splits across soaked players!
            if (enc.participantCount <= 1) {
                baseRpgDmg *= 0.65;
            } else {
                baseRpgDmg /= Math.max(1, Math.min(2, inside.size()));
            }
        }

        for (ServerPlayer player : inside) {
            if (tg.riftPolarityCheck()) {
                // Mingyan 50% Rift Rampage: standing in matching half (+X crimson / -X azure) avoids blast!
                String polarity = enc.playerPolarities.getOrDefault(player.getUUID(), "crimson");
                boolean onCrimsonHalf = player.getX() >= enc.arenaCenterX;
                if (("crimson".equals(polarity) && onCrimsonHalf) || ("azure".equals(polarity) && !onCrimsonHalf)) {
                    continue;
                }
            }
            float vanillaDmg = (float) Math.max(2.0, baseRpgDmg / 10.0);
            player.hurtServer(level, level.damageSources().mobAttack(boss), vanillaDmg);
        }

        RpgSkillData skill = RpgDataManager.getCurrent().findSkill(tg.skillId()).orElse(null);
        String vfxId = skill != null ? skill.vfxId() : "";
        String elemId = skill != null ? skill.element().id() : "fire";
        if (!vfxId.isBlank()) {
            RpgNetwork.sendToPlayersNear(level, tg.originX(), tg.originY(), tg.originZ(), BOSS_BAR_SYNC_RADIUS,
                new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                    tg.originX(), tg.originY() + 1.0, tg.originZ(),
                    (float) tg.radius(), elemId, vfxId, boss.getId()
                ));
        }
    }

    private static boolean isInsideTelegraph(ScheduledTelegraph tg, ServerPlayer player) {
        return switch (tg.shape().toLowerCase()) {
            case "cone" -> TelegraphGeometry.isInCone(
                tg.originX(), tg.originZ(), tg.yaw(), player.getX(), player.getZ(), tg.radius(), tg.angleDeg());
            case "line" -> TelegraphGeometry.isInLine(
                tg.originX(), tg.originZ(), tg.yaw(), player.getX(), player.getZ(), tg.length(), tg.width());
            case "ring" -> TelegraphGeometry.isInRing(
                tg.originX(), tg.originZ(), player.getX(), player.getZ(), tg.innerRadius(), tg.radius());
            default -> TelegraphGeometry.isInCircle(
                tg.originX(), tg.originZ(), player.getX(), player.getZ(), tg.radius());
        };
    }

    // ==================== Damage, Stagger & Death Hooks ====================

    @SubscribeEvent
    public void onBossIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        BossEncounter enc = this.encounters.get(entity.getUUID());
        if (enc == null || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (enc.invulnerablePhase) {
            event.setCanceled(true);
            RpgNetwork.sendToTrackingAndSelf(entity, new S2C_CombatFeedbackPacket(
                S2C_CombatFeedbackPacket.FeedbackType.IMMUNE,
                entity.getX(), entity.getY() + 2.4, entity.getZ(),
                0.0F, "light", "", entity.getId()
            ));
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            enc.participantUuids.add(attacker.getUUID());
            PersonalLootManager.getInstance().recordDamageParticipation(
                entity.getUUID(), attacker.getUUID(), event.getAmount() * 10.0, level.getGameTime()
            );
        }

        double mult = 1.0 - Math.max(0.0, Math.min(0.85, enc.damageReduction));
        if (enc.staggered) {
            mult *= enc.staggerDamageMult;
        }
        double rpgDmg = Math.max(1.0, event.getAmount() * 10.0 * mult);
        enc.rpgHp = Math.max(0.0, enc.rpgHp - rpgDmg);

        // Apply baseline toughness chip damage on every hit (boosted on Wanjian interrupt)
        double staggerHit = Math.max(4.0, Math.min(35.0, rpgDmg * 0.04));
        if (entity instanceof Mob mob) {
            applyBossStaggerDamage(level, enc, mob, staggerHit, level.getGameTime());
        }

        // Sync vanilla health smoothly to RPG HP
        if (enc.rpgHp <= 0.0) {
            event.setAmount(entity.getHealth() + 1000.0F);
        } else {
            float desiredVanilla = (float) Math.max(1.0, (enc.rpgHp / enc.rpgMaxHp) * entity.getMaxHealth());
            float delta = Math.max(0.05F, entity.getHealth() - desiredVanilla);
            event.setAmount(Math.min(delta, Math.max(0.05F, entity.getHealth() - 1.0F)));
        }
    }

    @SubscribeEvent
    public void onMobDamageTrackParticipation(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level)) {
            return;
        }
        if (victim instanceof RpgMobEntity && event.getSource().getEntity() instanceof ServerPlayer attacker) {
            PersonalLootManager.getInstance().recordDamageParticipation(
                victim.getUUID(), attacker.getUUID(), Math.max(1.0, event.getOriginalDamage() * 10.0), level.getGameTime()
            );
        }
    }

    @SubscribeEvent
    public void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        ServerPlayer killer = event.getSource().getEntity() instanceof ServerPlayer sp ? sp : null;

        // 1. Boss Encounter Defeated
        BossEncounter enc = this.encounters.remove(entity.getUUID());
        if (enc != null && entity instanceof Mob boss) {
            cleanupProps(level, enc);
            sendBossBar(level, enc, boss.getId(), boss.getX(), boss.getY(), boss.getZ(), false, level.getGameTime());

            // Distribute personal loot for open-world bosses immediately (dungeon bosses distribute with grade bonus via DungeonPoolManager)
            if (enc.dungeonInstanceId.isBlank()) {
                List<ServerPlayer> extra = killer != null ? List.of(killer) : List.of();
                PersonalLootManager.getInstance().distributePersonalLoot(
                    level, boss.getUUID(), boss.getX(), boss.getY(), boss.getZ(),
                    enc.lootTableId, enc.bossLevel, extra, false, 1.0
                );
            }

            for (BossLifecycleListener listener : this.lifecycleListeners) {
                listener.onBossDefeated(level, enc, boss, killer);
            }
            M3ModuleRegistrar.fireMobKilled(killer, enc.bossId, "boss", enc.xpReward);
            return;
        }

        // 2. Regular / Elite RpgMobEntity Defeated
        if (entity instanceof RpgMobEntity mob) {
            RpgSpawnerZoneManager.getInstance().notifyZoneMobKilled(mob.getSpawnerZoneId(), mob.getUUID());
            if (!mob.isMirageClone() && !mob.getLootTableId().isBlank()) {
                List<ServerPlayer> eligible = new ArrayList<>();
                if (killer != null) {
                    eligible.addAll(com.realmbridge.rpg.server.party.PartyManager.getInstance()
                        .getEligiblePartyMembers(killer, 48.0));
                }
                PersonalLootManager.getInstance().distributePersonalLoot(
                    level, mob.getUUID(), mob.getX(), mob.getY(), mob.getZ(),
                    mob.getLootTableId(), mob.getMobLevel(), eligible, false, 1.0
                );
            }
            if (!mob.isMirageClone()) {
                M3ModuleRegistrar.fireMobKilled(killer, mob.getMobId(), mob.getTier(), mob.getRpgXpReward());
            }
        }
    }

    public boolean applyBossStaggerDamage(ServerLevel level, BossEncounter enc, Mob boss, double amount, long nowTick) {
        if (enc == null || enc.staggered || enc.invulnerablePhase || amount <= 0.0) {
            return false;
        }
        enc.toughness = Math.max(0.0, enc.toughness - amount);
        syncBossEntityStates(boss, enc);
        if (enc.toughness <= 0.0) {
            int duration = enc.channelingWanjian ? 120 : enc.staggerDurationTicks; // 6s execute window on Wanjian interrupt!
            enc.channelingWanjian = false;
            forceBossStagger(level, enc, boss, duration, nowTick);
            return true;
        }
        return false;
    }

    private void forceBossStagger(ServerLevel level, BossEncounter enc, Mob boss, int durationTicks, long nowTick) {
        enc.staggered = true;
        enc.staggerEndTick = nowTick + Math.max(40, durationTicks);
        enc.staggerBreakCount++;
        enc.pendingTelegraphs.removeIf(ScheduledTelegraph::interruptibleChannel);
        clearBossActionState(boss);
        syncBossEntityStates(boss, enc);
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(),
            RpgSoundEvents.COMBAT_STAGGER_BREAK.get(), SoundSource.HOSTILE, 1.4F, 1.0F);
        RpgNetwork.sendToTrackingAndSelf(boss, new S2C_CombatFeedbackPacket(
            S2C_CombatFeedbackPacket.FeedbackType.STAGGER_BREAK,
            boss.getX(), boss.getY() + 2.6, boss.getZ(),
            0.0F, "light", "vfx_stagger_break", boss.getId()
        ));
        for (BossStaggerListener listener : this.staggerListeners) {
            listener.onBossStaggered(level, enc, boss);
        }
    }

    private static void syncBossEntityStates(Mob boss, BossEncounter enc) {
        if (boss instanceof BossAlkasEntity alkas) {
            alkas.setPhaseTwoActive(enc.currentPhase >= 2);
            alkas.setStaggered(enc.staggered);
            alkas.setToughness((float) enc.toughness);
        } else if (boss instanceof BossMingyanEntity mingyan) {
            mingyan.setPhaseMode(enc.mingyanStanceMode);
            mingyan.setPhaseTwoActive(enc.phase2Triggered);
            mingyan.setStaggered(enc.staggered);
            mingyan.setToughness((float) enc.toughness);
        } else if (boss instanceof BossXuanxiaoEntity xuanxiao) {
            xuanxiao.setPhaseTwoActive(enc.phase2Triggered);
            xuanxiao.setPhaseThreeActive(enc.phase3Triggered);
            xuanxiao.setStaggered(enc.staggered);
            xuanxiao.setToughness((float) enc.toughness);
        }
    }

    private static void clearBossActionState(Mob boss) {
        if (boss instanceof BossAlkasEntity alkas) {
            alkas.setActiveAction(BossAlkasEntity.ACTION_NONE);
        } else if (boss instanceof BossMingyanEntity mingyan) {
            mingyan.setActiveAction(BossMingyanEntity.ACTION_NONE);
        } else if (boss instanceof BossXuanxiaoEntity xuanxiao) {
            xuanxiao.setActiveAction(BossXuanxiaoEntity.ACTION_NONE);
        }
    }

    private static void playBossCastSound(ServerLevel level, Mob boss, String skillId) {
        SoundEvent sound;
        float pitch;
        if (skillId.startsWith("boss_alkas_")) {
            sound = skillId.contains("ignite") || skillId.contains("meteor")
                ? RpgSoundEvents.BOSS_ALKAS_IGNITE.get()
                : RpgSoundEvents.SKILL_HOLY_SLASH.get();
            pitch = skillId.contains("judgment") ? 0.85F : 0.96F;
        } else if (skillId.startsWith("boss_mingyan_")) {
            sound = skillId.contains("flame") || skillId.contains("magma") || skillId.contains("rampage")
                ? RpgSoundEvents.BOSS_ALKAS_IGNITE.get()
                : RpgSoundEvents.SKILL_ARCANE_CAST.get();
            pitch = skillId.contains("rampage") ? 0.78F : 1.0F;
        } else if (skillId.startsWith("boss_xuanxiao_")) {
            sound = RpgSoundEvents.SKILL_SWORD_QI.get();
            pitch = skillId.contains("wanjian") ? 1.22F : (skillId.contains("bagua") ? 0.88F : 1.08F);
        } else {
            return;
        }
        level.playSound(null, boss.getX(), boss.getY(), boss.getZ(), sound, SoundSource.HOSTILE, 1.35F, pitch);
    }

    /**
     * Spawns dramatic directed {@link FlyingSwordProjEntity} volleys for Boss 3 Xuanxiao's sword arts.
     */
    private static void spawnXuanxiaoFlyingSwordVolley(
        ServerLevel level,
        BossEncounter enc,
        Mob boss,
        ServerPlayer target,
        String skillId,
        float aimYaw
    ) {
        Vec3 bossOrigin = new Vec3(boss.getX(), boss.getY() + 2.4, boss.getZ());
        Vec3 targetCenter = target != null
            ? new Vec3(target.getX(), target.getY() + 1.0, target.getZ())
            : new Vec3(enc.arenaCenterX, enc.arenaCenterY + 1.0, enc.arenaCenterZ);

        switch (skillId) {
            case "boss_xuanxiao_sword_pierce" -> {
                // 3-sword fan piercing forward toward target
                double[] angleOffsets = {-14.0, 0.0, 14.0};
                for (double degOffset : angleOffsets) {
                    double[] fwd = TelegraphGeometry.forwardXZ((float) (aimYaw + degOffset));
                    Vec3 spawn = bossOrigin.add(fwd[0] * 1.4, 0.0, fwd[1] * 1.4);
                    Vec3 dest = bossOrigin.add(fwd[0] * 18.0, -0.6, fwd[1] * 18.0);
                    launchFlyingSword(level, spawn, dest, 0.95, 36);
                }
            }
            case "boss_xuanxiao_sword_rain" -> {
                // 6 descending sky-swords raining down onto target circle
                for (int i = 0; i < 6; i++) {
                    double angle = (Math.PI * 2.0 * i) / 6.0;
                    double r = (i == 0) ? 0.5 : 3.2;
                    double tx = targetCenter.x + Math.cos(angle) * r;
                    double tz = targetCenter.z + Math.sin(angle) * r;
                    Vec3 skySpawn = new Vec3(tx, targetCenter.y + 9.5 + (i % 3) * 1.2, tz);
                    Vec3 groundDest = new Vec3(tx, targetCenter.y - 0.5, tz);
                    launchFlyingSword(level, skySpawn, groundDest, 0.65, 40);
                }
            }
            case "boss_xuanxiao_blade_storm" -> {
                // 8 radial lotus-ring swords sweeping outward around Xuanxiao
                for (int i = 0; i < 8; i++) {
                    double angle = (Math.PI * 2.0 * i) / 8.0;
                    double dx = Math.cos(angle);
                    double dz = Math.sin(angle);
                    Vec3 spawn = bossOrigin.add(dx * 2.2, -0.4, dz * 2.2);
                    Vec3 dest = bossOrigin.add(dx * 10.5, -0.8, dz * 10.5);
                    launchFlyingSword(level, spawn, dest, 0.55, 30);
                }
            }
            case "boss_xuanxiao_wanjian" -> {
                // 10 converging sovereign swords descending from an elevated crown ring toward target/center
                Vec3 convergePoint = targetCenter;
                for (int i = 0; i < 10; i++) {
                    double angle = (Math.PI * 2.0 * i) / 10.0;
                    double rx = enc.arenaCenterX + Math.cos(angle) * 10.5;
                    double rz = enc.arenaCenterZ + Math.sin(angle) * 10.5;
                    double ry = enc.arenaCenterY + 7.5 + (i % 2) * 1.6;
                    launchFlyingSword(level, new Vec3(rx, ry, rz), convergePoint, 0.45, 65);
                }
            }
            default -> {
            }
        }
    }

    private static void launchFlyingSword(ServerLevel level, Vec3 spawnPos, Vec3 targetPos, double speed, int lifetimeTicks) {
        FlyingSwordProjEntity sword = RpgEntities.PROJ_FLYING_SWORD.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (sword == null) {
            return;
        }
        sword.snapTo(spawnPos.x, spawnPos.y, spawnPos.z, 0.0F, 0.0F);
        sword.setEmpowered(true);
        sword.launchToward(targetPos, speed, lifetimeTicks);
        level.addFreshEntity(sword);
    }

    private static void broadcastCombatMessage(List<ServerPlayer> players, Component message) {
        for (ServerPlayer player : players) {
            player.sendSystemMessage(message);
        }
    }

    private void sendBossBar(
        ServerLevel level,
        BossEncounter enc,
        int entityId,
        double x,
        double y,
        double z,
        boolean active,
        long nowTick
    ) {
        int staggerRem = enc.staggered ? (int) Math.max(0L, enc.staggerEndTick - nowTick) : 0;
        RpgNetwork.sendToPlayersNear(level, x, y, z, BOSS_BAR_SYNC_RADIUS,
            new S2C_BossBarSyncPacket(
                entityId,
                enc.bossId,
                "realmbridge.boss." + enc.bossId + ".name",
                enc.bossLevel,
                enc.currentPhase,
                enc.rpgHp,
                enc.rpgMaxHp,
                enc.toughness,
                enc.maxToughness,
                enc.staggered,
                staggerRem,
                active
            ));
    }

    private void cleanupProps(ServerLevel level, BossEncounter enc) {
        for (UUID propId : enc.activePropUuids) {
            Entity prop = level.getEntity(propId);
            if (prop != null && prop.isAlive()) {
                prop.discard();
            }
        }
        enc.activePropUuids.clear();
    }

    private static List<ServerPlayer> findNearbyCombatPlayers(ServerLevel level, Mob boss, double radius) {
        AABB box = boss.getBoundingBox().inflate(radius, 16.0, radius);
        return level.getEntitiesOfClass(ServerPlayer.class, box, p -> p.isAlive() && !p.isSpectator());
    }

    private static ServerPlayer selectTargetAvoidingSoloDeadlock(
        BossEncounter enc,
        Mob boss,
        List<ServerPlayer> players,
        ServerLevel level
    ) {
        if (players.isEmpty()) {
            return null;
        }
        if (players.size() == 1) {
            return players.get(0);
        }
        // In multiplayer: 60% current aggro/closest target, 40% random player to prevent trivial static-tank cheese
        if (level.getRandom().nextDouble() < 0.40) {
            return players.get(level.getRandom().nextInt(players.size()));
        }
        ServerPlayer closest = players.get(0);
        double bestDist = boss.distanceToSqr(closest);
        for (ServerPlayer p : players) {
            double d = boss.distanceToSqr(p);
            if (d < bestDist) {
                bestDist = d;
                closest = p;
            }
        }
        return closest;
    }

    private static double readPhaseTriggerHp(String bossId, int phaseIndex, double fallback) {
        var dataOpt = RpgDataManager.getCurrent().findBoss(bossId);
        if (dataOpt.isPresent() && dataOpt.get().rawJson() != null
            && dataOpt.get().rawJson().has("phases")
            && dataOpt.get().rawJson().get("phases").isJsonArray()) {
            JsonArray arr = dataOpt.get().rawJson().getAsJsonArray("phases");
            if (phaseIndex >= 0 && phaseIndex < arr.size() && arr.get(phaseIndex).isJsonObject()) {
                JsonObject obj = arr.get(phaseIndex).getAsJsonObject();
                if (obj.has("trigger_hp_pct")) {
                    return obj.get("trigger_hp_pct").getAsDouble();
                }
            }
        }
        return fallback;
    }

    private static JsonObject firstObjectChild(JsonObject parent) {
        for (String key : parent.keySet()) {
            if (parent.get(key).isJsonObject()) {
                return parent.getAsJsonObject(key);
            }
        }
        return null;
    }
}
