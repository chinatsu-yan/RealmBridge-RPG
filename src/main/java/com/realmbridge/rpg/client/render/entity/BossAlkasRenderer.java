package com.realmbridge.rpg.client.render.entity;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.render.layer.RpgEmissiveLayer;
import com.realmbridge.rpg.client.render.model.BossAlkasModel;
import com.realmbridge.rpg.client.render.state.BossAlkasRenderState;
import com.realmbridge.rpg.common.entity.BossAlkasEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * Native MC 26.1.2 / NeoForge 26.1.2 Renderer for boss_alkas (v2.1).
 * Zero external skeletal libraries; uses deferred SubmitNodeCollector + RpgEmissiveLayer.
 */
public class BossAlkasRenderer extends LivingEntityRenderer<BossAlkasEntity, BossAlkasRenderState, BossAlkasModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/boss/boss_alkas.png"
    );
    private static final Identifier EMISSIVE_TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/boss/boss_alkas_emissive.png"
    );

    public BossAlkasRenderer(EntityRendererProvider.Context context) {
        super(context, new BossAlkasModel(context.bakeLayer(BossAlkasModel.LAYER_LOCATION)), 1.15F);
        this.addLayer(new RpgEmissiveLayer<>(
            this,
            EMISSIVE_TEXTURE,
            state -> state.emissiveArgbTint
        ));
    }

    @Override
    public BossAlkasRenderState createRenderState() {
        return new BossAlkasRenderState();
    }

    @Override
    public void extractRenderState(BossAlkasEntity entity, BossAlkasRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);

        state.phaseTwoActive = entity.isPhaseTwoActive();
        state.staggered = entity.isStaggered();
        state.idleState.copyFrom(entity.idleAnimationState);
        state.slashCleaveState.copyFrom(entity.slashCleaveAnimationState);
        state.chargeRushState.copyFrom(entity.chargeRushAnimationState);
        state.shieldSlamState.copyFrom(entity.shieldSlamAnimationState);
        state.phase2IgniteState.copyFrom(entity.phase2IgniteAnimationState);
        state.staggeredState.copyFrom(entity.staggeredAnimationState);
        state.deathState.copyFrom(entity.deathAnimationState);

        // World-Tick driven pulse (pauses cleanly in singleplayer Esc pause)
        float tickAge = entity.tickCount + partialTick;
        float base = state.staggered ? 0.35F : (state.phaseTwoActive ? 0.92F : 0.78F);
        float amp = state.staggered ? 0.08F : (state.phaseTwoActive ? 0.08F : 0.16F);
        float speed = state.phaseTwoActive ? 0.18F : 0.10F;
        state.emissivePulse = Mth.clamp(base + amp * Mth.sin(tickAge * speed), 0.15F, 1.0F);
        int alpha = Mth.clamp(Math.round(state.emissivePulse * 255.0F), 0, 255);
        state.emissiveArgbTint = ARGB.color(alpha, 255, 255, 255);
    }


    @Override
    protected boolean shouldShowName(BossAlkasEntity entity, double distanceToCameraSq) {
        return super.shouldShowName(entity, distanceToCameraSq)
            && (entity.shouldShowName() || (entity.hasCustomName() && entity == this.entityRenderDispatcher.crosshairPickEntity));
    }

    @Override
    public Identifier getTextureLocation(BossAlkasRenderState state) {
        return TEXTURE;
    }
}
