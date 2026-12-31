package com.realmbridge.rpg.client.render.model;

import com.realmbridge.rpg.client.render.animation.HolyFlamePillarAnimations;
import com.realmbridge.rpg.client.render.state.HolyFlamePillarRenderState;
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
 * Native MC 26.1.2 / NeoForge 26.1.2 EntityModel for prop_holy_flame_pillar (v2).
 * UV Space: 128x128 mapped to 256x256 PNG (32px/block).
 * Note: super.setupAnim(state) in MC 26.1.2 resets all ModelPart poses automatically.
 */
public class HolyFlamePillarModel extends EntityModel<HolyFlamePillarRenderState> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
        Identifier.fromNamespaceAndPath("realmbridge", "prop_holy_flame_pillar"), "main"
    );

    private final ModelPart root;


    private final KeyframeAnimation idleActiveAnimation;
    private final KeyframeAnimation shatterAnimation;

    public HolyFlamePillarModel(ModelPart root) {
        super(root);
        this.root = root.getChild("root");


        this.idleActiveAnimation = HolyFlamePillarAnimations.IDLE_ACTIVE.bake(root);
        this.shatterAnimation = HolyFlamePillarAnimations.SHATTER.bake(root);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshDefinition = new MeshDefinition();
        PartDefinition partDefinition = meshDefinition.getRoot();

        PartDefinition root = partDefinition.addOrReplaceChild(
            "root",
            CubeListBuilder.create()
            , PartPose.offset(0.0F, 24.0F, 0.0F)
        );

        PartDefinition base = root.addOrReplaceChild(
            "base",
            CubeListBuilder.create()
                .texOffs(38, 1).addBox(-7.0F, -3.0F, -7.0F, 14.0F, 3.0F, 14.0F)
                .texOffs(54, 34).addBox(-6.0F, -6.0F, -6.0F, 12.0F, 3.0F, 12.0F)
            , PartPose.offset(0.0F, 0.0F, 0.0F)
        );

        PartDefinition plinth_oct_part = base.addOrReplaceChild(
            "plinth_oct_part",
            CubeListBuilder.create()
                .texOffs(1, 51).addBox(-6.0F, -1.5F, -6.0F, 12.0F, 3.0F, 12.0F)
            , PartPose.offsetAndRotation(0.0F, -1.5F, 0.0F, 0.0F, -0.7854F, 0.0F)
        );

        PartDefinition buttress_0_part = base.addOrReplaceChild(
            "buttress_0_part",
            CubeListBuilder.create()
                .texOffs(12, 93).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 8.0F, 2.0F)
            , PartPose.offsetAndRotation(-4.3841F, -6.0F, 4.3841F, 0.0F, 0.7854F, 0.0F)
        );

        PartDefinition buttress_1_part = base.addOrReplaceChild(
            "buttress_1_part",
            CubeListBuilder.create()
                .texOffs(21, 93).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 8.0F, 2.0F)
            , PartPose.offsetAndRotation(4.3841F, -6.0F, 4.3841F, 0.0F, 2.3562F, 0.0F)
        );

        PartDefinition buttress_2_part = base.addOrReplaceChild(
            "buttress_2_part",
            CubeListBuilder.create()
                .texOffs(30, 93).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 8.0F, 2.0F)
            , PartPose.offsetAndRotation(4.3841F, -6.0F, -4.3841F, 0.0F, 3.927F, 0.0F)
        );

        PartDefinition buttress_3_part = base.addOrReplaceChild(
            "buttress_3_part",
            CubeListBuilder.create()
                .texOffs(39, 93).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 8.0F, 2.0F)
            , PartPose.offsetAndRotation(-4.3841F, -6.0F, -4.3841F, 0.0F, 5.4978F, 0.0F)
        );

        PartDefinition shaft = base.addOrReplaceChild(
            "shaft",
            CubeListBuilder.create()
                .texOffs(1, 1).addBox(-4.5F, -23.0F, -4.5F, 9.0F, 23.0F, 9.0F)
                .texOffs(1, 67).addBox(-5.5F, -12.5F, -5.5F, 11.0F, 2.0F, 11.0F)
                .texOffs(50, 51).addBox(-5.5F, -25.0F, -5.5F, 11.0F, 2.0F, 11.0F)
                .texOffs(1, 34).addBox(-6.5F, -28.0F, -6.5F, 13.0F, 3.0F, 13.0F)
                .texOffs(87, 67).addBox(-4.5F, -29.0F, -4.5F, 9.0F, 2.0F, 9.0F)
            , PartPose.offset(0.0F, -6.0F, 0.0F)
        );

        PartDefinition column_chamfer_top_part = shaft.addOrReplaceChild(
            "column_chamfer_top_part",
            CubeListBuilder.create()
                .texOffs(38, 81).addBox(-4.5F, -1.0F, -4.5F, 9.0F, 2.0F, 9.0F)
            , PartPose.offsetAndRotation(0.0F, -22.0F, 0.0F, 0.0F, -0.7854F, 0.0F)
        );

        PartDefinition column_chamfer_bot_part = shaft.addOrReplaceChild(
            "column_chamfer_bot_part",
            CubeListBuilder.create()
                .texOffs(1, 81).addBox(-4.5F, -1.0F, -4.5F, 9.0F, 2.0F, 9.0F)
            , PartPose.offsetAndRotation(0.0F, -1.0F, 0.0F, 0.0F, -0.7854F, 0.0F)
        );

        PartDefinition mid_collar_oct_part = shaft.addOrReplaceChild(
            "mid_collar_oct_part",
            CubeListBuilder.create()
                .texOffs(46, 67).addBox(-5.0F, -1.0F, -5.0F, 10.0F, 2.0F, 10.0F)
            , PartPose.offsetAndRotation(0.0F, -11.5F, 0.0F, 0.0F, -0.7854F, 0.0F)
        );

        PartDefinition prong_n = shaft.addOrReplaceChild(
            "prong_n",
            CubeListBuilder.create()
                .texOffs(48, 93).addBox(-1.5F, -7.0F, -1.5F, 3.0F, 7.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, -27.0F, -6.0F, 0.3142F, 0.0F, 0.0F)
        );

        PartDefinition prong_n_tip_part = prong_n.addOrReplaceChild(
            "prong_n_tip_part",
            CubeListBuilder.create()
                .texOffs(84, 93).addBox(-1.0F, -5.0F, -0.5F, 2.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -6.5F, -1.0F, -0.4538F, 0.0F, 0.0F)
        );

        PartDefinition prong_s = shaft.addOrReplaceChild(
            "prong_s",
            CubeListBuilder.create()
                .texOffs(59, 93).addBox(-1.5F, -7.0F, -0.5F, 3.0F, 7.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, -27.0F, 6.0F, -0.3142F, 0.0F, 0.0F)
        );

        PartDefinition prong_s_tip_part = prong_s.addOrReplaceChild(
            "prong_s_tip_part",
            CubeListBuilder.create()
                .texOffs(91, 93).addBox(-1.0F, -5.0F, -0.5F, 2.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -6.5F, 1.0F, 0.4538F, 0.0F, 0.0F)
        );

        PartDefinition prong_e = shaft.addOrReplaceChild(
            "prong_e",
            CubeListBuilder.create()
                .texOffs(113, 81).addBox(-1.5F, -7.0F, -1.5F, 2.0F, 7.0F, 3.0F)
            , PartPose.offsetAndRotation(-6.0F, -27.0F, 0.0F, 0.0F, 0.0F, -0.3142F)
        );

        PartDefinition prong_e_tip_part = prong_e.addOrReplaceChild(
            "prong_e_tip_part",
            CubeListBuilder.create()
                .texOffs(70, 93).addBox(-0.5F, -5.0F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-1.0F, -6.5F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition prong_w = shaft.addOrReplaceChild(
            "prong_w",
            CubeListBuilder.create()
                .texOffs(1, 93).addBox(-0.5F, -7.0F, -1.5F, 2.0F, 7.0F, 3.0F)
            , PartPose.offsetAndRotation(6.0F, -27.0F, 0.0F, 0.0F, 0.0F, 0.3142F)
        );

        PartDefinition prong_w_tip_part = prong_w.addOrReplaceChild(
            "prong_w_tip_part",
            CubeListBuilder.create()
                .texOffs(77, 93).addBox(-0.5F, -5.0F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(1.0F, -6.5F, 0.0F, 0.0F, 0.0F, -0.4538F)
        );

        PartDefinition crystal = shaft.addOrReplaceChild(
            "crystal",
            CubeListBuilder.create()
                .texOffs(75, 81).addBox(-2.0F, -3.5F, -2.0F, 4.0F, 7.0F, 4.0F)
            , PartPose.offset(0.0F, -34.0F, 0.0F)
        );

        PartDefinition crystal_oct_part = crystal.addOrReplaceChild(
            "crystal_oct_part",
            CubeListBuilder.create()
                .texOffs(92, 81).addBox(-2.5F, -2.5F, -2.5F, 5.0F, 5.0F, 5.0F)
            , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, -0.7854F, 0.0F)
        );

        return LayerDefinition.create(meshDefinition, 128, 128);
    }

    @Override
    public void setupAnim(HolyFlamePillarRenderState state) {
        super.setupAnim(state);
        this.idleActiveAnimation.apply(state.idleActiveState, state.ageInTicks);
        this.shatterAnimation.apply(state.shatterState, state.ageInTicks);


    }
}
