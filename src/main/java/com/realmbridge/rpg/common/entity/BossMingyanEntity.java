package com.realmbridge.rpg.common.entity;

import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.S2C_BossBarSyncPacket;
import com.realmbridge.rpg.common.network.S2C_CombatFeedbackPacket;
import com.realmbridge.rpg.common.registry.RpgSoundEvents;
import com.realmbridge.rpg.server.mob.BossFightController;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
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
import net.neoforged.neoforge.entity.PartEntity;

/**
 * Boss 2: Rift Dual-Phase Beast, Mingyan (boss_mingyan).
 * Features asymmetric Pyro-Demon / Yin-Specter dual-stance switching, 50% Rift Rampage phase,
 * World-Tick stagger/boss-bar sync, and 4 NeoForge PartEntity sub-hitboxes matching boss_mingyan.json.
 */
public class BossMingyanEntity extends Monster {
    public static final String BOSS_ID = "boss_mingyan";
    public static final int PHASE_PYRO_DEMON = 0;
    public static final int PHASE_YIN_SPECTER = 1;
    public static final int PHASE_RIFT_RAMPAGE = 2;

    public static final int ACTION_NONE = 0;
    public static final int ACTION_FLAME_SLAM = 1;
    public static final int ACTION_MAGMA_SWEEP = 2;
    public static final int ACTION_SPECTER_RING = 3;
    public static final int ACTION_SOUL_BARRAGE = 4;
    public static final int ACTION_PHASE_SHIFT = 5;
    public static final int ACTION_RIFT_RAMPAGE = 6;

    private static final double DEFAULT_MAX_TOUGHNESS = 600.0;
    private static final int DEFAULT_STAGGER_DURATION_TICKS = 95;
    private static final int STANCE_SHIFT_INTERVAL_TICKS = 400;

    private static final EntityDataAccessor<Integer> DATA_PHASE_MODE =
        SynchedEntityData.defineId(BossMingyanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_PHASE_TWO =
        SynchedEntityData.defineId(BossMingyanEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_STAGGERED =
        SynchedEntityData.defineId(BossMingyanEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_ACTION =
        SynchedEntityData.defineId(BossMingyanEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_TOUGHNESS =
        SynchedEntityData.defineId(BossMingyanEntity.class, EntityDataSerializers.FLOAT);

    public final AnimationState idleAnimationState = new AnimationState();
    public final AnimationState flameSlamAnimationState = new AnimationState();
    public final AnimationState magmaSweepAnimationState = new AnimationState();
    public final AnimationState specterRingAnimationState = new AnimationState();
    public final AnimationState soulBarrageAnimationState = new AnimationState();
    public final AnimationState phaseShiftAnimationState = new AnimationState();
    public final AnimationState riftRampageAnimationState = new AnimationState();
    public final AnimationState staggeredAnimationState = new AnimationState();
    public final AnimationState deathAnimationState = new AnimationState();

    private final BossMingyanPartEntity partHead;
    private final BossMingyanPartEntity partTorso;
    private final BossMingyanPartEntity partClawR;
    private final BossMingyanPartEntity partClawL;
    private final BossMingyanPartEntity[] parts;

    private double maxToughness = DEFAULT_MAX_TOUGHNESS;
    private long staggerEndTick = 0L;
    private long actionEndTick = 0L;
    private long nextStanceShiftTick = 0L;
    private int bossLevel = 20;

    public BossMingyanEntity(EntityType<? extends Monster> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 400;
        this.setPersistenceRequired();

        this.partHead = new BossMingyanPartEntity(this, "socket_head", 1.2F, 1.2F, 1.20F);
        this.partTorso = new BossMingyanPartEntity(this, "socket_torso", 1.9F, 2.2F, 1.00F);
        this.partClawR = new BossMingyanPartEntity(this, "socket_claw_r", 1.1F, 1.3F, 1.00F);
        this.partClawL = new BossMingyanPartEntity(this, "socket_claw_l", 1.1F, 1.3F, 1.00F);
        this.parts = new BossMingyanPartEntity[]{this.partHead, this.partTorso, this.partClawR, this.partClawL};
        this.setId(ENTITY_COUNTER.getAndAdd(this.parts.length + 1) + 1);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 600.0)
            .add(Attributes.MOVEMENT_SPEED, 0.27)
            .add(Attributes.ATTACK_DAMAGE, 18.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.90)
            .add(Attributes.FOLLOW_RANGE, 48.0)
            .add(Attributes.ARMOR, 12.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 28.0F));
        this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE_MODE, PHASE_PYRO_DEMON);
        builder.define(DATA_PHASE_TWO, false);
        builder.define(DATA_STAGGERED, false);
        builder.define(DATA_ACTION, ACTION_NONE);
        builder.define(DATA_TOUGHNESS, (float) DEFAULT_MAX_TOUGHNESS);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (this.parts != null) {
            for (int i = 0; i < this.parts.length; i++) {
                this.parts[i].setId(id + i + 1);
            }
        }
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return this.parts;
    }

    public boolean hurtPart(ServerLevel level, BossMingyanPartEntity part, DamageSource source, float amount) {
        float scaled = amount * part.getDamageMultiplier();
        if (part.getDamageMultiplier() > 1.01F) {
            BossFightController controller = BossFightController.getInstance();
            controller.getEncounter(this.getUUID()).ifPresent(enc -> {
                controller.applyBossStaggerDamage(level, enc, this, 12.0 * part.getDamageMultiplier(), level.getGameTime());
                RpgNetwork.sendToTrackingAndSelf(part, new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.DAMAGE_CRIT,
                    part.getX(), part.getY() + 0.6, part.getZ(),
                    scaled * 10.0F, "physical", "vfx_stagger_break", this.getId()
                ));
            });
        }
        return this.hurtServer(level, source, scaled);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        updatePartPositions();
    }

