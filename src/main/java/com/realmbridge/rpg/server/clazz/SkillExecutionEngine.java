package com.realmbridge.rpg.server.clazz;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgElement;
import com.realmbridge.rpg.common.data.RpgSkillData;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.entity.BossAlkasEntity;
import com.realmbridge.rpg.common.entity.BossMingyanEntity;
import com.realmbridge.rpg.common.entity.BossXuanxiaoEntity;
import com.realmbridge.rpg.common.entity.mob.RpgMobEntity;
import com.realmbridge.rpg.common.math.RpgDamageFormula;
import com.realmbridge.rpg.common.math.TelegraphGeometry;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.S2C_CombatFeedbackPacket;
import com.realmbridge.rpg.common.network.S2C_TelegraphSpawnPacket;
import com.realmbridge.rpg.common.registry.RpgSoundEvents;
import com.realmbridge.rpg.server.combat.PlayerCombatState;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.item.SetBonusEvaluator;
import com.realmbridge.rpg.server.mob.BossFightController;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Data-driven M2 Skill Execution Engine extending M1 combat (docs/01 §1 &amp; docs/09 §2.2).
 *
 * <p>Supports:
 * <ul>
 *   <li>Specialization {@code skill_overrides} &amp; {@code core_mechanic} modifiers.</li>
 *   <li>Server-side World-Tick projectiles (piercing / single-target) with zero extra entity registration.</li>
 *   <li>Multi-hit slashes ({@code hit_count > 1}) spaced cleanly across {@code active_ticks}.</li>
 *   <li>Persistent ground arrays ({@code summon_zone}) pulsing heals/damage on World-Tick cadence.</li>
 *   <li>Ally shields, cleanse, parry-counter buffs, enemy debuffs ({@code apply_status}), knockback, and taunt.</li>
 *   <li>Stagger damage, {@link S2C_TelegraphSpawnPacket} ground telegraph emission, and VFX broadcasts.</li>
 * </ul>
 * All timers strictly use {@link ServerLevel#getGameTime()} for exact singleplayer Esc-pause parity.
 */
public final class SkillExecutionEngine {
    private static final AtomicInteger NEXT_TELEGRAPH_ID = new AtomicInteger(10000);
    private static final List<ActiveProjectile> ACTIVE_PROJECTILES = new CopyOnWriteArrayList<>();
    private static final List<ScheduledMultiHit> SCHEDULED_HITS = new CopyOnWriteArrayList<>();
    private static final List<ActiveGroundZone> ACTIVE_ZONES = new CopyOnWriteArrayList<>();

    private SkillExecutionEngine() {}

    public record SkillOverrideMod(
        String skillId,
        double damageMultAdd,
        int cooldownTicksDelta,
        double staggerAdd
    ) {}

    public record EffectiveSkillSpec(
        RpgSkillData baseSkill,
        double effectiveDamageMult,
        int effectiveCooldownTicks,
        double effectiveStaggerDamage
    ) {}

    private static final class ActiveProjectile {
        final ResourceKey<Level> dimension;
        final UUID casterUuid;
        final RpgSkillData skill;
        final double damageMult;
        final double staggerDamage;
        final double vx;
        final double vy;
        final double vz;
        final double hitRadius;
        final boolean piercing;
        final int maxTargets;
        final long expireTick;
        final Set<Integer> hitEntityIds = new HashSet<>();
        double x;
        double y;
        double z;

        ActiveProjectile(
            ResourceKey<Level> dimension,
            UUID casterUuid,
            RpgSkillData skill,
            double damageMult,
            double staggerDamage,
            double x, double y, double z,
            double vx, double vy, double vz,
            double hitRadius,
            boolean piercing,
            int maxTargets,
            long expireTick
        ) {
            this.dimension = dimension;
            this.casterUuid = casterUuid;
            this.skill = skill;
            this.damageMult = damageMult;
            this.staggerDamage = staggerDamage;
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.hitRadius = hitRadius;
            this.piercing = piercing;
            this.maxTargets = maxTargets;
            this.expireTick = expireTick;
        }
    }

    private record ScheduledMultiHit(
        ResourceKey<Level> dimension,
        UUID casterUuid,
        RpgSkillData skill,
        float aimYaw,
        double damageMultPerHit,
        double staggerPerHit,
        int hitIndex,
        long triggerTick
    ) {}

    private static final class ActiveGroundZone {
        final ResourceKey<Level> dimension;
        final UUID casterUuid;
        final RpgSkillData skill;
        final double x;
        final double y;
        final double z;
        final double radius;
        final double damageMultPerTick;
        final double healMultPerTick;
        final double staggerPerTick;
        final boolean healsAllies;
        final boolean damagesEnemies;
        final boolean soloDealsDamage;
        final int tickInterval;
        final long expireTick;
        long nextPulseTick;

        ActiveGroundZone(
            ResourceKey<Level> dimension,
            UUID casterUuid,
            RpgSkillData skill,
            double x, double y, double z,
            double radius,
            double damageMultPerTick,
            double healMultPerTick,
            double staggerPerTick,
            boolean healsAllies,
            boolean damagesEnemies,
            boolean soloDealsDamage,
            int tickInterval,
            long startTick,
            long expireTick
        ) {
            this.dimension = dimension;
            this.casterUuid = casterUuid;
            this.skill = skill;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.damageMultPerTick = damageMultPerTick;
            this.healMultPerTick = healMultPerTick;
            this.staggerPerTick = staggerPerTick;
            this.healsAllies = healsAllies;
            this.damagesEnemies = damagesEnemies;
            this.soloDealsDamage = soloDealsDamage;
            this.tickInterval = Math.max(5, tickInterval);
            this.nextPulseTick = startTick + this.tickInterval;
            this.expireTick = expireTick;
        }
    }

    // -------------------------------------------------------------------------
    // Pure Override & Spec Resolution (Unit-Testable)
    // -------------------------------------------------------------------------

    /**
     * Parses specialization {@code skill_overrides} from {@link RpgClassData#rawJson()}.
     */
    public static List<SkillOverrideMod> parseSkillOverrides(RpgClassData specData) {
        if (specData == null || specData.rawJson() == null) {
            return List.of();
        }
        JsonObject raw = specData.rawJson();
        if (!raw.has("skill_overrides") || !raw.get("skill_overrides").isJsonArray()) {
            return List.of();
        }
        List<SkillOverrideMod> list = new ArrayList<>();
        for (JsonElement el : raw.getAsJsonArray("skill_overrides")) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject obj = el.getAsJsonObject();
            String skillId = str(obj, "skill_id", "");
            if (skillId.isBlank()) {
                continue;
            }
            list.add(new SkillOverrideMod(
                skillId,
                dbl(obj, "damage_mult_add", 0.0),
                integer(obj, "cooldown_ticks_delta", 0),
                dbl(obj, "stagger_add", 0.0)
            ));
        }
        return List.copyOf(list);
    }

    /**
     * Resolves an effective skill definition after applying any matching specialization
     * {@code skill_overrides} (damage multiplier add, cooldown tick delta, stagger bonus).
     */
    public static EffectiveSkillSpec resolveEffectiveSkill(
        RpgSkillData skill,
        PlayerRpgProfile profile,
        RpgDataRegistry registry
    ) {
        if (skill == null) {
            return null;
        }
        double dmgMult = skill.damageMultiplier();
        int cdTicks = skill.cooldownTicks();
        double stagger = skill.staggerDamage();

        if (profile != null && registry != null && !profile.classProgress().specializationId().isBlank()) {
            RpgClassData spec = registry.findClass(profile.classProgress().specializationId()).orElse(null);
            for (SkillOverrideMod mod : parseSkillOverrides(spec)) {
                if (mod.skillId().equals(skill.id())) {
                    dmgMult = Math.max(0.0, dmgMult + mod.damageMultAdd());
                    cdTicks = Math.max(10, cdTicks + mod.cooldownTicksDelta());
                    stagger = Math.max(0.0, stagger + mod.staggerAdd());
                }
            }
        }
        return new EffectiveSkillSpec(skill, dmgMult, cdTicks, stagger);
    }

    /**
     * Resolves the skill bound to slot index {@code 0..4} (Z/X/C/V/R) for a player profile,
     * falling back to the first V1 branch under the player's archetype during Lv.1-9.
     */
    public static RpgSkillData resolveSkillForSlot(
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        int slotIndex
    ) {
        if (profile == null || registry == null || slotIndex < 0 || slotIndex >= PlayerCombatState.SKILL_SLOT_COUNT) {
            return null;
        }
        String branchId = profile.classProgress().branchId();
        if (branchId.isBlank() && !profile.classProgress().archetypeId().isBlank()) {
            RpgClassData arch = registry.findClass(profile.classProgress().archetypeId()).orElse(null);
            if (arch != null) {
                for (String candidate : arch.branchIds()) {
                    RpgClassData b = registry.findClass(candidate).orElse(null);
                    if (b != null && b.enabledInV1()) {
                        branchId = b.id();
                        break;
                    }
                }
            }
        }
        if (branchId.isBlank()) {
            return null;
        }
        RpgClassData branch = registry.findClass(branchId).orElse(null);
        if (branch == null) {
            return null;
        }
        String skillId = branch.skills().slotByIndex(slotIndex);
        return registry.findSkill(skillId).orElse(null);
    }

    // -------------------------------------------------------------------------
    // Static Delegation Hook for @m0-engine RpgCombatManager
    // -------------------------------------------------------------------------

    /**
     * Executes a full data-driven player skill for {@code slotIndex} (0..3 active, 4 ultimate).
     * Intended as a 1-line delegation hook from {@code RpgCombatManager#handleCastSkill}.
     *
     * @return {@code true} if the skill was resolved and processed by M2 engine, {@code false} to fall back.
     */
    public static boolean executePlayerSkill(ServerPlayer player, int slotIndex, float aimYaw, float aimPitch) {
        if (!(player.level() instanceof ServerLevel level) || !player.isAlive()) {
            return false;
        }
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerRpgProfile profile = combatMgr.getProfileRepository().load(player);
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgSkillData rawSkill = resolveSkillForSlot(profile, registry, slotIndex);
        if (rawSkill == null) {
            return false;
        }
        if (profile.level() < rawSkill.unlockLevel()) {
            return true; // recognized skill, blocked by unlock level
        }

        EffectiveSkillSpec spec = resolveEffectiveSkill(rawSkill, profile, registry);
        RpgSkillData effectiveSkill = buildAdjustedSkill(rawSkill, spec);

        RpgStatContainer stats = combatMgr.getOrCreateStats(player);
        PlayerCombatState combat = combatMgr.getOrCreateCombatState(player);
        long nowTick = level.getGameTime();

        PlayerCombatState.SkillCastResult cast = combat.tryCastSkill(nowTick, slotIndex, effectiveSkill, stats);
        if (!cast.accepted()) {
            return true;
        }

        // Apply horizontal dash if defined
        if (rawSkill.dashDistance() > 0.0) {
            double[] fwd = TelegraphGeometry.forwardXZ(aimYaw);
            double scale = Math.max(0.5, Math.min(2.2, rawSkill.dashDistance() * 0.26));
            Vec3 cur = player.getDeltaMovement();
            player.setDeltaMovement(fwd[0] * scale, Math.max(0.06, cur.y), fwd[1] * scale);
            player.hurtMarked = true;
        }

        playSkillSound(level, player, rawSkill);

        // Emit telegraph packet if defined on skill (e.g. targeted circle, ground array, ultimate slam)
        double[] aimCenter = computeTargetedOrigin(player, aimYaw, rawSkill.hitbox());
        if (rawSkill.telegraph() != null) {
            emitTelegraph(level, aimCenter[0], player.getY(), aimCenter[1], aimYaw, rawSkill);
        }

        // Process core specialization mechanic triggers (e.g. bulwark_fortress shield on cast)
        applySpecializationCastMechanic(player, profile, registry, stats, combat, nowTick);

        // Process set bonus 4pc triggers (e.g. radiant_vow_4pc on ultimate, yuxiao_cloud_4pc on skill cast)
        applySetCastProcs(player, profile, registry, stats, combat, slotIndex, nowTick);

        // Execute non-damage / utility skill effects (shields, cleanse, parry_counter, summon_zone)
        boolean spawnedZone = processSkillEffects(
            level, player, profile, registry, stats, combat, rawSkill, spec, aimCenter[0], player.getY(), aimCenter[1], nowTick
        );

        // Direct heal on cast (for instant healing skills)
        if (rawSkill.isHeal() && !spawnedZone) {
            applySkillHeal(level, player, profile, registry, stats, combat, rawSkill, aimYaw, aimCenter[0], aimCenter[1], cast.healMultiplier(), cast.staggerDamage());
        }

        // Delivery mode dispatch: projectile / multi-hit / instant area
        String shape = rawSkill.hitbox().shape().toLowerCase(Locale.ROOT);
        if ("projectile".equals(shape)) {
            spawnProjectile(level, player, rawSkill, aimYaw, aimPitch, spec.effectiveDamageMult(), cast.staggerDamage(), nowTick);
        } else if (spec.effectiveDamageMult() > 0.0) {
            int hits = Math.max(1, rawSkill.hitCount());
            double perHitMult = spec.effectiveDamageMult() / hits;
            double perHitStagger = cast.staggerDamage() / hits;
            int initialSlashStep = (slotIndex == 4 && hits == 1) ? 3 : 1;

            // Immediate first hit (always emits cast-origin VFX even if 0 enemies are hit)
            executeAreaStrike(
                level, player, profile, registry, stats, aimYaw, aimCenter[0], aimCenter[1],
                rawSkill, perHitMult, perHitStagger, nowTick, true, initialSlashStep
            );

            // Schedule subsequent multi-slash hits strictly on World Ticks
            if (hits > 1) {
                int spacing = Math.max(2, Math.max(rawSkill.activeTicks(), hits * 2) / hits);
                for (int h = 1; h < hits; h++) {
                    int stepIndex = (h == hits - 1) ? 3 : ((h % 2) + 1);
                    SCHEDULED_HITS.add(new ScheduledMultiHit(
                        level.dimension(), player.getUUID(), rawSkill, aimYaw,
                        perHitMult, perHitStagger, stepIndex, nowTick + (long) h * spacing
                    ));
                }
            }
        } else if (!rawSkill.vfxId().isBlank() && !(rawSkill.isHeal() && !spawnedZone)) {
            RpgNetwork.sendToTrackingAndSelf(player, new S2C_CombatFeedbackPacket(
                S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                aimCenter[0], player.getY() + 1.15, aimCenter[1],
                slotIndex == 4 ? 3.0F : 0.0F, rawSkill.element().id(), rawSkill.vfxId(), player.getId()
            ));
        }

        RpgNetwork.sendToPlayer(player, combat.toSyncPacket(nowTick, stats, profile));
        return true;
    }

    // -------------------------------------------------------------------------
    // World-Tick Driver (Projectiles, Multi-Hit Slashes, Ground Arrays)
    // -------------------------------------------------------------------------

    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        tickProjectiles(server);
        tickScheduledMultiHits(server);
        tickGroundZones(server);
    }

    private static void tickProjectiles(MinecraftServer server) {
        if (ACTIVE_PROJECTILES.isEmpty()) {
            return;
        }
        Iterator<ActiveProjectile> it = ACTIVE_PROJECTILES.iterator();
        while (it.hasNext()) {
            ActiveProjectile proj = it.next();
            ServerLevel level = server.getLevel(proj.dimension);
            if (level == null || level.getGameTime() >= proj.expireTick) {
                ACTIVE_PROJECTILES.remove(proj);
                continue;
            }
            ServerPlayer caster = server.getPlayerList().getPlayer(proj.casterUuid);
            if (caster == null || !caster.isAlive()) {
                ACTIVE_PROJECTILES.remove(proj);
                continue;
            }

            proj.x += proj.vx;
            proj.y += proj.vy;
            proj.z += proj.vz;

            AABB box = new AABB(
                proj.x - proj.hitRadius, proj.y - proj.hitRadius, proj.z - proj.hitRadius,
                proj.x + proj.hitRadius, proj.y + proj.hitRadius, proj.z + proj.hitRadius
            );
            List<LivingEntity> targets = level.getEntitiesOfClass(
                LivingEntity.class, box,
                e -> e != caster && e.isAlive() && !(e instanceof Player) && !proj.hitEntityIds.contains(e.getId())
            );
            if (!targets.isEmpty()) {
                RpgCombatManager combatMgr = RpgCombatManager.getInstance();
                PlayerRpgProfile profile = combatMgr.getProfileRepository().load(caster);
                RpgStatContainer stats = combatMgr.getOrCreateStats(caster);
                RpgDataRegistry registry = RpgDataManager.getCurrent();

                for (LivingEntity target : targets) {
                    if (proj.hitEntityIds.size() >= proj.maxTargets) {
                        break;
                    }
                    proj.hitEntityIds.add(target.getId());
                    damageSingleTarget(level, caster, target, profile, registry, stats, proj.skill, proj.damageMult, proj.staggerDamage, level.getGameTime());
                    if (!proj.piercing) {
                        ACTIVE_PROJECTILES.remove(proj);
                        break;
                    }
                }
                if (proj.hitEntityIds.size() >= proj.maxTargets) {
                    ACTIVE_PROJECTILES.remove(proj);
                }
            }
        }
    }

    private static void tickScheduledMultiHits(MinecraftServer server) {
        if (SCHEDULED_HITS.isEmpty()) {
            return;
        }
        for (ScheduledMultiHit hit : SCHEDULED_HITS) {
            ServerLevel level = server.getLevel(hit.dimension());
            if (level == null) {
                SCHEDULED_HITS.remove(hit);
                continue;
            }
            if (level.getGameTime() < hit.triggerTick()) {
                continue;
            }
            SCHEDULED_HITS.remove(hit);
            ServerPlayer caster = server.getPlayerList().getPlayer(hit.casterUuid());
            if (caster == null || !caster.isAlive()) {
                continue;
            }
            RpgCombatManager combatMgr = RpgCombatManager.getInstance();
            PlayerRpgProfile profile = combatMgr.getProfileRepository().load(caster);
            RpgStatContainer stats = combatMgr.getOrCreateStats(caster);
            double[] center = computeTargetedOrigin(caster, hit.aimYaw(), hit.skill().hitbox());
            executeAreaStrike(
                level, caster, profile, RpgDataManager.getCurrent(), stats,
                hit.aimYaw(), center[0], center[1], hit.skill(),
                hit.damageMultPerHit(), hit.staggerPerHit(), level.getGameTime(),
                true, hit.hitIndex()
            );
        }
    }

    private static void tickGroundZones(MinecraftServer server) {
        if (ACTIVE_ZONES.isEmpty()) {
            return;
        }
        for (ActiveGroundZone zone : ACTIVE_ZONES) {
            ServerLevel level = server.getLevel(zone.dimension);
            if (level == null || level.getGameTime() >= zone.expireTick) {
                ACTIVE_ZONES.remove(zone);
                continue;
            }
            long nowTick = level.getGameTime();
            if (nowTick < zone.nextPulseTick) {
                continue;
            }
            zone.nextPulseTick = nowTick + zone.tickInterval;

            ServerPlayer caster = server.getPlayerList().getPlayer(zone.casterUuid);
            if (caster == null || !caster.isAlive()) {
                ACTIVE_ZONES.remove(zone);
                continue;
            }
            RpgCombatManager combatMgr = RpgCombatManager.getInstance();
            PlayerRpgProfile profile = combatMgr.getProfileRepository().load(caster);
            RpgStatContainer stats = combatMgr.getOrCreateStats(caster);
            PlayerCombatState combat = combatMgr.getOrCreateCombatState(caster);
            RpgDataRegistry registry = RpgDataManager.getCurrent();

            AABB zoneBox = new AABB(
                zone.x - zone.radius, zone.y - 2.0, zone.z - zone.radius,
                zone.x + zone.radius, zone.y + 3.0, zone.z + zone.radius
            );

            // Pulse ally healing
            if (zone.healsAllies && zone.healMultPerTick > 0.0) {
                List<ServerPlayer> allies = level.getEntitiesOfClass(ServerPlayer.class, zoneBox, Player::isAlive);
                for (ServerPlayer ally : allies) {
                    if (!TelegraphGeometry.isInCircle(zone.x, zone.z, ally.getX(), ally.getZ(), zone.radius)) {
                        continue;
                    }
                    RpgStatContainer allyStats = combatMgr.getOrCreateStats(ally);
                    PlayerCombatState allyCombat = combatMgr.getOrCreateCombatState(ally);
                    double rawHeal = stats.getStat(RpgStatKey.MAGIC_ATK) * zone.healMultPerTick * stats.getStat(RpgStatKey.HEAL_POWER);
                    double healed = allyCombat.heal(rawHeal * allyStats.getStat(RpgStatKey.HEAL_RECEIVED), allyStats.getStat(RpgStatKey.MAX_HP));
                    if (healed > 0.0) {
                        RpgNetwork.sendToTrackingAndSelf(ally, new S2C_CombatFeedbackPacket(
                            S2C_CombatFeedbackPacket.FeedbackType.HEAL,
                            ally.getX(), ally.getY() + 1.3, ally.getZ(),
                            (float) healed, zone.skill.element().id(), zone.skill.vfxId(), ally.getId()
                        ));
                    }
                }
            }

            // Pulse hostile damage (either offensive ground array or Solo Stance healer zone damage)
            boolean shouldDamage = zone.damagesEnemies || (zone.soloDealsDamage && combat.isSoloStanceActive());
            if (shouldDamage) {
                double mult = zone.damageMultPerTick > 0.0 ? zone.damageMultPerTick : (zone.healMultPerTick * 0.75);
                List<LivingEntity> enemies = level.getEntitiesOfClass(
                    LivingEntity.class, zoneBox,
                    e -> e != caster && e.isAlive() && !(e instanceof Player)
                );
                for (LivingEntity enemy : enemies) {
                    if (TelegraphGeometry.isInCircle(zone.x, zone.z, enemy.getX(), enemy.getZ(), zone.radius)) {
                        damageSingleTarget(level, caster, enemy, profile, registry, stats, zone.skill, mult, zone.staggerPerTick, nowTick);
                    }
                }
            }

            if (!zone.skill.vfxId().isBlank()) {
                RpgNetwork.sendToPlayersNear(level, zone.x, zone.y, zone.z, 48.0, new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                    zone.x, zone.y + 0.2, zone.z,
                    0.0F, zone.skill.element().id(), zone.skill.vfxId(), caster.getId()
                ));
            }
        }
    }

    // -------------------------------------------------------------------------
    // Internal Mechanics
    // -------------------------------------------------------------------------

    private static void spawnProjectile(
        ServerLevel level,
        ServerPlayer caster,
        RpgSkillData skill,
        float aimYaw,
        float aimPitch,
        double damageMult,
        double staggerDamage,
        long nowTick
    ) {
        double speed = Math.max(0.6, skill.hitbox().projectileSpeed() > 0.0 ? skill.hitbox().projectileSpeed() : 1.4);
        Vec3 look = Vec3.directionFromRotation(aimPitch, aimYaw).normalize();
        double range = Math.max(6.0, skill.hitbox().range());
        int lifetimeTicks = Math.max(10, Math.min(80, (int) Math.ceil(range / speed)));

        ACTIVE_PROJECTILES.add(new ActiveProjectile(
            level.dimension(),
            caster.getUUID(),
            skill,
            damageMult,
            staggerDamage,
            caster.getX() + look.x * 0.6,
            caster.getEyeY() - 0.15,
            caster.getZ() + look.z * 0.6,
            look.x * speed,
            look.y * speed,
            look.z * speed,
            Math.max(0.75, skill.hitbox().width() * 0.5),
            skill.hitbox().piercing(),
            Math.max(1, skill.hitbox().maxTargets()),
            nowTick + lifetimeTicks
        ));

        if (!skill.vfxId().isBlank()) {
            RpgNetwork.sendToTrackingAndSelf(caster, new S2C_CombatFeedbackPacket(
                S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                caster.getX(), caster.getEyeY() - 0.2, caster.getZ(),
                0.0F, skill.element().id(), skill.vfxId(), caster.getId()
            ));
        }
    }

    private static boolean processSkillEffects(
        ServerLevel level,
        ServerPlayer caster,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        RpgStatContainer stats,
        PlayerCombatState combat,
        RpgSkillData skill,
        EffectiveSkillSpec spec,
        double originX, double originY, double originZ,
        long nowTick
    ) {
        boolean spawnedZone = false;
        if (skill.effects() == null || skill.effects().isEmpty()) {
            return false;
        }
        double radius = Math.max(3.0, skill.hitbox().radius());
        AABB allyBox = caster.getBoundingBox().inflate(radius, 3.0, radius);

        for (JsonElement el : skill.effects()) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject ef = el.getAsJsonObject();
            String type = str(ef, "type", "").toLowerCase(Locale.ROOT);
            switch (type) {
                case "shield" -> {
                    double pct = dbl(ef, "value", 0.15);
                    int dur = integer(ef, "duration_ticks", 100);
                    String target = str(ef, "target", "self");
                    if ("ally".equalsIgnoreCase(target)) {
                        List<ServerPlayer> allies = level.getEntitiesOfClass(ServerPlayer.class, allyBox, Player::isAlive);
                        for (ServerPlayer ally : allies) {
                            RpgStatContainer allyStats = RpgCombatManager.getInstance().getOrCreateStats(ally);
                            PlayerCombatState allyCombat = RpgCombatManager.getInstance().getOrCreateCombatState(ally);
                            allyCombat.addShield(allyStats.getStat(RpgStatKey.MAX_HP) * pct, stats);
                            allyCombat.addBuff("shield_" + skill.id(), nowTick + dur, 1, false);
                        }
                    } else {
                        combat.addShield(stats.getStat(RpgStatKey.MAX_HP) * pct, stats);
                        combat.addBuff("shield_" + skill.id(), nowTick + dur, 1, false);
                    }
                }
                case "cleanse" -> {
                    int maxCleanse = Math.max(1, integer(ef, "value", 2));
                    List<ServerPlayer> allies = level.getEntitiesOfClass(ServerPlayer.class, allyBox, Player::isAlive);
                    for (ServerPlayer ally : allies) {
                        int removed = 0;
                        List<MobEffectInstance> harmful = ally.getActiveEffects().stream()
                            .filter(inst -> !inst.getEffect().value().isBeneficial())
                            .toList();
                        for (MobEffectInstance inst : harmful) {
                            if (removed >= maxCleanse) {
                                break;
                            }
                            ally.removeEffect(inst.getEffect());
                            removed++;
                        }
                    }
                }
                case "parry_counter" -> {
                    int window = integer(ef, "window_ticks", 16);
                    combat.addBuff("parry_counter", nowTick + window, 1, false);
                }
                case "summon_zone" -> {
                    int dur = Math.max(20, integer(ef, "duration_ticks", 80));
                    int interval = Math.max(10, integer(ef, "tick_interval_ticks", 20));
                    boolean soloDeals = ef.has("solo_deals_damage") && ef.get("solo_deals_damage").getAsBoolean();
                    int pulses = Math.max(1, dur / interval);
                    ACTIVE_ZONES.add(new ActiveGroundZone(
                        level.dimension(),
                        caster.getUUID(),
                        skill,
                        originX, originY, originZ,
                        radius,
                        spec.effectiveDamageMult() / pulses,
                        skill.healMultiplier() / pulses,
                        spec.effectiveStaggerDamage() / pulses,
                        skill.isHeal(),
                        spec.effectiveDamageMult() > 0.0,
                        soloDeals,
                        interval,
                        nowTick,
                        nowTick + dur
                    ));
                    emitZoneTelegraph(level, originX, originY, originZ, radius, dur, skill);
                    spawnedZone = true;
                }
                default -> {
                    // Enemy-targeted effects (apply_status, knockback, taunt) are applied on target hit
                }
            }
        }
        return spawnedZone;
    }

    private static void applySkillHeal(
        ServerLevel level,
        ServerPlayer caster,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        RpgStatContainer stats,
        PlayerCombatState combat,
        RpgSkillData skill,
        float aimYaw,
        double originX, double originZ,
        double healMult,
        double staggerDamage
    ) {
        double radius = Math.max(4.0, skill.hitbox().radius());
        AABB allyBox = new AABB(
            originX - radius, caster.getY() - 2.5, originZ - radius,
            originX + radius, caster.getY() + 3.0, originZ + radius
        );
        List<ServerPlayer> allies = level.getEntitiesOfClass(ServerPlayer.class, allyBox, Player::isAlive);
        if (!allies.contains(caster)) {
            allies = new ArrayList<>(allies);
            allies.add(caster);
        }
        for (ServerPlayer ally : allies) {
            RpgStatContainer allyStats = RpgCombatManager.getInstance().getOrCreateStats(ally);
            PlayerCombatState allyCombat = RpgCombatManager.getInstance().getOrCreateCombatState(ally);
            double healBase = stats.getStat(RpgStatKey.MAGIC_ATK) * healMult * stats.getStat(RpgStatKey.HEAL_POWER);
            double healed = allyCombat.heal(healBase * allyStats.getStat(RpgStatKey.HEAL_RECEIVED), allyStats.getStat(RpgStatKey.MAX_HP));
            String healVfx = ally == caster ? skill.vfxId() : "";
            RpgNetwork.sendToTrackingAndSelf(ally, new S2C_CombatFeedbackPacket(
                S2C_CombatFeedbackPacket.FeedbackType.HEAL,
                ally.getX(), ally.getY() + 1.4, ally.getZ(),
                (float) healed, skill.element().id(), healVfx, ally.getId()
            ));
        }

        // Solo Stance healer compensation: heals also damage hostiles in radius (docs/01 §1.4)
        RpgClassData.SoloStanceDef soloDef = resolveSoloStance(profile, registry);
        if (combat.isSoloStanceActive() && soloDef != null && soloDef.healToDamageRatio() > 0.0) {
            executeAreaStrike(
                level, caster, profile, registry, stats, aimYaw, originX, originZ,
                skill, healMult * soloDef.healToDamageRatio(), staggerDamage, level.getGameTime(),
                false, 0
            );
        }
    }

    private static void executeAreaStrike(
        ServerLevel level,
        ServerPlayer attacker,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        RpgStatContainer stats,
        float yaw,
        double originX,
        double originZ,
        RpgSkillData skill,
        double skillMultiplier,
        double staggerDamage,
        long nowTick,
        boolean emitCastOriginVfx,
        int comboStepOrPower
    ) {
        // Always emit ONE cast-origin VFX packet aimed from the player even if 0 enemies are hit
        if (emitCastOriginVfx && skill.vfxId() != null && !skill.vfxId().isBlank()) {
            RpgNetwork.sendToTrackingAndSelf(attacker, new S2C_CombatFeedbackPacket(
                S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                originX, attacker.getY() + 1.15, originZ,
                (float) comboStepOrPower, skill.element().id(), skill.vfxId(), attacker.getId()
            ));
        }

        RpgSkillData.HitboxDef hitbox = skill.hitbox();
        double searchR = Math.max(2.5, Math.max(hitbox.range(), hitbox.radius()));
        AABB searchBox = new AABB(
            originX - searchR - 1.0, attacker.getY() - 2.5, originZ - searchR - 1.0,
            originX + searchR + 1.0, attacker.getY() + 3.5, originZ + searchR + 1.0
        );
        List<LivingEntity> candidates = level.getEntitiesOfClass(
            LivingEntity.class, searchBox,
            e -> e != attacker && e.isAlive() && !(e instanceof Player)
        );
        candidates.sort(Comparator.comparingDouble(e -> e.distanceToSqr(originX, attacker.getY(), originZ)));

        int hits = 0;
        int maxTargets = Math.max(1, hitbox.maxTargets());

        // Solo Stance tank taunt multiplier boost
        double effectiveMult = skillMultiplier;
        if (hasEffectType(skill, "taunt")) {
            PlayerCombatState combat = RpgCombatManager.getInstance().getOrCreateCombatState(attacker);
            RpgClassData.SoloStanceDef soloDef = resolveSoloStance(profile, registry);
            if (combat.isSoloStanceActive() && soloDef != null && soloDef.tauntAoeDamageMult() > 1.0) {
                effectiveMult *= soloDef.tauntAoeDamageMult();
            }
        }

        for (LivingEntity target : candidates) {
            if (hits >= maxTargets) {
                break;
            }
            if (!matchesHitbox(originX, originZ, yaw, target, hitbox)) {
                continue;
            }
            damageSingleTarget(level, attacker, target, profile, registry, stats, skill, effectiveMult, staggerDamage, nowTick);
            hits++;
        }
    }

    private static void damageSingleTarget(
        ServerLevel level,
        ServerPlayer attacker,
        LivingEntity target,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        RpgStatContainer stats,
        RpgSkillData skill,
        double skillMultiplier,
        double staggerDamage,
        long nowTick
    ) {
        boolean targetStaggered = isTargetStaggered(target);
        boolean isCrit = attacker.getRandom().nextDouble() < stats.getStat(RpgStatKey.CRIT_RATE);
        boolean magical = skill.isMagical();
        RpgElement element = skill.element();

        double targetDef = 25.0;
        int targetLevel = profile.level();
        if (target instanceof RpgMobEntity rpgMob) {
            targetDef = magical ? rpgMob.getRpgMagicDef() : rpgMob.getRpgPhysDef();
            targetLevel = rpgMob.getMobLevel();
        }

        double baseAtk = magical ? stats.getStat(RpgStatKey.MAGIC_ATK) : stats.getStat(RpgStatKey.PHYS_ATK);
        double pen = magical ? stats.getStat(RpgStatKey.MAGIC_PEN) : stats.getStat(RpgStatKey.PHYS_PEN);

        RpgDamageFormula.DamageResult dmg = RpgDamageFormula.calculateDamage(new RpgDamageFormula.DamageInput(
            baseAtk,
            skillMultiplier,
            targetDef,
            pen,
            profile.level(),
            targetLevel,
            stats.getElementalDamageBonus(element),
            0.0,
            isCrit,
            stats.getStat(RpgStatKey.CRIT_DMG),
            targetStaggered,
            0.0
        ));

        float vanillaAmount = (float) Math.max(1.0, dmg.finalDamage() / 10.0);
        target.hurtServer(level, level.damageSources().playerAttack(attacker), vanillaAmount);

        // Apply lifesteal
        double lifesteal = stats.getStat(RpgStatKey.LIFESTEAL);
        if (lifesteal > 0.0) {
            PlayerCombatState combat = RpgCombatManager.getInstance().getOrCreateCombatState(attacker);
            combat.heal(dmg.finalDamage() * lifesteal, stats.getStat(RpgStatKey.MAX_HP));
        }

        // Route Boss stagger damage authoritatively through BossFightController first
        applyTargetStaggerDamage(level, target, staggerDamage, element, nowTick);

        // Apply enemy-targeted skill effects (apply_status, knockback, taunt)
        applyEnemyEffects(attacker, target, skill);

        S2C_CombatFeedbackPacket.FeedbackType fbType = isCrit
            ? S2C_CombatFeedbackPacket.FeedbackType.DAMAGE_CRIT
            : (magical
                ? S2C_CombatFeedbackPacket.FeedbackType.DAMAGE_MAGICAL
                : S2C_CombatFeedbackPacket.FeedbackType.DAMAGE_PHYSICAL);

        // Cast-origin VFX was already emitted at player/zone origin; keep hit packet clean (no duplicate slash ribbons)
        RpgNetwork.sendToTrackingAndSelf(target, new S2C_CombatFeedbackPacket(
            fbType,
            target.getX(), target.getY() + target.getBbHeight() * 0.7, target.getZ(),
            (float) dmg.finalDamage(), element.id(), "", target.getId()
        ));
    }

    private static boolean isTargetStaggered(LivingEntity target) {
        if (target instanceof Mob mob) {
            var encOpt = BossFightController.getInstance().getEncounter(mob.getUUID());
            if (encOpt.isPresent()) {
                return encOpt.get().staggered;
            }
        }
        return (target instanceof BossAlkasEntity alkas && alkas.isStaggered())
            || (target instanceof BossMingyanEntity mingyan && mingyan.isStaggered())
            || (target instanceof BossXuanxiaoEntity xuanxiao && xuanxiao.isStaggered())
            || (target instanceof RpgMobEntity rpgMob && rpgMob.isStaggered());
    }

    private static void applyTargetStaggerDamage(
        ServerLevel level,
        LivingEntity target,
        double staggerDamage,
        RpgElement element,
        long nowTick
    ) {
        if (staggerDamage <= 0.0) {
            return;
        }
        if (target instanceof Mob mob) {
            var encOpt = BossFightController.getInstance().getEncounter(mob.getUUID());
            if (encOpt.isPresent()) {
                BossFightController.getInstance().applyBossStaggerDamage(level, encOpt.get(), mob, staggerDamage, nowTick);
                return;
            }
        }
        if (target instanceof BossAlkasEntity alkas) {
            boolean broke = alkas.applyStaggerDamage(staggerDamage, nowTick);
            if (broke) {
                RpgNetwork.sendToTrackingAndSelf(alkas, new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.STAGGER_BREAK,
                    alkas.getX(), alkas.getY() + 2.5, alkas.getZ(),
                    (float) staggerDamage, element.id(), "vfx_stagger_break", alkas.getId()
                ));
            }
        } else if (target instanceof BossMingyanEntity mingyan) {
            boolean broke = mingyan.applyStaggerDamage(staggerDamage, nowTick);
            if (broke) {
                RpgNetwork.sendToTrackingAndSelf(mingyan, new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.STAGGER_BREAK,
                    mingyan.getX(), mingyan.getY() + 3.0, mingyan.getZ(),
                    (float) staggerDamage, element.id(), "vfx_stagger_break", mingyan.getId()
                ));
            }
        } else if (target instanceof BossXuanxiaoEntity xuanxiao) {
            boolean broke = xuanxiao.applyStaggerDamage(staggerDamage, nowTick);
            if (broke) {
                RpgNetwork.sendToTrackingAndSelf(xuanxiao, new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.STAGGER_BREAK,
                    xuanxiao.getX(), xuanxiao.getY() + 2.8, xuanxiao.getZ(),
                    (float) staggerDamage, element.id(), "vfx_stagger_break", xuanxiao.getId()
                ));
            }
        } else if (target instanceof RpgMobEntity rpgMob) {
            rpgMob.applyStaggerDamage(staggerDamage, nowTick);
        }
    }

    private static void applyEnemyEffects(ServerPlayer caster, LivingEntity target, RpgSkillData skill) {
        if (skill.effects() == null || skill.effects().isEmpty()) {
            return;
        }
        for (JsonElement el : skill.effects()) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject ef = el.getAsJsonObject();
            String type = str(ef, "type", "").toLowerCase(Locale.ROOT);
            switch (type) {
                case "apply_status" -> {
                    String statusId = str(ef, "status_id", "").toLowerCase(Locale.ROOT);
                    int duration = Math.max(20, integer(ef, "duration_ticks", 80));
                    if (statusId.contains("venom") || statusId.contains("poison")) {
                        target.addEffect(new MobEffectInstance(MobEffects.POISON, duration, 0), caster);
                    } else if (statusId.contains("frost") || statusId.contains("slow") || statusId.contains("chill") || statusId.contains("snare")) {
                        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, duration, 1), caster);
                    } else if (statusId.contains("burn") || statusId.contains("scorch") || statusId.contains("flame")) {
                        target.igniteForTicks(duration);
                    } else if (statusId.contains("mark") || statusId.contains("hunter")) {
                        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, duration, 0), caster);
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, 0), caster);
                    } else {
                        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, 0), caster);
                    }
                }
                case "knockback" -> {
                    double strength = Math.max(0.3, Math.min(2.5, dbl(ef, "value", 0.8)));
                    double dx = caster.getX() - target.getX();
                    double dz = caster.getZ() - target.getZ();
                    target.knockback(strength, dx, dz);
                }
                case "taunt" -> {
                    if (target instanceof Mob mob) {
                        mob.setTarget(caster);
                    }
                    int dur = Math.max(40, integer(ef, "duration_ticks", 100));
                    target.addEffect(new MobEffectInstance(MobEffects.GLOWING, dur, 0), caster);
                }
                default -> {}
            }
        }
    }

    private static void applySpecializationCastMechanic(
        ServerPlayer player,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        RpgStatContainer stats,
        PlayerCombatState combat,
        long nowTick
    ) {
        String specId = profile.classProgress().specializationId();
        if (specId.isBlank()) {
            return;
        }
        RpgClassData spec = registry.findClass(specId).orElse(null);
        if (spec == null || spec.rawJson() == null || !spec.rawJson().has("core_mechanic")
            || !spec.rawJson().get("core_mechanic").isJsonObject()) {
            return;
        }
        JsonObject mech = spec.rawJson().getAsJsonObject("core_mechanic");
        if (!"on_skill_cast".equalsIgnoreCase(str(mech, "trigger", ""))) {
            return;
        }
        if (mech.has("params") && mech.get("params").isJsonObject()) {
            JsonObject params = mech.getAsJsonObject("params");
            double shieldPct = dbl(params, "shield_hp_pct", 0.0);
            int dur = integer(params, "duration_ticks", 100);
            if (shieldPct > 0.0) {
                combat.addShield(stats.getStat(RpgStatKey.MAX_HP) * shieldPct, stats);
                combat.addBuff("mech_" + str(mech, "id", specId), nowTick + dur, 1, false);
            }
        }
    }

    private static void applySetCastProcs(
        ServerPlayer player,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        RpgStatContainer stats,
        PlayerCombatState combat,
        int slotIndex,
        long nowTick
    ) {
        List<net.minecraft.world.item.ItemStack> tenSlots =
            RpgCombatManager.getInstance().collectTenSlotEquipment(player, profile);
        SetBonusEvaluator.EvaluationResult eval = SetBonusEvaluator.evaluateStacks(tenSlots, registry);
        String trigger = (slotIndex == 4) ? "on_ultimate" : "on_skill_cast";
        for (SetBonusEvaluator.ActiveProc proc : eval.procsForTrigger(trigger)) {
            double shieldPct = proc.params().getOrDefault("shield_pct", 0.0);
            int dur = proc.params().getOrDefault("duration_ticks", 100.0).intValue();
            if (shieldPct > 0.0) {
                combat.addShield(stats.getStat(RpgStatKey.MAX_HP) * shieldPct, stats);
            }
            combat.addBuff("set_" + proc.procId(), nowTick + Math.max(40, dur), 1, false);
        }
    }

    private static void emitTelegraph(
        ServerLevel level, double ox, double oy, double oz, float yaw, RpgSkillData skill
    ) {
        RpgSkillData.TelegraphDef tg = skill.telegraph();
        RpgSkillData.HitboxDef hb = skill.hitbox();
        S2C_TelegraphSpawnPacket pkt = new S2C_TelegraphSpawnPacket(
            NEXT_TELEGRAPH_ID.incrementAndGet(),
            tg.shape(),
            tg.style(),
            tg.dangerLevel(),
            ox, oy, oz,
            yaw,
            (float) Math.max(1.5, hb.radius()),
            (float) Math.max(0.0, hb.innerRadius()),
            (float) Math.max(1.0, hb.width()),
            (float) Math.max(2.0, hb.range()),
            (float) (hb.angleDeg() > 0.0 ? hb.angleDeg() : 90.0),
            level.getGameTime(),
            Math.max(10, tg.durationTicks()),
            Math.max(0, tg.lockTicksBeforeEnd()),
            -1
        );
        RpgNetwork.sendToPlayersNear(level, ox, oy, oz, 48.0, pkt);
    }

    private static void emitZoneTelegraph(
        ServerLevel level, double ox, double oy, double oz, double radius, int durationTicks, RpgSkillData skill
    ) {
        String style = "eastern".equalsIgnoreCase(skill.system()) ? "eastern_bagua" : "western_rune";
        S2C_TelegraphSpawnPacket pkt = new S2C_TelegraphSpawnPacket(
            NEXT_TELEGRAPH_ID.incrementAndGet(),
            "circle",
            style,
            "normal",
            ox, oy, oz,
            0.0F,
            (float) radius,
            0.0F,
            0.0F,
            (float) radius,
            360.0F,
            level.getGameTime(),
            durationTicks,
            0,
            -1
        );
        RpgNetwork.sendToPlayersNear(level, ox, oy, oz, 48.0, pkt);
    }

    private static double[] computeTargetedOrigin(ServerPlayer caster, float aimYaw, RpgSkillData.HitboxDef hb) {
        if ("targeted_circle".equalsIgnoreCase(hb.shape()) && hb.range() > 1.0) {
            double[] fwd = TelegraphGeometry.forwardXZ(aimYaw);
            double dist = Math.min(hb.range(), 8.0);
            return new double[]{caster.getX() + fwd[0] * dist, caster.getZ() + fwd[1] * dist};
        }
        return new double[]{caster.getX(), caster.getZ()};
    }

    private static boolean matchesHitbox(double ox, double oz, float yaw, LivingEntity target, RpgSkillData.HitboxDef hb) {
        double tx = target.getX();
        double tz = target.getZ();
        return switch (hb.shape().toLowerCase(Locale.ROOT)) {
            case "circle", "self", "targeted_circle" ->
                TelegraphGeometry.isInCircle(ox, oz, tx, tz, Math.max(1.5, hb.radius()));
            case "ring" ->
                TelegraphGeometry.isInRing(ox, oz, tx, tz, hb.innerRadius(), Math.max(2.0, hb.radius()));
            case "line" ->
                TelegraphGeometry.isInLine(ox, oz, yaw, tx, tz, Math.max(2.0, hb.range()), Math.max(1.5, hb.width()));
            default ->
                TelegraphGeometry.isInCone(ox, oz, yaw, tx, tz, Math.max(2.5, hb.range()), hb.angleDeg() > 0.0 ? hb.angleDeg() : 110.0);
        };
    }

    private static void playSkillSound(ServerLevel level, ServerPlayer caster, RpgSkillData skill) {
        SoundEvent sound = RpgSoundEvents.COMBAT_BASIC_SWING.get();
        if ("eastern".equalsIgnoreCase(skill.system())) {
            sound = RpgSoundEvents.SKILL_SWORD_QI.get();
        } else if (skill.isMagical()) {
            sound = RpgSoundEvents.SKILL_ARCANE_CAST.get();
        } else if (skill.element() == RpgElement.LIGHT) {
            sound = RpgSoundEvents.SKILL_HOLY_SLASH.get();
        }
        level.playSound(null, caster.getX(), caster.getY(), caster.getZ(), sound, SoundSource.PLAYERS, 0.9F, 1.0F);
    }

    private static RpgSkillData buildAdjustedSkill(RpgSkillData base, EffectiveSkillSpec spec) {
        return new RpgSkillData(
            base.id(), base.ownerType(), base.branchId(), base.slotType(), base.unlockLevel(),
            base.nameKey(), base.descKey(), base.icon(), base.system(), base.element(),
            base.damageType(), base.castType(), base.windupTicks(), base.activeTicks(), base.recoveryTicks(),
            base.dodgeCancelable(), base.comboWindowTicks(), spec.effectiveCooldownTicks(),
            base.staminaCost(), base.resourceCost(), base.resourceGain(),
            spec.effectiveDamageMult(), base.healMultiplier(), base.hitCount(),
            spec.effectiveStaggerDamage(), base.grantsSuperArmor(), base.iframeTicks(),
            base.dashDistance(), base.hitbox(), base.telegraph(), base.effects(),
            base.vfxId(), base.soundId(), base.animationId(), base.rawJson()
        );
    }

    private static RpgClassData.SoloStanceDef resolveSoloStance(PlayerRpgProfile profile, RpgDataRegistry registry) {
        var spec = registry.findClass(profile.classProgress().specializationId());
        if (spec.isPresent() && spec.get().soloStance() != null) {
            return spec.get().soloStance();
        }
        return registry.findClass(profile.classProgress().branchId()).map(RpgClassData::soloStance).orElse(null);
    }

    private static boolean hasEffectType(RpgSkillData skill, String effectType) {
        if (skill.effects() == null) {
            return false;
        }
        for (JsonElement el : skill.effects()) {
            if (el.isJsonObject() && effectType.equalsIgnoreCase(str(el.getAsJsonObject(), "type", ""))) {
                return true;
            }
        }
        return false;
    }

    private static String str(JsonObject obj, String key, String fallback) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : fallback;
    }

    private static int integer(JsonObject obj, String key, int fallback) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isNumber()
            ? obj.get(key).getAsInt() : fallback;
    }

    private static double dbl(JsonObject obj, String key, double fallback) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isNumber()
            ? obj.get(key).getAsDouble() : fallback;
    }
}
