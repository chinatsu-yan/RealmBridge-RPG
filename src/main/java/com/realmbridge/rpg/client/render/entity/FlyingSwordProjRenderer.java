package com.realmbridge.rpg.client.render.entity;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.render.layer.RpgEmissiveLayer;
import com.realmbridge.rpg.client.render.model.FlyingSwordProjModel;
import com.realmbridge.rpg.client.render.state.FlyingSwordProjRenderState;
import com.realmbridge.rpg.common.entity.FlyingSwordProjEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * Native MC 26.1.2 / NeoForge 26.1.2 Renderer for Flying Sword barrage projectile (proj_flying_sword).
 */
public class FlyingSwordProjRenderer
    extends LivingEntityRenderer<FlyingSwordProjEntity, FlyingSwordProjRenderState, FlyingSwordProjModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/prop/proj_flying_sword.png"
    );
    private static final Identifier EMISSIVE_TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/prop/proj_flying_sword_emissive.png"
    );

    public FlyingSwordProjRenderer(EntityRendererProvider.Context context) {
        super(context, new FlyingSwordProjModel(context.bakeLayer(FlyingSwordProjModel.LAYER_LOCATION)), 0.40F);
        this.addLayer(new RpgEmissiveLayer<>(
            this,
            EMISSIVE_TEXTURE,
            state -> state.emissiveArgbTint
        ));
    }

    @Override
    public FlyingSwordProjRenderState createRenderState() {
        return new FlyingSwordProjRenderState();
    }

    @Override
    public void extractRenderState(FlyingSwordProjEntity entity, FlyingSwordProjRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);

        state.phaseTwoActive = entity.isEmpowered();
        state.staggered = false;
        state.flySpinState.copyFrom(entity.flySpinAnimationState);

        float tickAge = entity.tickCount + partialTick;
        state.emissivePulse = Mth.clamp(0.88F + 0.12F * Mth.sin(tickAge * 0.25F), 0.20F, 1.0F);
        int alpha = Mth.clamp(Math.round(state.emissivePulse * 255.0F), 0, 255);
        state.emissiveArgbTint = ARGB.color(alpha, 255, 255, 255);
    }

    @Override
    public Identifier getTextureLocation(FlyingSwordProjRenderState state) {
        return TEXTURE;
    }
}
