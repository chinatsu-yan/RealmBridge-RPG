package com.realmbridge.rpg.common.entity.mob;

import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgSkillData;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.data.RpgWorldModels;
import com.realmbridge.rpg.common.math.TelegraphGeometry;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.S2C_CombatFeedbackPacket;
import com.realmbridge.rpg.common.network.S2C_TelegraphSpawnPacket;
import com.realmbridge.rpg.common.registry.RpgSoundEvents;
import com.realmbridge.rpg.server.mob.EliteAffixProcessor;
import com.realmbridge.rpg.server.mob.MobScalingRules;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Single data-driven RPG mob entity hosting all 24 V1 wild/dungeon normal, veteran, elite,
 * and prop entities via {@code mobId} -> {@link RpgDataManager}.
 * Supports synced RPG HP/toughness/stagger/affixes, World-Tick mob skills & elite affixes,
 * leash-radius pull-back full-heal reset, and MC 26.1.2 {@link ValueInput}/{@link ValueOutput} persistence.
 */
public class RpgMobEntity extends Monster {
    private static final int DEFAULT_STAGGER_DURATION_TICKS = 80; // 4.0s
    private static final AtomicInteger MOB_TELEGRAPH_SEQ = new AtomicInteger(20_000);

    private static final EntityDataAccessor<String> DATA_MOB_ID =
        SynchedEntityData.defineId(RpgMobEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_ARCHETYPE_ID =
        SynchedEntityData.defineId(RpgMobEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_TIER =
        SynchedEntityData.defineId(RpgMobEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_LEVEL =
        SynchedEntityData.defineId(RpgMobEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_AFFIX_IDS =
        SynchedEntityData.defineId(RpgMobEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> DATA_RPG_HP =
        SynchedEntityData.defineId(RpgMobEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_RPG_MAX_HP =
        SynchedEntityData.defineId(RpgMobEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_TOUGHNESS =
        SynchedEntityData.defineId(RpgMobEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_MAX_TOUGHNESS =
        SynchedEntityData.defineId(RpgMobEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_STAGGERED =
        SynchedEntityData.defineId(RpgMobEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_SHIELD =
        SynchedEntityData.defineId(RpgMobEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_ATTACK_ANIM_TICK =
        SynchedEntityData.defineId(RpgMobEntity.class, EntityDataSerializers.INT);

    private double homeX;
    private double homeY;
    private double homeZ;
    private boolean homeInitialized = false;
    private double leashRadius = MobScalingRules.DEFAULT_LEASH_RADIUS;
    private boolean leashing = false;

    private double rpgAttackPower = 18.0;
    private double rpgPhysDef = 12.0;
    private double rpgMagicDef = 12.0;
    private double baseMoveSpeed = 0.30;
    private int rpgXpReward = 25;
    private String lootTableId = "";
    private String spawnerZoneId = "";
    private String dungeonInstanceId = "";

    private boolean mirageClone = false;
    private long mirageExpireTick = 0L;
    private long staggerEndTick = 0L;
    private long nextSkillCastTick = 0L;
    private int skillRotationCursor = 0;

    // Active mob skill windup pending detonation
    private String pendingSkillId = "";
    private long pendingSkillResolveTick = 0L;
    private double pendingOriginX;
    private double pendingOriginY;
    private double pendingOriginZ;
    private float pendingYaw;

    private final EliteAffixProcessor.AffixRuntimeState affixState = new EliteAffixProcessor.AffixRuntimeState();

    public RpgMobEntity(EntityType<? extends Monster> entityType, Level level) {
        super(entityType, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 40.0)
            .add(Attributes.MOVEMENT_SPEED, 0.30)
            .add(Attributes.ATTACK_DAMAGE, 4.0)
            .add(Attributes.FOLLOW_RANGE, 24.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.15)
            .add(Attributes.ARMOR, 2.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.05, false));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.75));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MOB_ID, "mob_goblin_scout");
        builder.define(DATA_ARCHETYPE_ID, "humanoid");
        builder.define(DATA_TIER, "normal");
        builder.define(DATA_LEVEL, 1);
        builder.define(DATA_AFFIX_IDS, "");
        builder.define(DATA_RPG_HP, 150.0F);
        builder.define(DATA_RPG_MAX_HP, 150.0F);
        builder.define(DATA_TOUGHNESS, 0.0F);
        builder.define(DATA_MAX_TOUGHNESS, 0.0F);
        builder.define(DATA_STAGGERED, false);
        builder.define(DATA_SHIELD, 0.0F);
        builder.define(DATA_ATTACK_ANIM_TICK, 0);
    }

    /**
     * Configures this entity from datapack {@link RpgWorldModels.MobData}, target level, affixes,
     * and scaling multipliers (party/difficulty/elite upgrade).
     */
    public void initializeFromData(
        RpgWorldModels.MobData data,
        int targetLevel,
        List<String> affixes,
        double hpMult,
        double atkMult,
        double toughnessMult,
        boolean upgradedToElite
    ) {
        if (data == null) {
            return;
        }
        int clampedLevel = Math.max(1, Math.min(30, targetLevel));
        String effectiveTier = upgradedToElite ? "elite" : data.tier();
        double tierHpBonus = upgradedToElite && !"elite".equalsIgnoreCase(data.tier()) ? 2.2 : 1.0;
        double tierAtkBonus = upgradedToElite && !"elite".equalsIgnoreCase(data.tier()) ? 1.35 : 1.0;

        double baseHp = data.baseStats().getOrDefault(RpgStatKey.MAX_HP, 150.0);
        double hpPerLv = MobScalingRules.readLevelScaling(data, "hp_per_level", 15.0);
        double scaledHp = MobScalingRules.scaleMobStat(baseHp, hpPerLv, data.baseLevel(), clampedLevel)
            * Math.max(0.05, hpMult) * tierHpBonus;

        double basePhysAtk = data.baseStats().getOrDefault(RpgStatKey.PHYS_ATK, 16.0);
        double baseMagAtk = data.baseStats().getOrDefault(RpgStatKey.MAGIC_ATK, 12.0);
        double atkPerLv = MobScalingRules.readLevelScaling(data, "atk_per_level", 1.5);
        double scaledAtk = MobScalingRules.scaleMobStat(Math.max(basePhysAtk, baseMagAtk), atkPerLv, data.baseLevel(), clampedLevel)
            * Math.max(0.10, atkMult) * tierAtkBonus;

        double basePhysDef = data.baseStats().getOrDefault(RpgStatKey.PHYS_DEF, 12.0);
        double baseMagDef = data.baseStats().getOrDefault(RpgStatKey.MAGIC_DEF, 12.0);
        double defPerLv = MobScalingRules.readLevelScaling(data, "def_per_level", 1.0);
        this.rpgPhysDef = MobScalingRules.scaleMobStat(basePhysDef, defPerLv, data.baseLevel(), clampedLevel);
        this.rpgMagicDef = MobScalingRules.scaleMobStat(baseMagDef, defPerLv, data.baseLevel(), clampedLevel);
        this.rpgAttackPower = scaledAtk;

        double rawToughness = data.toughness();
        if (rawToughness <= 0.0 && "elite".equalsIgnoreCase(effectiveTier)) {
            rawToughness = 180.0 + clampedLevel * 8.0;
        }
        double scaledToughness = rawToughness * Math.max(0.0, toughnessMult);

        this.baseMoveSpeed = data.baseStats().getOrDefault(RpgStatKey.MOVE_SPEED, 0.30);
        if ("prop".equalsIgnoreCase(effectiveTier)) {
            this.baseMoveSpeed = 0.0;
        }
        this.leashRadius = data.leashRadius() > 0.0 ? data.leashRadius() : MobScalingRules.DEFAULT_LEASH_RADIUS;
        this.rpgXpReward = data.xpReward() * (upgradedToElite && !"elite".equalsIgnoreCase(data.tier()) ? 3 : 1);
        this.lootTableId = data.lootTableId();

        setMobId(data.id());
        setArchetypeId(data.modelArchetype());
        setTier(effectiveTier);
        setMobLevel(clampedLevel);
        setAffixIdList(affixes != null ? affixes : List.of());
        setRpgMaxHp((float) scaledHp);
        setRpgHp((float) scaledHp);
        setMaxToughness((float) scaledToughness);
        setToughness((float) scaledToughness);
        setStaggered(false);
        setRpgShield(0.0F);

        var maxHpAttr = this.getAttribute(Attributes.MAX_HEALTH);
        if (maxHpAttr != null) {
            double vanillaMax = Math.max(10.0, Math.min(1024.0, scaledHp / 10.0));
            maxHpAttr.setBaseValue(vanillaMax);
            this.setHealth((float) vanillaMax);
        }
        var moveAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (moveAttr != null) {
            moveAttr.setBaseValue(this.baseMoveSpeed);
        }
        var atkAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atkAttr != null) {
            atkAttr.setBaseValue(Math.max(1.0, scaledAtk / 10.0));
        }
        var followAttr = this.getAttribute(Attributes.FOLLOW_RANGE);
        if (followAttr != null && data.aggroRadius() > 0.0) {
            followAttr.setBaseValue(Math.max(12.0, data.aggroRadius() + 4.0));
        }
        var kbAttr = this.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kbAttr != null) {
            kbAttr.setBaseValue("elite".equalsIgnoreCase(effectiveTier) ? 0.60 : ("veteran".equalsIgnoreCase(effectiveTier) ? 0.30 : 0.10));
        }

        this.setCustomName(Component.literal("[Lv." + clampedLevel + "] ")
            .append(Component.translatable(data.nameKey())));
        this.setCustomNameVisible("elite".equalsIgnoreCase(effectiveTier));
        this.refreshDimensions();
    }

    @Override
    protected Component getTypeName() {
        String id = getMobId();
        if (id != null && !id.isBlank()) {
            return Component.translatableWithFallback("realmbridge.mob." + id + ".name", id);
        }
        return super.getTypeName();
    }

    public void setHomePosition(double x, double y, double z) {
        this.homeX = x;
        this.homeY = y;
        this.homeZ = z;
        this.homeInitialized = true;
    }

    public Vec3 getHomePos() {
        return new Vec3(this.homeX, this.homeY, this.homeZ);
    }

    public void markAsMirageClone(long expireWorldTick) {
        this.mirageClone = true;
        this.mirageExpireTick = expireWorldTick;
        this.rpgXpReward = 0;
        this.lootTableId = "";
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        float scale = "elite".equalsIgnoreCase(getTier()) ? 1.25F : 1.0F;
        return switch (getArchetypeId()) {
            case "small_agile" -> EntityDimensions.scalable(0.65F * scale, 1.35F * scale);
            case "quadruped" -> EntityDimensions.scalable(1.10F * scale, 1.15F * scale);
            case "floating_construct" -> EntityDimensions.scalable(0.95F * scale, 1.75F * scale);
            case "prop" -> EntityDimensions.scalable(1.20F, 2.20F);
            default -> EntityDimensions.scalable(0.85F * scale, 1.95F * scale);
        };
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide() || !(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        long nowTick = serverLevel.getGameTime();

        if (!this.homeInitialized) {
            setHomePosition(this.getX(), this.getY(), this.getZ());
        }

        // Expire temporary mirage clones
        if (this.mirageClone && this.mirageExpireTick > 0L && nowTick >= this.mirageExpireTick) {
            this.discard();
            return;
        }

        // Stagger recovery (World-Tick based)
        if (isStaggered()) {
            this.getNavigation().stop();
            if (nowTick >= this.staggerEndTick) {
                setStaggered(false);
                setToughness(getMaxToughness());
            }
            return;
        }

        // Leash check & pull-back reset (only for wild/open-world mobs; dungeon mobs stay engaged in room)
        if (this.dungeonInstanceId.isBlank() && this.leashRadius > 0.0 && !"prop".equalsIgnoreCase(getTier())) {
            if (!this.leashing && MobScalingRules.shouldLeash(this.homeX, this.homeZ, this.getX(), this.getZ(), this.leashRadius)) {
                enterLeashReset();
            }
            if (this.leashing) {
                tickLeashReturn();
                return;
            }
        }

        // Tick mob data-driven skills & telegraphs
        tickMobSkills(serverLevel, nowTick);

        // Tick 8 elite affixes
        EliteAffixProcessor.tickMobAffixes(serverLevel, this, this.affixState, nowTick);
    }

    private void enterLeashReset() {
        this.leashing = true;
        this.setTarget(null);
        this.pendingSkillId = "";
        this.affixState.reset();
        setRpgHp(getRpgMaxHp());
        setToughness(getMaxToughness());
        setStaggered(false);
        setRpgShield(0.0F);
        this.setHealth(this.getMaxHealth());
        var moveAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (moveAttr != null) {
            moveAttr.setBaseValue(this.baseMoveSpeed);
        }
    }

    private void tickLeashReturn() {
        this.setTarget(null);
        if (MobScalingRules.isWithinHomeReturn(this.homeX, this.homeZ, this.getX(), this.getZ())) {
            this.leashing = false;
            this.getNavigation().stop();
            setRpgHp(getRpgMaxHp());
            this.setHealth(this.getMaxHealth());
            return;
        }
        // Pull briskly back to home spawn; teleport if severely displaced (>48 blocks)
        double distSq = this.distanceToSqr(this.homeX, this.homeY, this.homeZ);
        if (distSq > 48.0 * 48.0) {
            this.snapTo(this.homeX, this.homeY, this.homeZ, this.getYRot(), 0.0F);
            this.leashing = false;
        } else {
            this.getNavigation().moveTo(this.homeX, this.homeY, this.homeZ, 1.45);
        }
    }

    private void tickMobSkills(ServerLevel level, long nowTick) {
        // Detonate pending windup skill
        if (!this.pendingSkillId.isBlank() && nowTick >= this.pendingSkillResolveTick) {
            String skillId = this.pendingSkillId;
            this.pendingSkillId = "";
            RpgSkillData skill = RpgDataManager.getCurrent().findSkill(skillId).orElse(null);
            if (skill != null) {
                executeMobSkillImpact(level, skill);
            }
            return;
        }

        if (!this.pendingSkillId.isBlank() || nowTick < this.nextSkillCastTick) {
            return;
        }

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive()) {
            return;
        }

        RpgWorldModels.MobData data = RpgDataManager.getCurrent().mobEntities().get(getMobId());
        if (data == null || data.skillIds().isEmpty()) {
            return;
        }

        String skillId = data.skillIds().get(this.skillRotationCursor % data.skillIds().size());
        this.skillRotationCursor++;
        RpgSkillData skill = RpgDataManager.getCurrent().findSkill(skillId).orElse(null);
        if (skill == null) {
            this.nextSkillCastTick = nowTick + 80L;
            return;
        }

        double maxRange = Math.max(4.5, Math.max(skill.hitbox().range(), skill.hitbox().radius()));
        if (this.distanceTo(target) > maxRange + 2.0) {
            return;
        }

        double hasteBonus = EliteAffixProcessor.computeHasteBonus(this, this.affixState);
        int windup = Math.max(12, skill.windupTicks() > 0 ? skill.windupTicks() : 20);
        int cd = Math.max(60, (int) Math.round((skill.cooldownTicks() > 0 ? skill.cooldownTicks() : 120) / (1.0 + hasteBonus)));

        this.pendingSkillId = skillId;
        this.pendingSkillResolveTick = nowTick + windup;
        this.nextSkillCastTick = nowTick + windup + cd;

        // Aim toward target
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        float aimYaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
        this.pendingYaw = aimYaw;
        boolean targeted = "targeted_circle".equalsIgnoreCase(skill.hitbox().shape());
        this.pendingOriginX = targeted ? target.getX() : this.getX();
        this.pendingOriginY = targeted ? target.getY() : this.getY();
        this.pendingOriginZ = targeted ? target.getZ() : this.getZ();
        this.entityData.set(DATA_ATTACK_ANIM_TICK, this.tickCount);

        if (skill.telegraph() != null) {
            RpgSkillData.TelegraphDef tg = skill.telegraph();
            RpgSkillData.HitboxDef hb = skill.hitbox();
            RpgNetwork.sendToPlayersNear(level, this.pendingOriginX, this.pendingOriginY, this.pendingOriginZ, 48.0,
                new S2C_TelegraphSpawnPacket(
                    MOB_TELEGRAPH_SEQ.incrementAndGet(),
                    tg.shape(),
                    tg.style(),
                    tg.dangerLevel(),
                    this.pendingOriginX,
                    this.pendingOriginY,
                    this.pendingOriginZ,
                    aimYaw,
                    (float) Math.max(1.5, hb.radius()),
                    (float) hb.innerRadius(),
                    (float) Math.max(1.2, hb.width()),
                    (float) Math.max(2.0, hb.range()),
                    (float) (hb.angleDeg() > 0.0 ? hb.angleDeg() : 110.0),
                    nowTick,
                    windup,
                    tg.lockTicksBeforeEnd(),
                    targeted ? target.getId() : -1
                ));
        }
    }

    private void executeMobSkillImpact(ServerLevel level, RpgSkillData skill) {
        RpgSkillData.HitboxDef hb = skill.hitbox();
        double searchR = Math.max(hb.range(), hb.radius()) + 2.0;
        AABB box = new AABB(
            this.pendingOriginX - searchR, this.pendingOriginY - 2.0, this.pendingOriginZ - searchR,
            this.pendingOriginX + searchR, this.pendingOriginY + 3.5, this.pendingOriginZ + searchR
        );
        List<ServerPlayer> candidates = level.getEntitiesOfClass(ServerPlayer.class, box, p -> p.isAlive() && !p.isSpectator());
        double rpgDmg = this.rpgAttackPower * Math.max(0.5, skill.damageMultiplier());
        float vanillaDmg = (float) Math.max(1.5, rpgDmg / 10.0);

        for (ServerPlayer player : candidates) {
            boolean hit = switch (hb.shape().toLowerCase()) {
                case "circle", "self", "targeted_circle", "projectile" ->
                    TelegraphGeometry.isInCircle(this.pendingOriginX, this.pendingOriginZ, player.getX(), player.getZ(), Math.max(1.8, hb.radius()));
                case "ring" ->
                    TelegraphGeometry.isInRing(this.pendingOriginX, this.pendingOriginZ, player.getX(), player.getZ(), hb.innerRadius(), Math.max(2.5, hb.radius()));
                case "line" ->
                    TelegraphGeometry.isInLine(this.pendingOriginX, this.pendingOriginZ, this.pendingYaw, player.getX(), player.getZ(), Math.max(3.0, hb.range()), Math.max(1.5, hb.width()));
                default ->
                    TelegraphGeometry.isInCone(this.pendingOriginX, this.pendingOriginZ, this.pendingYaw, player.getX(), player.getZ(), Math.max(3.0, hb.range()), hb.angleDeg() > 0.0 ? hb.angleDeg() : 110.0);
            };
            if (hit) {
                if (player.hurtServer(level, level.damageSources().mobAttack(this), vanillaDmg)) {
                    EliteAffixProcessor.onMobDealDamage(level, this, player, rpgDmg, this.affixState, level.getGameTime());
                }
            }
        }
        if (!skill.vfxId().isBlank()) {
            RpgNetwork.sendToPlayersNear(level, this.pendingOriginX, this.pendingOriginY, this.pendingOriginZ, 48.0,
                new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                    this.pendingOriginX, this.pendingOriginY + 1.0, this.pendingOriginZ(),
                    0.0F, skill.element().id(), skill.vfxId(), this.getId()
                ));
        }
    }

    private double pendingOriginZ() {
        return this.pendingOriginZ;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        this.entityData.set(DATA_ATTACK_ANIM_TICK, this.tickCount);
        boolean ok = super.doHurtTarget(level, target);
        if (ok && target instanceof LivingEntity living) {
            EliteAffixProcessor.onMobDealDamage(level, this, living, this.rpgAttackPower, this.affixState, level.getGameTime());
        }
        return ok;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (this.leashing) {
            return false;
        }
        long nowTick = level.getGameTime();
        double incomingRpg = Math.max(1.0, amount * 10.0);
        if (isStaggered()) {
            incomingRpg *= 1.35;
        }

        // Shield absorption (e.g. elite_bastion)
        float shield = getRpgShield();
        double remainingRpg = incomingRpg;
        if (shield > 0.0F) {
            double absorbed = Math.min(shield, remainingRpg);
            setRpgShield((float) (shield - absorbed));
            remainingRpg -= absorbed;
            if (getRpgShield() <= 0.0F && getMaxToughness() > 0.0F) {
                // Breaking elite shield chunks toughness by 25%
                applyStaggerDamage(getMaxToughness() * 0.25, nowTick);
            }
        }

        float nextHp = (float) Math.max(0.0, getRpgHp() - remainingRpg);
        setRpgHp(nextHp);

        if (source.getEntity() instanceof LivingEntity attacker) {
            EliteAffixProcessor.onMobDamaged(level, this, attacker, incomingRpg, this.affixState, nowTick);
        }

        // Map remaining RPG HP smoothly to vanilla health so death triggers cleanly at 0 RPG HP
        float maxRpg = Math.max(1.0F, getRpgMaxHp());
        if (nextHp <= 0.0F) {
            return super.hurtServer(level, source, this.getHealth() + 100.0F);
        }
        float desiredVanillaHp = Math.max(0.5F, (nextHp / maxRpg) * this.getMaxHealth());
        float deltaVanilla = Math.max(0.01F, this.getHealth() - desiredVanillaHp);
        boolean hurt = super.hurtServer(level, source, Math.min(deltaVanilla, Math.max(0.01F, this.getHealth() - 0.5F)));
        if (hurt && this.isAlive()) {
            this.setHealth(desiredVanillaHp);
        }
        return hurt;
    }

    /**
     * Applies toughness/stagger damage; returns true if this hit triggered Stagger Break.
     */
    public boolean applyStaggerDamage(double amount, long nowTick) {
        if (getMaxToughness() <= 0.0F || isStaggered() || amount <= 0.0 || !this.isAlive()) {
            return false;
        }
        float next = (float) Math.max(0.0, getToughness() - amount);
        setToughness(next);
        if (next <= 0.0F) {
            setStaggered(true);
            this.pendingSkillId = "";
            this.staggerEndTick = nowTick + DEFAULT_STAGGER_DURATION_TICKS;
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                    RpgSoundEvents.COMBAT_STAGGER_BREAK.get(), SoundSource.HOSTILE, 1.1F, 1.05F);
                RpgNetwork.sendToTrackingAndSelf(this, new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.STAGGER_BREAK,
                    this.getX(), this.getY() + this.getBbHeight() * 0.9, this.getZ(),
                    (float) amount, "physical", "vfx_stagger_break", this.getId()
                ));
            }
            return true;
        }
        return false;
    }

    public void healRpgHp(float amount) {
        if (amount <= 0.0F || !this.isAlive()) {
            return;
        }
        float next = Math.min(getRpgMaxHp(), getRpgHp() + amount);
        setRpgHp(next);
        float maxRpg = Math.max(1.0F, getRpgMaxHp());
        this.setHealth(Math.max(1.0F, (next / maxRpg) * this.getMaxHealth()));
    }

    // --- Synced Getters & Setters (also consumed by @mob-archetypes client renderer) ---

    public String getMobId() {
        return this.entityData.get(DATA_MOB_ID);
    }

    public void setMobId(String mobId) {
        this.entityData.set(DATA_MOB_ID, mobId == null ? "" : mobId);
    }

    public String getArchetypeId() {
        return this.entityData.get(DATA_ARCHETYPE_ID);
    }

    public void setArchetypeId(String archetypeId) {
        this.entityData.set(DATA_ARCHETYPE_ID, archetypeId == null ? "humanoid" : archetypeId);
    }

    public String getTier() {
        return this.entityData.get(DATA_TIER);
    }

    public void setTier(String tier) {
        this.entityData.set(DATA_TIER, tier == null ? "normal" : tier);
    }

    public int getMobLevel() {
        return this.entityData.get(DATA_LEVEL);
    }

    public void setMobLevel(int level) {
        this.entityData.set(DATA_LEVEL, Math.max(1, level));
    }

    public String getAffixIdsRaw() {
        return this.entityData.get(DATA_AFFIX_IDS);
    }

    public List<String> getAffixIdList() {
        String raw = getAffixIdsRaw();
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .toList();
    }

    public void setAffixIdList(List<String> affixes) {
        if (affixes == null || affixes.isEmpty()) {
            this.entityData.set(DATA_AFFIX_IDS, "");
            return;
        }
        List<String> clean = new ArrayList<>();
        for (String a : affixes) {
            if (a != null && !a.isBlank()) {
                clean.add(a.trim());
            }
        }
        this.entityData.set(DATA_AFFIX_IDS, String.join(",", clean));
    }

    public float getRpgHp() {
        return this.entityData.get(DATA_RPG_HP);
    }

    public void setRpgHp(float hp) {
        this.entityData.set(DATA_RPG_HP, Math.max(0.0F, hp));
    }

    public float getRpgMaxHp() {
        return this.entityData.get(DATA_RPG_MAX_HP);
    }

    public void setRpgMaxHp(float maxHp) {
        this.entityData.set(DATA_RPG_MAX_HP, Math.max(1.0F, maxHp));
    }

    public float getToughness() {
        return this.entityData.get(DATA_TOUGHNESS);
    }

    public void setToughness(float toughness) {
        this.entityData.set(DATA_TOUGHNESS, Math.max(0.0F, toughness));
    }

    public float getMaxToughness() {
        return this.entityData.get(DATA_MAX_TOUGHNESS);
    }

    public void setMaxToughness(float maxToughness) {
        this.entityData.set(DATA_MAX_TOUGHNESS, Math.max(0.0F, maxToughness));
    }

    public boolean isStaggered() {
        return this.entityData.get(DATA_STAGGERED);
    }

    public void setStaggered(boolean staggered) {
        this.entityData.set(DATA_STAGGERED, staggered);
    }

    public float getRpgShield() {
        return this.entityData.get(DATA_SHIELD);
    }

    public void setRpgShield(float shield) {
        this.entityData.set(DATA_SHIELD, Math.max(0.0F, shield));
    }

    public int getAttackAnimTick() {
        return this.entityData.get(DATA_ATTACK_ANIM_TICK);
    }

    public boolean isLeashing() {
        return this.leashing;
    }

    public double getLeashRadius() {
        return this.leashRadius;
    }

    public void setLeashRadius(double leashRadius) {
        this.leashRadius = Math.max(0.0, leashRadius);
    }

    public double getRpgAttackPower() {
        return this.rpgAttackPower;
    }

    public double getRpgPhysDef() {
        return this.rpgPhysDef;
    }

    public double getRpgMagicDef() {
        return this.rpgMagicDef;
    }

    public double getBaseMoveSpeed() {
        return this.baseMoveSpeed;
    }

    public int getRpgXpReward() {
        return this.rpgXpReward;
    }

    public String getLootTableId() {
        return this.lootTableId;
    }

    public String getSpawnerZoneId() {
        return this.spawnerZoneId;
    }

    public void setSpawnerZoneId(String spawnerZoneId) {
        this.spawnerZoneId = spawnerZoneId == null ? "" : spawnerZoneId;
    }

    public String getDungeonInstanceId() {
        return this.dungeonInstanceId;
    }

    public void setDungeonInstanceId(String dungeonInstanceId) {
        this.dungeonInstanceId = dungeonInstanceId == null ? "" : dungeonInstanceId;
    }

    public boolean isMirageClone() {
        return this.mirageClone;
    }

    public EliteAffixProcessor.AffixRuntimeState getAffixState() {
        return this.affixState;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("MobId", getMobId());
        output.putString("ArchetypeId", getArchetypeId());
        output.putString("Tier", getTier());
        output.putInt("MobLevel", getMobLevel());
        output.putString("AffixIds", getAffixIdsRaw());
        output.putFloat("RpgHp", getRpgHp());
        output.putFloat("RpgMaxHp", getRpgMaxHp());
        output.putFloat("Toughness", getToughness());
        output.putFloat("MaxToughness", getMaxToughness());
        output.putBoolean("Staggered", isStaggered());
        output.putFloat("Shield", getRpgShield());
        output.putDouble("HomeX", this.homeX);
        output.putDouble("HomeY", this.homeY);
        output.putDouble("HomeZ", this.homeZ);
        output.putBoolean("HomeInit", this.homeInitialized);
        output.putDouble("LeashRadius", this.leashRadius);
        output.putDouble("RpgAtk", this.rpgAttackPower);
        output.putDouble("RpgPhysDef", this.rpgPhysDef);
        output.putDouble("RpgMagicDef", this.rpgMagicDef);
        output.putInt("RpgXp", this.rpgXpReward);
        output.putString("LootTableId", this.lootTableId);
        output.putString("SpawnerZoneId", this.spawnerZoneId);
        output.putString("DungeonInstanceId", this.dungeonInstanceId);
        output.putBoolean("MirageClone", this.mirageClone);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setMobId(input.getStringOr("MobId", "mob_goblin_scout"));
        setArchetypeId(input.getStringOr("ArchetypeId", "humanoid"));
        setTier(input.getStringOr("Tier", "normal"));
        setMobLevel(input.getIntOr("MobLevel", 1));
        this.entityData.set(DATA_AFFIX_IDS, input.getStringOr("AffixIds", ""));
        setRpgMaxHp(input.getFloatOr("RpgMaxHp", 150.0F));
        setRpgHp(input.getFloatOr("RpgHp", getRpgMaxHp()));
        setMaxToughness(input.getFloatOr("MaxToughness", 0.0F));
        setToughness(input.getFloatOr("Toughness", getMaxToughness()));
        setStaggered(input.getBooleanOr("Staggered", false));
        setRpgShield(input.getFloatOr("Shield", 0.0F));
        this.homeX = input.getDoubleOr("HomeX", this.getX());
        this.homeY = input.getDoubleOr("HomeY", this.getY());
        this.homeZ = input.getDoubleOr("HomeZ", this.getZ());
        this.homeInitialized = input.getBooleanOr("HomeInit", false);
        this.leashRadius = input.getDoubleOr("LeashRadius", MobScalingRules.DEFAULT_LEASH_RADIUS);
        this.rpgAttackPower = input.getDoubleOr("RpgAtk", 18.0);
        this.rpgPhysDef = input.getDoubleOr("RpgPhysDef", 12.0);
        this.rpgMagicDef = input.getDoubleOr("RpgMagicDef", 12.0);
        this.rpgXpReward = input.getIntOr("RpgXp", 25);
        this.lootTableId = input.getStringOr("LootTableId", "");
        this.spawnerZoneId = input.getStringOr("SpawnerZoneId", "");
        this.dungeonInstanceId = input.getStringOr("DungeonInstanceId", "");
        this.mirageClone = input.getBooleanOr("MirageClone", false);
        this.refreshDimensions();
    }
}
