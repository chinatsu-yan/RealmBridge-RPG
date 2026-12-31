package com.realmbridge.rpg.common.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Boss 3 Xuanxiao &amp; Flying Sword cultivator barrage visual/projectile entity ({@code proj_flying_sword}).
 * Supports directed World-Tick gliding via {@link #launchToward(Vec3, double, int)}, crisp cyan
 * sword-qi particle wakes ({@link ParticleTypes#END_ROD} / {@link ParticleTypes#GLOW}), and clean arrival discard.
 */
public class FlyingSwordProjEntity extends Mob {
    private static final double ARRIVAL_DISTANCE_SQ = 1.25;

    private static final EntityDataAccessor<Boolean> DATA_EMPOWERED =
        SynchedEntityData.defineId(FlyingSwordProjEntity.class, EntityDataSerializers.BOOLEAN);

    public final AnimationState flySpinAnimationState = new AnimationState();

    private int lifetimeTicks = 80;
    private long expireWorldTick = -1L;
    private boolean launched = false;
    private Vec3 flightVelocity = Vec3.ZERO;
    private Vec3 targetPos = null;
    private float flightYaw = 0.0F;
    private float flightPitch = 0.0F;

    public FlyingSwordProjEntity(EntityType<? extends Mob> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
        this.setInvulnerable(true);
        this.noPhysics = true;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 20.0)
            .add(Attributes.MOVEMENT_SPEED, 0.4)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_EMPOWERED, true);
    }

    /**
     * Aims and launches this flying sword cleanly along a straight trajectory toward {@code targetPos}.
     * Lifetime is anchored to {@code ServerLevel.getGameTime()} for exact singleplayer Esc-pause parity.
     */
    public void launchToward(Vec3 targetPos, double speed, int lifetimeTicks) {
        if (targetPos == null) {
            return;
        }
        int safeLifetime = Math.max(8, lifetimeTicks);
        this.lifetimeTicks = safeLifetime;
        this.targetPos = targetPos;
        this.launched = true;
        this.noPhysics = true;
        this.setNoGravity(true);

        Vec3 delta = targetPos.subtract(this.position());
        double dist = delta.length();
        Vec3 dir = dist > 1.0E-4 ? delta.scale(1.0 / dist) : new Vec3(0.0, 0.0, 1.0);
        double safeSpeed = Math.max(0.15, speed);
        this.flightVelocity = dir.scale(safeSpeed);

        this.flightYaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        double horiz = Math.hypot(dir.x, dir.z);
        this.flightPitch = (float) Math.toDegrees(-Math.atan2(dir.y, Math.max(1.0E-4, horiz)));

        this.setYRot(this.flightYaw);
        this.setYBodyRot(this.flightYaw);
        this.setYHeadRot(this.flightYaw);
        this.setXRot(this.flightPitch);
        this.yRotO = this.flightYaw;
        this.xRotO = this.flightPitch;
        this.yBodyRotO = this.flightYaw;
        this.setDeltaMovement(this.flightVelocity);
        this.hurtMarked = true;

        if (this.level() instanceof ServerLevel serverLevel) {
            this.expireWorldTick = serverLevel.getGameTime() + safeLifetime;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            this.flySpinAnimationState.startIfStopped(this.tickCount);
            if (this.tickCount % 2 == 0) {
                this.level().addParticle(
                    ParticleTypes.GLOW,
                    this.getX(), this.getY() + 0.35, this.getZ(),
                    0.0, 0.01, 0.0
                );
                this.level().addParticle(
                    ParticleTypes.END_ROD,
                    this.getX(), this.getY() + 0.35, this.getZ(),
                    0.0, 0.0, 0.0
                );
            }
            return;
        }

        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        long nowTick = serverLevel.getGameTime();

        if (this.launched) {
            Vec3 nextPos = this.position().add(this.flightVelocity);
            this.setPos(nextPos.x, nextPos.y, nextPos.z);
            this.setDeltaMovement(this.flightVelocity);
            this.setYRot(this.flightYaw);
            this.setYBodyRot(this.flightYaw);
            this.setYHeadRot(this.flightYaw);
            this.setXRot(this.flightPitch);
            this.hurtMarked = true;

            // Emit crisp cyan sword-qi particle wake every 2 ticks
            if (nowTick % 2L == 0L) {
                serverLevel.sendParticles(
                    ParticleTypes.GLOW,
                    nextPos.x, nextPos.y + 0.35, nextPos.z,
                    2, 0.10, 0.10, 0.10, 0.01
                );
                serverLevel.sendParticles(
                    ParticleTypes.END_ROD,
                    nextPos.x, nextPos.y + 0.35, nextPos.z,
                    1, 0.05, 0.05, 0.05, 0.005
                );
            }

            boolean arrived = this.targetPos != null
                && nextPos.distanceToSqr(this.targetPos) <= ARRIVAL_DISTANCE_SQ;
            boolean expired = this.expireWorldTick > 0L
                ? nowTick >= this.expireWorldTick
                : (this.lifetimeTicks > 0 && this.tickCount >= this.lifetimeTicks);

            if (arrived || expired) {
                serverLevel.sendParticles(
                    ParticleTypes.END_ROD,
                    nextPos.x, nextPos.y + 0.35, nextPos.z,
                    4, 0.22, 0.22, 0.22, 0.04
                );
                serverLevel.sendParticles(
                    ParticleTypes.GLOW,
                    nextPos.x, nextPos.y + 0.35, nextPos.z,
                    4, 0.25, 0.25, 0.25, 0.03
                );
                this.discard();
                return;
            }
        } else {
            if (this.expireWorldTick < 0L && this.lifetimeTicks > 0) {
                this.expireWorldTick = nowTick + this.lifetimeTicks;
            }
            if (this.expireWorldTick > 0L && nowTick >= this.expireWorldTick) {
                this.discard();
            }
        }
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    public boolean isEmpowered() {
        return this.entityData.get(DATA_EMPOWERED);
    }

    public void setEmpowered(boolean empowered) {
        this.entityData.set(DATA_EMPOWERED, empowered);
    }

    public void setLifetimeTicks(int ticks) {
        this.lifetimeTicks = ticks;
        if (this.level() instanceof ServerLevel serverLevel && ticks > 0) {
            this.expireWorldTick = serverLevel.getGameTime() + ticks;
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Empowered", isEmpowered());
        output.putInt("LifetimeTicks", this.lifetimeTicks);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setEmpowered(input.getBooleanOr("Empowered", true));
        this.lifetimeTicks = input.getIntOr("LifetimeTicks", 80);
    }
}
