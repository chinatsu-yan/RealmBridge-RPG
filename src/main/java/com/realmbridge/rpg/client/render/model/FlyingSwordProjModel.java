package com.realmbridge.rpg.client.render.model;

import com.realmbridge.rpg.client.render.animation.FlyingSwordProjAnimations;
import com.realmbridge.rpg.client.render.state.FlyingSwordProjRenderState;
import net.minecraft.client.animation.KeyframeAnimation;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Native MC 26.1.2 / NeoForge 26.1.2 EntityModel for proj_flying_sword (v2).
 * UV Space: 64x64 mapped to 128x128 PNG (32px/block).
 * Note: super.setupAnim(state) in MC 26.1.2 resets all ModelPart poses automatically.
 */
public class FlyingSwordProjModel extends EntityModel<FlyingSwordProjRenderState> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
        Identifier.fromNamespaceAndPath("realmbridge", "proj_flying_sword"), "main"
    );

    private final ModelPart root;


    private final KeyframeAnimation flySpinAnimation;

    public FlyingSwordProjModel(ModelPart root) {
        super(root);
        this.root = root.getChild("root");


        this.flySpinAnimation = FlyingSwordProjAnimations.FLY_SPIN.bake(root);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshDefinition = new MeshDefinition();
        PartDefinition partDefinition = meshDefinition.getRoot();

        PartDefinition root = partDefinition.addOrReplaceChild(
            "root",
            CubeListBuilder.create()
            , PartPose.offset(0.0F, 24.0F, 0.0F)
        );

        PartDefinition sword_body = root.addOrReplaceChild(
            "sword_body",
            CubeListBuilder.create()
                .texOffs(10, 18).addBox(-1.0F, -1.0F, 7.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.2F))
                .texOffs(41, 1).addBox(-0.5F, -0.5F, 2.0F, 1.0F, 1.0F, 5.0F)
                .texOffs(25, 11).addBox(-2.0F, -1.0F, 0.0F, 4.0F, 2.0F, 2.0F, new CubeDeformation(-0.1F))
                .texOffs(1, 18).addBox(-1.0F, -1.0F, 0.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.12F))
                .texOffs(1, 1).addBox(-1.5F, -0.5F, -7.5F, 3.0F, 1.0F, 8.0F, new CubeDeformation(-0.04F))
                .texOffs(24, 1).addBox(-1.0F, -0.5F, -13.0F, 2.0F, 1.0F, 6.0F, new CubeDeformation(-0.1F))
                .texOffs(14, 11).addBox(-0.5F, -0.5F, -16.5F, 1.0F, 1.0F, 4.0F, new CubeDeformation(-0.18F))
                .texOffs(1, 11).addBox(-0.5F, -0.5F, 8.5F, 1.0F, 1.0F, 5.0F, new CubeDeformation(-0.22F))
            , PartPose.offset(0.0F, -8.0F, 0.0F)
        );

        PartDefinition guard_wing_r_part = sword_body.addOrReplaceChild(
            "guard_wing_r_part",
            CubeListBuilder.create()
                .texOffs(51, 11).addBox(-3.0F, -0.5F, -2.0F, 3.0F, 1.0F, 3.0F, new CubeDeformation(-0.18F))
            , PartPose.offsetAndRotation(-1.5F, 0.0F, 0.5F, 0.0F, -0.4887F, 0.0F)
        );

        PartDefinition guard_wing_l_part = sword_body.addOrReplaceChild(
            "guard_wing_l_part",
            CubeListBuilder.create()
                .texOffs(38, 11).addBox(0.0F, -0.5F, -2.0F, 3.0F, 1.0F, 3.0F, new CubeDeformation(-0.18F))
            , PartPose.offsetAndRotation(1.5F, 0.0F, 0.5F, 0.0F, 0.4887F, 0.0F)
        );

        return LayerDefinition.create(meshDefinition, 64, 64);
    }

    @Override
    public void setupAnim(FlyingSwordProjRenderState state) {
        super.setupAnim(state);
        this.flySpinAnimation.apply(state.flySpinState, state.ageInTicks);


    }
}
