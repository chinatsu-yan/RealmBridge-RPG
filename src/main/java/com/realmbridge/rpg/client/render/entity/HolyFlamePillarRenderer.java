package com.realmbridge.rpg.client.render.entity;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.render.layer.RpgEmissiveLayer;
import com.realmbridge.rpg.client.render.model.HolyFlamePillarModel;
import com.realmbridge.rpg.client.render.state.HolyFlamePillarRenderState;
import com.realmbridge.rpg.common.entity.HolyFlamePillarEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * Native MC 26.1.2 / NeoForge 26.1.2 Renderer for prop_holy_flame_pillar (v2.1).
 * Zero external skeletal libraries; uses deferred SubmitNodeCollector + RpgEmissiveLayer.
 */
public class HolyFlamePillarRenderer
    extends LivingEntityRenderer<HolyFlamePillarEntity, HolyFlamePillarRenderState, HolyFlamePillarModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/prop/prop_holy_flame_pillar.png"
    );
    private static final Identifier EMISSIVE_TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/prop/prop_holy_flame_pillar_emissive.png"
    );

    public HolyFlamePillarRenderer(EntityRendererProvider.Context context) {
        super(context, new HolyFlamePillarModel(context.bakeLayer(HolyFlamePillarModel.LAYER_LOCATION)), 0.75F);
        this.addLayer(new RpgEmissiveLayer<>(
            this,
            EMISSIVE_TEXTURE,
            state -> state.emissiveArgbTint
        ));
    }

    @Override
    public HolyFlamePillarRenderState createRenderState() {
        return new HolyFlamePillarRenderState();
    }

    @Override
    public void extractRenderState(HolyFlamePillarEntity entity, HolyFlamePillarRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);

        state.phaseTwoActive = entity.isEmpowered();
        state.staggered = entity.isShattered();
        state.idleActiveState.copyFrom(entity.idleActiveAnimationState);
        state.shatterState.copyFrom(entity.shatterAnimationState);

        // World-Tick driven pulse (pauses cleanly in singleplayer Esc pause)
        float tickAge = entity.tickCount + partialTick;
        float base = state.staggered ? 0.10F : (state.phaseTwoActive ? 0.90F : 0.72F);
        float amp = state.staggered ? 0.02F : 0.12F;
        float speed = state.phaseTwoActive ? 0.16F : 0.10F;
        state.emissivePulse = Mth.clamp(base + amp * Mth.sin(tickAge * speed), 0.05F, 1.0F);
        int alpha = Mth.clamp(Math.round(state.emissivePulse * 255.0F), 0, 255);
        state.emissiveArgbTint = ARGB.color(alpha, 255, 255, 255);
    }


    @Override
    protected boolean shouldShowName(HolyFlamePillarEntity entity, double distanceToCameraSq) {
        return super.shouldShowName(entity, distanceToCameraSq)
            && (entity.shouldShowName() || (entity.hasCustomName() && entity == this.entityRenderDispatcher.crosshairPickEntity));
    }

    @Override
    public Identifier getTextureLocation(HolyFlamePillarRenderState state) {
        return TEXTURE;
    }
}
