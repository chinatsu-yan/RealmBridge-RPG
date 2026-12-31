package com.realmbridge.rpg.client.render.model;

import com.realmbridge.rpg.client.render.animation.BaguaNodeAnimations;
import com.realmbridge.rpg.client.render.state.BaguaNodeRenderState;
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
 * Native MC 26.1.2 / NeoForge 26.1.2 EntityModel for prop_bagua_node (v2).
 * UV Space: 128x128 mapped to 256x256 PNG (32px/block).
 * Note: super.setupAnim(state) in MC 26.1.2 resets all ModelPart poses automatically.
 */
public class BaguaNodeModel extends EntityModel<BaguaNodeRenderState> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
        Identifier.fromNamespaceAndPath("realmbridge", "prop_bagua_node"), "main"
    );

    private final ModelPart root;


    private final KeyframeAnimation idleDormantAnimation;
    private final KeyframeAnimation activatedAnimation;

    public BaguaNodeModel(ModelPart root) {
        super(root);
        this.root = root.getChild("root");


        this.idleDormantAnimation = BaguaNodeAnimations.IDLE_DORMANT.bake(root);
        this.activatedAnimation = BaguaNodeAnimations.ACTIVATED.bake(root);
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
                .texOffs(1, 1).addBox(-11.0F, -2.0F, -11.0F, 22.0F, 2.0F, 22.0F)
                .texOffs(1, 51).addBox(-9.0F, -5.0F, -9.0F, 18.0F, 3.0F, 18.0F)
                .texOffs(41, 106).addBox(-2.0F, -5.8F, -2.0F, 4.0F, 1.0F, 4.0F)
            , PartPose.offset(0.0F, 0.0F, 0.0F)
        );

        PartDefinition plinth_low_b_part = base.addOrReplaceChild(
            "plinth_low_b_part",
            CubeListBuilder.create()
                .texOffs(1, 26).addBox(-11.0F, -1.0F, -11.0F, 22.0F, 2.0F, 22.0F, new CubeDeformation(-0.05F))
            , PartPose.offsetAndRotation(0.0F, -1.0F, 0.0F, 0.0F, -0.7854F, 0.0F)
        );

        PartDefinition bagua_disc_b_part = base.addOrReplaceChild(
            "bagua_disc_b_part",
            CubeListBuilder.create()
                .texOffs(1, 73).addBox(-9.0F, -1.5F, -9.0F, 18.0F, 3.0F, 18.0F, new CubeDeformation(-0.06F))
            , PartPose.offsetAndRotation(0.0F, -3.5F, 0.0F, 0.0F, -0.7854F, 0.0F)
        );

        PartDefinition socket_jade_ring_part = base.addOrReplaceChild(
            "socket_jade_ring_part",
            CubeListBuilder.create()
                .texOffs(69, 95).addBox(-3.0F, -0.5F, -3.0F, 6.0F, 1.0F, 6.0F)
            , PartPose.offsetAndRotation(0.0F, -5.0F, 0.0F, 0.0F, -0.7854F, 0.0F)
        );

        PartDefinition bronze_clasp_0_part = base.addOrReplaceChild(
            "bronze_clasp_0_part",
            CubeListBuilder.create()
                .texOffs(116, 95).addBox(-1.0F, -2.5F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-7.21F, -3.5F, 7.21F, 0.0F, 0.7854F, 0.0F)
        );

        PartDefinition clasp_jade_0_part = base.addOrReplaceChild(
            "clasp_jade_0_part",
            CubeListBuilder.create()
                .texOffs(58, 106).addBox(-0.5F, -1.0F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(-7.21F, -6.5F, 7.21F, 0.0F, 0.7854F, 0.0F)
        );

        PartDefinition bronze_clasp_1_part = base.addOrReplaceChild(
            "bronze_clasp_1_part",
            CubeListBuilder.create()
                .texOffs(1, 106).addBox(-1.0F, -2.5F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(7.21F, -3.5F, 7.21F, 0.0F, 2.3562F, 0.0F)
        );

        PartDefinition clasp_jade_1_part = base.addOrReplaceChild(
            "clasp_jade_1_part",
            CubeListBuilder.create()
                .texOffs(63, 106).addBox(-0.5F, -1.0F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(7.21F, -6.5F, 7.21F, 0.0F, 2.3562F, 0.0F)
        );

        PartDefinition bronze_clasp_2_part = base.addOrReplaceChild(
            "bronze_clasp_2_part",
            CubeListBuilder.create()
                .texOffs(10, 106).addBox(-1.0F, -2.5F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(7.21F, -3.5F, -7.21F, 0.0F, 3.927F, 0.0F)
        );

        PartDefinition clasp_jade_2_part = base.addOrReplaceChild(
            "clasp_jade_2_part",
            CubeListBuilder.create()
                .texOffs(68, 106).addBox(-0.5F, -1.0F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(7.21F, -6.5F, -7.21F, 0.0F, 3.927F, 0.0F)
        );

        PartDefinition bronze_clasp_3_part = base.addOrReplaceChild(
            "bronze_clasp_3_part",
            CubeListBuilder.create()
                .texOffs(19, 106).addBox(-1.0F, -2.5F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-7.21F, -3.5F, -7.21F, 0.0F, 5.4978F, 0.0F)
        );

        PartDefinition clasp_jade_3_part = base.addOrReplaceChild(
            "clasp_jade_3_part",
            CubeListBuilder.create()
                .texOffs(73, 106).addBox(-0.5F, -1.0F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(-7.21F, -6.5F, -7.21F, 0.0F, 5.4978F, 0.0F)
        );

        PartDefinition taiji_seal = base.addOrReplaceChild(
            "taiji_seal",
            CubeListBuilder.create()
                .texOffs(1, 95).addBox(-4.5F, -0.5F, -4.5F, 9.0F, 1.0F, 9.0F)
            , PartPose.offset(0.0F, -15.0F, 0.0F)
        );

        PartDefinition taiji_rim_oct_part = taiji_seal.addOrReplaceChild(
            "taiji_rim_oct_part",
            CubeListBuilder.create()
                .texOffs(74, 73).addBox(-5.0F, -0.5F, -5.0F, 10.0F, 1.0F, 10.0F, new CubeDeformation(-0.15F))
            , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.7854F, 0.0F)
        );

        PartDefinition seal_crystal_v_part = taiji_seal.addOrReplaceChild(
            "seal_crystal_v_part",
            CubeListBuilder.create()
                .texOffs(60, 95).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 8.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.7854F, 0.0F)
        );

        PartDefinition seal_crystal_mid_part = taiji_seal.addOrReplaceChild(
            "seal_crystal_mid_part",
            CubeListBuilder.create()
                .texOffs(28, 106).addBox(-1.5F, -1.5F, -1.5F, 3.0F, 3.0F, 3.0F)
            , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.7854F, -0.7854F, 0.0F)
        );

        PartDefinition orbit_ring = base.addOrReplaceChild(
            "orbit_ring",
            CubeListBuilder.create()
            , PartPose.offset(0.0F, -15.0F, 0.0F)
        );

        PartDefinition bracket_n = orbit_ring.addOrReplaceChild(
            "bracket_n",
            CubeListBuilder.create()
                .texOffs(94, 95).addBox(-2.0F, -3.0F, -1.0F, 4.0F, 6.0F, 1.0F)
                .texOffs(83, 106).addBox(-0.5F, -0.5F, -1.0F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.14F))
            , PartPose.offsetAndRotation(0.0F, 0.0F, -7.5F, 0.2443F, 0.0F, 0.0F)
        );

        PartDefinition bracket_s = orbit_ring.addOrReplaceChild(
            "bracket_s",
            CubeListBuilder.create()
                .texOffs(105, 95).addBox(-2.0F, -3.0F, 0.0F, 4.0F, 6.0F, 1.0F)
                .texOffs(88, 106).addBox(-0.5F, -0.5F, 0.0F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.14F))
            , PartPose.offsetAndRotation(0.0F, 0.0F, 7.5F, -0.2443F, 0.0F, 0.0F)
        );

        PartDefinition bracket_e = orbit_ring.addOrReplaceChild(
            "bracket_e",
            CubeListBuilder.create()
                .texOffs(38, 95).addBox(-1.0F, -3.0F, -2.0F, 1.0F, 6.0F, 4.0F)
                .texOffs(78, 106).addBox(-1.0F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.14F))
            , PartPose.offsetAndRotation(-7.5F, 0.0F, 0.0F, 0.0F, 0.0F, -0.2443F)
        );

        PartDefinition bracket_w = orbit_ring.addOrReplaceChild(
            "bracket_w",
            CubeListBuilder.create()
                .texOffs(49, 95).addBox(0.0F, -3.0F, -2.0F, 1.0F, 6.0F, 4.0F)
                .texOffs(93, 106).addBox(0.0F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.14F))
            , PartPose.offsetAndRotation(7.5F, 0.0F, 0.0F, 0.0F, 0.0F, 0.2443F)
        );

        return LayerDefinition.create(meshDefinition, 128, 128);
    }

    @Override
    public void setupAnim(BaguaNodeRenderState state) {
        super.setupAnim(state);
        this.idleDormantAnimation.apply(state.idleDormantState, state.ageInTicks);
        this.activatedAnimation.apply(state.activatedState, state.ageInTicks);


    }
}
