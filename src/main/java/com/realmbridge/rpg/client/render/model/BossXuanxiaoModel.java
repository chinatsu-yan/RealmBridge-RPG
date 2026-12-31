package com.realmbridge.rpg.client.render.model;

import com.realmbridge.rpg.client.render.animation.BossXuanxiaoAnimations;
import com.realmbridge.rpg.client.render.state.BossXuanxiaoRenderState;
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
 * Native MC 26.1.2 / NeoForge 26.1.2 EntityModel for boss_xuanxiao (v2).
 * UV Space: 256x256 mapped to 512x512 PNG (32px/block).
 * Note: super.setupAnim(state) in MC 26.1.2 resets all ModelPart poses automatically.
 */
public class BossXuanxiaoModel extends EntityModel<BossXuanxiaoRenderState> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
        Identifier.fromNamespaceAndPath("realmbridge", "boss_xuanxiao"), "main"
    );

    private final ModelPart root;
    private final ModelPart head;

    private final KeyframeAnimation idleAnimation;
    private final KeyframeAnimation moveGlideAnimation;
    private final KeyframeAnimation swordPierceAnimation;
    private final KeyframeAnimation tripleBlinkSlashAnimation;
    private final KeyframeAnimation bladeStormAnimation;
    private final KeyframeAnimation phase2BaguaAscendAnimation;
    private final KeyframeAnimation phase3WanjianAnimation;
    private final KeyframeAnimation staggeredAnimation;
    private final KeyframeAnimation deathAnimation;

    public BossXuanxiaoModel(ModelPart root) {
        super(root);
        this.root = root.getChild("root");
        this.head = root.getChild("root").getChild("pelvis").getChild("torso").getChild("head");

        this.idleAnimation = BossXuanxiaoAnimations.IDLE.bake(root);
        this.moveGlideAnimation = BossXuanxiaoAnimations.MOVE_GLIDE.bake(root);
        this.swordPierceAnimation = BossXuanxiaoAnimations.SWORD_PIERCE.bake(root);
        this.tripleBlinkSlashAnimation = BossXuanxiaoAnimations.TRIPLE_BLINK_SLASH.bake(root);
        this.bladeStormAnimation = BossXuanxiaoAnimations.BLADE_STORM.bake(root);
        this.phase2BaguaAscendAnimation = BossXuanxiaoAnimations.PHASE2_BAGUA_ASCEND.bake(root);
        this.phase3WanjianAnimation = BossXuanxiaoAnimations.PHASE3_WANJIAN.bake(root);
        this.staggeredAnimation = BossXuanxiaoAnimations.STAGGERED.bake(root);
        this.deathAnimation = BossXuanxiaoAnimations.DEATH.bake(root);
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
                .texOffs(145, 40).addBox(-4.0F, -2.0F, -3.0F, 8.0F, 4.0F, 6.0F)
                .texOffs(187, 53).addBox(-4.5F, -1.0F, -3.5F, 9.0F, 2.0F, 7.0F)
                .texOffs(121, 81).addBox(-1.5F, -1.5F, -4.5F, 3.0F, 3.0F, 1.0F)
                .texOffs(1, 87).addBox(-2.0F, -1.0F, -4.2F, 4.0F, 2.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offset(0.0F, -34.0F, 0.0F)
        );

        PartDefinition spirit_core_lower = pelvis.addOrReplaceChild(
            "spirit_core_lower",
            CubeListBuilder.create()
                .texOffs(1, 1).addBox(-3.0F, -6.0F, -2.0F, 6.0F, 18.0F, 4.0F)
                .texOffs(90, 53).addBox(-2.0F, 10.0F, -1.0F, 4.0F, 8.0F, 2.0F)
            , PartPose.offset(0.0F, 8.0F, 0.0F)
        );

        PartDefinition spirit_wisp_1_part = spirit_core_lower.addOrReplaceChild(
            "spirit_wisp_1_part",
            CubeListBuilder.create()
                .texOffs(20, 74).addBox(-0.5F, -2.5F, -0.5F, 1.0F, 5.0F, 1.0F, new CubeDeformation(-0.22F))
            , PartPose.offsetAndRotation(-5.5F, 15.5F, -2.5F, -0.2443F, 0.4538F, 0.384F)
        );

        PartDefinition spirit_wisp_2_part = spirit_core_lower.addOrReplaceChild(
            "spirit_wisp_2_part",
            CubeListBuilder.create()
                .texOffs(25, 74).addBox(-0.5F, -2.5F, -0.5F, 1.0F, 5.0F, 1.0F, new CubeDeformation(-0.22F))
            , PartPose.offsetAndRotation(5.5F, 16.5F, -2.0F, -0.2094F, -0.4538F, -0.4189F)
        );

        PartDefinition spirit_wisp_3_part = spirit_core_lower.addOrReplaceChild(
            "spirit_wisp_3_part",
            CubeListBuilder.create()
                .texOffs(30, 74).addBox(-0.5F, -2.5F, -0.5F, 1.0F, 5.0F, 1.0F, new CubeDeformation(-0.22F))
            , PartPose.offsetAndRotation(-5.0F, 17.5F, 3.0F, 0.2793F, -0.4189F, 0.3142F)
        );

        PartDefinition spirit_wisp_4_part = spirit_core_lower.addOrReplaceChild(
            "spirit_wisp_4_part",
            CubeListBuilder.create()
                .texOffs(35, 74).addBox(-0.5F, -2.5F, -0.5F, 1.0F, 5.0F, 1.0F, new CubeDeformation(-0.22F))
            , PartPose.offsetAndRotation(5.0F, 16.0F, 2.5F, 0.2443F, 0.4189F, -0.3142F)
        );

        PartDefinition skirt_front_1 = pelvis.addOrReplaceChild(
            "skirt_front_1",
            CubeListBuilder.create()
                .texOffs(218, 24).addBox(-3.0F, 0.0F, -0.5F, 6.0F, 11.0F, 1.0F)
                .texOffs(130, 81).addBox(-1.0F, 2.0F, -1.3F, 2.0F, 3.0F, 1.0F)
                .texOffs(15, 74).addBox(-0.5F, 5.0F, -1.2F, 1.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 1.5F, -3.5F, -0.1222F, 0.0F, 0.0F)
        );

        PartDefinition skirt_front_2 = skirt_front_1.addOrReplaceChild(
            "skirt_front_2",
            CubeListBuilder.create()
                .texOffs(84, 24).addBox(-3.5F, 0.0F, -0.5F, 7.0F, 13.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, -0.0873F, 0.0F, 0.0F)
        );

        PartDefinition skirt_side_right_1 = pelvis.addOrReplaceChild(
            "skirt_side_right_1",
            CubeListBuilder.create()
                .texOffs(98, 1).addBox(-0.6F, 0.0F, -3.5F, 1.0F, 13.0F, 7.0F)
            , PartPose.offsetAndRotation(-4.2F, 1.0F, 0.0F, 0.0698F, 0.1396F, 0.2443F)
        );

        PartDefinition hip_drape_right_part = skirt_side_right_1.addOrReplaceChild(
            "hip_drape_right_part",
            CubeListBuilder.create()
                .texOffs(44, 24).addBox(-0.8F, 0.0F, -2.5F, 1.0F, 10.0F, 5.0F)
            , PartPose.offsetAndRotation(-0.6F, 0.0F, 0.0F, 0.0F, 0.0F, 0.1396F)
        );

        PartDefinition skirt_side_right_2 = skirt_side_right_1.addOrReplaceChild(
            "skirt_side_right_2",
            CubeListBuilder.create()
                .texOffs(41, 1).addBox(-0.5F, 0.0F, -4.0F, 1.0F, 13.0F, 8.0F)
            , PartPose.offsetAndRotation(-0.1F, 13.0F, 0.0F, 0.1047F, 0.0F, 0.1396F)
        );

        PartDefinition skirt_side_left_1 = pelvis.addOrReplaceChild(
            "skirt_side_left_1",
            CubeListBuilder.create()
                .texOffs(81, 1).addBox(-0.4F, 0.0F, -3.5F, 1.0F, 13.0F, 7.0F)
            , PartPose.offsetAndRotation(4.2F, 1.0F, 0.0F, 0.0698F, -0.1396F, -0.2443F)
        );

        PartDefinition hip_drape_left_part = skirt_side_left_1.addOrReplaceChild(
            "hip_drape_left_part",
            CubeListBuilder.create()
                .texOffs(31, 24).addBox(-0.2F, 0.0F, -2.5F, 1.0F, 10.0F, 5.0F)
            , PartPose.offsetAndRotation(0.6F, 0.0F, 0.0F, 0.0F, 0.0F, -0.1396F)
        );

        PartDefinition skirt_side_left_2 = skirt_side_left_1.addOrReplaceChild(
            "skirt_side_left_2",
            CubeListBuilder.create()
                .texOffs(22, 1).addBox(-0.5F, 0.0F, -4.0F, 1.0F, 13.0F, 8.0F)
            , PartPose.offsetAndRotation(0.1F, 13.0F, 0.0F, 0.1047F, 0.0F, -0.1396F)
        );

        PartDefinition skirt_back_1 = pelvis.addOrReplaceChild(
            "skirt_back_1",
            CubeListBuilder.create()
                .texOffs(197, 24).addBox(-4.5F, 0.0F, -0.2F, 9.0F, 11.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 1.0F, 3.2F, 0.1745F, 0.0F, 0.0F)
        );

        PartDefinition skirt_back_2 = skirt_back_1.addOrReplaceChild(
            "skirt_back_2",
            CubeListBuilder.create()
                .texOffs(43, 40).addBox(-5.5F, 0.0F, -0.5F, 11.0F, 10.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.3F, 0.1396F, 0.0F, 0.0F)
        );

        PartDefinition skirt_back_3 = skirt_back_2.addOrReplaceChild(
            "skirt_back_3",
            CubeListBuilder.create()
                .texOffs(228, 40).addBox(-4.5F, 0.0F, -0.5F, 9.0F, 9.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, 0.1047F, 0.0F, 0.0F)
        );

        PartDefinition back_tail_r_part = skirt_back_3.addOrReplaceChild(
            "back_tail_r_part",
            CubeListBuilder.create()
                .texOffs(37, 64).addBox(-3.7F, -1.0F, -0.5F, 4.0F, 8.0F, 1.0F)
            , PartPose.offsetAndRotation(-4.5F, 0.0F, 0.0F, 0.0873F, -0.2443F, 0.1745F)
        );

        PartDefinition back_tail_l_part = skirt_back_3.addOrReplaceChild(
            "back_tail_l_part",
            CubeListBuilder.create()
                .texOffs(26, 64).addBox(-0.3F, -1.0F, -0.5F, 4.0F, 8.0F, 1.0F)
            , PartPose.offsetAndRotation(4.5F, 0.0F, 0.0F, 0.0873F, 0.2443F, -0.1745F)
        );

        PartDefinition torso = pelvis.addOrReplaceChild(
            "torso",
            CubeListBuilder.create()
                .texOffs(166, 24).addBox(-4.5F, -6.0F, -3.0F, 9.0F, 6.0F, 6.0F)
                .texOffs(115, 1).addBox(-6.5F, -16.0F, -3.5F, 13.0F, 10.0F, 7.0F)
                .texOffs(43, 53).addBox(-3.5F, -16.0F, -4.2F, 7.0F, 9.0F, 1.0F)
                .texOffs(85, 81).addBox(-1.5F, -11.5F, -5.4F, 3.0F, 3.0F, 1.0F)
            , PartPose.offset(0.0F, -1.0F, 0.0F)
        );

        PartDefinition lapel_outer_r_part = torso.addOrReplaceChild(
            "lapel_outer_r_part",
            CubeListBuilder.create()
                .texOffs(151, 24).addBox(-6.0F, -6.0F, -0.5F, 6.0F, 12.0F, 1.0F)
            , PartPose.offsetAndRotation(-0.5F, -8.0F, -4.3F, 0.0873F, 0.2443F, -0.0873F)
        );

        PartDefinition lapel_outer_l_part = torso.addOrReplaceChild(
            "lapel_outer_l_part",
            CubeListBuilder.create()
                .texOffs(136, 24).addBox(0.0F, -6.0F, -0.5F, 6.0F, 12.0F, 1.0F)
            , PartPose.offsetAndRotation(0.5F, -8.0F, -4.3F, 0.0873F, -0.2443F, 0.0873F)
        );

        PartDefinition collar_trim_r_part = torso.addOrReplaceChild(
            "collar_trim_r_part",
            CubeListBuilder.create()
                .texOffs(73, 64).addBox(-2.0F, -7.0F, -0.5F, 2.0F, 8.0F, 1.0F, new CubeDeformation(-0.12F))
            , PartPose.offsetAndRotation(-0.5F, -9.0F, -4.7F, 0.1047F, 0.2094F, -0.4189F)
        );

        PartDefinition collar_trim_l_part = torso.addOrReplaceChild(
            "collar_trim_l_part",
            CubeListBuilder.create()
                .texOffs(66, 64).addBox(0.0F, -7.0F, -0.5F, 2.0F, 8.0F, 1.0F, new CubeDeformation(-0.12F))
            , PartPose.offsetAndRotation(0.5F, -9.0F, -4.7F, 0.1047F, -0.2094F, 0.4189F)
        );

        PartDefinition chest_lotus_frame_r_part = torso.addOrReplaceChild(
            "chest_lotus_frame_r_part",
            CubeListBuilder.create()
                .texOffs(156, 81).addBox(-1.0F, -2.8F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.15F))
            , PartPose.offsetAndRotation(-1.2F, -9.2F, -4.8F, 0.0F, 0.1745F, -0.4189F)
        );

        PartDefinition chest_lotus_frame_l_part = torso.addOrReplaceChild(
            "chest_lotus_frame_l_part",
            CubeListBuilder.create()
                .texOffs(151, 81).addBox(0.0F, -2.8F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.15F))
            , PartPose.offsetAndRotation(1.2F, -9.2F, -4.8F, 0.0F, -0.1745F, 0.4189F)
        );

        PartDefinition chest_lotus_jade_bot_part = torso.addOrReplaceChild(
            "chest_lotus_jade_bot_part",
            CubeListBuilder.create()
                .texOffs(85, 87).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(0.0F, -8.2F, -4.8F, 0.0F, 0.0F, 0.7854F)
        );

        PartDefinition high_collar_back_part = torso.addOrReplaceChild(
            "high_collar_back_part",
            CubeListBuilder.create()
                .texOffs(167, 64).addBox(-4.5F, -5.0F, -0.5F, 9.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -15.5F, 3.3F, -0.3142F, 0.0F, 0.0F)
        );

        PartDefinition high_collar_r_part = torso.addOrReplaceChild(
            "high_collar_r_part",
            CubeListBuilder.create()
                .texOffs(75, 53).addBox(-0.5F, -4.0F, -3.0F, 1.0F, 4.0F, 6.0F)
            , PartPose.offsetAndRotation(-4.1F, -15.5F, 0.5F, 0.0F, 0.0F, -0.3491F)
        );

        PartDefinition high_collar_l_part = torso.addOrReplaceChild(
            "high_collar_l_part",
            CubeListBuilder.create()
                .texOffs(60, 53).addBox(-0.5F, -4.0F, -3.0F, 1.0F, 4.0F, 6.0F)
            , PartPose.offsetAndRotation(4.1F, -15.5F, 0.5F, 0.0F, 0.0F, 0.3491F)
        );

        PartDefinition cloud_yoke_front_part = torso.addOrReplaceChild(
            "cloud_yoke_front_part",
            CubeListBuilder.create()
                .texOffs(208, 81).addBox(-6.0F, -1.0F, -0.5F, 12.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -15.0F, -3.7F, 0.1745F, 0.0F, 0.0F)
        );

        PartDefinition cloud_yoke_back_part = torso.addOrReplaceChild(
            "cloud_yoke_back_part",
            CubeListBuilder.create()
                .texOffs(181, 81).addBox(-6.0F, -1.0F, -0.5F, 12.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -15.0F, 3.7F, -0.1745F, 0.0F, 0.0F)
        );

        PartDefinition cloud_mantle_right_in_part = torso.addOrReplaceChild(
            "cloud_mantle_right_in_part",
            CubeListBuilder.create()
                .texOffs(201, 40).addBox(-4.5F, -1.0F, -4.0F, 5.0F, 2.0F, 8.0F)
            , PartPose.offsetAndRotation(-6.0F, -15.0F, 0.0F, 0.0F, 0.0F, 0.2094F)
        );

        PartDefinition cloud_mantle_right_wing_part = torso.addOrReplaceChild(
            "cloud_mantle_right_wing_part",
            CubeListBuilder.create()
                .texOffs(1, 64).addBox(-4.7F, -1.0F, -3.5F, 5.0F, 2.0F, 7.0F)
            , PartPose.offsetAndRotation(-9.8F, -15.5F, 0.0F, 0.0F, 0.0F, 0.4189F)
        );

        PartDefinition cloud_jade_right_part = torso.addOrReplaceChild(
            "cloud_jade_right_part",
            CubeListBuilder.create()
                .texOffs(30, 87).addBox(-3.2F, -1.5F, -1.0F, 2.0F, 1.0F, 2.0F)
            , PartPose.offsetAndRotation(-9.8F, -15.5F, 0.0F, 0.0F, 0.0F, 0.4189F)
        );

        PartDefinition cloud_lappet_right_part = torso.addOrReplaceChild(
            "cloud_lappet_right_part",
            CubeListBuilder.create()
                .texOffs(22, 53).addBox(-3.5F, 0.0F, -3.0F, 4.0F, 4.0F, 6.0F)
            , PartPose.offsetAndRotation(-8.0F, -14.5F, 0.0F, 0.0F, 0.0F, -0.3142F)
        );

        PartDefinition cloud_scroll_tip_right_part = torso.addOrReplaceChild(
            "cloud_scroll_tip_right_part",
            CubeListBuilder.create()
                .texOffs(242, 64).addBox(-1.5F, -2.5F, -1.5F, 2.0F, 3.0F, 3.0F, new CubeDeformation(-0.16F))
            , PartPose.offsetAndRotation(-13.5F, -16.5F, 0.0F, 0.0F, 0.0F, -0.4887F)
        );

        PartDefinition cloud_jade_drop_right_part = torso.addOrReplaceChild(
            "cloud_jade_drop_right_part",
            CubeListBuilder.create()
                .texOffs(166, 81).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(-12.0F, -14.0F, -3.7F, -0.1396F, 0.0F, 0.1745F)
        );

        PartDefinition cloud_mantle_left_in_part = torso.addOrReplaceChild(
            "cloud_mantle_left_in_part",
            CubeListBuilder.create()
                .texOffs(174, 40).addBox(-0.5F, -1.0F, -4.0F, 5.0F, 2.0F, 8.0F)
            , PartPose.offsetAndRotation(6.0F, -15.0F, 0.0F, 0.0F, 0.0F, -0.2094F)
        );

        PartDefinition cloud_mantle_left_wing_part = torso.addOrReplaceChild(
            "cloud_mantle_left_wing_part",
            CubeListBuilder.create()
                .texOffs(220, 53).addBox(-0.3F, -1.0F, -3.5F, 5.0F, 2.0F, 7.0F)
            , PartPose.offsetAndRotation(9.8F, -15.5F, 0.0F, 0.0F, 0.0F, -0.4189F)
        );

        PartDefinition cloud_jade_left_part = torso.addOrReplaceChild(
            "cloud_jade_left_part",
            CubeListBuilder.create()
                .texOffs(21, 87).addBox(1.2F, -1.5F, -1.0F, 2.0F, 1.0F, 2.0F)
            , PartPose.offsetAndRotation(9.8F, -15.5F, 0.0F, 0.0F, 0.0F, -0.4189F)
        );

        PartDefinition cloud_lappet_left_part = torso.addOrReplaceChild(
            "cloud_lappet_left_part",
            CubeListBuilder.create()
                .texOffs(1, 53).addBox(-0.5F, 0.0F, -3.0F, 4.0F, 4.0F, 6.0F)
            , PartPose.offsetAndRotation(8.0F, -14.5F, 0.0F, 0.0F, 0.0F, 0.3142F)
        );

        PartDefinition cloud_scroll_tip_left_part = torso.addOrReplaceChild(
            "cloud_scroll_tip_left_part",
            CubeListBuilder.create()
                .texOffs(231, 64).addBox(-0.5F, -2.5F, -1.5F, 2.0F, 3.0F, 3.0F, new CubeDeformation(-0.16F))
            , PartPose.offsetAndRotation(13.5F, -16.5F, 0.0F, 0.0F, 0.0F, 0.4887F)
        );

        PartDefinition cloud_jade_drop_left_part = torso.addOrReplaceChild(
            "cloud_jade_drop_left_part",
            CubeListBuilder.create()
                .texOffs(161, 81).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(12.0F, -14.0F, -3.7F, -0.1396F, 0.0F, -0.1745F)
        );

        PartDefinition head = torso.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(205, 64).addBox(-1.5F, -2.0F, -1.5F, 3.0F, 3.0F, 3.0F)
                .texOffs(57, 24).addBox(-3.0F, -8.5F, -3.5F, 6.0F, 7.0F, 7.0F)
                .texOffs(114, 40).addBox(-3.5F, -9.5F, -4.0F, 7.0F, 2.0F, 8.0F)
            , PartPose.offset(0.0F, -16.5F, 0.0F)
        );

        PartDefinition mask_brow_r_part = head.addOrReplaceChild(
            "mask_brow_r_part",
            CubeListBuilder.create()
                .texOffs(192, 87).addBox(-3.0F, -0.6F, -0.5F, 3.0F, 1.0F, 1.0F, new CubeDeformation(-0.16F))
            , PartPose.offsetAndRotation(-0.2F, -6.1F, -3.9F, 0.1396F, 0.2793F, 0.2094F)
        );

        PartDefinition mask_brow_l_part = head.addOrReplaceChild(
            "mask_brow_l_part",
            CubeListBuilder.create()
                .texOffs(183, 87).addBox(0.0F, -0.6F, -0.5F, 3.0F, 1.0F, 1.0F, new CubeDeformation(-0.16F))
            , PartPose.offsetAndRotation(0.2F, -6.1F, -3.9F, 0.1396F, -0.2793F, -0.2094F)
        );

        PartDefinition hair_lock_r_part = head.addOrReplaceChild(
            "hair_lock_r_part",
            CubeListBuilder.create()
                .texOffs(182, 53).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 9.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(-2.9F, -8.0F, -3.1F, 0.0698F, 0.1745F, 0.1047F)
        );

        PartDefinition hair_lock_l_part = head.addOrReplaceChild(
            "hair_lock_l_part",
            CubeListBuilder.create()
                .texOffs(177, 53).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 9.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(2.9F, -8.0F, -3.1F, 0.0698F, -0.1745F, -0.1047F)
        );

        PartDefinition hair_back_1 = head.addOrReplaceChild(
            "hair_back_1",
            CubeListBuilder.create()
                .texOffs(68, 40).addBox(-3.0F, -1.0F, -0.5F, 6.0F, 10.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -5.0F, 3.5F, 0.1745F, 0.0F, 0.0F)
        );

        PartDefinition hair_back_2 = hair_back_1.addOrReplaceChild(
            "hair_back_2",
            CubeListBuilder.create()
                .texOffs(103, 53).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 9.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, 0.1396F, 0.0F, 0.0F)
        );

        PartDefinition hair_crown = head.addOrReplaceChild(
            "hair_crown",
            CubeListBuilder.create()
                .texOffs(218, 64).addBox(-1.5F, -3.0F, -1.5F, 3.0F, 3.0F, 3.0F)
                .texOffs(188, 64).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 2.0F, 4.0F)
                .texOffs(92, 87).addBox(-1.0F, -3.7F, -3.0F, 2.0F, 2.0F, 1.0F, new CubeDeformation(-0.12F))
                .texOffs(104, 87).addBox(-5.5F, -2.3F, -0.5F, 11.0F, 1.0F, 1.0F, new CubeDeformation(-0.2F))
                .texOffs(103, 81).addBox(-6.8F, -2.8F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.3F))
                .texOffs(94, 81).addBox(4.8F, -2.8F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.3F))
            , PartPose.offset(0.0F, -9.0F, 0.0F)
        );

        PartDefinition crown_crest_c_part = hair_crown.addOrReplaceChild(
            "crown_crest_c_part",
            CubeListBuilder.create()
                .texOffs(80, 64).addBox(-0.5F, -3.5F, -2.0F, 1.0F, 4.0F, 4.0F)
            , PartPose.offsetAndRotation(0.0F, -2.0F, -0.5F, 0.1745F, 0.0F, 0.0F)
        );

        PartDefinition crown_prong_r_part = hair_crown.addOrReplaceChild(
            "crown_prong_r_part",
            CubeListBuilder.create()
                .texOffs(8, 74).addBox(-0.6F, -4.0F, -1.0F, 1.0F, 4.0F, 2.0F, new CubeDeformation(-0.15F))
            , PartPose.offsetAndRotation(-2.0F, -1.0F, 0.0F, 0.0F, 0.0F, -0.2793F)
        );

        PartDefinition crown_prong_l_part = hair_crown.addOrReplaceChild(
            "crown_prong_l_part",
            CubeListBuilder.create()
                .texOffs(1, 74).addBox(-0.4F, -4.0F, -1.0F, 1.0F, 4.0F, 2.0F, new CubeDeformation(-0.15F))
            , PartPose.offsetAndRotation(2.0F, -1.0F, 0.0F, 0.0F, 0.0F, 0.2793F)
        );

        PartDefinition ribbon_r_1 = hair_crown.addOrReplaceChild(
            "ribbon_r_1",
            CubeListBuilder.create()
                .texOffs(15, 40).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 11.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(-2.6F, -1.0F, 1.8F, 0.2793F, 0.4189F, 0.7679F)
        );

        PartDefinition ribbon_r_2 = ribbon_r_1.addOrReplaceChild(
            "ribbon_r_2",
            CubeListBuilder.create()
                .texOffs(22, 40).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 11.0F, 1.0F, new CubeDeformation(-0.22F))
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.2094F, -0.2443F, -0.2793F)
        );

        PartDefinition ribbon_r_3 = ribbon_r_2.addOrReplaceChild(
            "ribbon_r_3",
            CubeListBuilder.create()
                .texOffs(29, 40).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 11.0F, 1.0F, new CubeDeformation(-0.24F))
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, -0.1396F, 0.2443F, -0.2094F)
        );

        PartDefinition ribbon_r_4 = ribbon_r_3.addOrReplaceChild(
            "ribbon_r_4",
            CubeListBuilder.create()
                .texOffs(36, 40).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 11.0F, 1.0F, new CubeDeformation(-0.26F))
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.2443F, -0.2094F, 0.3142F)
        );

        PartDefinition ribbon_l_1 = hair_crown.addOrReplaceChild(
            "ribbon_l_1",
            CubeListBuilder.create()
                .texOffs(242, 24).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 11.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(2.6F, -1.0F, 1.8F, 0.2793F, -0.4189F, -0.7679F)
        );

        PartDefinition ribbon_l_2 = ribbon_l_1.addOrReplaceChild(
            "ribbon_l_2",
            CubeListBuilder.create()
                .texOffs(249, 24).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 11.0F, 1.0F, new CubeDeformation(-0.22F))
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.2094F, 0.2443F, 0.2793F)
        );

        PartDefinition ribbon_l_3 = ribbon_l_2.addOrReplaceChild(
            "ribbon_l_3",
            CubeListBuilder.create()
                .texOffs(1, 40).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 11.0F, 1.0F, new CubeDeformation(-0.24F))
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, -0.1396F, -0.2443F, 0.2094F)
        );

        PartDefinition ribbon_l_4 = ribbon_l_3.addOrReplaceChild(
            "ribbon_l_4",
            CubeListBuilder.create()
                .texOffs(8, 40).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 11.0F, 1.0F, new CubeDeformation(-0.26F))
            , PartPose.offsetAndRotation(0.0F, 11.0F, 0.0F, 0.2443F, 0.2094F, -0.3142F)
        );

        PartDefinition right_arm = torso.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create()
                .texOffs(227, 1).addBox(-2.0F, 0.0F, -2.5F, 4.0F, 10.0F, 5.0F)
                .texOffs(57, 64).addBox(-1.5F, 1.5F, -3.0F, 3.0F, 8.0F, 1.0F)
            , PartPose.offsetAndRotation(-8.2F, -13.0F, 0.0F, -0.1396F, 0.1047F, 0.2094F)
        );

        PartDefinition right_forearm = right_arm.addOrReplaceChild(
            "right_forearm",
            CubeListBuilder.create()
                .texOffs(96, 40).addBox(-1.5F, 2.0F, -1.5F, 3.0F, 8.0F, 3.0F)
                .texOffs(72, 81).addBox(-1.5F, 6.0F, -1.5F, 3.0F, 1.0F, 3.0F, new CubeDeformation(0.14F))
                .texOffs(144, 74).addBox(-1.0F, 10.0F, -1.0F, 2.0F, 3.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, -0.4538F, 0.2094F, -0.0698F)
        );

        PartDefinition right_sleeve_drape = right_forearm.addOrReplaceChild(
            "right_sleeve_drape",
            CubeListBuilder.create()
                .texOffs(175, 1).addBox(-1.5F, -0.5F, -1.0F, 3.0F, 11.0F, 6.0F)
            , PartPose.offsetAndRotation(0.0F, 1.5F, 0.5F, 0.1745F, 0.0F, 0.1047F)
        );

        PartDefinition r_wide_sleeve_inner_part = right_sleeve_drape.addOrReplaceChild(
            "r_wide_sleeve_inner_part",
            CubeListBuilder.create()
                .texOffs(16, 24).addBox(-1.0F, 0.0F, -2.5F, 2.0F, 10.0F, 5.0F)
            , PartPose.offsetAndRotation(0.0F, 3.5F, 2.5F, 0.1047F, 0.0F, 0.0698F)
        );

        PartDefinition r_wide_sleeve_tip_part = right_sleeve_drape.addOrReplaceChild(
            "r_wide_sleeve_tip_part",
            CubeListBuilder.create()
                .texOffs(114, 24).addBox(-0.5F, 0.0F, -2.5F, 1.0F, 9.0F, 5.0F)
            , PartPose.offsetAndRotation(0.0F, 8.0F, 3.8F, 0.1396F, 0.0F, 0.1047F)
        );

        PartDefinition weapon_main = right_forearm.addOrReplaceChild(
            "weapon_main",
            CubeListBuilder.create()
                .texOffs(26, 81).addBox(-0.5F, 13.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.26F))
                .texOffs(171, 81).addBox(-0.5F, 10.0F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.22F))
                .texOffs(112, 81).addBox(-1.0F, 8.5F, -1.0F, 2.0F, 2.0F, 2.0F, new CubeDeformation(-0.1F))
                .texOffs(109, 40).addBox(-0.5F, -1.5F, -0.5F, 1.0F, 10.0F, 1.0F, new CubeDeformation(0.1F))
                .texOffs(96, 91).addBox(-0.5F, 3.0F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.18F))
                .texOffs(46, 81).addBox(-2.0F, -3.5F, -1.0F, 4.0F, 2.0F, 2.0F)
                .texOffs(124, 74).addBox(-1.0F, -4.0F, -1.5F, 2.0F, 2.0F, 3.0F, new CubeDeformation(-0.24F))
                .texOffs(127, 24).addBox(-1.5F, -16.0F, -0.5F, 3.0F, 13.0F, 1.0F, new CubeDeformation(0.06F))
                .texOffs(233, 24).addBox(-1.5F, -26.0F, -0.5F, 3.0F, 11.0F, 1.0F, new CubeDeformation(-0.04F))
                .texOffs(170, 53).addBox(-1.0F, -34.0F, -0.5F, 2.0F, 9.0F, 1.0F, new CubeDeformation(0.08F))
                .texOffs(133, 64).addBox(-1.0F, -39.0F, -0.5F, 2.0F, 6.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(21, 81).addBox(-0.5F, -42.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.12F))
            , PartPose.offsetAndRotation(0.0F, 11.5F, -0.5F, 1.9199F, 0.3142F, 0.2793F)
        );

        PartDefinition jian_lotus_r1_part = weapon_main.addOrReplaceChild(
            "jian_lotus_r1_part",
            CubeListBuilder.create()
                .texOffs(48, 87).addBox(-3.0F, -1.5F, -0.5F, 3.0F, 2.0F, 1.0F, new CubeDeformation(-0.08F))
            , PartPose.offsetAndRotation(-1.5F, -2.5F, 0.0F, 0.0F, 0.0F, 0.4887F)
        );

        PartDefinition jian_lotus_l1_part = weapon_main.addOrReplaceChild(
            "jian_lotus_l1_part",
            CubeListBuilder.create()
                .texOffs(39, 87).addBox(0.0F, -1.5F, -0.5F, 3.0F, 2.0F, 1.0F, new CubeDeformation(-0.08F))
            , PartPose.offsetAndRotation(1.5F, -2.5F, 0.0F, 0.0F, 0.0F, -0.4887F)
        );

        PartDefinition jian_lotus_r2_part = weapon_main.addOrReplaceChild(
            "jian_lotus_r2_part",
            CubeListBuilder.create()
                .texOffs(144, 81).addBox(-1.5F, -3.0F, -0.5F, 2.0F, 3.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(-4.0F, -3.5F, 0.0F, 0.0F, 0.0F, 0.2094F)
        );

        PartDefinition jian_lotus_l2_part = weapon_main.addOrReplaceChild(
            "jian_lotus_l2_part",
            CubeListBuilder.create()
                .texOffs(137, 81).addBox(-0.5F, -3.0F, -0.5F, 2.0F, 3.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(4.0F, -3.5F, 0.0F, 0.0F, 0.0F, -0.2094F)
        );

        PartDefinition left_arm = torso.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create()
                .texOffs(208, 1).addBox(-2.0F, 0.0F, -2.5F, 4.0F, 10.0F, 5.0F)
                .texOffs(48, 64).addBox(-1.5F, 1.5F, -3.0F, 3.0F, 8.0F, 1.0F)
            , PartPose.offsetAndRotation(8.2F, -13.0F, 0.0F, -0.4887F, -0.2793F, -0.2443F)
        );

        PartDefinition left_forearm = left_arm.addOrReplaceChild(
            "left_forearm",
            CubeListBuilder.create()
                .texOffs(83, 40).addBox(-1.5F, 2.0F, -1.5F, 3.0F, 8.0F, 3.0F)
                .texOffs(59, 81).addBox(-1.5F, 6.0F, -1.5F, 3.0F, 1.0F, 3.0F, new CubeDeformation(0.14F))
                .texOffs(135, 74).addBox(-1.0F, 10.0F, -1.0F, 2.0F, 3.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, -0.6632F, -0.384F, 0.1396F)
        );

        PartDefinition left_sleeve_drape = left_forearm.addOrReplaceChild(
            "left_sleeve_drape",
            CubeListBuilder.create()
                .texOffs(156, 1).addBox(-1.5F, -0.5F, -1.0F, 3.0F, 11.0F, 6.0F)
            , PartPose.offsetAndRotation(0.0F, 1.5F, 0.5F, 0.1745F, 0.0F, -0.1047F)
        );

        PartDefinition l_wide_sleeve_inner_part = left_sleeve_drape.addOrReplaceChild(
            "l_wide_sleeve_inner_part",
            CubeListBuilder.create()
                .texOffs(1, 24).addBox(-1.0F, 0.0F, -2.5F, 2.0F, 10.0F, 5.0F)
            , PartPose.offsetAndRotation(0.0F, 3.5F, 2.5F, 0.1047F, 0.0F, -0.0698F)
        );

        PartDefinition l_wide_sleeve_tip_part = left_sleeve_drape.addOrReplaceChild(
            "l_wide_sleeve_tip_part",
            CubeListBuilder.create()
                .texOffs(101, 24).addBox(-0.5F, 0.0F, -2.5F, 1.0F, 9.0F, 5.0F)
            , PartPose.offsetAndRotation(0.0F, 8.0F, 3.8F, 0.1396F, 0.0F, -0.1047F)
        );

        PartDefinition l_sword_fingers_part = left_forearm.addOrReplaceChild(
            "l_sword_fingers_part",
            CubeListBuilder.create()
                .texOffs(176, 81).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.12F))
            , PartPose.offsetAndRotation(0.0F, 13.0F, -1.0F, -0.3142F, 0.0F, 0.0F)
        );

        PartDefinition l_finger_aura_part = left_forearm.addOrReplaceChild(
            "l_finger_aura_part",
            CubeListBuilder.create()
                .texOffs(99, 87).addBox(-0.5F, 2.0F, -1.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.26F))
            , PartPose.offsetAndRotation(0.0F, 13.0F, -1.0F, -0.3142F, 0.0F, 0.0F)
        );

        PartDefinition sword_box = torso.addOrReplaceChild(
            "sword_box",
            CubeListBuilder.create()
                .texOffs(60, 1).addBox(-3.5F, -8.0F, -1.5F, 7.0F, 17.0F, 3.0F)
                .texOffs(201, 1).addBox(-4.0F, -6.5F, -1.0F, 1.0F, 14.0F, 2.0F)
                .texOffs(194, 1).addBox(3.0F, -6.5F, -1.0F, 1.0F, 14.0F, 2.0F)
                .texOffs(140, 64).addBox(-4.5F, -9.5F, -2.0F, 9.0F, 2.0F, 4.0F)
                .texOffs(31, 81).addBox(-2.5F, -11.5F, -1.0F, 5.0F, 2.0F, 2.0F)
                .texOffs(235, 81).addBox(-2.5F, -8.0F, -1.0F, 5.0F, 1.0F, 2.0F)
                .texOffs(90, 74).addBox(-4.0F, 8.5F, -1.5F, 8.0F, 2.0F, 3.0F)
                .texOffs(12, 87).addBox(-1.5F, 10.5F, -0.5F, 3.0F, 2.0F, 1.0F)
                .texOffs(65, 74).addBox(-4.0F, -4.5F, -2.0F, 8.0F, 1.0F, 4.0F, new CubeDeformation(-0.12F))
                .texOffs(40, 74).addBox(-4.0F, 4.5F, -2.0F, 8.0F, 1.0F, 4.0F, new CubeDeformation(-0.12F))
                .texOffs(113, 74).addBox(-2.0F, -1.5F, 1.1F, 4.0F, 4.0F, 1.0F, new CubeDeformation(-0.12F))
            , PartPose.offsetAndRotation(0.0F, -9.0F, 7.0F, -0.0698F, 0.0F, -0.0873F)
        );

        PartDefinition sword_ring = torso.addOrReplaceChild(
            "sword_ring",
            CubeListBuilder.create()
            , PartPose.offset(0.0F, -9.5F, 11.5F)
        );

        PartDefinition bagua_halo_arc_0_part = sword_ring.addOrReplaceChild(
            "bagua_halo_arc_0_part",
            CubeListBuilder.create()
                .texOffs(153, 74).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(-14.49F, -3.88F, -0.8F, 0.0F, 0.0F, 0.2618F)
        );

        PartDefinition bagua_halo_arc_1_part = sword_ring.addOrReplaceChild(
            "bagua_halo_arc_1_part",
            CubeListBuilder.create()
                .texOffs(158, 74).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(-10.61F, -10.61F, -0.8F, 0.0F, 0.0F, 0.7854F)
        );

        PartDefinition bagua_halo_arc_2_part = sword_ring.addOrReplaceChild(
            "bagua_halo_arc_2_part",
            CubeListBuilder.create()
                .texOffs(173, 74).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(-3.88F, -14.49F, -0.8F, 0.0F, 0.0F, 1.309F)
        );

        PartDefinition bagua_halo_arc_3_part = sword_ring.addOrReplaceChild(
            "bagua_halo_arc_3_part",
            CubeListBuilder.create()
                .texOffs(178, 74).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(3.88F, -14.49F, -0.8F, 0.0F, 0.0F, 1.8326F)
        );

        PartDefinition bagua_halo_arc_4_part = sword_ring.addOrReplaceChild(
            "bagua_halo_arc_4_part",
            CubeListBuilder.create()
                .texOffs(183, 74).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(10.61F, -10.61F, -0.8F, 0.0F, 0.0F, 2.3562F)
        );

        PartDefinition bagua_halo_arc_5_part = sword_ring.addOrReplaceChild(
            "bagua_halo_arc_5_part",
            CubeListBuilder.create()
                .texOffs(188, 74).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(14.49F, -3.88F, -0.8F, 0.0F, 0.0F, 2.8798F)
        );

        PartDefinition bagua_halo_arc_6_part = sword_ring.addOrReplaceChild(
            "bagua_halo_arc_6_part",
            CubeListBuilder.create()
                .texOffs(193, 74).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(14.49F, 3.88F, -0.8F, 0.0F, 0.0F, 3.4034F)
        );

        PartDefinition bagua_halo_arc_7_part = sword_ring.addOrReplaceChild(
            "bagua_halo_arc_7_part",
            CubeListBuilder.create()
                .texOffs(198, 74).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(10.61F, 10.61F, -0.8F, 0.0F, 0.0F, 3.927F)
        );

        PartDefinition bagua_halo_arc_8_part = sword_ring.addOrReplaceChild(
            "bagua_halo_arc_8_part",
            CubeListBuilder.create()
                .texOffs(203, 74).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(3.88F, 14.49F, -0.8F, 0.0F, 0.0F, 4.4506F)
        );

        PartDefinition bagua_halo_arc_9_part = sword_ring.addOrReplaceChild(
            "bagua_halo_arc_9_part",
            CubeListBuilder.create()
                .texOffs(208, 74).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(-3.88F, 14.49F, -0.8F, 0.0F, 0.0F, 4.9742F)
        );

        PartDefinition bagua_halo_arc_10_part = sword_ring.addOrReplaceChild(
            "bagua_halo_arc_10_part",
            CubeListBuilder.create()
                .texOffs(163, 74).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(-10.61F, 10.61F, -0.8F, 0.0F, 0.0F, 5.4978F)
        );

        PartDefinition bagua_halo_arc_11_part = sword_ring.addOrReplaceChild(
            "bagua_halo_arc_11_part",
            CubeListBuilder.create()
                .texOffs(168, 74).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.2F))
            , PartPose.offsetAndRotation(-14.49F, 3.88F, -0.8F, 0.0F, 0.0F, 6.0214F)
        );

        PartDefinition bagua_halo_node_0_part = sword_ring.addOrReplaceChild(
            "bagua_halo_node_0_part",
            CubeListBuilder.create()
                .texOffs(57, 87).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F, new CubeDeformation(-0.24F))
            , PartPose.offsetAndRotation(-15.0F, 0.0F, -0.9F, 0.0F, 0.0F, 0.7854F)
        );

        PartDefinition bagua_halo_node_1_part = sword_ring.addOrReplaceChild(
            "bagua_halo_node_1_part",
            CubeListBuilder.create()
                .texOffs(64, 87).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F, new CubeDeformation(-0.24F))
            , PartPose.offsetAndRotation(0.0F, -15.0F, -0.9F, 0.0F, 0.0F, 0.7854F)
        );

        PartDefinition bagua_halo_node_2_part = sword_ring.addOrReplaceChild(
            "bagua_halo_node_2_part",
            CubeListBuilder.create()
                .texOffs(71, 87).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F, new CubeDeformation(-0.24F))
            , PartPose.offsetAndRotation(15.0F, 0.0F, -0.9F, 0.0F, 0.0F, 0.7854F)
        );

        PartDefinition bagua_halo_node_3_part = sword_ring.addOrReplaceChild(
            "bagua_halo_node_3_part",
            CubeListBuilder.create()
                .texOffs(78, 87).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F, new CubeDeformation(-0.24F))
            , PartPose.offsetAndRotation(0.0F, 15.0F, -0.9F, 0.0F, 0.0F, 0.7854F)
        );

        PartDefinition flying_sword_1 = sword_ring.addOrReplaceChild(
            "flying_sword_1",
            CubeListBuilder.create()
                .texOffs(41, 91).addBox(-0.5F, 4.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(218, 74).addBox(-0.5F, 0.5F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(129, 87).addBox(-1.5F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.06F))
                .texOffs(36, 91).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.16F))
                .texOffs(116, 53).addBox(-1.5F, -9.5F, -0.5F, 3.0F, 9.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(91, 64).addBox(-1.0F, -16.0F, -0.5F, 2.0F, 7.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(213, 74).addBox(-0.5F, -19.5F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.14F))
            , PartPose.offsetAndRotation(-7.52F, -16.9F, 0.1F, 0.0F, 0.0F, -0.4189F)
        );

        PartDefinition fs1_guard_r_part = flying_sword_1.addOrReplaceChild(
            "fs1_guard_r_part",
            CubeListBuilder.create()
                .texOffs(208, 87).addBox(-2.0F, -0.8F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(-1.2F, -0.2F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition fs1_guard_l_part = flying_sword_1.addOrReplaceChild(
            "fs1_guard_l_part",
            CubeListBuilder.create()
                .texOffs(201, 87).addBox(0.0F, -0.8F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(1.2F, -0.2F, 0.0F, 0.0F, 0.0F, -0.4538F)
        );

        PartDefinition flying_sword_2 = sword_ring.addOrReplaceChild(
            "flying_sword_2",
            CubeListBuilder.create()
                .texOffs(51, 91).addBox(-0.5F, 4.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(228, 74).addBox(-0.5F, 0.5F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(138, 87).addBox(-1.5F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.06F))
                .texOffs(46, 91).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.16F))
                .texOffs(125, 53).addBox(-1.5F, -9.5F, -0.5F, 3.0F, 9.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(98, 64).addBox(-1.0F, -16.0F, -0.5F, 2.0F, 7.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(223, 74).addBox(-0.5F, -19.5F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.14F))
            , PartPose.offsetAndRotation(7.52F, -16.9F, 0.1F, 0.0F, 0.0F, 0.4189F)
        );

        PartDefinition fs2_guard_r_part = flying_sword_2.addOrReplaceChild(
            "fs2_guard_r_part",
            CubeListBuilder.create()
                .texOffs(222, 87).addBox(-2.0F, -0.8F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(-1.2F, -0.2F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition fs2_guard_l_part = flying_sword_2.addOrReplaceChild(
            "fs2_guard_l_part",
            CubeListBuilder.create()
                .texOffs(215, 87).addBox(0.0F, -0.8F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(1.2F, -0.2F, 0.0F, 0.0F, 0.0F, -0.4538F)
        );

        PartDefinition flying_sword_3 = sword_ring.addOrReplaceChild(
            "flying_sword_3",
            CubeListBuilder.create()
                .texOffs(61, 91).addBox(-0.5F, 4.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(238, 74).addBox(-0.5F, 0.5F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(147, 87).addBox(-1.5F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.06F))
                .texOffs(56, 91).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.16F))
                .texOffs(134, 53).addBox(-1.5F, -9.5F, -0.5F, 3.0F, 9.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(105, 64).addBox(-1.0F, -16.0F, -0.5F, 2.0F, 7.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(233, 74).addBox(-0.5F, -19.5F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.14F))
            , PartPose.offsetAndRotation(-17.0F, -11.46F, 1.1F, 0.0F, 0.0F, -0.9774F)
        );

        PartDefinition fs3_guard_r_part = flying_sword_3.addOrReplaceChild(
            "fs3_guard_r_part",
            CubeListBuilder.create()
                .texOffs(236, 87).addBox(-2.0F, -0.8F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(-1.2F, -0.2F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition fs3_guard_l_part = flying_sword_3.addOrReplaceChild(
            "fs3_guard_l_part",
            CubeListBuilder.create()
                .texOffs(229, 87).addBox(0.0F, -0.8F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(1.2F, -0.2F, 0.0F, 0.0F, 0.0F, -0.4538F)
        );

        PartDefinition flying_sword_4 = sword_ring.addOrReplaceChild(
            "flying_sword_4",
            CubeListBuilder.create()
                .texOffs(71, 91).addBox(-0.5F, 4.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(248, 74).addBox(-0.5F, 0.5F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(156, 87).addBox(-1.5F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.06F))
                .texOffs(66, 91).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.16F))
                .texOffs(143, 53).addBox(-1.5F, -9.5F, -0.5F, 3.0F, 9.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(112, 64).addBox(-1.0F, -16.0F, -0.5F, 2.0F, 7.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(243, 74).addBox(-0.5F, -19.5F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.14F))
            , PartPose.offsetAndRotation(17.0F, -11.46F, 1.1F, 0.0F, 0.0F, 0.9774F)
        );

        PartDefinition fs4_guard_r_part = flying_sword_4.addOrReplaceChild(
            "fs4_guard_r_part",
            CubeListBuilder.create()
                .texOffs(1, 91).addBox(-2.0F, -0.8F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(-1.2F, -0.2F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition fs4_guard_l_part = flying_sword_4.addOrReplaceChild(
            "fs4_guard_l_part",
            CubeListBuilder.create()
                .texOffs(243, 87).addBox(0.0F, -0.8F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(1.2F, -0.2F, 0.0F, 0.0F, 0.0F, -0.4538F)
        );

        PartDefinition flying_sword_5 = sword_ring.addOrReplaceChild(
            "flying_sword_5",
            CubeListBuilder.create()
                .texOffs(81, 91).addBox(-0.5F, 4.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(6, 81).addBox(-0.5F, 0.5F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(165, 87).addBox(-1.5F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.06F))
                .texOffs(76, 91).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.16F))
                .texOffs(152, 53).addBox(-1.5F, -9.5F, -0.5F, 3.0F, 9.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(119, 64).addBox(-1.0F, -16.0F, -0.5F, 2.0F, 7.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(1, 81).addBox(-0.5F, -19.5F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.14F))
            , PartPose.offsetAndRotation(-21.49F, -0.75F, 2.1F, 0.0F, 0.0F, -1.5359F)
        );

        PartDefinition fs5_guard_r_part = flying_sword_5.addOrReplaceChild(
            "fs5_guard_r_part",
            CubeListBuilder.create()
                .texOffs(15, 91).addBox(-2.0F, -0.8F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(-1.2F, -0.2F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition fs5_guard_l_part = flying_sword_5.addOrReplaceChild(
            "fs5_guard_l_part",
            CubeListBuilder.create()
                .texOffs(8, 91).addBox(0.0F, -0.8F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(1.2F, -0.2F, 0.0F, 0.0F, 0.0F, -0.4538F)
        );

        PartDefinition flying_sword_6 = sword_ring.addOrReplaceChild(
            "flying_sword_6",
            CubeListBuilder.create()
                .texOffs(91, 91).addBox(-0.5F, 4.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(16, 81).addBox(-0.5F, 0.5F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(174, 87).addBox(-1.5F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F, new CubeDeformation(0.06F))
                .texOffs(86, 91).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.16F))
                .texOffs(161, 53).addBox(-1.5F, -9.5F, -0.5F, 3.0F, 9.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(126, 64).addBox(-1.0F, -16.0F, -0.5F, 2.0F, 7.0F, 1.0F, new CubeDeformation(-0.1F))
                .texOffs(11, 81).addBox(-0.5F, -19.5F, -0.5F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.14F))
            , PartPose.offsetAndRotation(21.49F, -0.75F, 2.1F, 0.0F, 0.0F, 1.5359F)
        );

        PartDefinition fs6_guard_r_part = flying_sword_6.addOrReplaceChild(
            "fs6_guard_r_part",
            CubeListBuilder.create()
                .texOffs(29, 91).addBox(-2.0F, -0.8F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(-1.2F, -0.2F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition fs6_guard_l_part = flying_sword_6.addOrReplaceChild(
            "fs6_guard_l_part",
            CubeListBuilder.create()
                .texOffs(22, 91).addBox(0.0F, -0.8F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(1.2F, -0.2F, 0.0F, 0.0F, 0.0F, -0.4538F)
        );

        return LayerDefinition.create(meshDefinition, 256, 256);
    }

    @Override
    public void setupAnim(BossXuanxiaoRenderState state) {
        super.setupAnim(state);
        this.idleAnimation.apply(state.idleState, state.ageInTicks);
        this.moveGlideAnimation.apply(state.moveGlideState, state.ageInTicks);
        this.swordPierceAnimation.apply(state.swordPierceState, state.ageInTicks);
        this.tripleBlinkSlashAnimation.apply(state.tripleBlinkSlashState, state.ageInTicks);
        this.bladeStormAnimation.apply(state.bladeStormState, state.ageInTicks);
        this.phase2BaguaAscendAnimation.apply(state.phase2BaguaAscendState, state.ageInTicks);
        this.phase3WanjianAnimation.apply(state.phase3WanjianState, state.ageInTicks);
        this.staggeredAnimation.apply(state.staggeredState, state.ageInTicks);
        this.deathAnimation.apply(state.deathState, state.ageInTicks);
        this.head.yRot += state.yRot * Mth.DEG_TO_RAD * 0.50F;
        this.head.xRot += state.xRot * Mth.DEG_TO_RAD * 0.40F;

    }
}
