package com.realmbridge.rpg.client.render.entity;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.render.layer.RpgEmissiveLayer;
import com.realmbridge.rpg.client.render.model.BossMingyanModel;
import com.realmbridge.rpg.client.render.state.BossMingyanRenderState;
import com.realmbridge.rpg.common.entity.BossMingyanEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * Native MC 26.1.2 / NeoForge 26.1.2 Renderer for boss_mingyan.
 * Zero external skeletal libraries; uses deferred SubmitNodeCollector + RpgEmissiveLayer with dual-phase ARGB tinting.
 */
public class BossMingyanRenderer
    extends LivingEntityRenderer<BossMingyanEntity, BossMingyanRenderState, BossMingyanModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/boss/boss_mingyan.png"
    );
    private static final Identifier EMISSIVE_TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/boss/boss_mingyan_emissive.png"
    );

    public BossMingyanRenderer(EntityRendererProvider.Context context) {
        super(context, new BossMingyanModel(context.bakeLayer(BossMingyanModel.LAYER_LOCATION)), 1.45F);
        this.addLayer(new RpgEmissiveLayer<>(
            this,
            EMISSIVE_TEXTURE,
            state -> state.emissiveArgbTint
        ));
    }

    @Override
    public BossMingyanRenderState createRenderState() {
        return new BossMingyanRenderState();
    }

    @Override
    public void extractRenderState(BossMingyanEntity entity, BossMingyanRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);

        state.phaseMode = entity.getPhaseMode();
        state.phaseTwoActive = entity.isPhaseTwoActive();
        state.staggered = entity.isStaggered();
        state.idleState.copyFrom(entity.idleAnimationState);
        state.flameSlamState.copyFrom(entity.flameSlamAnimationState);
        state.magmaSweepState.copyFrom(entity.magmaSweepAnimationState);
        state.specterRingState.copyFrom(entity.specterRingAnimationState);
        state.soulBarrageState.copyFrom(entity.soulBarrageAnimationState);
        state.phaseShiftState.copyFrom(entity.phaseShiftAnimationState);
        state.riftRampageState.copyFrom(entity.riftRampageAnimationState);
        state.staggeredState.copyFrom(entity.staggeredAnimationState);
        state.deathState.copyFrom(entity.deathAnimationState);

        // World-Tick driven dual-phase pulse (pauses cleanly in singleplayer Esc pause)
        float tickAge = entity.tickCount + partialTick;
        float base = state.staggered ? 0.35F : (state.phaseTwoActive ? 0.92F : 0.78F);
        float amp = state.staggered ? 0.08F : (state.phaseTwoActive ? 0.08F : 0.16F);
        float speed = state.phaseTwoActive ? 0.18F : 0.10F;
        state.emissivePulse = Mth.clamp(base + amp * Mth.sin(tickAge * speed), 0.15F, 1.0F);
        int alpha = Mth.clamp(Math.round(state.emissivePulse * 255.0F), 0, 255);
        int r = state.phaseMode == BossMingyanEntity.PHASE_YIN_SPECTER ? 185 : 255;
        int g = state.phaseMode == BossMingyanEntity.PHASE_PYRO_DEMON ? 225 : 255;
        int b = state.phaseMode == BossMingyanEntity.PHASE_PYRO_DEMON ? 185 : 255;
        state.emissiveArgbTint = ARGB.color(alpha, r, g, b);
    }


    @Override
    protected boolean shouldShowName(BossMingyanEntity entity, double distanceToCameraSq) {
        return super.shouldShowName(entity, distanceToCameraSq)
            && (entity.shouldShowName() || (entity.hasCustomName() && entity == this.entityRenderDispatcher.crosshairPickEntity));
    }

    @Override
    public Identifier getTextureLocation(BossMingyanRenderState state) {
        return TEXTURE;
    }
}
