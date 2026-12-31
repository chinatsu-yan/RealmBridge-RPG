package com.realmbridge.rpg.client.render.model;

import com.realmbridge.rpg.client.render.animation.BossMingyanAnimations;
import com.realmbridge.rpg.client.render.state.BossMingyanRenderState;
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
 * Native MC 26.1.2 / NeoForge 26.1.2 EntityModel for boss_mingyan (v2).
 * UV Space: 256x256 mapped to 512x512 PNG (32px/block).
 * Note: super.setupAnim(state) in MC 26.1.2 resets all ModelPart poses automatically.
 */
public class BossMingyanModel extends EntityModel<BossMingyanRenderState> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
        Identifier.fromNamespaceAndPath("realmbridge", "boss_mingyan"), "main"
    );

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart yinYangCore;
    private final ModelPart specterRing;
    private final ModelPart socketHead;
    private final ModelPart socketTorso;
    private final ModelPart socketClawR;
    private final ModelPart socketClawL;

    private final KeyframeAnimation idleAnimation;
    private final KeyframeAnimation walkAnimation;
    private final KeyframeAnimation flameSlamAnimation;
    private final KeyframeAnimation magmaSweepAnimation;
    private final KeyframeAnimation specterRingAnimation;
    private final KeyframeAnimation soulBarrageAnimation;
    private final KeyframeAnimation phaseShiftAnimation;
    private final KeyframeAnimation riftRampageAnimation;
    private final KeyframeAnimation staggeredAnimation;
    private final KeyframeAnimation deathAnimation;

    public BossMingyanModel(ModelPart root) {
        super(root);
        this.root = root.getChild("root");
        this.head = root.getChild("root").getChild("pelvis").getChild("torso").getChild("neck").getChild("head");
        this.yinYangCore = root.getChild("root").getChild("pelvis").getChild("torso").getChild("yin_yang_core");
        this.specterRing = root.getChild("root").getChild("pelvis").getChild("torso").getChild("specter_ring");
        this.socketHead = root.getChild("root").getChild("pelvis").getChild("torso").getChild("neck").getChild("head").getChild("socket_head");
        this.socketTorso = root.getChild("root").getChild("pelvis").getChild("torso").getChild("socket_torso");
        this.socketClawR = root.getChild("root").getChild("pelvis").getChild("torso").getChild("right_arm").getChild("right_forearm").getChild("right_claw").getChild("socket_claw_r");
        this.socketClawL = root.getChild("root").getChild("pelvis").getChild("torso").getChild("left_arm").getChild("left_forearm").getChild("left_claw").getChild("socket_claw_l");

        this.idleAnimation = BossMingyanAnimations.IDLE.bake(root);
        this.walkAnimation = BossMingyanAnimations.WALK.bake(root);
        this.flameSlamAnimation = BossMingyanAnimations.FLAME_SLAM.bake(root);
        this.magmaSweepAnimation = BossMingyanAnimations.MAGMA_SWEEP.bake(root);
        this.specterRingAnimation = BossMingyanAnimations.SPECTER_RING.bake(root);
        this.soulBarrageAnimation = BossMingyanAnimations.SOUL_BARRAGE.bake(root);
        this.phaseShiftAnimation = BossMingyanAnimations.PHASE_SHIFT.bake(root);
        this.riftRampageAnimation = BossMingyanAnimations.RIFT_RAMPAGE.bake(root);
        this.staggeredAnimation = BossMingyanAnimations.STAGGERED.bake(root);
        this.deathAnimation = BossMingyanAnimations.DEATH.bake(root);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshDefinition = new MeshDefinition();
        PartDefinition partDefinition = meshDefinition.getRoot();

        PartDefinition root = partDefinition.addOrReplaceChild(
            "root",
            CubeListBuilder.create()
            , PartPose.offset(0.0F, 24.0F, 0.0F)
        );

        PartDefinition pelvis = root.addOrReplaceChild(
            "pelvis",
            CubeListBuilder.create()
                .texOffs(170, 62).addBox(-6.0F, -3.0F, -4.0F, 6.0F, 6.0F, 8.0F)
                .texOffs(141, 62).addBox(0.0F, -3.0F, -4.0F, 6.0F, 6.0F, 8.0F)
                .texOffs(28, 146).addBox(-1.0F, -1.0F, -6.5F, 2.0F, 4.0F, 2.0F)
            , PartPose.offset(0.0F, -25.2F, 4.0F)
        );

        PartDefinition hip_plate_r_part = pelvis.addOrReplaceChild(
            "hip_plate_r_part",
            CubeListBuilder.create()
                .texOffs(113, 45).addBox(-2.0F, -1.0F, -4.5F, 3.0F, 7.0F, 9.0F)
            , PartPose.offsetAndRotation(-6.0F, -2.0F, -0.5F, 0.0F, 0.1396F, -0.2094F)
        );

        PartDefinition hip_fauld_r_part = pelvis.addOrReplaceChild(
            "hip_fauld_r_part",
            CubeListBuilder.create()
                .texOffs(42, 137).addBox(-3.0F, 0.0F, -1.0F, 6.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-3.5F, 0.0F, -5.0F, -0.2094F, 0.1745F, 0.0F)
        );

        PartDefinition hip_bone_l_part = pelvis.addOrReplaceChild(
            "hip_bone_l_part",
            CubeListBuilder.create()
                .texOffs(88, 45).addBox(-1.0F, -2.0F, -4.5F, 3.0F, 7.0F, 9.0F)
            , PartPose.offsetAndRotation(6.0F, -2.0F, -0.5F, 0.0F, -0.1745F, 0.2443F)
        );

        PartDefinition hip_clasp_l_part = pelvis.addOrReplaceChild(
            "hip_clasp_l_part",
            CubeListBuilder.create()
                .texOffs(141, 146).addBox(-2.5F, -1.5F, -1.0F, 5.0F, 3.0F, 2.0F)
            , PartPose.offsetAndRotation(3.0F, 1.0F, -5.0F, -0.1396F, -0.1745F, 0.0F)
        );

        PartDefinition loin_ribbon_1 = pelvis.addOrReplaceChild(
            "loin_ribbon_1",
            CubeListBuilder.create()
                .texOffs(182, 105).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 9.0F, 1.0F)
            , PartPose.offsetAndRotation(3.0F, 2.5F, -6.2F, -0.2094F, -0.1396F, 0.0698F)
        );

        PartDefinition loin_ribbon_2 = loin_ribbon_1.addOrReplaceChild(
            "loin_ribbon_2",
            CubeListBuilder.create()
                .texOffs(193, 105).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 9.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, -0.1396F, 0.0F, 0.0349F)
        );

        PartDefinition right_leg = pelvis.addOrReplaceChild(
            "right_leg",
            CubeListBuilder.create()
                .texOffs(164, 1).addBox(-3.5F, -0.5F, -3.5F, 6.0F, 13.0F, 7.0F)
            , PartPose.offsetAndRotation(-8.0F, 1.5F, 0.0F, -0.4538F, 0.1047F, 0.1047F)
        );

        PartDefinition r_thigh_armor_part = right_leg.addOrReplaceChild(
            "r_thigh_armor_part",
            CubeListBuilder.create()
                .texOffs(49, 25).addBox(-3.0F, -1.0F, -3.5F, 6.0F, 11.0F, 7.0F)
            , PartPose.offsetAndRotation(-1.5F, 0.5F, -1.0F, 0.0F, 0.1047F, -0.1047F)
        );

        PartDefinition r_thigh_spike_part = right_leg.addOrReplaceChild(
            "r_thigh_spike_part",
            CubeListBuilder.create()
                .texOffs(28, 137).addBox(-1.5F, -5.0F, -1.0F, 2.0F, 6.0F, 2.0F)
            , PartPose.offsetAndRotation(-4.0F, 3.5F, -1.0F, 0.0F, 0.0F, -0.4887F)
        );

        PartDefinition right_shin = right_leg.addOrReplaceChild(
            "right_shin",
            CubeListBuilder.create()
                .texOffs(190, 25).addBox(-2.5F, -0.5F, -2.5F, 5.0F, 12.0F, 5.0F)
            , PartPose.offsetAndRotation(-0.5F, 12.5F, 0.0F, 0.8727F, 0.0F, -0.0698F)
        );

        PartDefinition r_knee_plate_part = right_shin.addOrReplaceChild(
            "r_knee_plate_part",
            CubeListBuilder.create()
                .texOffs(93, 117).addBox(-2.5F, -3.0F, -2.0F, 5.0F, 5.0F, 4.0F)
            , PartPose.offsetAndRotation(0.0F, -0.5F, -2.0F, -0.384F, 0.0F, 0.0F)
        );

        PartDefinition r_knee_spike_part = right_shin.addOrReplaceChild(
            "r_knee_spike_part",
            CubeListBuilder.create()
                .texOffs(59, 137).addBox(-1.0F, -3.5F, -2.0F, 2.0F, 4.0F, 3.0F)
            , PartPose.offsetAndRotation(0.0F, -1.5F, -4.0F, -0.6283F, 0.0F, 0.0F)
        );

        PartDefinition r_calf_spur_part = right_shin.addOrReplaceChild(
            "r_calf_spur_part",
            CubeListBuilder.create()
                .texOffs(10, 137).addBox(-1.0F, -4.0F, -0.5F, 2.0F, 6.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, 6.0F, 2.5F, 0.4189F, 0.0F, 0.0F)
        );

        PartDefinition right_foot = right_shin.addOrReplaceChild(
            "right_foot",
            CubeListBuilder.create()
                .texOffs(226, 78).addBox(-3.0F, -1.5F, -5.5F, 6.0F, 4.0F, 8.0F)
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, -0.4189F, 0.0F, -0.0349F)
        );

        PartDefinition r_toe_0_part = right_foot.addOrReplaceChild(
            "r_toe_0_part",
            CubeListBuilder.create()
                .texOffs(159, 127).addBox(-1.0F, -1.5F, -5.0F, 2.0F, 3.0F, 5.0F)
            , PartPose.offsetAndRotation(2.5F, 1.0F, -5.5F, -0.0698F, -0.2443F, 0.0F)
        );

        PartDefinition r_toe_1_part = right_foot.addOrReplaceChild(
            "r_toe_1_part",
            CubeListBuilder.create()
                .texOffs(174, 127).addBox(-1.0F, -1.5F, -5.0F, 2.0F, 3.0F, 5.0F)
            , PartPose.offsetAndRotation(0.0F, 1.0F, -5.5F, -0.0698F, 0.0F, 0.0F)
        );

        PartDefinition r_toe_2_part = right_foot.addOrReplaceChild(
            "r_toe_2_part",
            CubeListBuilder.create()
                .texOffs(189, 127).addBox(-1.0F, -1.5F, -5.0F, 2.0F, 3.0F, 5.0F)
            , PartPose.offsetAndRotation(-2.5F, 1.0F, -5.5F, -0.0698F, 0.2443F, 0.0F)
        );

        PartDefinition r_heel_claw_part = right_foot.addOrReplaceChild(
            "r_heel_claw_part",
            CubeListBuilder.create()
                .texOffs(178, 146).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 3.0F)
            , PartPose.offsetAndRotation(0.0F, 0.5F, 2.5F, 0.2443F, 0.0F, 0.0F)
        );

        PartDefinition left_leg = pelvis.addOrReplaceChild(
            "left_leg",
            CubeListBuilder.create()
                .texOffs(137, 1).addBox(-2.5F, -0.5F, -3.5F, 6.0F, 13.0F, 7.0F)
            , PartPose.offsetAndRotation(8.0F, 1.5F, 0.0F, -0.4538F, -0.1047F, -0.1047F)
        );

        PartDefinition l_thigh_bone_part = left_leg.addOrReplaceChild(
            "l_thigh_bone_part",
            CubeListBuilder.create()
                .texOffs(138, 45).addBox(-1.0F, -1.0F, -2.5F, 4.0F, 11.0F, 5.0F)
            , PartPose.offsetAndRotation(1.5F, 0.5F, -1.0F, 0.0F, -0.1396F, 0.1047F)
        );

        PartDefinition l_thigh_spine_part = left_leg.addOrReplaceChild(
            "l_thigh_spine_part",
            CubeListBuilder.create()
                .texOffs(30, 127).addBox(-0.5F, -5.0F, -1.0F, 2.0F, 7.0F, 2.0F)
            , PartPose.offsetAndRotation(4.0F, 3.5F, -0.5F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition left_shin = left_leg.addOrReplaceChild(
            "left_shin",
            CubeListBuilder.create()
                .texOffs(157, 45).addBox(-2.0F, -0.5F, -2.0F, 4.0F, 12.0F, 4.0F)
                .texOffs(66, 92).addBox(-1.5F, 0.0F, -3.5F, 3.0F, 10.0F, 2.0F)
                .texOffs(84, 127).addBox(-3.0F, 8.5F, -3.0F, 6.0F, 2.0F, 6.0F)
            , PartPose.offsetAndRotation(0.5F, 12.5F, 0.0F, 0.8727F, 0.0F, 0.0698F)
        );

        PartDefinition l_knee_bone_part = left_shin.addOrReplaceChild(
            "l_knee_bone_part",
            CubeListBuilder.create()
                .texOffs(74, 117).addBox(-2.5F, -3.0F, -2.0F, 5.0F, 5.0F, 4.0F)
            , PartPose.offsetAndRotation(0.0F, -0.5F, -2.0F, -0.3491F, 0.0F, 0.0F)
        );

        PartDefinition l_knee_horn_part = left_shin.addOrReplaceChild(
            "l_knee_horn_part",
            CubeListBuilder.create()
                .texOffs(217, 127).addBox(-1.0F, -4.5F, -2.5F, 2.0F, 5.0F, 3.0F)
            , PartPose.offsetAndRotation(0.0F, -1.5F, -4.0F, -0.5934F, 0.0F, 0.0F)
        );

        PartDefinition left_foot = left_shin.addOrReplaceChild(
            "left_foot",
            CubeListBuilder.create()
                .texOffs(1, 92).addBox(-2.5F, -1.5F, -5.5F, 5.0F, 4.0F, 8.0F)
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, -0.4189F, 0.0F, 0.0349F)
        );

        PartDefinition l_toe_0_part = left_foot.addOrReplaceChild(
            "l_toe_0_part",
            CubeListBuilder.create()
                .texOffs(131, 117).addBox(-1.0F, -1.5F, -6.0F, 2.0F, 3.0F, 6.0F)
            , PartPose.offsetAndRotation(2.5F, 1.0F, -5.5F, -0.0698F, -0.2443F, 0.0F)
        );

        PartDefinition l_toe_1_part = left_foot.addOrReplaceChild(
            "l_toe_1_part",
            CubeListBuilder.create()
                .texOffs(148, 117).addBox(-1.0F, -1.5F, -6.0F, 2.0F, 3.0F, 6.0F)
            , PartPose.offsetAndRotation(0.0F, 1.0F, -5.5F, -0.0698F, 0.0F, 0.0F)
        );

        PartDefinition l_toe_2_part = left_foot.addOrReplaceChild(
            "l_toe_2_part",
            CubeListBuilder.create()
                .texOffs(165, 117).addBox(-1.0F, -1.5F, -6.0F, 2.0F, 3.0F, 6.0F)
            , PartPose.offsetAndRotation(-2.5F, 1.0F, -5.5F, -0.0698F, 0.2443F, 0.0F)
        );

        PartDefinition l_heel_bone_part = left_foot.addOrReplaceChild(
            "l_heel_bone_part",
            CubeListBuilder.create()
                .texOffs(167, 146).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 3.0F)
            , PartPose.offsetAndRotation(0.0F, 0.5F, 2.5F, 0.2443F, 0.0F, 0.0F)
        );

        PartDefinition tail_1 = pelvis.addOrReplaceChild(
            "tail_1",
            CubeListBuilder.create()
                .texOffs(107, 25).addBox(-5.0F, -3.0F, 0.0F, 5.0F, 7.0F, 10.0F)
                .texOffs(76, 25).addBox(0.0F, -3.0F, 0.0F, 5.0F, 7.0F, 10.0F)
            , PartPose.offsetAndRotation(0.0F, 0.7F, 4.0F, -0.4189F, 0.0F, 0.0F)
        );

        PartDefinition tail_1_bone_l_part = tail_1.addOrReplaceChild(
            "tail_1_bone_l_part",
            CubeListBuilder.create()
                .texOffs(199, 62).addBox(-1.0F, -3.0F, -4.0F, 2.0F, 6.0F, 8.0F)
            , PartPose.offsetAndRotation(4.5F, -1.0F, 5.0F, 0.0F, 0.0F, 0.2094F)
        );

        PartDefinition tail_1_spine_r_part = tail_1.addOrReplaceChild(
            "tail_1_spine_r_part",
            CubeListBuilder.create()
                .texOffs(236, 117).addBox(-1.0F, -5.0F, -2.0F, 2.0F, 5.0F, 4.0F)
            , PartPose.offsetAndRotation(-2.0F, -2.5F, 4.0F, 0.384F, 0.0F, -0.2443F)
        );

        PartDefinition tail_1_spine_l_part = tail_1.addOrReplaceChild(
            "tail_1_spine_l_part",
            CubeListBuilder.create()
                .texOffs(169, 105).addBox(-1.0F, -6.0F, -2.0F, 2.0F, 6.0F, 4.0F)
            , PartPose.offsetAndRotation(2.0F, -2.5F, 5.0F, 0.4538F, 0.0F, 0.2443F)
        );

        PartDefinition tail_2 = tail_1.addOrReplaceChild(
            "tail_2",
            CubeListBuilder.create()
                .texOffs(59, 45).addBox(-4.0F, -3.0F, 0.0F, 4.0F, 6.0F, 10.0F)
                .texOffs(30, 45).addBox(0.0F, -3.0F, 0.0F, 4.0F, 6.0F, 10.0F)
                .texOffs(109, 78).addBox(2.5F, -3.5F, 1.0F, 2.0F, 5.0F, 8.0F)
            , PartPose.offsetAndRotation(0.0F, 0.5F, 9.5F, -0.1745F, -0.0698F, 0.0F)
        );

        PartDefinition tail_2_spine_r_part = tail_2.addOrReplaceChild(
            "tail_2_spine_r_part",
            CubeListBuilder.create()
                .texOffs(228, 127).addBox(-1.0F, -5.0F, -1.5F, 2.0F, 5.0F, 3.0F)
            , PartPose.offsetAndRotation(-1.5F, -2.5F, 4.0F, 0.4189F, 0.0F, -0.2793F)
        );

        PartDefinition tail_2_spine_l_part = tail_2.addOrReplaceChild(
            "tail_2_spine_l_part",
            CubeListBuilder.create()
                .texOffs(1, 127).addBox(-1.0F, -6.0F, -1.5F, 2.0F, 6.0F, 3.0F)
            , PartPose.offsetAndRotation(1.5F, -2.5F, 5.0F, 0.4887F, 0.0F, 0.2793F)
        );

        PartDefinition tail_3 = tail_2.addOrReplaceChild(
            "tail_3",
            CubeListBuilder.create()
                .texOffs(224, 45).addBox(-2.5F, -2.5F, 0.0F, 5.0F, 5.0F, 10.0F)
                .texOffs(59, 78).addBox(-3.5F, -2.5F, 0.5F, 3.0F, 4.0F, 9.0F)
            , PartPose.offsetAndRotation(0.0F, 0.0F, 9.5F, 0.384F, -0.1047F, 0.0F)
        );

        PartDefinition tail_3_fin_r_part = tail_3.addOrReplaceChild(
            "tail_3_fin_r_part",
            CubeListBuilder.create()
                .texOffs(51, 92).addBox(-0.5F, -6.0F, -3.0F, 1.0F, 6.0F, 6.0F)
            , PartPose.offsetAndRotation(-1.0F, -2.0F, 5.0F, 0.2793F, 0.0F, -0.3142F)
        );

        PartDefinition tail_3_fin_l_part = tail_3.addOrReplaceChild(
            "tail_3_fin_l_part",
            CubeListBuilder.create()
                .texOffs(130, 78).addBox(-0.5F, -7.0F, -3.0F, 1.0F, 7.0F, 6.0F)
            , PartPose.offsetAndRotation(1.0F, -2.0F, 5.0F, 0.3142F, 0.0F, 0.3142F)
        );

        PartDefinition tail_4 = tail_3.addOrReplaceChild(
            "tail_4",
            CubeListBuilder.create()
                .texOffs(32, 78).addBox(-2.0F, -2.0F, 0.0F, 4.0F, 4.0F, 9.0F)
                .texOffs(234, 92).addBox(0.5F, -1.5F, 0.5F, 2.0F, 3.0F, 8.0F)
            , PartPose.offsetAndRotation(0.0F, 0.0F, 9.5F, 0.4189F, 0.1047F, 0.0F)
        );

        PartDefinition tail_4_fin_r_part = tail_4.addOrReplaceChild(
            "tail_4_fin_r_part",
            CubeListBuilder.create()
                .texOffs(145, 78).addBox(-0.5F, -7.0F, -3.0F, 1.0F, 7.0F, 6.0F)
            , PartPose.offsetAndRotation(-1.0F, -1.5F, 4.5F, 0.2443F, 0.0F, -0.3491F)
        );

        PartDefinition tail_4_fin_l_part = tail_4.addOrReplaceChild(
            "tail_4_fin_l_part",
            CubeListBuilder.create()
                .texOffs(220, 62).addBox(-0.5F, -8.0F, -3.0F, 1.0F, 8.0F, 6.0F)
            , PartPose.offsetAndRotation(1.0F, -1.5F, 4.5F, 0.2793F, 0.0F, 0.3491F)
        );

        PartDefinition tail_5 = tail_4.addOrReplaceChild(
            "tail_5",
            CubeListBuilder.create()
                .texOffs(112, 117).addBox(-1.5F, -1.5F, 0.0F, 3.0F, 3.0F, 6.0F)
            , PartPose.offsetAndRotation(0.0F, 0.0F, 8.5F, 0.3142F, 0.1396F, 0.0F)
        );

        PartDefinition tail_tip_pyro_part = tail_5.addOrReplaceChild(
            "tail_tip_pyro_part",
            CubeListBuilder.create()
                .texOffs(28, 92).addBox(-1.5F, -1.5F, -0.5F, 2.0F, 3.0F, 9.0F)
            , PartPose.offsetAndRotation(-1.5F, -0.5F, 4.5F, -0.1396F, 0.3491F, 0.0F)
        );

        PartDefinition tail_tip_yin_part = tail_5.addOrReplaceChild(
            "tail_tip_yin_part",
            CubeListBuilder.create()
                .texOffs(84, 78).addBox(-0.5F, -1.5F, -0.5F, 2.0F, 3.0F, 10.0F)
            , PartPose.offsetAndRotation(1.5F, -0.5F, 4.5F, -0.1396F, -0.384F, 0.0F)
        );

        PartDefinition tail_fin_center_part = tail_5.addOrReplaceChild(
            "tail_fin_center_part",
            CubeListBuilder.create()
                .texOffs(109, 62).addBox(-0.5F, -7.0F, -4.0F, 1.0F, 7.0F, 8.0F)
            , PartPose.offsetAndRotation(0.0F, -1.0F, 5.0F, 0.384F, 0.0F, 0.0F)
        );

        PartDefinition torso = pelvis.addOrReplaceChild(
            "torso",
            CubeListBuilder.create()
                .texOffs(28, 62).addBox(-6.0F, -8.0F, -3.5F, 6.0F, 8.0F, 7.0F)
                .texOffs(1, 62).addBox(0.0F, -8.0F, -3.5F, 6.0F, 8.0F, 7.0F)
                .texOffs(38, 1).addBox(-10.0F, -23.0F, -3.0F, 10.0F, 15.0F, 8.0F)
                .texOffs(1, 1).addBox(0.0F, -23.0F, -3.0F, 10.0F, 15.0F, 8.0F)
            , PartPose.offsetAndRotation(0.0F, -2.8F, 0.0F, 0.3142F, 0.0F, 0.0F)
        );

        PartDefinition socket_torso = torso.addOrReplaceChild(
            "socket_torso",
            CubeListBuilder.create()
            , PartPose.offset(0.0F, -13.0F, -3.0F)
        );

        PartDefinition ab_plate_r_0_part = torso.addOrReplaceChild(
            "ab_plate_r_0_part",
            CubeListBuilder.create()
                .texOffs(99, 153).addBox(-5.0F, -1.0F, -1.0F, 5.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(-1.0F, -2.5F, -4.2F, 0.1047F, 0.3142F, -0.1396F)
        );

        PartDefinition ab_rib_l_0_part = torso.addOrReplaceChild(
            "ab_rib_l_0_part",
            CubeListBuilder.create()
                .texOffs(129, 153).addBox(0.0F, -1.0F, -1.0F, 5.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(1.0F, -2.5F, -4.2F, 0.1047F, -0.3142F, 0.1396F)
        );

        PartDefinition ab_plate_r_1_part = torso.addOrReplaceChild(
            "ab_plate_r_1_part",
            CubeListBuilder.create()
                .texOffs(114, 153).addBox(-5.0F, -1.0F, -1.0F, 5.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(-1.0F, -5.5F, -4.2F, 0.1047F, 0.3142F, -0.1396F)
        );

        PartDefinition ab_rib_l_1_part = torso.addOrReplaceChild(
            "ab_rib_l_1_part",
            CubeListBuilder.create()
                .texOffs(144, 153).addBox(0.0F, -1.0F, -1.0F, 5.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(1.0F, -5.5F, -4.2F, 0.1047F, -0.3142F, 0.1396F)
        );

        PartDefinition chest_carapace_r1_part = torso.addOrReplaceChild(
            "chest_carapace_r1_part",
            CubeListBuilder.create()
                .texOffs(138, 25).addBox(-8.0F, -6.0F, -2.5F, 8.0F, 12.0F, 5.0F)
            , PartPose.offsetAndRotation(-3.5F, -16.0F, -5.5F, 0.1396F, 0.384F, -0.1047F)
        );

        PartDefinition chest_carapace_r2_part = torso.addOrReplaceChild(
            "chest_carapace_r2_part",
            CubeListBuilder.create()
                .texOffs(34, 105).addBox(-7.5F, -2.0F, -3.0F, 8.0F, 4.0F, 6.0F)
            , PartPose.offsetAndRotation(-4.5F, -22.0F, -4.5F, -0.1745F, 0.2793F, -0.2094F)
        );

        PartDefinition core_claw_r_up_part = torso.addOrReplaceChild(
            "core_claw_r_up_part",
            CubeListBuilder.create()
                .texOffs(172, 153).addBox(-1.5F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(-4.5F, -17.5F, -8.2F, 0.0F, 0.4887F, 0.2793F)
        );

        PartDefinition core_claw_r_dn_part = torso.addOrReplaceChild(
            "core_claw_r_dn_part",
            CubeListBuilder.create()
                .texOffs(159, 153).addBox(-1.5F, -1.0F, -1.0F, 4.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(-4.5F, -11.5F, -8.2F, 0.0F, 0.4887F, -0.2793F)
        );

        PartDefinition chest_flank_l_part = torso.addOrReplaceChild(
            "chest_flank_l_part",
            CubeListBuilder.create()
                .texOffs(165, 25).addBox(0.0F, -6.0F, -2.5F, 7.0F, 12.0F, 5.0F)
            , PartPose.offsetAndRotation(4.0F, -16.0F, -4.0F, 0.1047F, -0.3491F, 0.1047F)
        );

        PartDefinition chest_rib_l_0_part = torso.addOrReplaceChild(
            "chest_rib_l_0_part",
            CubeListBuilder.create()
                .texOffs(63, 153).addBox(0.0F, -1.0F, -1.0F, 7.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(3.5F, -20.5F, -7.8F, 0.0F, -0.4189F, 0.2793F)
        );

        PartDefinition chest_rib_l_1_part = torso.addOrReplaceChild(
            "chest_rib_l_1_part",
            CubeListBuilder.create()
                .texOffs(21, 153).addBox(0.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(3.5F, -17.0F, -7.8F, 0.0F, -0.4189F, 0.1745F)
        );

        PartDefinition chest_rib_l_2_part = torso.addOrReplaceChild(
            "chest_rib_l_2_part",
            CubeListBuilder.create()
                .texOffs(42, 153).addBox(0.0F, -1.0F, -1.0F, 8.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(3.5F, -13.5F, -7.8F, 0.0F, -0.4189F, 0.0698F)
        );

        PartDefinition chest_rib_l_3_part = torso.addOrReplaceChild(
            "chest_rib_l_3_part",
            CubeListBuilder.create()
                .texOffs(82, 153).addBox(0.0F, -1.0F, -1.0F, 6.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(3.5F, -10.0F, -7.8F, 0.0F, -0.4189F, -0.1047F)
        );

        PartDefinition clavicle_jade_l_part = torso.addOrReplaceChild(
            "clavicle_jade_l_part",
            CubeListBuilder.create()
                .texOffs(57, 127).addBox(-1.0F, -1.5F, -2.5F, 8.0F, 3.0F, 5.0F)
            , PartPose.offsetAndRotation(3.5F, -22.0F, -4.5F, -0.1396F, -0.2793F, 0.2094F)
        );

        PartDefinition yin_yang_core = torso.addOrReplaceChild(
            "yin_yang_core",
            CubeListBuilder.create()
                .texOffs(238, 137).addBox(-2.0F, -2.0F, -1.8F, 4.0F, 4.0F, 2.0F)
                .texOffs(237, 146).addBox(-5.1F, -2.0F, -1.1F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offset(0.0F, -14.5F, -7.0F)
        );

        PartDefinition core_yang_arc1_part = yin_yang_core.addOrReplaceChild(
            "core_yang_arc1_part",
            CubeListBuilder.create()
                .texOffs(216, 146).addBox(-1.0F, -2.0F, -0.5F, 2.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-3.2F, -1.5F, -0.9F, 0.0F, 0.0F, 0.4189F)
        );

        PartDefinition core_yang_arc2_part = yin_yang_core.addOrReplaceChild(
            "core_yang_arc2_part",
            CubeListBuilder.create()
                .texOffs(1, 159).addBox(-2.0F, -1.0F, -0.5F, 4.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(-1.5F, -3.5F, -0.9F, 0.0F, 0.0F, -0.2793F)
        );

        PartDefinition core_yin_arc1_part = yin_yang_core.addOrReplaceChild(
            "core_yin_arc1_part",
            CubeListBuilder.create()
                .texOffs(223, 146).addBox(-1.0F, -2.0F, -0.5F, 2.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(3.2F, 1.5F, -0.9F, 0.0F, 0.0F, 0.4189F)
        );

        PartDefinition core_yin_arc2_part = yin_yang_core.addOrReplaceChild(
            "core_yin_arc2_part",
            CubeListBuilder.create()
                .texOffs(12, 159).addBox(-2.0F, -1.0F, -0.5F, 4.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(1.5F, 3.5F, -0.9F, 0.0F, 0.0F, -0.2793F)
        );

        PartDefinition core_ring_seg_1_part = yin_yang_core.addOrReplaceChild(
            "core_ring_seg_1_part",
            CubeListBuilder.create()
                .texOffs(242, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(0.0F, -4.6F, -0.6F, 0.0F, 0.0F, 1.5708F)
        );

        PartDefinition core_ring_seg_2_part = yin_yang_core.addOrReplaceChild(
            "core_ring_seg_2_part",
            CubeListBuilder.create()
                .texOffs(247, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(4.6F, 0.0F, -0.6F, 0.0F, 0.0F, 3.1416F)
        );

        PartDefinition core_ring_seg_3_part = yin_yang_core.addOrReplaceChild(
            "core_ring_seg_3_part",
            CubeListBuilder.create()
                .texOffs(1, 153).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(0.0F, 4.6F, -0.6F, 0.0F, 0.0F, 4.7124F)
        );

        PartDefinition dorsal_pyro_spine_0_part = torso.addOrReplaceChild(
            "dorsal_pyro_spine_0_part",
            CubeListBuilder.create()
                .texOffs(1, 105).addBox(-1.5F, -8.0F, -1.5F, 3.0F, 8.0F, 3.0F)
            , PartPose.offsetAndRotation(-4.0F, -21.0F, 4.5F, 0.4887F, 0.0F, -0.2793F)
        );

        PartDefinition dorsal_pyro_tip_0_part = torso.addOrReplaceChild(
            "dorsal_pyro_tip_0_part",
            CubeListBuilder.create()
                .texOffs(189, 146).addBox(-1.0F, -10.0F, -1.0F, 2.0F, 3.0F, 2.0F)
            , PartPose.offsetAndRotation(-4.0F, -21.0F, 4.5F, 0.5934F, 0.0F, -0.3142F)
        );

        PartDefinition dorsal_pyro_spine_1_part = torso.addOrReplaceChild(
            "dorsal_pyro_spine_1_part",
            CubeListBuilder.create()
                .texOffs(143, 105).addBox(-1.5F, -7.0F, -1.5F, 3.0F, 7.0F, 3.0F)
            , PartPose.offsetAndRotation(-4.0F, -15.5F, 5.0F, 0.6632F, 0.0F, -0.2793F)
        );

        PartDefinition dorsal_pyro_tip_1_part = torso.addOrReplaceChild(
            "dorsal_pyro_tip_1_part",
            CubeListBuilder.create()
                .texOffs(198, 146).addBox(-1.0F, -9.0F, -1.0F, 2.0F, 3.0F, 2.0F)
            , PartPose.offsetAndRotation(-4.0F, -15.5F, 5.0F, 0.7679F, 0.0F, -0.3142F)
        );

        PartDefinition dorsal_pyro_spine_2_part = torso.addOrReplaceChild(
            "dorsal_pyro_spine_2_part",
            CubeListBuilder.create()
                .texOffs(197, 117).addBox(-1.5F, -6.0F, -1.5F, 3.0F, 6.0F, 3.0F)
            , PartPose.offsetAndRotation(-4.0F, -10.0F, 4.5F, 0.8029F, 0.0F, -0.2793F)
        );

        PartDefinition dorsal_pyro_tip_2_part = torso.addOrReplaceChild(
            "dorsal_pyro_tip_2_part",
            CubeListBuilder.create()
                .texOffs(207, 146).addBox(-1.0F, -8.0F, -1.0F, 2.0F, 3.0F, 2.0F)
            , PartPose.offsetAndRotation(-4.0F, -10.0F, 4.5F, 0.9076F, 0.0F, -0.3142F)
        );

        PartDefinition dorsal_yin_bone_0_part = torso.addOrReplaceChild(
            "dorsal_yin_bone_0_part",
            CubeListBuilder.create()
                .texOffs(25, 105).addBox(-1.0F, -9.0F, -1.0F, 2.0F, 9.0F, 2.0F)
            , PartPose.offsetAndRotation(3.5F, -22.0F, 4.5F, 0.4189F, 0.0F, 0.3142F)
        );

        PartDefinition dorsal_yin_bone_1_part = torso.addOrReplaceChild(
            "dorsal_yin_bone_1_part",
            CubeListBuilder.create()
                .texOffs(204, 105).addBox(-1.0F, -8.0F, -1.0F, 2.0F, 8.0F, 2.0F)
            , PartPose.offsetAndRotation(3.5F, -16.5F, 5.0F, 0.5934F, 0.0F, 0.3142F)
        );

        PartDefinition dorsal_yin_bone_2_part = torso.addOrReplaceChild(
            "dorsal_yin_bone_2_part",
            CubeListBuilder.create()
                .texOffs(12, 127).addBox(-1.0F, -7.0F, -1.0F, 2.0F, 7.0F, 2.0F)
            , PartPose.offsetAndRotation(3.5F, -11.0F, 4.5F, 0.7679F, 0.0F, 0.3142F)
        );

        PartDefinition dorsal_yin_bone_3_part = torso.addOrReplaceChild(
            "dorsal_yin_bone_3_part",
            CubeListBuilder.create()
                .texOffs(239, 127).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 6.0F, 2.0F)
            , PartPose.offsetAndRotation(3.5F, -6.0F, 4.0F, 0.9076F, 0.0F, 0.3142F)
        );

        PartDefinition r_shoulder_fort_1_part = torso.addOrReplaceChild(
            "r_shoulder_fort_1_part",
            CubeListBuilder.create()
                .texOffs(185, 45).addBox(-7.5F, -3.0F, -5.0F, 9.0F, 5.0F, 10.0F)
            , PartPose.offsetAndRotation(-10.0F, -22.0F, -2.0F, 0.0F, 0.1396F, -0.2793F)
        );

        PartDefinition r_shoulder_fort_2_part = torso.addOrReplaceChild(
            "r_shoulder_fort_2_part",
            CubeListBuilder.create()
                .texOffs(193, 78).addBox(-7.0F, -3.0F, -4.0F, 8.0F, 4.0F, 8.0F)
            , PartPose.offsetAndRotation(-13.0F, -24.0F, -2.0F, -0.0698F, 0.2094F, -0.4538F)
        );

        PartDefinition r_shoulder_horn_b = torso.addOrReplaceChild(
            "r_shoulder_horn_b",
            CubeListBuilder.create()
                .texOffs(204, 127).addBox(-1.5F, -4.5F, -1.5F, 3.0F, 5.0F, 3.0F)
            , PartPose.offsetAndRotation(-16.0F, -26.5F, -2.0F, 0.2094F, 0.0F, -0.4887F)
        );

        PartDefinition r_shoulder_horn_mid_part = r_shoulder_horn_b.addOrReplaceChild(
            "r_shoulder_horn_mid_part",
            CubeListBuilder.create()
                .texOffs(55, 146).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.1396F, 0.0F, 0.1745F)
        );

        PartDefinition r_shoulder_horn_tip_part = r_shoulder_horn_b.addOrReplaceChild(
            "r_shoulder_horn_tip_part",
            CubeListBuilder.create()
                .texOffs(16, 153).addBox(-0.5F, -4.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -7.5F, 0.0F, 0.2443F, 0.0F, 0.2793F)
        );

        PartDefinition r_shoulder_horn_2_part = torso.addOrReplaceChild(
            "r_shoulder_horn_2_part",
            CubeListBuilder.create()
                .texOffs(19, 137).addBox(-1.0F, -5.5F, -1.0F, 2.0F, 6.0F, 2.0F)
            , PartPose.offsetAndRotation(-12.5F, -25.5F, 1.0F, 0.4189F, 0.0F, -0.3142F)
        );

        PartDefinition l_shoulder_base_part = torso.addOrReplaceChild(
            "l_shoulder_base_part",
            CubeListBuilder.create()
                .texOffs(160, 78).addBox(-1.5F, -2.0F, -4.0F, 8.0F, 4.0F, 8.0F)
            , PartPose.offsetAndRotation(10.0F, -22.0F, -2.0F, 0.0F, -0.1396F, 0.2443F)
        );

        PartDefinition l_shoulder_jade_part = torso.addOrReplaceChild(
            "l_shoulder_jade_part",
            CubeListBuilder.create()
                .texOffs(165, 92).addBox(-0.5F, -2.0F, -4.5F, 5.0F, 3.0F, 8.0F)
            , PartPose.offsetAndRotation(10.0F, -22.0F, -2.0F, 0.0F, -0.1396F, 0.2793F)
        );

        PartDefinition l_shoulder_bone_b1 = torso.addOrReplaceChild(
            "l_shoulder_bone_b1",
            CubeListBuilder.create()
                .texOffs(70, 137).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(15.0F, -23.0F, -3.5F, 0.1396F, -0.1745F, 0.5236F)
        );

        PartDefinition l_sbone_1_tip_part = l_shoulder_bone_b1.addOrReplaceChild(
            "l_sbone_1_tip_part",
            CubeListBuilder.create()
                .texOffs(83, 146).addBox(-0.5F, -4.5F, -0.5F, 1.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -5.0F, 0.0F, 0.2443F, 0.0F, -0.2094F)
        );

        PartDefinition l_shoulder_bone_b2 = torso.addOrReplaceChild(
            "l_shoulder_bone_b2",
            CubeListBuilder.create()
                .texOffs(79, 137).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(12.5F, -24.0F, 0.0F, 0.384F, -0.1396F, 0.384F)
        );

        PartDefinition l_sbone_2_tip_part = l_shoulder_bone_b2.addOrReplaceChild(
            "l_sbone_2_tip_part",
            CubeListBuilder.create()
                .texOffs(228, 137).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -5.0F, 0.0F, 0.2443F, 0.0F, -0.2094F)
        );

        PartDefinition l_shoulder_bone_b3 = torso.addOrReplaceChild(
            "l_shoulder_bone_b3",
            CubeListBuilder.create()
                .texOffs(19, 146).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F)
            , PartPose.offsetAndRotation(16.5F, -20.5F, -1.5F, 0.2443F, -0.2793F, 0.9076F)
        );

        PartDefinition l_sbone_3_tip_part = l_shoulder_bone_b3.addOrReplaceChild(
            "l_sbone_3_tip_part",
            CubeListBuilder.create()
                .texOffs(88, 146).addBox(-0.5F, -4.5F, -0.5F, 1.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.2443F, 0.0F, -0.2094F)
        );

        PartDefinition specter_ring = torso.addOrReplaceChild(
            "specter_ring",
            CubeListBuilder.create()
                .texOffs(122, 137).addBox(-11.7F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
                .texOffs(235, 153).addBox(-0.5F, -14.7F, -0.5F, 1.0F, 3.0F, 1.0F)
            , PartPose.offsetAndRotation(17.5F, -30.0F, 5.5F, 0.1047F, -0.2793F, 0.2094F)
        );

        PartDefinition specter_ring_arc_1_part = specter_ring.addOrReplaceChild(
            "specter_ring_arc_1_part",
            CubeListBuilder.create()
                .texOffs(129, 137).addBox(-0.5F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-10.0909F, -4.8595F, 0.0F, 0.0F, 0.0F, 0.4488F)
        );

        PartDefinition specter_ring_arc_2_part = specter_ring.addOrReplaceChild(
            "specter_ring_arc_2_part",
            CubeListBuilder.create()
                .texOffs(164, 137).addBox(-0.5F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-6.9831F, -8.7565F, 0.0F, 0.0F, 0.0F, 0.8976F)
        );

        PartDefinition specter_ring_arc_4_part = specter_ring.addOrReplaceChild(
            "specter_ring_arc_4_part",
            CubeListBuilder.create()
                .texOffs(171, 137).addBox(-0.5F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(2.4922F, -10.9192F, 0.0F, 0.0F, 0.0F, 1.7952F)
        );

        PartDefinition specter_ring_arc_5_part = specter_ring.addOrReplaceChild(
            "specter_ring_arc_5_part",
            CubeListBuilder.create()
                .texOffs(178, 137).addBox(-0.5F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(6.9831F, -8.7565F, 0.0F, 0.0F, 0.0F, 2.244F)
        );

        PartDefinition specter_ring_arc_6_part = specter_ring.addOrReplaceChild(
            "specter_ring_arc_6_part",
            CubeListBuilder.create()
                .texOffs(185, 137).addBox(-0.5F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(10.0909F, -4.8595F, 0.0F, 0.0F, 0.0F, 2.6928F)
        );

        PartDefinition specter_ring_arc_7_part = specter_ring.addOrReplaceChild(
            "specter_ring_arc_7_part",
            CubeListBuilder.create()
                .texOffs(192, 137).addBox(-0.5F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(11.2F, 0.0F, 0.0F, 0.0F, 0.0F, 3.1416F)
        );

        PartDefinition specter_ring_arc_8_part = specter_ring.addOrReplaceChild(
            "specter_ring_arc_8_part",
            CubeListBuilder.create()
                .texOffs(199, 137).addBox(-0.5F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(10.0909F, 4.8595F, 0.0F, 0.0F, 0.0F, 3.5904F)
        );

        PartDefinition specter_ring_arc_9_part = specter_ring.addOrReplaceChild(
            "specter_ring_arc_9_part",
            CubeListBuilder.create()
                .texOffs(206, 137).addBox(-0.5F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(6.9831F, 8.7565F, 0.0F, 0.0F, 0.0F, 4.0392F)
        );

        PartDefinition specter_ring_arc_10_part = specter_ring.addOrReplaceChild(
            "specter_ring_arc_10_part",
            CubeListBuilder.create()
                .texOffs(136, 137).addBox(-0.5F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(2.4922F, 10.9192F, 0.0F, 0.0F, 0.0F, 4.488F)
        );

        PartDefinition specter_ring_arc_11_part = specter_ring.addOrReplaceChild(
            "specter_ring_arc_11_part",
            CubeListBuilder.create()
                .texOffs(143, 137).addBox(-0.5F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-2.4922F, 10.9192F, 0.0F, 0.0F, 0.0F, 4.9368F)
        );

        PartDefinition specter_ring_arc_12_part = specter_ring.addOrReplaceChild(
            "specter_ring_arc_12_part",
            CubeListBuilder.create()
                .texOffs(150, 137).addBox(-0.5F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-6.9831F, 8.7565F, 0.0F, 0.0F, 0.0F, 5.3856F)
        );

        PartDefinition specter_ring_arc_13_part = specter_ring.addOrReplaceChild(
            "specter_ring_arc_13_part",
            CubeListBuilder.create()
                .texOffs(157, 137).addBox(-0.5F, -2.5F, -1.0F, 1.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-10.0909F, 4.8595F, 0.0F, 0.0F, 0.0F, 5.8344F)
        );

        PartDefinition specter_ring_finial_0_part = specter_ring.addOrReplaceChild(
            "specter_ring_finial_0_part",
            CubeListBuilder.create()
                .texOffs(230, 153).addBox(-0.5F, -1.5F, -0.5F, 1.0F, 3.0F, 1.0F)
            , PartPose.offsetAndRotation(-13.2F, 0.0F, 0.0F, 0.0F, 0.0F, -1.5708F)
        );

        PartDefinition specter_ring_finial_2_part = specter_ring.addOrReplaceChild(
            "specter_ring_finial_2_part",
            CubeListBuilder.create()
                .texOffs(240, 153).addBox(-0.5F, -1.5F, -0.5F, 1.0F, 3.0F, 1.0F)
            , PartPose.offsetAndRotation(13.2F, 0.0F, 0.0F, 0.0F, 0.0F, 1.5708F)
        );

        PartDefinition specter_ring_finial_3_part = specter_ring.addOrReplaceChild(
            "specter_ring_finial_3_part",
            CubeListBuilder.create()
                .texOffs(245, 153).addBox(-0.5F, -1.5F, -0.5F, 1.0F, 3.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 13.2F, 0.0F, 0.0F, 0.0F, 3.1416F)
        );

        PartDefinition talisman_ribbon_1 = torso.addOrReplaceChild(
            "talisman_ribbon_1",
            CubeListBuilder.create()
                .texOffs(77, 92).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 11.0F, 1.0F)
            , PartPose.offsetAndRotation(16.0F, -21.0F, 1.5F, 0.1745F, -0.4538F, -0.4189F)
        );

        PartDefinition talisman_ribbon_2 = talisman_ribbon_1.addOrReplaceChild(
            "talisman_ribbon_2",
            CubeListBuilder.create()
                .texOffs(88, 92).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 11.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.1396F, -0.1396F, -0.1745F)
        );

        PartDefinition talisman_ribbon_3 = talisman_ribbon_2.addOrReplaceChild(
            "talisman_ribbon_3",
            CubeListBuilder.create()
                .texOffs(99, 92).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 11.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.1396F, 0.0698F, -0.1047F)
        );

        PartDefinition talisman_ribbon_4 = talisman_ribbon_3.addOrReplaceChild(
            "talisman_ribbon_4",
            CubeListBuilder.create()
                .texOffs(14, 105).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 10.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, -0.1047F, 0.0F, -0.0698F)
        );

        PartDefinition talisman_outer_1 = torso.addOrReplaceChild(
            "talisman_outer_1",
            CubeListBuilder.create()
                .texOffs(110, 92).addBox(-1.5F, 0.0F, -0.5F, 3.0F, 11.0F, 1.0F)
            , PartPose.offsetAndRotation(18.5F, -19.0F, -2.0F, 0.1396F, -0.384F, -0.4189F)
        );

        PartDefinition talisman_outer_2 = talisman_outer_1.addOrReplaceChild(
            "talisman_outer_2",
            CubeListBuilder.create()
                .texOffs(119, 92).addBox(-1.5F, 0.0F, -0.5F, 3.0F, 11.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.2094F, -0.1047F, -0.1745F)
        );

        PartDefinition neck = torso.addOrReplaceChild(
            "neck",
            CubeListBuilder.create()
                .texOffs(82, 62).addBox(-5.0F, -6.5F, -4.0F, 5.0F, 7.0F, 8.0F)
                .texOffs(55, 62).addBox(0.0F, -6.5F, -4.0F, 5.0F, 7.0F, 8.0F)
            , PartPose.offsetAndRotation(0.0F, -22.5F, -1.5F, 0.2443F, 0.0F, 0.0F)
        );

        PartDefinition neck_plate_r_part = neck.addOrReplaceChild(
            "neck_plate_r_part",
            CubeListBuilder.create()
                .texOffs(182, 117).addBox(-2.0F, -3.0F, -1.5F, 4.0F, 6.0F, 3.0F)
            , PartPose.offsetAndRotation(-3.5F, -3.5F, 3.5F, 0.2793F, 0.0F, -0.2094F)
        );

        PartDefinition neck_bone_l_part = neck.addOrReplaceChild(
            "neck_bone_l_part",
            CubeListBuilder.create()
                .texOffs(39, 127).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 7.0F, 2.0F)
            , PartPose.offsetAndRotation(3.0F, -2.5F, 4.0F, 0.4538F, 0.0F, 0.2443F)
        );

        PartDefinition head = neck.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(211, 25).addBox(-5.0F, -6.5F, -7.0F, 5.0F, 7.0F, 9.0F)
                .texOffs(1, 45).addBox(0.0F, -6.5F, -7.0F, 5.0F, 7.0F, 9.0F)
                .texOffs(38, 159).addBox(-2.0F, 0.5F, -12.0F, 1.0F, 2.0F, 1.0F)
                .texOffs(33, 159).addBox(1.0F, 0.5F, -12.0F, 1.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -6.0F, -1.0F, -0.5236F, 0.0F, 0.0F)
        );

        PartDefinition socket_head = head.addOrReplaceChild(
            "socket_head",
            CubeListBuilder.create()
            , PartPose.offset(0.0F, -1.5F, -6.0F)
        );

        PartDefinition brow_ridge_r_part = head.addOrReplaceChild(
            "brow_ridge_r_part",
            CubeListBuilder.create()
                .texOffs(122, 146).addBox(-5.5F, -1.5F, -1.3F, 6.0F, 2.0F, 3.0F)
            , PartPose.offsetAndRotation(-1.0F, -6.0F, -7.0F, 0.1396F, 0.2793F, -0.2793F)
        );

        PartDefinition brow_ridge_l_part = head.addOrReplaceChild(
            "brow_ridge_l_part",
            CubeListBuilder.create()
                .texOffs(103, 146).addBox(-0.5F, -1.5F, -1.3F, 6.0F, 2.0F, 3.0F)
            , PartPose.offsetAndRotation(1.0F, -6.0F, -7.0F, 0.1396F, -0.2793F, 0.3142F)
        );

        PartDefinition cheek_plate_r_part = head.addOrReplaceChild(
            "cheek_plate_r_part",
            CubeListBuilder.create()
                .texOffs(126, 105).addBox(-1.5F, -2.0F, -3.0F, 2.0F, 4.0F, 6.0F)
            , PartPose.offsetAndRotation(-5.0F, -1.0F, -3.0F, 0.0F, 0.2443F, -0.1745F)
        );

        PartDefinition cheek_bone_l_part = head.addOrReplaceChild(
            "cheek_bone_l_part",
            CubeListBuilder.create()
                .texOffs(109, 105).addBox(-0.5F, -2.0F, -3.0F, 2.0F, 4.0F, 6.0F)
            , PartPose.offsetAndRotation(5.0F, -1.0F, -3.0F, 0.0F, -0.2443F, 0.2094F)
        );

        PartDefinition forehead_crest_part = head.addOrReplaceChild(
            "forehead_crest_part",
            CubeListBuilder.create()
                .texOffs(192, 92).addBox(-1.0F, -2.0F, -3.8F, 2.0F, 3.0F, 8.0F)
            , PartPose.offsetAndRotation(0.0F, -7.0F, -3.5F, 0.1745F, 0.0F, 0.0F)
        );

        PartDefinition snout_pyro_r_part = head.addOrReplaceChild(
            "snout_pyro_r_part",
            CubeListBuilder.create()
                .texOffs(32, 117).addBox(-4.0F, -1.5F, -5.0F, 4.0F, 3.0F, 6.0F)
            , PartPose.offsetAndRotation(0.0F, -1.0F, -7.0F, 0.0698F, 0.1396F, 0.0F)
        );

        PartDefinition snout_yin_l_part = head.addOrReplaceChild(
            "snout_yin_l_part",
            CubeListBuilder.create()
                .texOffs(53, 117).addBox(0.0F, -1.5F, -5.0F, 4.0F, 3.0F, 6.0F)
            , PartPose.offsetAndRotation(0.0F, -1.0F, -7.0F, 0.0698F, -0.1396F, 0.0F)
        );

        PartDefinition fang_up_r1_part = head.addOrReplaceChild(
            "fang_up_r1_part",
            CubeListBuilder.create()
                .texOffs(225, 153).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 3.0F, 1.0F)
            , PartPose.offsetAndRotation(-3.0F, 0.5F, -11.0F, -0.1745F, 0.0F, -0.1047F)
        );

        PartDefinition fang_up_l1_part = head.addOrReplaceChild(
            "fang_up_l1_part",
            CubeListBuilder.create()
                .texOffs(220, 153).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 3.0F, 1.0F)
            , PartPose.offsetAndRotation(3.0F, 0.5F, -11.0F, -0.1745F, 0.0F, 0.1047F)
        );

        PartDefinition jaw = head.addOrReplaceChild(
            "jaw",
            CubeListBuilder.create()
                .texOffs(86, 105).addBox(-4.0F, -1.0F, -6.5F, 4.0F, 3.0F, 7.0F)
                .texOffs(63, 105).addBox(0.0F, -1.0F, -6.5F, 4.0F, 3.0F, 7.0F)
                .texOffs(28, 159).addBox(-3.0F, -2.0F, -6.0F, 1.0F, 2.0F, 1.0F)
                .texOffs(23, 159).addBox(2.0F, -2.0F, -6.0F, 1.0F, 2.0F, 1.0F)
                .texOffs(209, 153).addBox(-2.0F, -0.5F, -4.0F, 2.0F, 1.0F, 3.0F)
                .texOffs(198, 153).addBox(0.0F, -0.5F, -4.0F, 2.0F, 1.0F, 3.0F)
            , PartPose.offsetAndRotation(0.0F, 1.0F, -5.0F, 0.1396F, 0.0F, 0.0F)
        );

        PartDefinition jaw_chin_spike_part = jaw.addOrReplaceChild(
            "jaw_chin_spike_part",
            CubeListBuilder.create()
                .texOffs(156, 146).addBox(-1.0F, -0.5F, -1.5F, 2.0F, 2.0F, 3.0F)
            , PartPose.offsetAndRotation(0.0F, 2.0F, -6.0F, 0.3142F, 0.0F, 0.0F)
        );

        PartDefinition horn_pyro_1 = head.addOrReplaceChild(
            "horn_pyro_1",
            CubeListBuilder.create()
                .texOffs(210, 117).addBox(-2.0F, -5.5F, -1.5F, 3.0F, 6.0F, 3.0F)
            , PartPose.offsetAndRotation(-4.2F, -5.0F, -2.5F, 0.2443F, 0.3142F, -0.8727F)
        );

        PartDefinition horn_pyro_2 = horn_pyro_1.addOrReplaceChild(
            "horn_pyro_2",
            CubeListBuilder.create()
                .texOffs(223, 117).addBox(-1.5F, -5.5F, -1.5F, 3.0F, 6.0F, 3.0F)
            , PartPose.offsetAndRotation(-0.5F, -5.0F, 0.0F, 0.384F, 0.1396F, 0.4887F)
        );

        PartDefinition horn_pyro_3 = horn_pyro_2.addOrReplaceChild(
            "horn_pyro_3",
            CubeListBuilder.create()
                .texOffs(1, 146).addBox(-1.0F, -3.5F, -1.0F, 2.0F, 4.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, -5.0F, 0.0F, 0.2793F, 0.0F, 0.384F)
        );

        PartDefinition horn_yin_1 = head.addOrReplaceChild(
            "horn_yin_1",
            CubeListBuilder.create()
                .texOffs(1, 137).addBox(-0.5F, -5.5F, -1.0F, 2.0F, 6.0F, 2.0F)
                .texOffs(185, 153).addBox(-1.0F, -2.5F, -1.5F, 3.0F, 1.0F, 3.0F)
            , PartPose.offsetAndRotation(4.2F, -5.0F, -2.0F, -0.3142F, -0.2793F, 0.733F)
        );

        PartDefinition horn_yin_2 = horn_yin_1.addOrReplaceChild(
            "horn_yin_2",
            CubeListBuilder.create()
                .texOffs(21, 127).addBox(-1.0F, -6.5F, -1.0F, 2.0F, 7.0F, 2.0F)
            , PartPose.offsetAndRotation(0.5F, -5.0F, 0.0F, -0.384F, -0.1396F, -0.384F)
        );

        PartDefinition horn_yin_tine_part = horn_yin_2.addOrReplaceChild(
            "horn_yin_tine_part",
            CubeListBuilder.create()
                .texOffs(78, 146).addBox(0.0F, -4.5F, -0.5F, 1.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(0.5F, -2.5F, -0.5F, 0.4538F, 0.0F, 0.5585F)
        );

        PartDefinition horn_yin_3 = horn_yin_2.addOrReplaceChild(
            "horn_yin_3",
            CubeListBuilder.create()
                .texOffs(37, 137).addBox(-0.5F, -6.5F, -0.5F, 1.0F, 7.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -6.0F, 0.0F, -0.3142F, 0.0F, -0.3142F)
        );

        PartDefinition right_arm = torso.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create()
                .texOffs(108, 1).addBox(-6.0F, 0.0F, -4.0F, 7.0F, 14.0F, 7.0F)
            , PartPose.offsetAndRotation(-12.5F, -20.0F, -2.5F, -0.2443F, 0.1396F, 0.2094F)
        );

        PartDefinition r_bicep_armor_part = right_arm.addOrReplaceChild(
            "r_bicep_armor_part",
            CubeListBuilder.create()
                .texOffs(1, 25).addBox(-2.5F, -1.0F, -4.0F, 5.0F, 11.0F, 8.0F)
            , PartPose.offsetAndRotation(-4.5F, 2.0F, -1.0F, 0.0F, 0.0F, -0.1396F)
        );

        PartDefinition right_forearm = right_arm.addOrReplaceChild(
            "right_forearm",
            CubeListBuilder.create()
                .texOffs(75, 1).addBox(-4.0F, 0.0F, -4.0F, 8.0F, 15.0F, 8.0F)
                .texOffs(128, 92).addBox(-4.5F, 13.0F, -4.5F, 9.0F, 2.0F, 9.0F)
            , PartPose.offsetAndRotation(-3.0F, 13.5F, -0.5F, -0.6981F, 0.1047F, -0.1047F)
        );

        PartDefinition r_elbow_spur_part = right_forearm.addOrReplaceChild(
            "r_elbow_spur_part",
            CubeListBuilder.create()
                .texOffs(156, 105).addBox(-1.5F, -5.0F, -1.0F, 3.0F, 7.0F, 3.0F)
            , PartPose.offsetAndRotation(-0.5F, 1.0F, 4.5F, 0.4538F, 0.0F, -0.2443F)
        );

        PartDefinition r_elbow_spur_tip_part = right_forearm.addOrReplaceChild(
            "r_elbow_spur_tip_part",
            CubeListBuilder.create()
                .texOffs(46, 146).addBox(-1.0F, -8.0F, -0.5F, 2.0F, 4.0F, 2.0F)
            , PartPose.offsetAndRotation(-0.5F, 1.0F, 4.5F, 0.4538F, 0.0F, -0.2443F)
        );

        PartDefinition r_bracer_outer_part = right_forearm.addOrReplaceChild(
            "r_bracer_outer_part",
            CubeListBuilder.create()
                .texOffs(212, 1).addBox(-2.0F, -1.5F, -3.5F, 3.0F, 13.0F, 7.0F)
            , PartPose.offsetAndRotation(-3.5F, 2.5F, 0.0F, 0.0F, 0.0F, -0.1396F)
        );

        PartDefinition right_claw = right_forearm.addOrReplaceChild(
            "right_claw",
            CubeListBuilder.create()
                .texOffs(1, 78).addBox(-4.0F, 0.0F, -4.0F, 8.0F, 6.0F, 7.0F)
                .texOffs(1, 117).addBox(-4.5F, 4.5F, -4.5F, 8.0F, 2.0F, 7.0F)
            , PartPose.offsetAndRotation(0.0F, 15.0F, -0.5F, -0.1745F, 0.0F, -0.0698F)
        );

        PartDefinition socket_claw_r = right_claw.addOrReplaceChild(
            "socket_claw_r",
            CubeListBuilder.create()
            , PartPose.offset(0.0F, 5.5F, -1.5F)
        );

        PartDefinition r_claw_f0_b = right_claw.addOrReplaceChild(
            "r_claw_f0_b",
            CubeListBuilder.create()
                .texOffs(88, 137).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-2.5F, 5.5F, -3.1F, 0.2443F, 0.0F, -0.2443F)
        );

        PartDefinition r_claw_f0_tip_part = r_claw_f0_b.addOrReplaceChild(
            "r_claw_f0_tip_part",
            CubeListBuilder.create()
                .texOffs(93, 146).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 5.0F, 0.0F, 0.0F, 0.0F, -0.4887F)
        );

        PartDefinition r_claw_f1_b = right_claw.addOrReplaceChild(
            "r_claw_f1_b",
            CubeListBuilder.create()
                .texOffs(97, 137).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-2.5F, 5.5F, -0.5F, 0.0F, 0.0F, -0.2443F)
        );

        PartDefinition r_claw_f1_tip_part = r_claw_f1_b.addOrReplaceChild(
            "r_claw_f1_tip_part",
            CubeListBuilder.create()
                .texOffs(233, 137).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 6.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 5.0F, 0.0F, 0.0F, 0.0F, -0.4887F)
        );

        PartDefinition r_claw_f2_b = right_claw.addOrReplaceChild(
            "r_claw_f2_b",
            CubeListBuilder.create()
                .texOffs(106, 137).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-2.5F, 5.5F, 2.1F, -0.2443F, 0.0F, -0.2443F)
        );

        PartDefinition r_claw_f2_tip_part = r_claw_f2_b.addOrReplaceChild(
            "r_claw_f2_tip_part",
            CubeListBuilder.create()
                .texOffs(98, 146).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 5.0F, 0.0F, 0.0F, 0.0F, -0.4887F)
        );

        PartDefinition r_claw_thumb_b = right_claw.addOrReplaceChild(
            "r_claw_thumb_b",
            CubeListBuilder.create()
                .texOffs(37, 146).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F)
            , PartPose.offsetAndRotation(3.5F, 4.5F, -4.0F, -0.3142F, -0.3142F, 0.384F)
        );

        PartDefinition r_claw_thumb_tip_part = r_claw_thumb_b.addOrReplaceChild(
            "r_claw_thumb_tip_part",
            CubeListBuilder.create()
                .texOffs(11, 153).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 4.0F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition left_arm = torso.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create()
                .texOffs(28, 25).addBox(-0.5F, 0.0F, -3.0F, 5.0F, 14.0F, 5.0F)
            , PartPose.offsetAndRotation(12.0F, -20.0F, -2.5F, -0.3142F, -0.1745F, -0.2443F)
        );

        PartDefinition l_bicep_bone_part = left_arm.addOrReplaceChild(
            "l_bicep_bone_part",
            CubeListBuilder.create()
                .texOffs(128, 62).addBox(-0.5F, -1.0F, -2.0F, 2.0F, 11.0F, 4.0F)
            , PartPose.offsetAndRotation(4.0F, 2.0F, -0.5F, 0.0F, 0.0F, 0.1396F)
        );

        PartDefinition left_forearm = left_arm.addOrReplaceChild(
            "left_forearm",
            CubeListBuilder.create()
                .texOffs(191, 1).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 15.0F, 5.0F)
                .texOffs(109, 127).addBox(-3.0F, 7.5F, -3.0F, 6.0F, 2.0F, 6.0F)
                .texOffs(134, 127).addBox(-3.0F, 12.5F, -3.0F, 6.0F, 2.0F, 6.0F)
            , PartPose.offsetAndRotation(2.5F, 13.5F, -0.5F, -0.7679F, -0.1745F, 0.1047F)
        );

        PartDefinition l_elbow_bone_part = left_forearm.addOrReplaceChild(
            "l_elbow_bone_part",
            CubeListBuilder.create()
                .texOffs(213, 105).addBox(-1.0F, -6.0F, -1.0F, 2.0F, 8.0F, 2.0F)
            , PartPose.offsetAndRotation(0.5F, 1.0F, 3.0F, 0.4887F, 0.0F, 0.2443F)
        );

        PartDefinition l_forearm_bone_blade_part = left_forearm.addOrReplaceChild(
            "l_forearm_bone_blade_part",
            CubeListBuilder.create()
                .texOffs(174, 45).addBox(-1.0F, -1.5F, -1.5F, 2.0F, 13.0F, 3.0F)
            , PartPose.offsetAndRotation(3.0F, 2.5F, 0.0F, 0.0F, 0.0F, 0.1396F)
        );

        PartDefinition talisman_arm_1 = left_forearm.addOrReplaceChild(
            "talisman_arm_1",
            CubeListBuilder.create()
                .texOffs(222, 105).addBox(-1.5F, 0.0F, -0.5F, 3.0F, 9.0F, 1.0F)
            , PartPose.offsetAndRotation(3.0F, 13.5F, 1.0F, 0.384F, -0.2793F, -0.3491F)
        );

        PartDefinition talisman_arm_2 = talisman_arm_1.addOrReplaceChild(
            "talisman_arm_2",
            CubeListBuilder.create()
                .texOffs(48, 127).addBox(-1.5F, 0.0F, -0.5F, 3.0F, 8.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, 0.2443F, 0.0F, -0.1745F)
        );

        PartDefinition left_claw = left_forearm.addOrReplaceChild(
            "left_claw",
            CubeListBuilder.create()
                .texOffs(213, 92).addBox(-2.0F, 0.0F, -2.5F, 5.0F, 6.0F, 5.0F)
                .texOffs(10, 146).addBox(-2.5F, 1.5F, -1.5F, 1.0F, 3.0F, 3.0F)
            , PartPose.offsetAndRotation(0.0F, 15.0F, -0.5F, -0.2443F, 0.0F, 0.1047F)
        );

        PartDefinition socket_claw_l = left_claw.addOrReplaceChild(
            "socket_claw_l",
            CubeListBuilder.create()
            , PartPose.offset(0.0F, 6.5F, -1.5F)
        );

        PartDefinition l_claw_f0_b = left_claw.addOrReplaceChild(
            "l_claw_f0_b",
            CubeListBuilder.create()
                .texOffs(64, 146).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(2.0F, 5.5F, -2.7F, 0.2094F, 0.0F, 0.2793F)
        );

        PartDefinition l_claw_f0_tip_part = l_claw_f0_b.addOrReplaceChild(
            "l_claw_f0_tip_part",
            CubeListBuilder.create()
                .texOffs(213, 137).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 6.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 5.0F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition l_claw_f1_b = left_claw.addOrReplaceChild(
            "l_claw_f1_b",
            CubeListBuilder.create()
                .texOffs(115, 137).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 6.0F, 1.0F)
            , PartPose.offsetAndRotation(2.0F, 5.5F, -0.5F, 0.0F, 0.0F, 0.2793F)
        );

        PartDefinition l_claw_f1_tip_part = l_claw_f1_b.addOrReplaceChild(
            "l_claw_f1_tip_part",
            CubeListBuilder.create()
                .texOffs(218, 137).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 6.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 6.0F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition l_claw_f2_b = left_claw.addOrReplaceChild(
            "l_claw_f2_b",
            CubeListBuilder.create()
                .texOffs(71, 146).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(2.0F, 5.5F, 1.7F, -0.2094F, 0.0F, 0.2793F)
        );

        PartDefinition l_claw_f2_tip_part = l_claw_f2_b.addOrReplaceChild(
            "l_claw_f2_tip_part",
            CubeListBuilder.create()
                .texOffs(223, 137).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 6.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 5.0F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition l_claw_thumb_b = left_claw.addOrReplaceChild(
            "l_claw_thumb_b",
            CubeListBuilder.create()
                .texOffs(230, 146).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-2.0F, 4.5F, -3.5F, -0.3142F, 0.2793F, -0.4189F)
        );

        PartDefinition l_claw_thumb_tip_part = l_claw_thumb_b.addOrReplaceChild(
            "l_claw_thumb_tip_part",
            CubeListBuilder.create()
                .texOffs(6, 153).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 4.0F, 0.0F, 0.0F, 0.0F, -0.4189F)
        );

        return LayerDefinition.create(meshDefinition, 256, 256);
    }

    @Override
    public void setupAnim(BossMingyanRenderState state) {
        super.setupAnim(state);
        this.idleAnimation.apply(state.idleState, state.ageInTicks);
        this.walkAnimation.applyWalk(state.walkAnimationPos, state.walkAnimationSpeed, 1.5F, 2.5F);
        this.flameSlamAnimation.apply(state.flameSlamState, state.ageInTicks);
        this.magmaSweepAnimation.apply(state.magmaSweepState, state.ageInTicks);
        this.specterRingAnimation.apply(state.specterRingState, state.ageInTicks);
        this.soulBarrageAnimation.apply(state.soulBarrageState, state.ageInTicks);
        this.phaseShiftAnimation.apply(state.phaseShiftState, state.ageInTicks);
        this.riftRampageAnimation.apply(state.riftRampageState, state.ageInTicks);
        this.staggeredAnimation.apply(state.staggeredState, state.ageInTicks);
        this.deathAnimation.apply(state.deathState, state.ageInTicks);
        this.head.yRot += state.yRot * Mth.DEG_TO_RAD * 0.50F;
        this.head.xRot += state.xRot * Mth.DEG_TO_RAD * 0.40F;
        // World-Tick procedural dual-phase spin (pauses cleanly in singleplayer Esc pause!)
        float coreSpeed = state.phaseMode == 2 ? 0.14F : 0.045F;
        float ringSpeed = state.phaseMode == 1 ? -0.075F : (state.phaseMode == 2 ? -0.11F : -0.022F);
        this.yinYangCore.zRot += state.ageInTicks * coreSpeed;
        this.specterRing.zRot += state.ageInTicks * ringSpeed;
        float ringScale = state.phaseMode == 0 ? 0.78F : (state.phaseMode == 2 ? 1.18F : 1.05F);
        this.specterRing.xScale *= ringScale;
        this.specterRing.yScale *= ringScale;
        this.specterRing.zScale *= ringScale;

    }

    public ModelPart getSocketHead() { return this.socketHead; }
    public ModelPart getSocketTorso() { return this.socketTorso; }
    public ModelPart getSocketClawR() { return this.socketClawR; }
    public ModelPart getSocketClawL() { return this.socketClawL; }
    public ModelPart getYinYangCore() { return this.yinYangCore; }
    public ModelPart getSpecterRing() { return this.specterRing; }
}
