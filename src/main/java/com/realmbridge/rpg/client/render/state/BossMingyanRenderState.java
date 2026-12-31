package com.realmbridge.rpg.client.render.state;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.AnimationState;

/**
 * Decoupled client RenderState for boss_mingyan (MC 26.1.2).
 */
public class BossMingyanRenderState extends LivingEntityRenderState {
    /** 0 = Pyro-Demon (+X), 1 = Yin-Specter (-X), 2 = 50% Rift Rampage (Dual Full Power). */
    public int phaseMode = 2;
    public boolean phaseTwoActive;
    public boolean staggered;
    public float emissivePulse = 1.0F;
    public int emissiveArgbTint = 0xFFFFFFFF;
    public final AnimationState idleState = new AnimationState();
    public final AnimationState flameSlamState = new AnimationState();
    public final AnimationState magmaSweepState = new AnimationState();
    public final AnimationState specterRingState = new AnimationState();
    public final AnimationState soulBarrageState = new AnimationState();
    public final AnimationState phaseShiftState = new AnimationState();
    public final AnimationState riftRampageState = new AnimationState();
    public final AnimationState staggeredState = new AnimationState();
    public final AnimationState deathState = new AnimationState();
}
