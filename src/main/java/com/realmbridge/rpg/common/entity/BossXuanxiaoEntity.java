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
 * Boss 3: Taixu Sovereign Sword Spirit, Xuanxiao (boss_xuanxiao).
 * Eastern levitating sword master with P1 Sword Arts, P2 (60%) Bagua Array Ascend,
 * P3 (25% Hard) Wanjian Guizong interruptible burst window, World-Tick stagger/boss-bar sync,
 * and 9 client AnimationStates matching boss_xuanxiao.json.
 */
public class BossXuanxiaoEntity extends Monster {
    public static final String BOSS_ID = "boss_xuanxiao";
    public static final int ACTION_NONE = 0;
    public static final int ACTION_SWORD_PIERCE = 1;
    public static final int ACTION_TRIPLE_BLINK = 2;
    public static final int ACTION_BLADE_STORM = 3;
    public static final int ACTION_PHASE2_BAGUA = 4;
    public static final int ACTION_PHASE3_WANJIAN = 5;

    private static final double DEFAULT_MAX_TOUGHNESS = 720.0;
    private static final int DEFAULT_STAGGER_DURATION_TICKS = 100;

    private static final EntityDataAccessor<Boolean> DATA_PHASE_TWO =
        SynchedEntityData.defineId(BossXuanxiaoEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_PHASE_THREE =
        SynchedEntityData.defineId(BossXuanxiaoEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_STAGGERED =
        SynchedEntityData.defineId(BossXuanxiaoEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_ACTION =
        SynchedEntityData.defineId(BossXuanxiaoEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_TOUGHNESS =
        SynchedEntityData.defineId(BossXuanxiaoEntity.class, EntityDataSerializers.FLOAT);

    public final AnimationState idleAnimationState = new AnimationState();
    public final AnimationState moveGlideAnimationState = new AnimationState();
    public final AnimationState swordPierceAnimationState = new AnimationState();
    public final AnimationState tripleBlinkSlashAnimationState = new AnimationState();
    public final AnimationState bladeStormAnimationState = new AnimationState();
    public final AnimationState phase2BaguaAscendAnimationState = new AnimationState();
    public final AnimationState phase3WanjianAnimationState = new AnimationState();
    public final AnimationState staggeredAnimationState = new AnimationState();
    public final AnimationState deathAnimationState = new AnimationState();

    private double maxToughness = DEFAULT_MAX_TOUGHNESS;
    private long staggerEndTick = 0L;
    private long actionEndTick = 0L;
    private int bossLevel = 25;

    public BossXuanxiaoEntity(EntityType<? extends Monster> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 600;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 800.0)
            .add(Attributes.MOVEMENT_SPEED, 0.31)
            .add(Attributes.ATTACK_DAMAGE, 22.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.90)
            .add(Attributes.FOLLOW_RANGE, 48.0)
            .add(Attributes.ARMOR, 14.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.05, false));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 28.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE_TWO, false);
        builder.define(DATA_PHASE_THREE, false);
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

        // Clear one-shot action clip cleanly whether standalone or driven by BossFightController
        if (getActiveAction() != ACTION_NONE && nowTick >= this.actionEndTick) {
            setActiveAction(ACTION_NONE);
        }

        // Suppress standalone self-phase, stagger recovery, and duplicate Boss Bar when BossFightController drives this encounter
        if (BossFightController.getInstance().getEncounter(this.getUUID()).isPresent()) {
            return;
        }

        // Phase 2 at <= 60% HP, Phase 3 at <= 25% HP (boss_xuanxiao.json)
        if (!isPhaseTwoActive() && this.isAlive() && this.getHealth() <= this.getMaxHealth() * 0.60F) {
            setPhaseTwoActive(true);
            triggerAction(ACTION_PHASE2_BAGUA, nowTick, 45);
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                RpgSoundEvents.SKILL_SWORD_QI.get(), SoundSource.HOSTILE, 1.5F, 0.90F);
        } else if (!isPhaseThreeActive() && this.isAlive() && this.getHealth() <= this.getMaxHealth() * 0.25F) {
            setPhaseThreeActive(true);
            triggerAction(ACTION_PHASE3_WANJIAN, nowTick, 60);
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                RpgSoundEvents.SKILL_SWORD_QI.get(), SoundSource.HOSTILE, 1.6F, 1.15F);
        }

        if (isStaggered() && nowTick >= this.staggerEndTick) {
            setStaggered(false);
            setToughness((float) this.maxToughness);
        }

        if (nowTick % 5 == 0) {
            int staggerRem = isStaggered() ? (int) Math.max(0L, this.staggerEndTick - nowTick) : 0;
            int phase = isPhaseThreeActive() ? 3 : (isPhaseTwoActive() ? 2 : 1);
            RpgNetwork.sendToPlayersNear(
                serverLevel, this.getX(), this.getY(), this.getZ(), 72.0,
                new S2C_BossBarSyncPacket(
                    this.getId(),
                    BOSS_ID,
                    "realmbridge.boss.boss_xuanxiao.name",
                    this.bossLevel,
                    phase,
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
            this.moveGlideAnimationState.stop();
            this.staggeredAnimationState.stop();
            this.deathAnimationState.startIfStopped(this.tickCount);
            return;
        }
        this.deathAnimationState.stop();
        if (isStaggered()) {
            this.idleAnimationState.stop();
            this.moveGlideAnimationState.stop();
            this.staggeredAnimationState.startIfStopped(this.tickCount);
        } else {
            this.staggeredAnimationState.stop();
            boolean moving = this.getDeltaMovement().horizontalDistanceSqr() > 0.0025;
            if (moving) {
                this.idleAnimationState.stop();
                this.moveGlideAnimationState.startIfStopped(this.tickCount);
            } else {
                this.moveGlideAnimationState.stop();
                this.idleAnimationState.startIfStopped(this.tickCount);
            }
        }

        int action = getActiveAction();
        toggleActionAnim(this.swordPierceAnimationState, action == ACTION_SWORD_PIERCE);
        toggleActionAnim(this.tripleBlinkSlashAnimationState, action == ACTION_TRIPLE_BLINK);
        toggleActionAnim(this.bladeStormAnimationState, action == ACTION_BLADE_STORM);
        toggleActionAnim(this.phase2BaguaAscendAnimationState, action == ACTION_PHASE2_BAGUA);
        toggleActionAnim(this.phase3WanjianAnimationState, action == ACTION_PHASE3_WANJIAN);
    }

    private void toggleActionAnim(AnimationState state, boolean active) {
        if (active) {
            state.startIfStopped(this.tickCount);
        } else {
            state.stop();
        }
    }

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
                    RpgSoundEvents.COMBAT_STAGGER_BREAK.get(), SoundSource.HOSTILE, 1.4F, 1.05F);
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

    public boolean isPhaseThreeActive() {
        return this.entityData.get(DATA_PHASE_THREE);
    }

    public void setPhaseThreeActive(boolean active) {
        this.entityData.set(DATA_PHASE_THREE, active);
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
        output.putBoolean("PhaseThreeActive", isPhaseThreeActive());
        output.putBoolean("Staggered", isStaggered());
        output.putFloat("Toughness", getToughness());
        output.putInt("BossLevel", this.bossLevel);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setPhaseTwoActive(input.getBooleanOr("PhaseTwoActive", false));
        setPhaseThreeActive(input.getBooleanOr("PhaseThreeActive", false));
        setStaggered(input.getBooleanOr("Staggered", false));
        setToughness(input.getFloatOr("Toughness", (float) DEFAULT_MAX_TOUGHNESS));
        this.bossLevel = input.getIntOr("BossLevel", 25);
    }
}
