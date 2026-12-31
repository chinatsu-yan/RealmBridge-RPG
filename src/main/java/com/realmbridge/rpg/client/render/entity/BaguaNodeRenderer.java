package com.realmbridge.rpg.client.render.entity;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.render.layer.RpgEmissiveLayer;
import com.realmbridge.rpg.client.render.model.BaguaNodeModel;
import com.realmbridge.rpg.client.render.state.BaguaNodeRenderState;
import com.realmbridge.rpg.common.entity.mob.BaguaNodeEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * Native MC 26.1.2 / NeoForge 26.1.2 bespoke Renderer for Boss 3's Bagua Life-Gate Node (prop_bagua_node).
 * Bound directly to M3's {@link BaguaNodeEntity}.
 */
public class BaguaNodeRenderer
    extends LivingEntityRenderer<BaguaNodeEntity, BaguaNodeRenderState, BaguaNodeModel> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/prop/prop_bagua_node.png"
    );
    private static final Identifier EMISSIVE_TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/entity/prop/prop_bagua_node_emissive.png"
    );

    public BaguaNodeRenderer(EntityRendererProvider.Context context) {
        super(context, new BaguaNodeModel(context.bakeLayer(BaguaNodeModel.LAYER_LOCATION)), 0.85F);
        this.addLayer(new RpgEmissiveLayer<>(
            this,
            EMISSIVE_TEXTURE,
            state -> state.emissiveArgbTint
        ));
    }

    @Override
    public BaguaNodeRenderState createRenderState() {
        return new BaguaNodeRenderState();
    }

    @Override
    public void extractRenderState(BaguaNodeEntity entity, BaguaNodeRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);

        state.phaseTwoActive = entity.isActivated();
        state.staggered = false;
        state.idleDormantState.copyFrom(entity.idleDormantAnimationState);
        state.activatedState.copyFrom(entity.activatedAnimationState);

        float tickAge = entity.tickCount + partialTick;
        float base = state.phaseTwoActive ? 0.96F : 0.65F;
        float amp = state.phaseTwoActive ? 0.04F : 0.16F;
        float speed = state.phaseTwoActive ? 0.20F : 0.10F;
        state.emissivePulse = Mth.clamp(base + amp * Mth.sin(tickAge * speed), 0.15F, 1.0F);
        int alpha = Mth.clamp(Math.round(state.emissivePulse * 255.0F), 0, 255);
        state.emissiveArgbTint = ARGB.color(alpha, 255, 255, 255);
    }


    @Override
    protected boolean shouldShowName(BaguaNodeEntity entity, double distanceToCameraSq) {
        return super.shouldShowName(entity, distanceToCameraSq)
            && (entity.shouldShowName() || (entity.hasCustomName() && entity == this.entityRenderDispatcher.crosshairPickEntity));
    }

    @Override
    public Identifier getTextureLocation(BaguaNodeRenderState state) {
        return TEXTURE;
    }
}
