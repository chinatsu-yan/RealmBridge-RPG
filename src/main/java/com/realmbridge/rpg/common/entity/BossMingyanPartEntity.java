package com.realmbridge.rpg.common.entity;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * NeoForge multi-part collision sub-entity for Boss 2 Mingyan (sockets: socket_head, socket_torso,
 * socket_claw_r, socket_claw_l). Supports weakpoint damage multipliers (1.2x on socket_head).
 */
public class BossMingyanPartEntity extends PartEntity<BossMingyanEntity> {
    private final String socketName;
    private final float damageMultiplier;
    private final EntityDimensions dimensions;

    public BossMingyanPartEntity(
        BossMingyanEntity parent,
        String socketName,
        float width,
        float height,
        float damageMultiplier
    ) {
        super(parent);
        this.socketName = socketName;
        this.damageMultiplier = damageMultiplier;
        this.dimensions = EntityDimensions.scalable(width, height);
        this.refreshDimensions();
    }

    public String getSocketName() {
        return this.socketName;
    }

    public float getDamageMultiplier() {
        return this.damageMultiplier;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        // Stateless sub-hitbox synced via parent position
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        // Not saved independently
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        // Not saved independently
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (this.isInvulnerableToBase(source)) {
            return false;
        }
        return this.getParent().hurtPart(level, this, source, amount);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || this.getParent() == entity;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return this.dimensions;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
