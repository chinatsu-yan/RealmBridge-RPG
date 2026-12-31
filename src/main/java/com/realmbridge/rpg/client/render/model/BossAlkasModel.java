package com.realmbridge.rpg.client.render.model;

import com.realmbridge.rpg.client.render.animation.BossAlkasAnimations;
import com.realmbridge.rpg.client.render.state.BossAlkasRenderState;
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
 * Native MC 26.1.2 / NeoForge 26.1.2 EntityModel for boss_alkas (v2).
 * UV Space: 256x256 mapped to 512x512 PNG (32px/block).
 * Note: super.setupAnim(state) in MC 26.1.2 resets all ModelPart poses automatically.
 */
public class BossAlkasModel extends EntityModel<BossAlkasRenderState> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
        Identifier.fromNamespaceAndPath("realmbridge", "boss_alkas"), "main"
    );

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart halo;
    private final KeyframeAnimation idleAnimation;
    private final KeyframeAnimation walkAnimation;
    private final KeyframeAnimation slashCleaveAnimation;
    private final KeyframeAnimation chargeRushAnimation;
    private final KeyframeAnimation shieldSlamAnimation;
    private final KeyframeAnimation phase2IgniteAnimation;
    private final KeyframeAnimation staggeredAnimation;
    private final KeyframeAnimation deathAnimation;

    public BossAlkasModel(ModelPart root) {
        super(root);
        this.root = root.getChild("root");
        this.head = root.getChild("root").getChild("pelvis").getChild("torso").getChild("head");
        this.halo = root.getChild("root").getChild("pelvis").getChild("torso").getChild("head").getChild("halo");
        this.idleAnimation = BossAlkasAnimations.IDLE.bake(root);
        this.walkAnimation = BossAlkasAnimations.WALK.bake(root);
        this.slashCleaveAnimation = BossAlkasAnimations.SLASH_CLEAVE.bake(root);
        this.chargeRushAnimation = BossAlkasAnimations.CHARGE_RUSH.bake(root);
        this.shieldSlamAnimation = BossAlkasAnimations.SHIELD_SLAM.bake(root);
        this.phase2IgniteAnimation = BossAlkasAnimations.PHASE2_IGNITE.bake(root);
        this.staggeredAnimation = BossAlkasAnimations.STAGGERED.bake(root);
        this.deathAnimation = BossAlkasAnimations.DEATH.bake(root);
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
                .texOffs(175, 98).addBox(-5.0F, -2.0F, -3.0F, 10.0F, 4.0F, 6.0F)
                .texOffs(186, 110).addBox(-5.5F, -2.0F, -3.5F, 11.0F, 2.0F, 7.0F)
                .texOffs(239, 139).addBox(-1.5F, -2.5F, -4.5F, 3.0F, 4.0F, 1.0F)
                .texOffs(29, 161).addBox(-0.5F, -1.5F, -5.0F, 1.0F, 2.0F, 1.0F)
            , PartPose.offset(0.0F, -30.0F, 0.0F)
        );

        PartDefinition rear_fauld_part = pelvis.addOrReplaceChild(
            "rear_fauld_part",
            CubeListBuilder.create()
                .texOffs(52, 121).addBox(-5.0F, 0.0F, -0.5F, 10.0F, 7.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 0.0F, 3.5F, 0.2094F, 0.0F, 0.0F)
        );

        PartDefinition front_tabard_upper = pelvis.addOrReplaceChild(
            "front_tabard_upper",
            CubeListBuilder.create()
                .texOffs(90, 98).addBox(-3.0F, 0.0F, -0.5F, 6.0F, 10.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 1.0F, -4.0F, -0.1396F, 0.0F, 0.0F)
        );

        PartDefinition front_tabard_lower = front_tabard_upper.addOrReplaceChild(
            "front_tabard_lower",
            CubeListBuilder.create()
                .texOffs(151, 85).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 11.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 10.0F, 0.0F, -0.0873F, 0.0F, 0.0F)
        );

        PartDefinition right_tasset = pelvis.addOrReplaceChild(
            "right_tasset",
            CubeListBuilder.create()
                .texOffs(60, 54).addBox(-1.0F, 0.0F, -3.5F, 1.0F, 8.0F, 7.0F)
            , PartPose.offsetAndRotation(-5.5F, 0.0F, 0.0F, 0.0F, 0.1047F, -0.2793F)
        );

        PartDefinition right_tasset_lower_part = right_tasset.addOrReplaceChild(
            "right_tasset_lower_part",
            CubeListBuilder.create()
                .texOffs(170, 70).addBox(-0.5F, 0.0F, -3.0F, 1.0F, 7.0F, 6.0F)
            , PartPose.offsetAndRotation(-1.0F, 7.0F, 0.0F, 0.0F, 0.0F, -0.1047F)
        );

        PartDefinition left_tasset = pelvis.addOrReplaceChild(
            "left_tasset",
            CubeListBuilder.create()
                .texOffs(43, 54).addBox(0.0F, 0.0F, -3.5F, 1.0F, 8.0F, 7.0F)
            , PartPose.offsetAndRotation(5.5F, 0.0F, 0.0F, 0.0F, -0.1047F, 0.2793F)
        );

        PartDefinition left_tasset_lower_part = left_tasset.addOrReplaceChild(
            "left_tasset_lower_part",
            CubeListBuilder.create()
                .texOffs(140, 70).addBox(-0.5F, 0.0F, -3.0F, 1.0F, 7.0F, 6.0F)
            , PartPose.offsetAndRotation(1.0F, 7.0F, 0.0F, 0.0F, 0.0F, 0.1047F)
        );

        PartDefinition right_leg = pelvis.addOrReplaceChild(
            "right_leg",
            CubeListBuilder.create()
                .texOffs(125, 33).addBox(-2.0F, 0.0F, -2.5F, 4.0F, 13.0F, 5.0F)
                .texOffs(163, 110).addBox(-1.5F, 2.0F, -3.5F, 3.0F, 9.0F, 1.0F)
            , PartPose.offsetAndRotation(-4.2F, 1.0F, 0.0F, 0.0F, 0.1571F, 0.096F)
        );

        PartDefinition right_cuisse_plate_part = right_leg.addOrReplaceChild(
            "right_cuisse_plate_part",
            CubeListBuilder.create()
                .texOffs(222, 70).addBox(-0.5F, 0.0F, -2.0F, 1.0F, 9.0F, 4.0F)
            , PartPose.offsetAndRotation(-2.0F, 2.0F, 0.0F, 0.0F, 0.0F, -0.0873F)
        );

        PartDefinition right_shin = right_leg.addOrReplaceChild(
            "right_shin",
            CubeListBuilder.create()
                .texOffs(73, 98).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 7.0F, 4.0F)
                .texOffs(66, 70).addBox(-2.5F, 6.0F, -2.5F, 5.0F, 8.0F, 5.0F)
                .texOffs(28, 110).addBox(-2.5F, 14.0F, -4.5F, 5.0F, 2.0F, 8.0F)
            , PartPose.offsetAndRotation(0.0F, 13.0F, 0.0F, 0.0F, 0.0F, -0.096F)
        );

        PartDefinition right_knee_cop_part = right_shin.addOrReplaceChild(
            "right_knee_cop_part",
            CubeListBuilder.create()
                .texOffs(204, 131).addBox(-2.0F, -2.0F, -1.0F, 4.0F, 4.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, 0.0F, -3.0F, 0.2443F, 0.0F, 0.0F)
        );

        PartDefinition right_knee_ridge_part = right_shin.addOrReplaceChild(
            "right_knee_ridge_part",
            CubeListBuilder.create()
                .texOffs(156, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -0.5F, -4.5F, 0.2793F, 0.0F, 0.0F)
        );

        PartDefinition right_shin_keel_part = right_shin.addOrReplaceChild(
            "right_shin_keel_part",
            CubeListBuilder.create()
                .texOffs(171, 85).addBox(-1.0F, -5.5F, -0.5F, 2.0F, 11.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 7.5F, -3.3F, 0.1047F, 0.0F, 0.0F)
        );

        PartDefinition right_ankle_fin_part = right_shin.addOrReplaceChild(
            "right_ankle_fin_part",
            CubeListBuilder.create()
                .texOffs(196, 121).addBox(-0.8F, -4.0F, -1.5F, 1.0F, 5.0F, 3.0F)
            , PartPose.offsetAndRotation(-2.5F, 12.0F, 0.5F, 0.0F, 0.0F, -0.3142F)
        );

        PartDefinition right_boot_prow_part = right_shin.addOrReplaceChild(
            "right_boot_prow_part",
            CubeListBuilder.create()
                .texOffs(145, 139).addBox(-1.5F, -1.5F, -3.0F, 3.0F, 2.0F, 3.0F)
            , PartPose.offsetAndRotation(0.0F, 15.5F, -4.5F, -0.1222F, 0.0F, 0.0F)
        );

        PartDefinition right_boot_tip_part = right_shin.addOrReplaceChild(
            "right_boot_tip_part",
            CubeListBuilder.create()
                .texOffs(22, 161).addBox(-0.5F, -0.5F, -1.5F, 1.0F, 1.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, 15.0F, -7.5F, -0.2094F, 0.0F, 0.0F)
        );

        PartDefinition left_leg = pelvis.addOrReplaceChild(
            "left_leg",
            CubeListBuilder.create()
                .texOffs(106, 33).addBox(-2.0F, 0.0F, -2.5F, 4.0F, 13.0F, 5.0F)
                .texOffs(154, 110).addBox(-1.5F, 2.0F, -3.5F, 3.0F, 9.0F, 1.0F)
            , PartPose.offsetAndRotation(4.2F, 1.0F, 0.0F, 0.0F, -0.1571F, -0.096F)
        );

        PartDefinition left_cuisse_plate_part = left_leg.addOrReplaceChild(
            "left_cuisse_plate_part",
            CubeListBuilder.create()
                .texOffs(211, 70).addBox(-0.5F, 0.0F, -2.0F, 1.0F, 9.0F, 4.0F)
            , PartPose.offsetAndRotation(2.0F, 2.0F, 0.0F, 0.0F, 0.0F, 0.0873F)
        );

        PartDefinition left_shin = left_leg.addOrReplaceChild(
            "left_shin",
            CubeListBuilder.create()
                .texOffs(56, 98).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 7.0F, 4.0F)
                .texOffs(45, 70).addBox(-2.5F, 6.0F, -2.5F, 5.0F, 8.0F, 5.0F)
                .texOffs(1, 110).addBox(-2.5F, 14.0F, -4.5F, 5.0F, 2.0F, 8.0F)
            , PartPose.offsetAndRotation(0.0F, 13.0F, 0.0F, 0.0F, 0.0F, 0.096F)
        );

        PartDefinition left_knee_cop_part = left_shin.addOrReplaceChild(
            "left_knee_cop_part",
            CubeListBuilder.create()
                .texOffs(165, 131).addBox(-2.0F, -2.0F, -1.0F, 4.0F, 4.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, 0.0F, -3.0F, 0.2443F, 0.0F, 0.0F)
        );

        PartDefinition left_knee_ridge_part = left_shin.addOrReplaceChild(
            "left_knee_ridge_part",
            CubeListBuilder.create()
                .texOffs(146, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -0.5F, -4.5F, 0.2793F, 0.0F, 0.0F)
        );

        PartDefinition left_shin_keel_part = left_shin.addOrReplaceChild(
            "left_shin_keel_part",
            CubeListBuilder.create()
                .texOffs(164, 85).addBox(-1.0F, -5.5F, -0.5F, 2.0F, 11.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 7.5F, -3.3F, 0.1047F, 0.0F, 0.0F)
        );

        PartDefinition left_ankle_fin_part = left_shin.addOrReplaceChild(
            "left_ankle_fin_part",
            CubeListBuilder.create()
                .texOffs(178, 121).addBox(-0.2F, -4.0F, -1.5F, 1.0F, 5.0F, 3.0F)
            , PartPose.offsetAndRotation(2.5F, 12.0F, 0.5F, 0.0F, 0.0F, 0.3142F)
        );

        PartDefinition left_boot_prow_part = left_shin.addOrReplaceChild(
            "left_boot_prow_part",
            CubeListBuilder.create()
                .texOffs(119, 139).addBox(-1.5F, -1.5F, -3.0F, 3.0F, 2.0F, 3.0F)
            , PartPose.offsetAndRotation(0.0F, 15.5F, -4.5F, -0.1222F, 0.0F, 0.0F)
        );

        PartDefinition left_boot_tip_part = left_shin.addOrReplaceChild(
            "left_boot_tip_part",
            CubeListBuilder.create()
                .texOffs(8, 161).addBox(-0.5F, -0.5F, -1.5F, 1.0F, 1.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, 15.0F, -7.5F, -0.2094F, 0.0F, 0.0F)
        );

        PartDefinition torso = pelvis.addOrReplaceChild(
            "torso",
            CubeListBuilder.create()
                .texOffs(10, 70).addBox(-5.0F, -6.0F, -3.5F, 10.0F, 6.0F, 7.0F)
                .texOffs(1, 33).addBox(-8.0F, -18.0F, -4.0F, 16.0F, 12.0F, 8.0F)
                .texOffs(183, 85).addBox(-8.5F, -18.5F, -4.5F, 17.0F, 2.0F, 9.0F)
                .texOffs(143, 121).addBox(-2.5F, -15.0F, -5.8F, 5.0F, 7.0F, 1.0F)
                .texOffs(144, 33).addBox(-2.0F, -17.0F, 4.0F, 4.0F, 15.0F, 2.0F)
            , PartPose.offset(0.0F, -2.0F, 0.0F)
        );

        PartDefinition rib_flank_r_part = torso.addOrReplaceChild(
            "rib_flank_r_part",
            CubeListBuilder.create()
                .texOffs(134, 85).addBox(-1.0F, -3.0F, -3.0F, 2.0F, 6.0F, 6.0F)
            , PartPose.offsetAndRotation(-4.2F, -4.0F, -0.5F, 0.0F, -0.3491F, -0.1745F)
        );

        PartDefinition plackart_r1_part = torso.addOrReplaceChild(
            "plackart_r1_part",
            CubeListBuilder.create()
                .texOffs(46, 157).addBox(-5.0F, -1.0F, -0.5F, 5.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(-1.0F, -5.4F, -5.2F, 0.1396F, 0.384F, -0.1745F)
        );

        PartDefinition plackart_r2_part = torso.addOrReplaceChild(
            "plackart_r2_part",
            CubeListBuilder.create()
                .texOffs(146, 157).addBox(-4.0F, -1.0F, -0.5F, 4.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(-0.8F, -3.4F, -4.7F, 0.0873F, 0.3491F, -0.1745F)
        );

        PartDefinition plackart_r3_part = torso.addOrReplaceChild(
            "plackart_r3_part",
            CubeListBuilder.create()
                .texOffs(157, 157).addBox(-4.0F, -1.0F, -0.5F, 4.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(-0.6F, -1.4F, -4.2F, 0.0349F, 0.2793F, -0.1396F)
        );

        PartDefinition rib_flank_l_part = torso.addOrReplaceChild(
            "rib_flank_l_part",
            CubeListBuilder.create()
                .texOffs(117, 85).addBox(-1.0F, -3.0F, -3.0F, 2.0F, 6.0F, 6.0F)
            , PartPose.offsetAndRotation(4.2F, -4.0F, -0.5F, 0.0F, 0.3491F, 0.1745F)
        );

        PartDefinition plackart_l1_part = torso.addOrReplaceChild(
            "plackart_l1_part",
            CubeListBuilder.create()
                .texOffs(33, 157).addBox(0.0F, -1.0F, -0.5F, 5.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(1.0F, -5.4F, -5.2F, 0.1396F, -0.384F, 0.1745F)
        );

        PartDefinition plackart_l2_part = torso.addOrReplaceChild(
            "plackart_l2_part",
            CubeListBuilder.create()
                .texOffs(124, 157).addBox(0.0F, -1.0F, -0.5F, 4.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(0.8F, -3.4F, -4.7F, 0.0873F, -0.3491F, 0.1745F)
        );

        PartDefinition plackart_l3_part = torso.addOrReplaceChild(
            "plackart_l3_part",
            CubeListBuilder.create()
                .texOffs(135, 157).addBox(0.0F, -1.0F, -0.5F, 4.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(0.6F, -1.4F, -4.2F, 0.0349F, -0.2793F, 0.1396F)
        );

        PartDefinition pectoral_right_part = torso.addOrReplaceChild(
            "pectoral_right_part",
            CubeListBuilder.create()
                .texOffs(106, 70).addBox(-7.0F, -5.5F, -0.3F, 7.0F, 11.0F, 2.0F)
            , PartPose.offsetAndRotation(-1.2F, -11.5F, -6.5F, 0.1222F, 0.384F, -0.1047F)
        );

        PartDefinition pectoral_left_part = torso.addOrReplaceChild(
            "pectoral_left_part",
            CubeListBuilder.create()
                .texOffs(87, 70).addBox(0.0F, -5.5F, -0.3F, 7.0F, 11.0F, 2.0F)
            , PartPose.offsetAndRotation(1.2F, -11.5F, -6.5F, 0.1222F, -0.384F, 0.1047F)
        );

        PartDefinition pectoral_rib_r_part = torso.addOrReplaceChild(
            "pectoral_rib_r_part",
            CubeListBuilder.create()
                .texOffs(118, 161).addBox(-6.4F, -4.7F, -0.7F, 6.0F, 1.0F, 1.0F, new CubeDeformation(-0.15F))
            , PartPose.offsetAndRotation(-1.2F, -11.5F, -6.5F, 0.1222F, 0.384F, -0.1047F)
        );

        PartDefinition pectoral_rib_l_part = torso.addOrReplaceChild(
            "pectoral_rib_l_part",
            CubeListBuilder.create()
                .texOffs(103, 161).addBox(0.4F, -4.7F, -0.7F, 6.0F, 1.0F, 1.0F, new CubeDeformation(-0.15F))
            , PartPose.offsetAndRotation(1.2F, -11.5F, -6.5F, 0.1222F, -0.384F, 0.1047F)
        );

        PartDefinition pectoral_rim_r_part = torso.addOrReplaceChild(
            "pectoral_rim_r_part",
            CubeListBuilder.create()
                .texOffs(148, 161).addBox(-6.3F, 4.0F, -0.6F, 6.0F, 1.0F, 1.0F, new CubeDeformation(-0.18F))
            , PartPose.offsetAndRotation(-1.2F, -11.5F, -6.5F, 0.1222F, 0.384F, -0.1047F)
        );

        PartDefinition pectoral_rim_l_part = torso.addOrReplaceChild(
            "pectoral_rim_l_part",
            CubeListBuilder.create()
                .texOffs(133, 161).addBox(0.3F, 4.0F, -0.6F, 6.0F, 1.0F, 1.0F, new CubeDeformation(-0.18F))
            , PartPose.offsetAndRotation(1.2F, -11.5F, -6.5F, 0.1222F, -0.384F, 0.1047F)
        );

        PartDefinition reliquary_rail_r_part = torso.addOrReplaceChild(
            "reliquary_rail_r_part",
            CubeListBuilder.create()
                .texOffs(47, 121).addBox(-0.8F, -4.0F, -0.5F, 1.0F, 8.0F, 1.0F, new CubeDeformation(-0.12F))
            , PartPose.offsetAndRotation(-1.2F, -11.5F, -6.2F, 0.1222F, 0.2443F, -0.0524F)
        );

        PartDefinition reliquary_rail_l_part = torso.addOrReplaceChild(
            "reliquary_rail_l_part",
            CubeListBuilder.create()
                .texOffs(42, 121).addBox(-0.2F, -4.0F, -0.5F, 1.0F, 8.0F, 1.0F, new CubeDeformation(-0.12F))
            , PartPose.offsetAndRotation(1.2F, -11.5F, -6.2F, 0.1222F, -0.2443F, 0.0524F)
        );

        PartDefinition reliquary_bar_upper_part = torso.addOrReplaceChild(
            "reliquary_bar_upper_part",
            CubeListBuilder.create()
                .texOffs(194, 161).addBox(-1.5F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F, new CubeDeformation(-0.24F))
            , PartPose.offsetAndRotation(0.0F, -13.3F, -5.9F, 0.1222F, 0.0F, 0.0F)
        );

        PartDefinition reliquary_bar_lower_part = torso.addOrReplaceChild(
            "reliquary_bar_lower_part",
            CubeListBuilder.create()
                .texOffs(185, 161).addBox(-1.5F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F, new CubeDeformation(-0.24F))
            , PartPose.offsetAndRotation(0.0F, -9.7F, -5.9F, 0.1222F, 0.0F, 0.0F)
        );

        PartDefinition sternum_collar_iron_part = torso.addOrReplaceChild(
            "sternum_collar_iron_part",
            CubeListBuilder.create()
                .texOffs(18, 157).addBox(-3.0F, -1.0F, -0.5F, 6.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -16.5F, -5.8F, -0.1396F, 0.0F, 0.0F)
        );

        PartDefinition sternum_collar_gold_part = torso.addOrReplaceChild(
            "sternum_collar_gold_part",
            CubeListBuilder.create()
                .texOffs(190, 157).addBox(-1.5F, -1.0F, -0.5F, 3.0F, 2.0F, 1.0F, new CubeDeformation(-0.08F))
            , PartPose.offsetAndRotation(0.0F, -16.2F, -6.2F, -0.1047F, 0.0F, 0.0F)
        );

        PartDefinition sternum_keel_iron_part = torso.addOrReplaceChild(
            "sternum_keel_iron_part",
            CubeListBuilder.create()
                .texOffs(68, 131).addBox(-1.5F, -3.0F, -0.5F, 3.0F, 6.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -5.5F, -5.4F, 0.1745F, 0.0F, 0.0F)
        );

        PartDefinition sternum_keel_gold_part = torso.addOrReplaceChild(
            "sternum_keel_gold_part",
            CubeListBuilder.create()
                .texOffs(82, 131).addBox(-0.5F, -3.0F, -0.5F, 1.0F, 6.0F, 1.0F, new CubeDeformation(-0.06F))
            , PartPose.offsetAndRotation(0.0F, -5.0F, -5.9F, 0.1745F, 0.0F, 0.0F)
        );

        PartDefinition gorget_front_part = torso.addOrReplaceChild(
            "gorget_front_part",
            CubeListBuilder.create()
                .texOffs(6, 139).addBox(-3.5F, -2.5F, -1.0F, 7.0F, 3.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, -17.5F, -5.0F, 0.2443F, 0.0F, 0.0F)
        );

        PartDefinition gorget_back_part = torso.addOrReplaceChild(
            "gorget_back_part",
            CubeListBuilder.create()
                .texOffs(87, 131).addBox(-5.0F, -5.0F, -0.5F, 10.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -18.0F, 4.0F, -0.3142F, 0.0F, 0.0F)
        );

        PartDefinition gorget_r_part = torso.addOrReplaceChild(
            "gorget_r_part",
            CubeListBuilder.create()
                .texOffs(39, 98).addBox(-0.5F, -4.0F, -3.5F, 1.0F, 4.0F, 7.0F)
            , PartPose.offsetAndRotation(-4.5F, -18.0F, 0.5F, 0.0F, 0.0F, -0.3142F)
        );

        PartDefinition gorget_l_part = torso.addOrReplaceChild(
            "gorget_l_part",
            CubeListBuilder.create()
                .texOffs(22, 98).addBox(-0.5F, -4.0F, -3.5F, 1.0F, 4.0F, 7.0F)
            , PartPose.offsetAndRotation(4.5F, -18.0F, 0.5F, 0.0F, 0.0F, 0.3142F)
        );

        PartDefinition cape_1 = torso.addOrReplaceChild(
            "cape_1",
            CubeListBuilder.create()
                .texOffs(1, 157).addBox(-3.5F, -0.5F, 0.6F, 7.0F, 2.0F, 1.0F, new CubeDeformation(-0.15F))
                .texOffs(55, 110).addBox(-5.5F, 0.0F, 0.0F, 11.0F, 9.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -17.0F, 5.0F, 0.2094F, 0.0F, 0.0F)
        );

        PartDefinition cape_2 = cape_1.addOrReplaceChild(
            "cape_2",
            CubeListBuilder.create()
                .texOffs(208, 98).addBox(-6.5F, 0.0F, 0.0F, 13.0F, 9.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, 0.1047F, 0.0F, 0.0F)
        );

        PartDefinition cape_3 = cape_2.addOrReplaceChild(
            "cape_3",
            CubeListBuilder.create()
                .texOffs(142, 98).addBox(-7.5F, 0.0F, 0.0F, 15.0F, 9.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, 0.0873F, 0.0F, 0.0F)
        );

        PartDefinition cape_4 = cape_3.addOrReplaceChild(
            "cape_4",
            CubeListBuilder.create()
                .texOffs(105, 98).addBox(-8.5F, 0.0F, 0.0F, 17.0F, 9.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, 0.0698F, 0.0F, 0.0F)
        );

        PartDefinition cape_5 = cape_4.addOrReplaceChild(
            "cape_5",
            CubeListBuilder.create()
                .texOffs(1, 98).addBox(-4.5F, 0.0F, 0.0F, 9.0F, 10.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, -0.0524F, 0.0F, 0.0F)
        );

        PartDefinition cape_hem_r_part = cape_5.addOrReplaceChild(
            "cape_hem_r_part",
            CubeListBuilder.create()
                .texOffs(130, 121).addBox(-5.0F, 0.0F, -0.5F, 5.0F, 7.0F, 1.0F)
            , PartPose.offsetAndRotation(-4.5F, 0.0F, 0.5F, 0.0698F, -0.2793F, 0.1047F)
        );

        PartDefinition cape_hem_l_part = cape_5.addOrReplaceChild(
            "cape_hem_l_part",
            CubeListBuilder.create()
                .texOffs(141, 110).addBox(0.0F, 0.0F, -0.5F, 5.0F, 9.0F, 1.0F)
            , PartPose.offsetAndRotation(4.5F, 0.0F, 0.5F, 0.0873F, 0.2793F, -0.1222F)
        );

        PartDefinition cape_flank_r_1 = cape_1.addOrReplaceChild(
            "cape_flank_r_1",
            CubeListBuilder.create()
                .texOffs(137, 54).addBox(-3.0F, 0.0F, -0.5F, 3.0F, 14.0F, 1.0F)
            , PartPose.offsetAndRotation(-5.7F, 3.0F, 0.6F, 0.1222F, -0.4189F, 0.2094F)
        );

        PartDefinition cape_flank_r_2 = cape_flank_r_1.addOrReplaceChild(
            "cape_flank_r_2",
            CubeListBuilder.create()
                .texOffs(244, 70).addBox(-1.5F, 0.0F, -0.5F, 3.0F, 12.0F, 1.0F)
            , PartPose.offsetAndRotation(-1.5F, 14.0F, 0.0F, 0.1047F, -0.1047F, 0.0698F)
        );

        PartDefinition cape_flank_l_1 = cape_1.addOrReplaceChild(
            "cape_flank_l_1",
            CubeListBuilder.create()
                .texOffs(231, 33).addBox(0.0F, 0.0F, -0.5F, 4.0F, 15.0F, 1.0F)
            , PartPose.offsetAndRotation(5.7F, 2.5F, 0.7F, 0.1222F, 0.4189F, -0.2094F)
        );

        PartDefinition cape_flank_l_2 = cape_flank_l_1.addOrReplaceChild(
            "cape_flank_l_2",
            CubeListBuilder.create()
                .texOffs(242, 33).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 15.0F, 1.0F)
            , PartPose.offsetAndRotation(2.0F, 15.0F, 0.0F, 0.1047F, 0.1047F, -0.0873F)
        );

        PartDefinition cape_mantle_l = cape_1.addOrReplaceChild(
            "cape_mantle_l",
            CubeListBuilder.create()
                .texOffs(18, 121).addBox(-1.8F, 0.0F, -0.1F, 6.0F, 8.0F, 1.0F)
            , PartPose.offsetAndRotation(5.8F, 0.5F, 1.5F, 0.0873F, 0.0F, -0.1745F)
        );

        PartDefinition head = torso.addOrReplaceChild(
            "head",
            CubeListBuilder.create()
                .texOffs(75, 121).addBox(-2.5F, -1.0F, -2.5F, 5.0F, 3.0F, 5.0F)
                .texOffs(170, 33).addBox(-3.5F, -8.5F, -3.5F, 7.0F, 8.0F, 8.0F)
                .texOffs(122, 110).addBox(-0.5F, -10.5F, -3.0F, 1.0F, 2.0F, 8.0F)
                .texOffs(113, 121).addBox(-4.1F, -8.5F, -3.6F, 1.0F, 1.0F, 7.0F, new CubeDeformation(-0.06F))
                .texOffs(96, 121).addBox(3.1F, -8.5F, -3.6F, 1.0F, 1.0F, 7.0F, new CubeDeformation(-0.06F))
                .texOffs(69, 161).addBox(-3.5F, -8.5F, 3.4F, 7.0F, 1.0F, 1.0F)
            , PartPose.offset(0.0F, -19.0F, 0.0F)
        );

        PartDefinition visor_beak_r_part = head.addOrReplaceChild(
            "visor_beak_r_part",
            CubeListBuilder.create()
                .texOffs(228, 139).addBox(-4.0F, -2.0F, 0.0F, 4.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -2.5F, -5.8F, 0.1745F, 0.5585F, 0.0F)
        );

        PartDefinition visor_beak_l_part = head.addOrReplaceChild(
            "visor_beak_l_part",
            CubeListBuilder.create()
                .texOffs(217, 139).addBox(0.0F, -2.0F, 0.0F, 4.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -2.5F, -5.8F, 0.1745F, -0.5585F, 0.0F)
        );

        PartDefinition visor_beak_keel_part = head.addOrReplaceChild(
            "visor_beak_keel_part",
            CubeListBuilder.create()
                .texOffs(161, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -2.5F, -5.7F, 0.1745F, 0.0F, 0.0F)
        );

        PartDefinition armet_brow_part = head.addOrReplaceChild(
            "armet_brow_part",
            CubeListBuilder.create()
                .texOffs(67, 152).addBox(-3.5F, -1.0F, -2.0F, 7.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, -7.5F, -3.5F, 0.2443F, 0.0F, 0.0F)
        );

        PartDefinition crown_band_front_part = head.addOrReplaceChild(
            "crown_band_front_part",
            CubeListBuilder.create()
                .texOffs(86, 161).addBox(-3.5F, -0.5F, -0.5F, 7.0F, 1.0F, 1.0F, new CubeDeformation(-0.08F))
            , PartPose.offsetAndRotation(0.0F, -8.1F, -3.9F, 0.1047F, 0.0F, 0.0F)
        );

        PartDefinition crown_jewel_base_part = head.addOrReplaceChild(
            "crown_jewel_base_part",
            CubeListBuilder.create()
                .texOffs(217, 157).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 2.0F, 1.0F, new CubeDeformation(-0.18F))
            , PartPose.offsetAndRotation(0.0F, -8.5F, -4.4F, 0.1396F, 0.0F, 0.0F)
        );

        PartDefinition crown_spire_c = head.addOrReplaceChild(
            "crown_spire_c",
            CubeListBuilder.create()
                .texOffs(224, 157).addBox(-1.0F, -1.5F, -0.5F, 2.0F, 2.0F, 1.0F, new CubeDeformation(-0.14F))
                .texOffs(123, 152).addBox(-0.5F, -4.05F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.18F))
                .texOffs(128, 152).addBox(-0.5F, -6.5F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.29F))
            , PartPose.offsetAndRotation(0.0F, -8.1F, -4.3F, 0.192F, 0.0F, 0.0F)
        );

        PartDefinition crown_spire_l1 = head.addOrReplaceChild(
            "crown_spire_l1",
            CubeListBuilder.create()
                .texOffs(231, 157).addBox(-1.0F, -1.5F, -0.5F, 2.0F, 2.0F, 1.0F, new CubeDeformation(-0.14F))
                .texOffs(34, 161).addBox(-0.5F, -3.05F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.18F))
                .texOffs(133, 152).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.29F))
            , PartPose.offsetAndRotation(2.0F, -8.1F, -4.0F, 0.1571F, 0.0F, 0.1658F)
        );

        PartDefinition crown_spire_r1 = head.addOrReplaceChild(
            "crown_spire_r1",
            CubeListBuilder.create()
                .texOffs(245, 157).addBox(-1.0F, -1.5F, -0.5F, 2.0F, 2.0F, 1.0F, new CubeDeformation(-0.14F))
                .texOffs(49, 161).addBox(-0.5F, -3.05F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.18F))
                .texOffs(54, 161).addBox(-0.5F, -4.5F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.29F))
            , PartPose.offsetAndRotation(-2.0F, -8.1F, -4.0F, 0.1571F, 0.0F, -0.1571F)
        );

        PartDefinition crown_spire_l2 = head.addOrReplaceChild(
            "crown_spire_l2",
            CubeListBuilder.create()
                .texOffs(238, 157).addBox(-1.0F, -1.5F, -0.5F, 2.0F, 2.0F, 1.0F, new CubeDeformation(-0.14F))
                .texOffs(39, 161).addBox(-0.5F, -3.05F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.18F))
                .texOffs(44, 161).addBox(-0.5F, -4.5F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.29F))
            , PartPose.offsetAndRotation(3.6F, -8.1F, -2.7F, 0.0698F, 0.0F, 0.2356F)
        );

        PartDefinition crown_spire_r2 = head.addOrReplaceChild(
            "crown_spire_r2",
            CubeListBuilder.create()
                .texOffs(221, 161).addBox(-1.0F, -0.5F, -0.5F, 2.0F, 1.0F, 1.0F, new CubeDeformation(-0.14F))
                .texOffs(59, 161).addBox(-0.5F, -2.05F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.18F))
                .texOffs(64, 161).addBox(-0.5F, -3.5F, -0.5F, 1.0F, 2.0F, 1.0F, new CubeDeformation(-0.29F))
            , PartPose.offsetAndRotation(-3.6F, -8.1F, -2.7F, 0.0698F, 0.0F, -0.2269F)
        );

        PartDefinition right_horn_1 = head.addOrReplaceChild(
            "right_horn_1",
            CubeListBuilder.create()
                .texOffs(41, 131).addBox(-1.5F, -4.0F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-3.5F, -7.0F, -0.5F, -0.2094F, 0.2793F, -0.8029F)
        );

        PartDefinition right_horn_2 = right_horn_1.addOrReplaceChild(
            "right_horn_2",
            CubeListBuilder.create()
                .texOffs(50, 131).addBox(-1.0F, -4.5F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(-0.5F, -4.0F, 0.0F, -0.384F, 0.1396F, 0.4189F)
        );

        PartDefinition right_horn_3 = right_horn_2.addOrReplaceChild(
            "right_horn_3",
            CubeListBuilder.create()
                .texOffs(1, 139).addBox(-0.5F, -4.5F, -0.5F, 1.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -4.5F, 0.0F, -0.4538F, 0.0F, 0.384F)
        );

        PartDefinition left_horn_1 = head.addOrReplaceChild(
            "left_horn_1",
            CubeListBuilder.create()
                .texOffs(23, 131).addBox(-0.5F, -4.0F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(3.5F, -7.0F, -0.5F, -0.2094F, -0.2793F, 0.8029F)
        );

        PartDefinition left_horn_2 = left_horn_1.addOrReplaceChild(
            "left_horn_2",
            CubeListBuilder.create()
                .texOffs(32, 131).addBox(-1.0F, -4.5F, -1.0F, 2.0F, 5.0F, 2.0F)
            , PartPose.offsetAndRotation(0.5F, -4.0F, 0.0F, -0.384F, -0.1396F, -0.4189F)
        );

        PartDefinition left_horn_3 = left_horn_2.addOrReplaceChild(
            "left_horn_3",
            CubeListBuilder.create()
                .texOffs(248, 131).addBox(-0.5F, -4.5F, -0.5F, 1.0F, 5.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -4.5F, 0.0F, -0.4538F, 0.0F, -0.384F)
        );

        PartDefinition halo = head.addOrReplaceChild(
            "halo",
            CubeListBuilder.create()
                .texOffs(51, 146).addBox(-9.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -8.5F, 7.5F, -0.1745F, 0.0F, 0.0F)
        );

        PartDefinition halo_arc_1_part = halo.addOrReplaceChild(
            "halo_arc_1_part",
            CubeListBuilder.create()
                .texOffs(56, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-8.2219F, -3.6606F, 0.0F, 0.0F, 0.0F, 0.4189F)
        );

        PartDefinition halo_arc_2_part = halo.addOrReplaceChild(
            "halo_arc_2_part",
            CubeListBuilder.create()
                .texOffs(76, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-6.0222F, -6.6883F, 0.0F, 0.0F, 0.0F, 0.8378F)
        );

        PartDefinition halo_arc_3_part = halo.addOrReplaceChild(
            "halo_arc_3_part",
            CubeListBuilder.create()
                .texOffs(81, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-2.7812F, -8.5595F, 0.0F, 0.0F, 0.0F, 1.2566F)
        );

        PartDefinition halo_arc_4_part = halo.addOrReplaceChild(
            "halo_arc_4_part",
            CubeListBuilder.create()
                .texOffs(86, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.9408F, -8.9507F, 0.0F, 0.0F, 0.0F, 1.6755F)
        );

        PartDefinition halo_arc_5_part = halo.addOrReplaceChild(
            "halo_arc_5_part",
            CubeListBuilder.create()
                .texOffs(91, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(8.9507F, -0.9408F, 0.0F, 0.0F, 0.0F, 3.0369F)
        );

        PartDefinition halo_arc_6_part = halo.addOrReplaceChild(
            "halo_arc_6_part",
            CubeListBuilder.create()
                .texOffs(96, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(8.5595F, 2.7812F, 0.0F, 0.0F, 0.0F, 3.4558F)
        );

        PartDefinition halo_arc_7_part = halo.addOrReplaceChild(
            "halo_arc_7_part",
            CubeListBuilder.create()
                .texOffs(101, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(6.6883F, 6.0222F, 0.0F, 0.0F, 0.0F, 3.8746F)
        );

        PartDefinition halo_arc_8_part = halo.addOrReplaceChild(
            "halo_arc_8_part",
            CubeListBuilder.create()
                .texOffs(106, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(3.6606F, 8.2219F, 0.0F, 0.0F, 0.0F, 4.2935F)
        );

        PartDefinition halo_arc_9_part = halo.addOrReplaceChild(
            "halo_arc_9_part",
            CubeListBuilder.create()
                .texOffs(111, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, 9.0F, 0.0F, 0.0F, 0.0F, 4.7124F)
        );

        PartDefinition halo_arc_10_part = halo.addOrReplaceChild(
            "halo_arc_10_part",
            CubeListBuilder.create()
                .texOffs(61, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-3.6606F, 8.2219F, 0.0F, 0.0F, 0.0F, 5.1313F)
        );

        PartDefinition halo_arc_11_part = halo.addOrReplaceChild(
            "halo_arc_11_part",
            CubeListBuilder.create()
                .texOffs(66, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-6.6883F, 6.0222F, 0.0F, 0.0F, 0.0F, 5.5501F)
        );

        PartDefinition halo_arc_12_part = halo.addOrReplaceChild(
            "halo_arc_12_part",
            CubeListBuilder.create()
                .texOffs(71, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-8.5595F, 2.7812F, 0.0F, 0.0F, 0.0F, 5.969F)
        );

        PartDefinition halo_outer_0_part = halo.addOrReplaceChild(
            "halo_outer_0_part",
            CubeListBuilder.create()
                .texOffs(116, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-10.842F, -3.5228F, 0.2F, 0.0F, 0.0F, 0.3142F)
        );

        PartDefinition halo_outer_1_part = halo.addOrReplaceChild(
            "halo_outer_1_part",
            CubeListBuilder.create()
                .texOffs(121, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-8.4719F, -7.6281F, 0.2F, 0.0F, 0.0F, 0.733F)
        );

        PartDefinition halo_outer_2_part = halo.addOrReplaceChild(
            "halo_outer_2_part",
            CubeListBuilder.create()
                .texOffs(126, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-4.6368F, -10.4144F, 0.2F, 0.0F, 0.0F, 1.1519F)
        );

        PartDefinition halo_outer_3_part = halo.addOrReplaceChild(
            "halo_outer_3_part",
            CubeListBuilder.create()
                .texOffs(131, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(7.6281F, 8.4719F, 0.2F, 0.0F, 0.0F, 3.9794F)
        );

        PartDefinition halo_outer_4_part = halo.addOrReplaceChild(
            "halo_outer_4_part",
            CubeListBuilder.create()
                .texOffs(136, 146).addBox(-0.5F, -2.0F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(3.5228F, 10.842F, 0.2F, 0.0F, 0.0F, 4.3982F)
        );

        PartDefinition halo_thorn_0_part = halo.addOrReplaceChild(
            "halo_thorn_0_part",
            CubeListBuilder.create()
                .texOffs(138, 152).addBox(-0.5F, -1.5F, -0.5F, 1.0F, 3.0F, 1.0F)
            , PartPose.offsetAndRotation(-9.3531F, -5.4F, 0.1F, 0.0F, 0.0F, -1.0472F)
        );

        PartDefinition halo_thorn_1_part = halo.addOrReplaceChild(
            "halo_thorn_1_part",
            CubeListBuilder.create()
                .texOffs(143, 152).addBox(-0.5F, -1.5F, -0.5F, 1.0F, 3.0F, 1.0F)
            , PartPose.offsetAndRotation(-1.1289F, -10.7408F, 0.1F, 0.0F, 0.0F, -0.1047F)
        );

        PartDefinition halo_thorn_2_part = halo.addOrReplaceChild(
            "halo_thorn_2_part",
            CubeListBuilder.create()
                .texOffs(148, 152).addBox(-0.5F, -1.5F, -0.5F, 1.0F, 3.0F, 1.0F)
            , PartPose.offsetAndRotation(9.3531F, 5.4F, 0.1F, 0.0F, 0.0F, 2.0944F)
        );

        PartDefinition halo_thorn_3_part = halo.addOrReplaceChild(
            "halo_thorn_3_part",
            CubeListBuilder.create()
                .texOffs(153, 152).addBox(-0.5F, -1.5F, -0.5F, 1.0F, 3.0F, 1.0F)
            , PartPose.offsetAndRotation(-6.3481F, 8.7374F, 0.1F, 0.0F, 0.0F, 3.7699F)
        );

        PartDefinition right_arm = torso.addOrReplaceChild(
            "right_arm",
            CubeListBuilder.create()
                .texOffs(22, 54).addBox(-4.5F, 1.0F, -2.5F, 5.0F, 10.0F, 5.0F)
            , PartPose.offsetAndRotation(-9.5F, -14.5F, 0.0F, -0.1047F, 0.0F, -0.1571F)
        );

        PartDefinition right_pauldron_t1_part = right_arm.addOrReplaceChild(
            "right_pauldron_t1_part",
            CubeListBuilder.create()
                .texOffs(32, 85).addBox(-5.5F, -1.5F, -4.5F, 6.0F, 3.0F, 9.0F)
            , PartPose.offsetAndRotation(1.5F, -1.5F, 0.0F, 0.0F, 0.0F, -0.2443F)
        );

        PartDefinition right_pauldron_t2_part = right_arm.addOrReplaceChild(
            "right_pauldron_t2_part",
            CubeListBuilder.create()
                .texOffs(181, 54).addBox(-6.5F, -1.0F, -5.0F, 7.0F, 4.0F, 10.0F)
            , PartPose.offsetAndRotation(-0.5F, 0.5F, 0.0F, 0.0F, 0.0F, -0.4538F)
        );

        PartDefinition right_pauldron_fin_part = right_arm.addOrReplaceChild(
            "right_pauldron_fin_part",
            CubeListBuilder.create()
                .texOffs(91, 139).addBox(-4.5F, -3.0F, -1.0F, 5.0F, 3.0F, 2.0F)
            , PartPose.offsetAndRotation(-2.5F, -0.5F, 0.0F, 0.0F, 0.0F, -0.5585F)
        );

        PartDefinition right_pauldron_t3_part = right_arm.addOrReplaceChild(
            "right_pauldron_t3_part",
            CubeListBuilder.create()
                .texOffs(90, 85).addBox(-4.5F, -0.5F, -4.0F, 5.0F, 4.0F, 8.0F)
            , PartPose.offsetAndRotation(-2.5F, 4.0F, 0.0F, 0.0F, 0.0F, -0.6981F)
        );

        PartDefinition right_forearm = right_arm.addOrReplaceChild(
            "right_forearm",
            CubeListBuilder.create()
                .texOffs(233, 54).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 10.0F, 4.0F)
                .texOffs(101, 110).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 5.0F, 5.0F)
                .texOffs(1, 121).addBox(-2.0F, 4.5F, -2.0F, 4.0F, 5.0F, 4.0F, new CubeDeformation(0.22F))
                .texOffs(131, 131).addBox(-2.5F, 4.5F, -2.5F, 5.0F, 1.0F, 5.0F, new CubeDeformation(0.14F))
                .texOffs(42, 139).addBox(-2.0F, 9.0F, -2.0F, 4.0F, 1.0F, 4.0F, new CubeDeformation(0.34F))
                .texOffs(222, 121).addBox(-2.0F, 9.5F, -2.0F, 4.0F, 3.0F, 4.0F)
                .texOffs(195, 139).addBox(-2.7F, 11.3F, -2.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.06F))
                .texOffs(15, 161).addBox(0.2F, 10.5F, -2.6F, 2.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(-2.0F, 11.0F, 0.0F, -0.4189F, 0.1396F, 0.0698F)
        );

        PartDefinition r_couter_shell_part = right_forearm.addOrReplaceChild(
            "r_couter_shell_part",
            CubeListBuilder.create()
                .texOffs(191, 131).addBox(-2.0F, -2.0F, -0.7F, 4.0F, 4.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, 0.0F, 2.2F, -0.384F, 0.0F, -0.1396F)
        );

        PartDefinition r_couter_fin_part = right_forearm.addOrReplaceChild(
            "r_couter_fin_part",
            CubeListBuilder.create()
                .texOffs(187, 121).addBox(-0.5F, -2.0F, -1.5F, 1.0F, 5.0F, 3.0F)
            , PartPose.offsetAndRotation(-2.0F, 0.0F, 2.0F, -0.4538F, 0.2793F, -0.2793F)
        );

        PartDefinition r_couter_ridge_part = right_forearm.addOrReplaceChild(
            "r_couter_ridge_part",
            CubeListBuilder.create()
                .texOffs(151, 146).addBox(-0.5F, -2.0F, 1.0F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.12F))
            , PartPose.offsetAndRotation(0.0F, 0.0F, 2.2F, -0.384F, 0.0F, -0.1396F)
        );

        PartDefinition r_vambrace_flange_part = right_forearm.addOrReplaceChild(
            "r_vambrace_flange_part",
            CubeListBuilder.create()
                .texOffs(179, 110).addBox(-0.8F, -0.5F, -1.0F, 1.0F, 8.0F, 2.0F, new CubeDeformation(-0.08F))
            , PartPose.offsetAndRotation(-2.2F, 1.5F, 0.0F, 0.0F, 0.0F, -0.1222F)
        );

        PartDefinition r_gauntlet_back_part = right_forearm.addOrReplaceChild(
            "r_gauntlet_back_part",
            CubeListBuilder.create()
                .texOffs(12, 131).addBox(-0.5F, -0.2F, -2.0F, 1.0F, 3.0F, 4.0F)
            , PartPose.offsetAndRotation(-2.0F, 9.5F, 0.0F, 0.0F, 0.0F, -0.1396F)
        );

        PartDefinition r_gauntlet_fingers_part = right_forearm.addOrReplaceChild(
            "r_gauntlet_fingers_part",
            CubeListBuilder.create()
                .texOffs(132, 139).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 2.0F, 3.0F)
            , PartPose.offsetAndRotation(0.0F, 12.0F, -0.5F, -0.2094F, 0.0F, 0.1396F)
        );

        PartDefinition weapon_main = right_forearm.addOrReplaceChild(
            "weapon_main",
            CubeListBuilder.create()
                .texOffs(188, 152).addBox(-0.5F, 13.0F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.16F))
                .texOffs(28, 146).addBox(-1.0F, 10.5F, -1.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(1, 70).addBox(-1.0F, -1.5F, -1.0F, 2.0F, 12.0F, 2.0F, new CubeDeformation(-0.08F))
                .texOffs(199, 157).addBox(-1.0F, 4.0F, -1.0F, 2.0F, 1.0F, 2.0F, new CubeDeformation(0.06F))
                .texOffs(59, 139).addBox(-3.0F, -4.5F, -1.0F, 6.0F, 3.0F, 2.0F)
                .texOffs(239, 121).addBox(-2.0F, -5.3F, -1.5F, 4.0F, 4.0F, 3.0F, new CubeDeformation(-0.1F))
                .texOffs(230, 131).addBox(-0.5F, -4.3F, -2.0F, 1.0F, 2.0F, 4.0F, new CubeDeformation(-0.12F))
                .texOffs(156, 121).addBox(-2.0F, -10.5F, -1.0F, 4.0F, 6.0F, 2.0F, new CubeDeformation(-0.12F))
                .texOffs(85, 157).addBox(-2.0F, -10.3F, -1.0F, 4.0F, 1.0F, 2.0F, new CubeDeformation(0.05F))
                .texOffs(157, 33).addBox(-2.5F, -25.5F, -0.5F, 5.0F, 16.0F, 1.0F, new CubeDeformation(0.22F))
                .texOffs(233, 70).addBox(-2.0F, -36.5F, -0.5F, 4.0F, 12.0F, 1.0F, new CubeDeformation(0.17F))
                .texOffs(33, 121).addBox(-1.5F, -43.5F, -0.5F, 3.0F, 8.0F, 1.0F, new CubeDeformation(0.11F))
                .texOffs(241, 131).addBox(-1.0F, -48.0F, -0.5F, 2.0F, 5.0F, 1.0F, new CubeDeformation(0.05F))
                .texOffs(183, 152).addBox(-0.5F, -50.0F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.04F))
            , PartPose.offsetAndRotation(0.0F, 10.0F, -1.0F, 1.8151F, 0.4538F, -0.4189F)
        );

        PartDefinition sword_pommel_collar_part = weapon_main.addOrReplaceChild(
            "sword_pommel_collar_part",
            CubeListBuilder.create()
                .texOffs(208, 157).addBox(-1.0F, -0.5F, -1.0F, 2.0F, 1.0F, 2.0F, new CubeDeformation(0.12F))
            , PartPose.offsetAndRotation(0.0F, 10.5F, 0.0F, 0.0F, -0.7854F, 0.0F)
        );

        PartDefinition sword_wing1_r_part = weapon_main.addOrReplaceChild(
            "sword_wing1_r_part",
            CubeListBuilder.create()
                .texOffs(101, 152).addBox(-5.0F, -1.0F, -1.0F, 5.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(-1.5F, -3.0F, 0.0F, 0.0F, 0.0F, 0.4189F)
        );

        PartDefinition sword_wing_spine_r_part = weapon_main.addOrReplaceChild(
            "sword_wing_spine_r_part",
            CubeListBuilder.create()
                .texOffs(174, 161).addBox(-4.5F, 0.3F, -0.5F, 4.0F, 1.0F, 1.0F, new CubeDeformation(-0.05F))
            , PartPose.offsetAndRotation(-1.5F, -3.0F, 0.0F, 0.0F, 0.0F, 0.4189F)
        );

        PartDefinition sword_wing2_r_part = weapon_main.addOrReplaceChild(
            "sword_wing2_r_part",
            CubeListBuilder.create()
                .texOffs(111, 157).addBox(-4.5F, -1.5F, -0.5F, 5.0F, 2.0F, 1.0F, new CubeDeformation(-0.06F))
            , PartPose.offsetAndRotation(-5.5F, -4.5F, 0.0F, 0.0F, 0.0F, 0.9774F)
        );

        PartDefinition sword_barb_r_part = weapon_main.addOrReplaceChild(
            "sword_barb_r_part",
            CubeListBuilder.create()
                .texOffs(212, 161).addBox(-2.5F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F, new CubeDeformation(-0.12F))
            , PartPose.offsetAndRotation(-4.5F, -2.0F, 0.0F, 0.0F, 0.0F, -0.4189F)
        );

        PartDefinition sword_wing1_l_part = weapon_main.addOrReplaceChild(
            "sword_wing1_l_part",
            CubeListBuilder.create()
                .texOffs(86, 152).addBox(0.0F, -1.0F, -1.0F, 5.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(1.5F, -3.0F, 0.0F, 0.0F, 0.0F, -0.4189F)
        );

        PartDefinition sword_wing_spine_l_part = weapon_main.addOrReplaceChild(
            "sword_wing_spine_l_part",
            CubeListBuilder.create()
                .texOffs(163, 161).addBox(0.5F, 0.3F, -0.5F, 4.0F, 1.0F, 1.0F, new CubeDeformation(-0.05F))
            , PartPose.offsetAndRotation(1.5F, -3.0F, 0.0F, 0.0F, 0.0F, -0.4189F)
        );

        PartDefinition sword_wing2_l_part = weapon_main.addOrReplaceChild(
            "sword_wing2_l_part",
            CubeListBuilder.create()
                .texOffs(98, 157).addBox(-0.5F, -1.5F, -0.5F, 5.0F, 2.0F, 1.0F, new CubeDeformation(-0.06F))
            , PartPose.offsetAndRotation(5.5F, -4.5F, 0.0F, 0.0F, 0.0F, -0.9774F)
        );

        PartDefinition sword_barb_l_part = weapon_main.addOrReplaceChild(
            "sword_barb_l_part",
            CubeListBuilder.create()
                .texOffs(203, 161).addBox(-0.5F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F, new CubeDeformation(-0.12F))
            , PartPose.offsetAndRotation(4.5F, -2.0F, 0.0F, 0.0F, 0.0F, 0.4189F)
        );

        PartDefinition sword_spur_r_part = weapon_main.addOrReplaceChild(
            "sword_spur_r_part",
            CubeListBuilder.create()
                .texOffs(44, 146).addBox(-2.0F, -3.0F, -0.5F, 2.0F, 4.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(-1.7F, -9.5F, 0.0F, 0.0F, 0.0F, -0.4538F)
        );

        PartDefinition sword_spur_l_part = weapon_main.addOrReplaceChild(
            "sword_spur_l_part",
            CubeListBuilder.create()
                .texOffs(37, 146).addBox(0.0F, -3.0F, -0.5F, 2.0F, 4.0F, 1.0F, new CubeDeformation(-0.1F))
            , PartPose.offsetAndRotation(1.7F, -9.5F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition left_arm = torso.addOrReplaceChild(
            "left_arm",
            CubeListBuilder.create()
                .texOffs(1, 54).addBox(-0.5F, 1.0F, -2.5F, 5.0F, 10.0F, 5.0F)
            , PartPose.offsetAndRotation(9.5F, -14.5F, 0.0F, -0.1396F, 0.0F, 0.1571F)
        );

        PartDefinition left_pauldron_t1_part = left_arm.addOrReplaceChild(
            "left_pauldron_t1_part",
            CubeListBuilder.create()
                .texOffs(1, 85).addBox(-0.5F, -1.5F, -4.5F, 6.0F, 3.0F, 9.0F)
            , PartPose.offsetAndRotation(-1.5F, -1.5F, 0.0F, 0.0F, 0.0F, 0.2443F)
        );

        PartDefinition left_pauldron_t2_part = left_arm.addOrReplaceChild(
            "left_pauldron_t2_part",
            CubeListBuilder.create()
                .texOffs(146, 54).addBox(-0.5F, -1.0F, -5.0F, 7.0F, 4.0F, 10.0F)
            , PartPose.offsetAndRotation(0.5F, 0.5F, 0.0F, 0.0F, 0.0F, 0.4538F)
        );

        PartDefinition left_pauldron_fin_part = left_arm.addOrReplaceChild(
            "left_pauldron_fin_part",
            CubeListBuilder.create()
                .texOffs(76, 139).addBox(-0.5F, -3.0F, -1.0F, 5.0F, 3.0F, 2.0F)
            , PartPose.offsetAndRotation(2.5F, -0.5F, 0.0F, 0.0F, 0.0F, 0.5585F)
        );

        PartDefinition left_pauldron_t3_part = left_arm.addOrReplaceChild(
            "left_pauldron_t3_part",
            CubeListBuilder.create()
                .texOffs(63, 85).addBox(-0.5F, -0.5F, -4.0F, 5.0F, 4.0F, 8.0F)
            , PartPose.offsetAndRotation(2.5F, 4.0F, 0.0F, 0.0F, 0.0F, 0.6981F)
        );

        PartDefinition left_forearm = left_arm.addOrReplaceChild(
            "left_forearm",
            CubeListBuilder.create()
                .texOffs(216, 54).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 10.0F, 4.0F)
                .texOffs(80, 110).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 5.0F, 5.0F)
                .texOffs(223, 110).addBox(-2.0F, 4.5F, -2.0F, 4.0F, 5.0F, 4.0F, new CubeDeformation(0.22F))
                .texOffs(110, 131).addBox(-2.5F, 4.5F, -2.5F, 5.0F, 1.0F, 5.0F, new CubeDeformation(0.14F))
                .texOffs(25, 139).addBox(-2.0F, 9.0F, -2.0F, 4.0F, 1.0F, 4.0F, new CubeDeformation(0.34F))
                .texOffs(205, 121).addBox(-2.0F, 9.5F, -2.0F, 4.0F, 3.0F, 4.0F)
                .texOffs(184, 139).addBox(1.7F, 11.3F, -2.0F, 1.0F, 1.0F, 4.0F, new CubeDeformation(0.06F))
                .texOffs(1, 161).addBox(-2.2F, 10.5F, -2.6F, 2.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(2.0F, 11.0F, 0.0F, -0.4538F, -0.2443F, -0.0698F)
        );

        PartDefinition l_couter_shell_part = left_forearm.addOrReplaceChild(
            "l_couter_shell_part",
            CubeListBuilder.create()
                .texOffs(152, 131).addBox(-2.0F, -2.0F, -0.7F, 4.0F, 4.0F, 2.0F)
            , PartPose.offsetAndRotation(0.0F, 0.0F, 2.2F, -0.384F, 0.0F, 0.1396F)
        );

        PartDefinition l_couter_fin_part = left_forearm.addOrReplaceChild(
            "l_couter_fin_part",
            CubeListBuilder.create()
                .texOffs(169, 121).addBox(-0.5F, -2.0F, -1.5F, 1.0F, 5.0F, 3.0F)
            , PartPose.offsetAndRotation(2.0F, 0.0F, 2.0F, -0.4538F, -0.2793F, 0.2793F)
        );

        PartDefinition l_couter_ridge_part = left_forearm.addOrReplaceChild(
            "l_couter_ridge_part",
            CubeListBuilder.create()
                .texOffs(141, 146).addBox(-0.5F, -2.0F, 1.0F, 1.0F, 4.0F, 1.0F, new CubeDeformation(-0.12F))
            , PartPose.offsetAndRotation(0.0F, 0.0F, 2.2F, -0.384F, 0.0F, 0.1396F)
        );

        PartDefinition l_vambrace_flange_part = left_forearm.addOrReplaceChild(
            "l_vambrace_flange_part",
            CubeListBuilder.create()
                .texOffs(172, 110).addBox(-0.2F, -0.5F, -1.0F, 1.0F, 8.0F, 2.0F, new CubeDeformation(-0.08F))
            , PartPose.offsetAndRotation(2.2F, 1.5F, 0.0F, 0.0F, 0.0F, 0.1222F)
        );

        PartDefinition l_gauntlet_back_part = left_forearm.addOrReplaceChild(
            "l_gauntlet_back_part",
            CubeListBuilder.create()
                .texOffs(1, 131).addBox(-0.5F, -0.2F, -2.0F, 1.0F, 3.0F, 4.0F)
            , PartPose.offsetAndRotation(2.0F, 9.5F, 0.0F, 0.0F, 0.0F, 0.1396F)
        );

        PartDefinition l_gauntlet_fingers_part = left_forearm.addOrReplaceChild(
            "l_gauntlet_fingers_part",
            CubeListBuilder.create()
                .texOffs(106, 139).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 2.0F, 3.0F)
            , PartPose.offsetAndRotation(0.0F, 12.0F, -0.5F, -0.2094F, 0.0F, -0.1396F)
        );

        PartDefinition weapon_off = left_forearm.addOrReplaceChild(
            "weapon_off",
            CubeListBuilder.create()
                .texOffs(206, 139).addBox(-1.5F, -2.0F, -2.0F, 3.0F, 3.0F, 2.0F)
                .texOffs(131, 1).addBox(-1.0F, -11.0F, -4.5F, 2.0F, 24.0F, 2.0F)
                .texOffs(1, 146).addBox(-1.0F, -14.0F, -4.5F, 2.0F, 3.0F, 2.0F)
                .texOffs(59, 131).addBox(-1.0F, 13.0F, -4.5F, 2.0F, 5.0F, 2.0F)
                .texOffs(178, 152).addBox(-0.5F, 18.0F, -4.0F, 1.0F, 3.0F, 1.0F)
                .texOffs(116, 152).addBox(-1.0F, -4.0F, -5.2F, 2.0F, 3.0F, 1.0F)
                .texOffs(77, 131).addBox(-0.5F, -10.0F, -5.3F, 1.0F, 6.0F, 1.0F)
                .texOffs(178, 85).addBox(-0.5F, -1.0F, -5.3F, 1.0F, 11.0F, 1.0F)
            , PartPose.offsetAndRotation(3.0F, 7.5F, -1.0F, 0.2094F, -0.8029F, 0.0F)
        );

        PartDefinition shield_face_r_part = weapon_off.addOrReplaceChild(
            "shield_face_r_part",
            CubeListBuilder.create()
                .texOffs(91, 33).addBox(-6.0F, -9.0F, -0.5F, 6.0F, 18.0F, 1.0F)
            , PartPose.offsetAndRotation(-0.5F, -2.0F, -3.5F, 0.0F, 0.3142F, 0.0F)
        );

        PartDefinition shield_face_l_part = weapon_off.addOrReplaceChild(
            "shield_face_l_part",
            CubeListBuilder.create()
                .texOffs(76, 33).addBox(0.0F, -9.0F, -0.5F, 6.0F, 18.0F, 1.0F)
            , PartPose.offsetAndRotation(0.5F, -2.0F, -3.5F, 0.0F, -0.3142F, 0.0F)
        );

        PartDefinition shield_crown_r_part = weapon_off.addOrReplaceChild(
            "shield_crown_r_part",
            CubeListBuilder.create()
                .texOffs(72, 157).addBox(-5.0F, -2.0F, -0.5F, 5.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(-0.5F, -11.0F, -3.5F, 0.0F, 0.3142F, -0.1396F)
        );

        PartDefinition shield_crown_l_part = weapon_off.addOrReplaceChild(
            "shield_crown_l_part",
            CubeListBuilder.create()
                .texOffs(59, 157).addBox(0.0F, -2.0F, -0.5F, 5.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(0.5F, -11.0F, -3.5F, 0.0F, -0.3142F, 0.1396F)
        );

        PartDefinition shield_taper1_r_part = weapon_off.addOrReplaceChild(
            "shield_taper1_r_part",
            CubeListBuilder.create()
                .texOffs(171, 139).addBox(-5.0F, -2.0F, -0.5F, 5.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-0.5F, 9.0F, -3.5F, 0.0F, 0.3142F, 0.0F)
        );

        PartDefinition shield_taper1_l_part = weapon_off.addOrReplaceChild(
            "shield_taper1_l_part",
            CubeListBuilder.create()
                .texOffs(158, 139).addBox(0.0F, -2.0F, -0.5F, 5.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.5F, 9.0F, -3.5F, 0.0F, -0.3142F, 0.0F)
        );

        PartDefinition shield_taper2_r_part = weapon_off.addOrReplaceChild(
            "shield_taper2_r_part",
            CubeListBuilder.create()
                .texOffs(19, 146).addBox(-3.0F, -2.0F, -0.5F, 3.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-0.5F, 13.0F, -3.5F, 0.0F, 0.3142F, 0.0F)
        );

        PartDefinition shield_taper2_l_part = weapon_off.addOrReplaceChild(
            "shield_taper2_l_part",
            CubeListBuilder.create()
                .texOffs(10, 146).addBox(0.0F, -2.0F, -0.5F, 3.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(0.5F, 13.0F, -3.5F, 0.0F, -0.3142F, 0.0F)
        );

        PartDefinition shield_wing_r_part = weapon_off.addOrReplaceChild(
            "shield_wing_r_part",
            CubeListBuilder.create()
                .texOffs(179, 157).addBox(-4.0F, -1.5F, -0.5F, 4.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(-1.0F, -2.5F, -4.3F, 0.0F, 0.3142F, 0.2793F)
        );

        PartDefinition shield_wing_l_part = weapon_off.addOrReplaceChild(
            "shield_wing_l_part",
            CubeListBuilder.create()
                .texOffs(168, 157).addBox(0.0F, -1.5F, -0.5F, 4.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(1.0F, -2.5F, -4.3F, 0.0F, -0.3142F, -0.2793F)
        );

        PartDefinition right_wing_inner = torso.addOrReplaceChild(
            "right_wing_inner",
            CubeListBuilder.create()
                .texOffs(34, 152).addBox(-14.0F, -1.0F, -0.5F, 14.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(-3.5F, -15.0F, 5.0F, -0.1396F, 0.4189F, 0.4538F)
        );

        PartDefinition right_covert_in_1_part = right_wing_inner.addOrReplaceChild(
            "right_covert_in_1_part",
            CubeListBuilder.create()
                .texOffs(198, 70).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 12.0F, 1.0F)
            , PartPose.offsetAndRotation(-3.5F, 0.5F, 1.8F, 0.1571F, -0.0873F, -0.1396F)
        );

        PartDefinition right_covert_in_2_part = right_wing_inner.addOrReplaceChild(
            "right_covert_in_2_part",
            CubeListBuilder.create()
                .texOffs(107, 54).addBox(-3.0F, 0.0F, -0.5F, 6.0F, 14.0F, 1.0F)
            , PartPose.offsetAndRotation(-9.0F, 0.5F, 1.9F, 0.1571F, -0.0873F, -0.0175F)
        );

        PartDefinition right_feather_in_1_part = right_wing_inner.addOrReplaceChild(
            "right_feather_in_1_part",
            CubeListBuilder.create()
                .texOffs(63, 33).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 19.0F, 1.0F)
            , PartPose.offsetAndRotation(-3.5F, 0.5F, 0.5F, -0.0698F, -0.0698F, -0.1745F)
        );

        PartDefinition right_feather_in_2_part = right_wing_inner.addOrReplaceChild(
            "right_feather_in_2_part",
            CubeListBuilder.create()
                .texOffs(166, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 23.0F, 1.0F)
            , PartPose.offsetAndRotation(-7.5F, 0.5F, 1.0F, -0.0698F, -0.0698F, -0.0698F)
        );

        PartDefinition right_feather_in_3_part = right_wing_inner.addOrReplaceChild(
            "right_feather_in_3_part",
            CubeListBuilder.create()
                .texOffs(105, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 26.0F, 1.0F)
            , PartPose.offsetAndRotation(-12.0F, 0.5F, 0.6F, -0.0698F, -0.0698F, 0.0524F)
        );

        PartDefinition right_wing_mid = right_wing_inner.addOrReplaceChild(
            "right_wing_mid",
            CubeListBuilder.create()
                .texOffs(203, 146).addBox(-16.0F, -1.0F, -1.0F, 16.0F, 2.0F, 2.0F)
                .texOffs(217, 131).addBox(-2.0F, -2.0F, -1.5F, 3.0F, 3.0F, 3.0F)
            , PartPose.offsetAndRotation(-14.0F, 0.0F, 0.5F, 0.0F, 0.1745F, -0.2793F)
        );

        PartDefinition right_wing_talon_1 = right_wing_mid.addOrReplaceChild(
            "right_wing_talon_1",
            CubeListBuilder.create()
                .texOffs(168, 152).addBox(-0.5F, -2.7F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.06F))
            , PartPose.offsetAndRotation(-0.5F, -1.8F, -0.5F, -0.2793F, 0.0F, -0.2793F)
        );

        PartDefinition right_wing_talon_2 = right_wing_talon_1.addOrReplaceChild(
            "right_wing_talon_2",
            CubeListBuilder.create()
                .texOffs(173, 152).addBox(-0.5F, -2.7F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.22F))
            , PartPose.offsetAndRotation(0.0F, -2.4F, 0.0F, -0.3142F, 0.0F, -0.1745F)
        );

        PartDefinition right_covert_mid_1_part = right_wing_mid.addOrReplaceChild(
            "right_covert_mid_1_part",
            CubeListBuilder.create()
                .texOffs(216, 33).addBox(-3.0F, 0.0F, -0.5F, 6.0F, 15.0F, 1.0F)
            , PartPose.offsetAndRotation(-3.0F, 0.5F, 1.3F, 0.1571F, -0.0873F, 0.3491F)
        );

        PartDefinition right_covert_mid_2_part = right_wing_mid.addOrReplaceChild(
            "right_covert_mid_2_part",
            CubeListBuilder.create()
                .texOffs(122, 54).addBox(-3.0F, 0.0F, -0.5F, 6.0F, 14.0F, 1.0F)
            , PartPose.offsetAndRotation(-9.0F, 0.5F, 1.5F, 0.1571F, -0.0873F, 0.4887F)
        );

        PartDefinition right_feather_mid_1_part = right_wing_mid.addOrReplaceChild(
            "right_feather_mid_1_part",
            CubeListBuilder.create()
                .texOffs(40, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 29.0F, 1.0F)
            , PartPose.offsetAndRotation(-2.0F, 0.5F, 0.6F, -0.0873F, -0.0698F, 0.3491F)
        );

        PartDefinition right_feather_mid_2_part = right_wing_mid.addOrReplaceChild(
            "right_feather_mid_2_part",
            CubeListBuilder.create()
                .texOffs(14, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 30.0F, 1.0F)
            , PartPose.offsetAndRotation(-6.5F, 0.5F, 0.1F, -0.0873F, -0.0698F, 0.4712F)
        );

        PartDefinition right_feather_mid_3_part = right_wing_mid.addOrReplaceChild(
            "right_feather_mid_3_part",
            CubeListBuilder.create()
                .texOffs(66, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 28.0F, 1.0F)
            , PartPose.offsetAndRotation(-11.5F, 0.5F, 0.6F, -0.0873F, -0.0698F, 0.6109F)
        );

        PartDefinition right_wing_outer = right_wing_mid.addOrReplaceChild(
            "right_wing_outer",
            CubeListBuilder.create()
                .texOffs(224, 152).addBox(-14.0F, -1.0F, -0.5F, 14.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(-16.0F, 0.0F, 0.0F, 0.0F, 0.2443F, -0.384F)
        );

        PartDefinition right_covert_out_1_part = right_wing_outer.addOrReplaceChild(
            "right_covert_out_1_part",
            CubeListBuilder.create()
                .texOffs(155, 70).addBox(-3.0F, 0.0F, -0.5F, 6.0F, 12.0F, 1.0F)
            , PartPose.offsetAndRotation(-2.5F, 0.2F, 1.2F, 0.1571F, -0.0873F, 0.9599F)
        );

        PartDefinition right_feather_out_1_part = right_wing_outer.addOrReplaceChild(
            "right_feather_out_1_part",
            CubeListBuilder.create()
                .texOffs(118, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 26.0F, 1.0F)
            , PartPose.offsetAndRotation(-1.0F, 0.0F, 0.1F, -0.0873F, -0.0698F, 1.0123F)
        );

        PartDefinition right_feather_out_2_part = right_wing_outer.addOrReplaceChild(
            "right_feather_out_2_part",
            CubeListBuilder.create()
                .texOffs(179, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 23.0F, 1.0F)
            , PartPose.offsetAndRotation(-6.0F, 0.0F, 0.6F, -0.0873F, -0.0698F, 1.1519F)
        );

        PartDefinition right_feather_out_3_part = right_wing_outer.addOrReplaceChild(
            "right_feather_out_3_part",
            CubeListBuilder.create()
                .texOffs(205, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 20.0F, 1.0F)
            , PartPose.offsetAndRotation(-10.5F, 0.0F, 0.2F, -0.0873F, -0.0698F, 1.2915F)
        );

        PartDefinition left_wing_inner = torso.addOrReplaceChild(
            "left_wing_inner",
            CubeListBuilder.create()
                .texOffs(1, 152).addBox(0.0F, -1.0F, -0.5F, 14.0F, 2.0F, 2.0F)
            , PartPose.offsetAndRotation(3.5F, -15.0F, 5.0F, -0.1396F, -0.4189F, -0.4538F)
        );

        PartDefinition left_covert_in_1_part = left_wing_inner.addOrReplaceChild(
            "left_covert_in_1_part",
            CubeListBuilder.create()
                .texOffs(185, 70).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 12.0F, 1.0F)
            , PartPose.offsetAndRotation(3.5F, 0.5F, 1.8F, 0.1571F, 0.0873F, 0.1396F)
        );

        PartDefinition left_covert_in_2_part = left_wing_inner.addOrReplaceChild(
            "left_covert_in_2_part",
            CubeListBuilder.create()
                .texOffs(77, 54).addBox(-3.0F, 0.0F, -0.5F, 6.0F, 14.0F, 1.0F)
            , PartPose.offsetAndRotation(9.0F, 0.5F, 1.9F, 0.1571F, 0.0873F, 0.0175F)
        );

        PartDefinition left_feather_in_1_part = left_wing_inner.addOrReplaceChild(
            "left_feather_in_1_part",
            CubeListBuilder.create()
                .texOffs(50, 33).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 19.0F, 1.0F)
            , PartPose.offsetAndRotation(3.5F, 0.5F, 0.5F, -0.0698F, 0.0698F, 0.1745F)
        );

        PartDefinition left_feather_in_2_part = left_wing_inner.addOrReplaceChild(
            "left_feather_in_2_part",
            CubeListBuilder.create()
                .texOffs(140, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 23.0F, 1.0F)
            , PartPose.offsetAndRotation(7.5F, 0.5F, 1.0F, -0.0698F, 0.0698F, 0.0698F)
        );

        PartDefinition left_feather_in_3_part = left_wing_inner.addOrReplaceChild(
            "left_feather_in_3_part",
            CubeListBuilder.create()
                .texOffs(79, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 26.0F, 1.0F)
            , PartPose.offsetAndRotation(12.0F, 0.5F, 0.6F, -0.0698F, 0.0698F, -0.0524F)
        );

        PartDefinition left_wing_mid = left_wing_inner.addOrReplaceChild(
            "left_wing_mid",
            CubeListBuilder.create()
                .texOffs(166, 146).addBox(0.0F, -1.0F, -1.0F, 16.0F, 2.0F, 2.0F)
                .texOffs(178, 131).addBox(-1.0F, -2.0F, -1.5F, 3.0F, 3.0F, 3.0F)
            , PartPose.offsetAndRotation(14.0F, 0.0F, 0.5F, 0.0F, -0.1745F, 0.2793F)
        );

        PartDefinition left_wing_talon_1 = left_wing_mid.addOrReplaceChild(
            "left_wing_talon_1",
            CubeListBuilder.create()
                .texOffs(158, 152).addBox(-0.5F, -2.7F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.06F))
            , PartPose.offsetAndRotation(0.5F, -1.8F, -0.5F, -0.2793F, 0.0F, 0.2793F)
        );

        PartDefinition left_wing_talon_2 = left_wing_talon_1.addOrReplaceChild(
            "left_wing_talon_2",
            CubeListBuilder.create()
                .texOffs(163, 152).addBox(-0.5F, -2.7F, -0.5F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.22F))
            , PartPose.offsetAndRotation(0.0F, -2.4F, 0.0F, -0.3142F, 0.0F, 0.1745F)
        );

        PartDefinition left_covert_mid_1_part = left_wing_mid.addOrReplaceChild(
            "left_covert_mid_1_part",
            CubeListBuilder.create()
                .texOffs(201, 33).addBox(-3.0F, 0.0F, -0.5F, 6.0F, 15.0F, 1.0F)
            , PartPose.offsetAndRotation(3.0F, 0.5F, 1.3F, 0.1571F, 0.0873F, -0.3491F)
        );

        PartDefinition left_covert_mid_2_part = left_wing_mid.addOrReplaceChild(
            "left_covert_mid_2_part",
            CubeListBuilder.create()
                .texOffs(92, 54).addBox(-3.0F, 0.0F, -0.5F, 6.0F, 14.0F, 1.0F)
            , PartPose.offsetAndRotation(9.0F, 0.5F, 1.5F, 0.1571F, 0.0873F, -0.4887F)
        );

        PartDefinition left_feather_mid_1_part = left_wing_mid.addOrReplaceChild(
            "left_feather_mid_1_part",
            CubeListBuilder.create()
                .texOffs(27, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 29.0F, 1.0F)
            , PartPose.offsetAndRotation(2.0F, 0.5F, 0.6F, -0.0873F, 0.0698F, -0.3491F)
        );

        PartDefinition left_feather_mid_2_part = left_wing_mid.addOrReplaceChild(
            "left_feather_mid_2_part",
            CubeListBuilder.create()
                .texOffs(1, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 30.0F, 1.0F)
            , PartPose.offsetAndRotation(6.5F, 0.5F, 0.1F, -0.0873F, 0.0698F, -0.4712F)
        );

        PartDefinition left_feather_mid_3_part = left_wing_mid.addOrReplaceChild(
            "left_feather_mid_3_part",
            CubeListBuilder.create()
                .texOffs(53, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 28.0F, 1.0F)
            , PartPose.offsetAndRotation(11.5F, 0.5F, 0.6F, -0.0873F, 0.0698F, -0.6109F)
        );

        PartDefinition left_wing_outer = left_wing_mid.addOrReplaceChild(
            "left_wing_outer",
            CubeListBuilder.create()
                .texOffs(193, 152).addBox(0.0F, -1.0F, -0.5F, 14.0F, 2.0F, 1.0F)
            , PartPose.offsetAndRotation(16.0F, 0.0F, 0.0F, 0.0F, -0.2443F, 0.384F)
        );

        PartDefinition left_covert_out_1_part = left_wing_outer.addOrReplaceChild(
            "left_covert_out_1_part",
            CubeListBuilder.create()
                .texOffs(125, 70).addBox(-3.0F, 0.0F, -0.5F, 6.0F, 12.0F, 1.0F)
            , PartPose.offsetAndRotation(2.5F, 0.2F, 1.2F, 0.1571F, 0.0873F, -0.9599F)
        );

        PartDefinition left_feather_out_1_part = left_wing_outer.addOrReplaceChild(
            "left_feather_out_1_part",
            CubeListBuilder.create()
                .texOffs(92, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 26.0F, 1.0F)
            , PartPose.offsetAndRotation(1.0F, 0.0F, 0.1F, -0.0873F, 0.0698F, -1.0123F)
        );

        PartDefinition left_feather_out_2_part = left_wing_outer.addOrReplaceChild(
            "left_feather_out_2_part",
            CubeListBuilder.create()
                .texOffs(153, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 23.0F, 1.0F)
            , PartPose.offsetAndRotation(6.0F, 0.0F, 0.6F, -0.0873F, 0.0698F, -1.1519F)
        );

        PartDefinition left_feather_out_3_part = left_wing_outer.addOrReplaceChild(
            "left_feather_out_3_part",
            CubeListBuilder.create()
                .texOffs(192, 1).addBox(-2.5F, 0.0F, -0.5F, 5.0F, 20.0F, 1.0F)
            , PartPose.offsetAndRotation(10.5F, 0.0F, 0.2F, -0.0873F, 0.0698F, -1.2915F)
        );

        return LayerDefinition.create(meshDefinition, 256, 256);
    }

    @Override
    public void setupAnim(BossAlkasRenderState state) {
        super.setupAnim(state);
        this.idleAnimation.apply(state.idleState, state.ageInTicks);
        this.walkAnimation.applyWalk(state.walkAnimationPos, state.walkAnimationSpeed, 1.5F, 2.5F);
        this.slashCleaveAnimation.apply(state.slashCleaveState, state.ageInTicks);
        this.chargeRushAnimation.apply(state.chargeRushState, state.ageInTicks);
        this.shieldSlamAnimation.apply(state.shieldSlamState, state.ageInTicks);
        this.phase2IgniteAnimation.apply(state.phase2IgniteState, state.ageInTicks);
        this.staggeredAnimation.apply(state.staggeredState, state.ageInTicks);
        this.deathAnimation.apply(state.deathState, state.ageInTicks);
        this.head.yRot += state.yRot * Mth.DEG_TO_RAD * 0.50F;
        this.head.xRot += state.xRot * Mth.DEG_TO_RAD * 0.40F;
        // Subtle procedural halo levitation spin (World-Tick driven for pause parity)
        this.halo.zRot += state.ageInTicks * (state.phaseTwoActive ? 0.045F : 0.014F);
    }
}
