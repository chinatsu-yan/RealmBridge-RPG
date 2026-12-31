package com.realmbridge.rpg.common.entity;

import com.realmbridge.rpg.common.registry.RpgSoundEvents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Boss 1 companion destructible arena prop: Holy Flame Pillar (prop_holy_flame_pillar v2.1).
 * Immobile, supports active glowing pulse and shatter state transitions.
 */
public class HolyFlamePillarEntity extends Mob {
    private static final EntityDataAccessor<Boolean> DATA_SHATTERED =
        SynchedEntityData.defineId(HolyFlamePillarEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_EMPOWERED =
        SynchedEntityData.defineId(HolyFlamePillarEntity.class, EntityDataSerializers.BOOLEAN);

    public final AnimationState idleActiveAnimationState = new AnimationState();
    public final AnimationState shatterAnimationState = new AnimationState();

    public HolyFlamePillarEntity(EntityType<? extends Mob> entityType, Level level) {
        super(entityType, level);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 80.0)
            .add(Attributes.MOVEMENT_SPEED, 0.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SHATTERED, false);
        builder.define(DATA_EMPOWERED, true);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            if (isShattered() || !this.isAlive()) {
                this.idleActiveAnimationState.stop();
                this.shatterAnimationState.startIfStopped(this.tickCount);
            } else {
                this.shatterAnimationState.stop();
                this.idleActiveAnimationState.startIfStopped(this.tickCount);
            }
        }
    }

    @Override
    public void die(DamageSource cause) {
        if (!isShattered()) {
            setShattered(true);
            if (this.level() instanceof ServerLevel serverLevel) {
                serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                    RpgSoundEvents.BOSS_PILLAR_SHATTER.get(), SoundSource.HOSTILE, 1.2F, 1.0F);
            }
        }
        super.die(cause);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    public boolean isShattered() {
        return this.entityData.get(DATA_SHATTERED);
    }

    public void setShattered(boolean shattered) {
        this.entityData.set(DATA_SHATTERED, shattered);
    }

    public boolean isEmpowered() {
        return this.entityData.get(DATA_EMPOWERED);
    }

    public void setEmpowered(boolean empowered) {
        this.entityData.set(DATA_EMPOWERED, empowered);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Shattered", isShattered());
        output.putBoolean("Empowered", isEmpowered());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setShattered(input.getBooleanOr("Shattered", false));
        setEmpowered(input.getBooleanOr("Empowered", true));
    }
}
