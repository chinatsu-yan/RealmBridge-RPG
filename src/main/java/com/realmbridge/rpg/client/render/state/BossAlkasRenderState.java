package com.realmbridge.rpg.client.render.state;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.AnimationState;

/**
 * Decoupled client RenderState for boss_alkas (MC 26.1.2).
 */
public class BossAlkasRenderState extends LivingEntityRenderState {
    public boolean phaseTwoActive;
    public boolean staggered;
    public float emissivePulse = 1.0F;
    public int emissiveArgbTint = 0xFFFFFFFF;
    public final AnimationState idleState = new AnimationState();
    public final AnimationState slashCleaveState = new AnimationState();
    public final AnimationState chargeRushState = new AnimationState();
    public final AnimationState shieldSlamState = new AnimationState();
    public final AnimationState phase2IgniteState = new AnimationState();
    public final AnimationState staggeredState = new AnimationState();
    public final AnimationState deathState = new AnimationState();
}
