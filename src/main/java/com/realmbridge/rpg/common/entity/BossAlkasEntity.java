package com.realmbridge.rpg.common.entity;

import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.S2C_BossBarSyncPacket;
import com.realmbridge.rpg.common.registry.RpgSoundEvents;
import com.realmbridge.rpg.server.mob.BossFightController;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Boss 1: Ashen Feather Lord, Alkas (boss_alkas v2.1).
 * Dedicated-server safe common entity with World-Tick phase/stagger tracking,
 * toughness bar sync, and zero-allocation client AnimationState hooks.
 */
public class BossAlkasEntity extends Monster {
    public static final String BOSS_ID = "boss_alkas";
    public static final int ACTION_NONE = 0;
    public static final int ACTION_SLASH_CLEAVE = 1;
    public static final int ACTION_CHARGE_RUSH = 2;
    public static final int ACTION_SHIELD_SLAM = 3;
    public static final int ACTION_PHASE2_IGNITE = 4;

    private static final double DEFAULT_MAX_TOUGHNESS = 120.0;
    private static final int DEFAULT_STAGGER_DURATION_TICKS = 90; // 4.5s

    private static final EntityDataAccessor<Boolean> DATA_PHASE_TWO =
        SynchedEntityData.defineId(BossAlkasEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_STAGGERED =
        SynchedEntityData.defineId(BossAlkasEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_ACTION =
        SynchedEntityData.defineId(BossAlkasEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_TOUGHNESS =
        SynchedEntityData.defineId(BossAlkasEntity.class, EntityDataSerializers.FLOAT);

    public final AnimationState idleAnimationState = new AnimationState();
    public final AnimationState slashCleaveAnimationState = new AnimationState();
    public final AnimationState chargeRushAnimationState = new AnimationState();
    public final AnimationState shieldSlamAnimationState = new AnimationState();
    public final AnimationState phase2IgniteAnimationState = new AnimationState();
    public final AnimationState staggeredAnimationState = new AnimationState();
    public final AnimationState deathAnimationState = new AnimationState();

    private double maxToughness = DEFAULT_MAX_TOUGHNESS;
    private long staggerEndTick = 0L;
    private long actionEndTick = 0L;
    private int bossLevel = 15;

    public BossAlkasEntity(EntityType<? extends Monster> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 200;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 400.0)
            .add(Attributes.MOVEMENT_SPEED, 0.28)
            .add(Attributes.ATTACK_DAMAGE, 14.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
            .add(Attributes.FOLLOW_RANGE, 40.0)
            .add(Attributes.ARMOR, 10.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 24.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE_TWO, false);
        builder.define(DATA_STAGGERED, false);
        builder.define(DATA_ACTION, ACTION_NONE);
        builder.define(DATA_TOUGHNESS, (float) DEFAULT_MAX_TOUGHNESS);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            updateClientAnimations();
            return;
        }
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        long nowTick = serverLevel.getGameTime();

        // Clear one-shot action state when clip completes (runs both standalone and under BossFightController)
        if (getActiveAction() != ACTION_NONE && nowTick >= this.actionEndTick) {
            setActiveAction(ACTION_NONE);
        }

        // Suppress standalone self-phase, stagger recovery, and duplicate Boss Bar when BossFightController drives this encounter
        if (BossFightController.getInstance().getEncounter(this.getUUID()).isPresent()) {
            return;
        }

        // Phase 2 transition at <= 55% HP (docs/03 §3.2)
        if (!isPhaseTwoActive() && this.isAlive() && this.getHealth() <= this.getMaxHealth() * 0.55F) {
            setPhaseTwoActive(true);
            triggerAction(ACTION_PHASE2_IGNITE, nowTick, 40);
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                RpgSoundEvents.BOSS_ALKAS_IGNITE.get(), SoundSource.HOSTILE, 1.4F, 0.95F);
        }

        // Stagger duration recovery (World-Tick based)
        if (isStaggered() && nowTick >= this.staggerEndTick) {
            setStaggered(false);
            setToughness((float) this.maxToughness);
        }

        // Sync Boss Bar & Toughness every 5 ticks
        if (nowTick % 5 == 0) {
            int staggerRem = isStaggered() ? (int) Math.max(0L, this.staggerEndTick - nowTick) : 0;
            RpgNetwork.sendToPlayersNear(
                serverLevel, this.getX(), this.getY(), this.getZ(), 64.0,
                new S2C_BossBarSyncPacket(
                    this.getId(),
                    BOSS_ID,
                    "realmbridge.boss.boss_alkas.name",
                    this.bossLevel,
                    isPhaseTwoActive() ? 2 : 1,
                    this.getHealth() * 10.0,
                    this.getMaxHealth() * 10.0,
                    getToughness(),
                    this.maxToughness,
                    isStaggered(),
                    staggerRem,
                    this.isAlive()
                )
            );
        }
    }

    private void updateClientAnimations() {
        if (!this.isAlive()) {
            this.idleAnimationState.stop();
            this.staggeredAnimationState.stop();
            this.deathAnimationState.startIfStopped(this.tickCount);
            return;
        }
        this.deathAnimationState.stop();
        if (isStaggered()) {
            this.idleAnimationState.stop();
            this.staggeredAnimationState.startIfStopped(this.tickCount);
        } else {
            this.staggeredAnimationState.stop();
            this.idleAnimationState.startIfStopped(this.tickCount);
        }

        int action = getActiveAction();
        toggleActionAnim(this.slashCleaveAnimationState, action == ACTION_SLASH_CLEAVE);
        toggleActionAnim(this.chargeRushAnimationState, action == ACTION_CHARGE_RUSH);
        toggleActionAnim(this.shieldSlamAnimationState, action == ACTION_SHIELD_SLAM);
        toggleActionAnim(this.phase2IgniteAnimationState, action == ACTION_PHASE2_IGNITE);
    }

    private void toggleActionAnim(AnimationState state, boolean active) {
        if (active) {
            state.startIfStopped(this.tickCount);
        } else {
            state.stop();
        }
    }

    /**
     * Applies toughness damage; returns true if this hit broke the boss into Staggered state.
     */
    public boolean applyStaggerDamage(double amount, long nowTick) {
        if (isStaggered() || amount <= 0.0 || !this.isAlive()) {
            return false;
        }
        float next = (float) Math.max(0.0, getToughness() - amount);
        setToughness(next);
        if (next <= 0.0F) {
            setStaggered(true);
            setActiveAction(ACTION_NONE);
            this.staggerEndTick = nowTick + DEFAULT_STAGGER_DURATION_TICKS;
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                    RpgSoundEvents.COMBAT_STAGGER_BREAK.get(), SoundSource.HOSTILE, 1.3F, 1.0F);
            }
            return true;
        }
        return false;
    }

    public void triggerAction(int actionId, long nowTick, int durationTicks) {
        setActiveAction(actionId);
        this.actionEndTick = nowTick + Math.max(1, durationTicks);
    }

    public boolean isPhaseTwoActive() {
        return this.entityData.get(DATA_PHASE_TWO);
    }

    public void setPhaseTwoActive(boolean active) {
        this.entityData.set(DATA_PHASE_TWO, active);
    }

    public boolean isStaggered() {
        return this.entityData.get(DATA_STAGGERED);
    }

    public void setStaggered(boolean staggered) {
        this.entityData.set(DATA_STAGGERED, staggered);
    }

    public int getActiveAction() {
        return this.entityData.get(DATA_ACTION);
    }

    public void setActiveAction(int actionId) {
        this.entityData.set(DATA_ACTION, actionId);
    }

    public float getToughness() {
        return this.entityData.get(DATA_TOUGHNESS);
    }

    public void setToughness(float toughness) {
        this.entityData.set(DATA_TOUGHNESS, toughness);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("PhaseTwoActive", isPhaseTwoActive());
        output.putBoolean("Staggered", isStaggered());
        output.putFloat("Toughness", getToughness());
        output.putInt("BossLevel", this.bossLevel);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setPhaseTwoActive(input.getBooleanOr("PhaseTwoActive", false));
        setStaggered(input.getBooleanOr("Staggered", false));
        setToughness(input.getFloatOr("Toughness", (float) DEFAULT_MAX_TOUGHNESS));
        this.bossLevel = input.getIntOr("BossLevel", 15);
    }
}
