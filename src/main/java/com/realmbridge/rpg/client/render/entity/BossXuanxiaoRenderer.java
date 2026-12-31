package com.realmbridge.rpg.client.render.entity;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.render.layer.RpgEmissiveLayer;
import com.realmbridge.rpg.client.render.model.BossXuanxiaoModel;
import com.realmbridge.rpg.client.render.state.BossXuanxiaoRenderState;
import com.realmbridge.rpg.common.entity.BossXuanxiaoEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * Native MC 26.1.2 / NeoForge 26.1.2 Renderer for Boss 3 Xuanxiao (boss_xuanxiao).
 */
public class BossXuanxiaoRenderer
    extends LivingEntityRenderer<BossXuanxiaoEntity, BossXuanxiaoRenderState, BossXuanxiaoModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/boss/boss_xuanxiao.png"
    );
    private static final Identifier EMISSIVE_TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/boss/boss_xuanxiao_emissive.png"
    );

    public BossXuanxiaoRenderer(EntityRendererProvider.Context context) {
        super(context, new BossXuanxiaoModel(context.bakeLayer(BossXuanxiaoModel.LAYER_LOCATION)), 1.05F);
        this.addLayer(new RpgEmissiveLayer<>(
            this,
            EMISSIVE_TEXTURE,
            state -> state.emissiveArgbTint
        ));
    }

    @Override
    public BossXuanxiaoRenderState createRenderState() {
        return new BossXuanxiaoRenderState();
    }

    @Override
    public void extractRenderState(BossXuanxiaoEntity entity, BossXuanxiaoRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);

        state.phaseTwoActive = entity.isPhaseTwoActive();
        state.staggered = entity.isStaggered();
        state.idleState.copyFrom(entity.idleAnimationState);
        state.moveGlideState.copyFrom(entity.moveGlideAnimationState);
        state.swordPierceState.copyFrom(entity.swordPierceAnimationState);
        state.tripleBlinkSlashState.copyFrom(entity.tripleBlinkSlashAnimationState);
        state.bladeStormState.copyFrom(entity.bladeStormAnimationState);
        state.phase2BaguaAscendState.copyFrom(entity.phase2BaguaAscendAnimationState);
        state.phase3WanjianState.copyFrom(entity.phase3WanjianAnimationState);
        state.staggeredState.copyFrom(entity.staggeredAnimationState);
        state.deathState.copyFrom(entity.deathAnimationState);

        // World-Tick driven sword-qi pulse
        float tickAge = entity.tickCount + partialTick;
        float base = state.staggered ? 0.35F : (state.phaseTwoActive ? 0.92F : 0.78F);
        float amp = state.staggered ? 0.08F : (state.phaseTwoActive ? 0.08F : 0.16F);
        float speed = state.phaseTwoActive ? 0.18F : 0.10F;
        state.emissivePulse = Mth.clamp(base + amp * Mth.sin(tickAge * speed), 0.15F, 1.0F);
        int alpha = Mth.clamp(Math.round(state.emissivePulse * 255.0F), 0, 255);
        state.emissiveArgbTint = ARGB.color(alpha, 255, 255, 255);
    }


    @Override
    protected boolean shouldShowName(BossXuanxiaoEntity entity, double distanceToCameraSq) {
        return super.shouldShowName(entity, distanceToCameraSq)
            && (entity.shouldShowName() || (entity.hasCustomName() && entity == this.entityRenderDispatcher.crosshairPickEntity));
    }

    @Override
    public Identifier getTextureLocation(BossXuanxiaoRenderState state) {
        return TEXTURE;
    }
}
