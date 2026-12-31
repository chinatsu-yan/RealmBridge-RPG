package com.realmbridge.rpg.client.render.layer;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.ToIntFunction;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;

/**
 * Reusable MC 26.1.2 / NeoForge 26.1.2 deferred Emissive RenderLayer.
 * Uses RenderTypes.entityTranslucentEmissive(...) + SubmitNodeCollector#order(1) for
 * dynamic ARGB breathing pulse, Boss phase dimming/brightening, and full Iris/Sodium compatibility.
 */
public class RpgEmissiveLayer<S extends LivingEntityRenderState, M extends EntityModel<S>> extends RenderLayer<S, M> {
    private final RenderType emissiveRenderType;
    private final ToIntFunction<S> argbTintSupplier;

    public RpgEmissiveLayer(
        RenderLayerParent<S, M> parent,
        Identifier emissiveTexture,
        ToIntFunction<S> argbTintSupplier
    ) {
        super(parent);
        this.emissiveRenderType = RenderTypes.entityTranslucentEmissive(emissiveTexture);
        this.argbTintSupplier = argbTintSupplier;
    }

    public RpgEmissiveLayer(RenderLayerParent<S, M> parent, Identifier emissiveTexture) {
        this(parent, emissiveTexture, state -> 0xFFFFFFFF);
    }

    @Override
    public void submit(
        PoseStack poseStack,
        SubmitNodeCollector collector,
        int packedLight,
        S state,
        float yRot,
        float xRot
    ) {
        if (state.isInvisible) {
            return;
        }
        int argbTint = this.argbTintSupplier.applyAsInt(state);
        if ((argbTint >>> 24) == 0) {
            return;
        }
        collector.order(1).submitModel(
            this.getParentModel(),
            state,
            poseStack,
            this.emissiveRenderType,
            LightCoordsUtil.FULL_BRIGHT,
            OverlayTexture.NO_OVERLAY,
            argbTint,
            null,
            state.outlineColor,
            null
        );
    }
}