    private void updatePartPositions() {
        float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
        double fwdX = -Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);
        double rightX = -fwdZ;
        double rightZ = fwdX;

        positionPart(this.partTorso, this.getX(), this.getY() + 1.4, this.getZ());
        positionPart(this.partHead, this.getX() + fwdX * 1.05, this.getY() + 3.25, this.getZ() + fwdZ * 1.05);
        positionPart(this.partClawR, this.getX() + fwdX * 0.85 + rightX * 1.25, this.getY() + 1.5, this.getZ() + fwdZ * 0.85 + rightZ * 1.25);
        positionPart(this.partClawL, this.getX() + fwdX * 0.85 - rightX * 1.25, this.getY() + 1.5, this.getZ() + fwdZ * 0.85 - rightZ * 1.25);
    }

    private static void positionPart(BossMingyanPartEntity part, double x, double y, double z) {
        part.xo = part.getX();
        part.yo = part.getY();
        part.zo = part.getZ();
        part.xOld = part.xo;
        part.yOld = part.yo;
        part.zOld = part.zo;
        part.setPos(x, y, z);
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

        // 50% HP Rift Rampage phase transition (boss_mingyan.json)
        if (!isPhaseTwoActive() && this.isAlive() && this.getHealth() <= this.getMaxHealth() * 0.50F) {
            setPhaseTwoActive(true);
            setPhaseMode(PHASE_RIFT_RAMPAGE);
            triggerAction(ACTION_RIFT_RAMPAGE, nowTick, 50);
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                RpgSoundEvents.BOSS_ALKAS_IGNITE.get(), SoundSource.HOSTILE, 1.5F, 0.80F);
        } else if (!isPhaseTwoActive() && this.isAlive()) {
            if (this.nextStanceShiftTick == 0L) {
                this.nextStanceShiftTick = nowTick + STANCE_SHIFT_INTERVAL_TICKS;
            } else if (nowTick >= this.nextStanceShiftTick && !isStaggered()) {
                int nextMode = getPhaseMode() == PHASE_PYRO_DEMON ? PHASE_YIN_SPECTER : PHASE_PYRO_DEMON;
                setPhaseMode(nextMode);
                triggerAction(ACTION_PHASE_SHIFT, nowTick, 30);
                this.nextStanceShiftTick = nowTick + STANCE_SHIFT_INTERVAL_TICKS;
            }
        }

        if (isStaggered() && nowTick >= this.staggerEndTick) {
            setStaggered(false);
            setToughness((float) this.maxToughness);
        }

        if (nowTick % 5 == 0) {
            int staggerRem = isStaggered() ? (int) Math.max(0L, this.staggerEndTick - nowTick) : 0;
            RpgNetwork.sendToPlayersNear(
                serverLevel, this.getX(), this.getY(), this.getZ(), 72.0,
                new S2C_BossBarSyncPacket(
                    this.getId(),
                    BOSS_ID,
                    "realmbridge.boss.boss_mingyan.name",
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
        toggleActionAnim(this.flameSlamAnimationState, action == ACTION_FLAME_SLAM);
        toggleActionAnim(this.magmaSweepAnimationState, action == ACTION_MAGMA_SWEEP);
        toggleActionAnim(this.specterRingAnimationState, action == ACTION_SPECTER_RING);
        toggleActionAnim(this.soulBarrageAnimationState, action == ACTION_SOUL_BARRAGE);
        toggleActionAnim(this.phaseShiftAnimationState, action == ACTION_PHASE_SHIFT);
        toggleActionAnim(this.riftRampageAnimationState, action == ACTION_RIFT_RAMPAGE);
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
                    RpgSoundEvents.COMBAT_STAGGER_BREAK.get(), SoundSource.HOSTILE, 1.4F, 0.95F);
            }
            return true;
        }
        return false;
    }

    public void triggerAction(int actionId, long nowTick, int durationTicks) {
        setActiveAction(actionId);
        this.actionEndTick = nowTick + Math.max(1, durationTicks);
    }

    public int getPhaseMode() {
        return this.entityData.get(DATA_PHASE_MODE);
    }

    public void setPhaseMode(int mode) {
        this.entityData.set(DATA_PHASE_MODE, mode);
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
        output.putInt("PhaseMode", getPhaseMode());
        output.putBoolean("PhaseTwoActive", isPhaseTwoActive());
        output.putBoolean("Staggered", isStaggered());
        output.putFloat("Toughness", getToughness());
        output.putInt("BossLevel", this.bossLevel);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setPhaseMode(input.getIntOr("PhaseMode", PHASE_PYRO_DEMON));
        setPhaseTwoActive(input.getBooleanOr("PhaseTwoActive", false));
        setStaggered(input.getBooleanOr("Staggered", false));
        setToughness(input.getFloatOr("Toughness", (float) DEFAULT_MAX_TOUGHNESS));
        this.bossLevel = input.getIntOr("BossLevel", 20);
    }
}
