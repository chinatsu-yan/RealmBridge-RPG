package com.realmbridge.rpg.common.entity;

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

/**
 * Taixu Sword Tomb dungeon environmental prop: Ancient Sword Stele ({@code prop_taixu_stele}).
 * Emits periodic linear sword-qi pulses along the Sword Steps corridor.
 */
public class TaixuSteleEntity extends Mob {
    private static final EntityDataAccessor<Boolean> DATA_PULSING =
        SynchedEntityData.defineId(TaixuSteleEntity.class, EntityDataSerializers.BOOLEAN);

    public final AnimationState idleAnimationState = new AnimationState();
    public final AnimationState pulseSlashAnimationState = new AnimationState();

    private long pulseEndTick = 0L;

    public TaixuSteleEntity(EntityType<? extends Mob> entityType, Level level) {
        super(entityType, level);
        this.setPersistenceRequired();
        this.setInvulnerable(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 200.0)
            .add(Attributes.MOVEMENT_SPEED, 0.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PULSING, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            if (isPulsing()) {
                this.idleAnimationState.stop();
                this.pulseSlashAnimationState.startIfStopped(this.tickCount);
            } else {
                this.pulseSlashAnimationState.stop();
                this.idleAnimationState.startIfStopped(this.tickCount);
            }
            return;
        }
        if (this.level() instanceof ServerLevel serverLevel) {
            long now = serverLevel.getGameTime();
            if (isPulsing() && now >= this.pulseEndTick) {
                setPulsing(false);
            }
        }
    }

    public void triggerPulse(long nowTick, int durationTicks) {
        setPulsing(true);
        this.pulseEndTick = nowTick + Math.max(10, durationTicks);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    public boolean isPulsing() {
        return this.entityData.get(DATA_PULSING);
    }

    public void setPulsing(boolean pulsing) {
        this.entityData.set(DATA_PULSING, pulsing);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Pulsing", isPulsing());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setPulsing(input.getBooleanOr("Pulsing", false));
    }
}
