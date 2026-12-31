package com.realmbridge.rpg.client.render.state;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.AnimationState;

/**
 * Decoupled client RenderState for prop_bagua_node (MC 26.1.2).
 */
public class BaguaNodeRenderState extends LivingEntityRenderState {
    public boolean phaseTwoActive;
    public boolean staggered;
    public float emissivePulse = 1.0F;
    public int emissiveArgbTint = 0xFFFFFFFF;
    public final AnimationState idleDormantState = new AnimationState();
    public final AnimationState activatedState = new AnimationState();
}
