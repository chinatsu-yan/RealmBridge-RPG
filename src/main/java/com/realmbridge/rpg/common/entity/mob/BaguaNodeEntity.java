package com.realmbridge.rpg.common.entity.mob;

import com.realmbridge.rpg.common.registry.RpgSoundEvents;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.phys.AABB;

/**
 * Boss 3 (Xuanxiao) Phase 2 arena prop: Xuanming Bagua Life-Gate Node ({@code prop_bagua_node}).
 * Solo-friendly dual completion: players can activate a node either by standing inside its
 * 2.5-block aura for 20 ticks (1.0s) OR by breaking its seal with attacks/skills.
 */
public class BaguaNodeEntity extends Mob {
    public static final int DEFAULT_STEP_CHARGE_TICKS = 20;
    public static final double STEP_RADIUS = 2.6;

    private static final EntityDataAccessor<Boolean> DATA_ACTIVATED =
        SynchedEntityData.defineId(BaguaNodeEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_NODE_INDEX =
        SynchedEntityData.defineId(BaguaNodeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_PROGRESS =
        SynchedEntityData.defineId(BaguaNodeEntity.class, EntityDataSerializers.FLOAT);

    public final AnimationState idleDormantAnimationState = new AnimationState();
    public final AnimationState activatedAnimationState = new AnimationState();

    private UUID ownerBossUuid;
    private int stepTicksAccumulated = 0;

    public BaguaNodeEntity(EntityType<? extends Mob> entityType, Level level) {
        super(entityType, level);
        this.setPersistenceRequired();
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, 45.0)
            .add(Attributes.MOVEMENT_SPEED, 0.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ACTIVATED, false);
        builder.define(DATA_NODE_INDEX, 0);
        builder.define(DATA_PROGRESS, 0.0F);
    }

    public void configure(UUID bossUuid, int nodeIndex) {
        this.ownerBossUuid = bossUuid;
        setNodeIndex(nodeIndex);
        setActivated(false);
        setStepProgress(0.0F);
        this.stepTicksAccumulated = 0;
        this.setCustomName(Component.translatable("realmbridge.mob.prop_bagua_node.name")
            .append(Component.literal(" #" + (nodeIndex + 1))));
        this.setCustomNameVisible(true);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            if (isActivated()) {
                this.idleDormantAnimationState.stop();
                this.activatedAnimationState.startIfStopped(this.tickCount);
            } else {
                this.activatedAnimationState.stop();
                this.idleDormantAnimationState.startIfStopped(this.tickCount);
            }
            return;
        }
        if (!(this.level() instanceof ServerLevel serverLevel) || isActivated() || !this.isAlive()) {
            return;
        }

        // Stepping inside the Bagua life-gate charges and activates it cleanly (solo-friendly).
        AABB aura = this.getBoundingBox().inflate(STEP_RADIUS, 1.5, STEP_RADIUS);
        List<ServerPlayer> standing = serverLevel.getEntitiesOfClass(
            ServerPlayer.class,
            aura,
            p -> p.isAlive() && !p.isSpectator()
        );
        if (!standing.isEmpty()) {
            this.stepTicksAccumulated++;
            float progress = Math.min(1.0F, (float) this.stepTicksAccumulated / DEFAULT_STEP_CHARGE_TICKS);
            setStepProgress(progress);
            if (this.stepTicksAccumulated >= DEFAULT_STEP_CHARGE_TICKS) {
                activateNode(serverLevel);
            }
        } else if (this.stepTicksAccumulated > 0) {
            this.stepTicksAccumulated = Math.max(0, this.stepTicksAccumulated - 1);
            setStepProgress((float) this.stepTicksAccumulated / DEFAULT_STEP_CHARGE_TICKS);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (isActivated()) {
            return false;
        }
        // Breaking the Bagua pillar with attacks also activates the life-gate immediately.
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && this.getHealth() <= 1.0F) {
            this.setHealth(1.0F);
            activateNode(level);
        }
        return hurt;
    }

    public void activateNode(ServerLevel level) {
        if (isActivated()) {
            return;
        }
        setActivated(true);
        setStepProgress(1.0F);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
            RpgSoundEvents.BOSS_PILLAR_SHATTER.get(), SoundSource.HOSTILE, 1.1F, 1.35F);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    public boolean isActivated() {
        return this.entityData.get(DATA_ACTIVATED);
    }

    public void setActivated(boolean activated) {
        this.entityData.set(DATA_ACTIVATED, activated);
    }

    public int getNodeIndex() {
        return this.entityData.get(DATA_NODE_INDEX);
    }

    public void setNodeIndex(int index) {
        this.entityData.set(DATA_NODE_INDEX, index);
    }

    public float getStepProgress() {
        return this.entityData.get(DATA_PROGRESS);
    }

    public void setStepProgress(float progress) {
        this.entityData.set(DATA_PROGRESS, progress);
    }

    public UUID getOwnerBossUuid() {
        return this.ownerBossUuid;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Activated", isActivated());
        output.putInt("NodeIndex", getNodeIndex());
        output.putFloat("StepProgress", getStepProgress());
        if (this.ownerBossUuid != null) {
            output.putString("OwnerBossUuid", this.ownerBossUuid.toString());
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setActivated(input.getBooleanOr("Activated", false));
        setNodeIndex(input.getIntOr("NodeIndex", 0));
        setStepProgress(input.getFloatOr("StepProgress", 0.0F));
        String uuidStr = input.getStringOr("OwnerBossUuid", "");
        if (!uuidStr.isBlank()) {
            try {
                this.ownerBossUuid = UUID.fromString(uuidStr);
            } catch (IllegalArgumentException ignored) {
                this.ownerBossUuid = null;
            }
        }
    }
}
