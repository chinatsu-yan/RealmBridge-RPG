package com.realmbridge.rpg.client.render.state;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.AnimationState;

/**
 * Decoupled client RenderState for prop_taixu_stele (MC 26.1.2).
 */
public class TaixuSteleRenderState extends LivingEntityRenderState {
    public boolean phaseTwoActive;
    public boolean staggered;
    public float emissivePulse = 1.0F;
    public int emissiveArgbTint = 0xFFFFFFFF;
    public final AnimationState idleState = new AnimationState();
    public final AnimationState pulseSlashState = new AnimationState();
}
