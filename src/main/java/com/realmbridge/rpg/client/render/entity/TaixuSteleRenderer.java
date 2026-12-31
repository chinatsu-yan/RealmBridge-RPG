package com.realmbridge.rpg.client.render.entity;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.render.layer.RpgEmissiveLayer;
import com.realmbridge.rpg.client.render.model.TaixuSteleModel;
import com.realmbridge.rpg.client.render.state.TaixuSteleRenderState;
import com.realmbridge.rpg.common.entity.TaixuSteleEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * Native MC 26.1.2 / NeoForge 26.1.2 Renderer for Taixu Sword Stele (prop_taixu_stele).
 */
public class TaixuSteleRenderer
    extends LivingEntityRenderer<TaixuSteleEntity, TaixuSteleRenderState, TaixuSteleModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/prop/prop_taixu_stele.png"
    );
    private static final Identifier EMISSIVE_TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/prop/prop_taixu_stele_emissive.png"
    );

    public TaixuSteleRenderer(EntityRendererProvider.Context context) {
        super(context, new TaixuSteleModel(context.bakeLayer(TaixuSteleModel.LAYER_LOCATION)), 0.80F);
        this.addLayer(new RpgEmissiveLayer<>(
            this,
            EMISSIVE_TEXTURE,
            state -> state.emissiveArgbTint
        ));
    }

    @Override
    public TaixuSteleRenderState createRenderState() {
        return new TaixuSteleRenderState();
    }

    @Override
    public void extractRenderState(TaixuSteleEntity entity, TaixuSteleRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);

        state.phaseTwoActive = entity.isPulsing();
        state.staggered = false;
        state.idleState.copyFrom(entity.idleAnimationState);
        state.pulseSlashState.copyFrom(entity.pulseSlashAnimationState);

        float tickAge = entity.tickCount + partialTick;
        float base = state.phaseTwoActive ? 0.94F : 0.72F;
        float amp = state.phaseTwoActive ? 0.06F : 0.14F;
        float speed = state.phaseTwoActive ? 0.22F : 0.10F;
        state.emissivePulse = Mth.clamp(base + amp * Mth.sin(tickAge * speed), 0.15F, 1.0F);
        int alpha = Mth.clamp(Math.round(state.emissivePulse * 255.0F), 0, 255);
        state.emissiveArgbTint = ARGB.color(alpha, 255, 255, 255);
    }


    @Override
    protected boolean shouldShowName(TaixuSteleEntity entity, double distanceToCameraSq) {
        return super.shouldShowName(entity, distanceToCameraSq)
            && (entity.shouldShowName() || (entity.hasCustomName() && entity == this.entityRenderDispatcher.crosshairPickEntity));
    }

    @Override
    public Identifier getTextureLocation(TaixuSteleRenderState state) {
        return TEXTURE;
    }
}
