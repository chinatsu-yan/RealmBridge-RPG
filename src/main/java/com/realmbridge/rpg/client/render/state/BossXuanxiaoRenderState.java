package com.realmbridge.rpg.client.render.state;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.AnimationState;

/**
 * Decoupled client RenderState for boss_xuanxiao (MC 26.1.2).
 */
public class BossXuanxiaoRenderState extends LivingEntityRenderState {
    public boolean phaseTwoActive;
    public boolean staggered;
    public float emissivePulse = 1.0F;
    public int emissiveArgbTint = 0xFFFFFFFF;
    public final AnimationState idleState = new AnimationState();
    public final AnimationState moveGlideState = new AnimationState();
    public final AnimationState swordPierceState = new AnimationState();
    public final AnimationState tripleBlinkSlashState = new AnimationState();
    public final AnimationState bladeStormState = new AnimationState();
    public final AnimationState phase2BaguaAscendState = new AnimationState();
    public final AnimationState phase3WanjianState = new AnimationState();
    public final AnimationState staggeredState = new AnimationState();
    public final AnimationState deathState = new AnimationState();
}
