package com.realmbridge.rpg.client.render.model;

import com.realmbridge.rpg.client.render.animation.TaixuSteleAnimations;
import com.realmbridge.rpg.client.render.state.TaixuSteleRenderState;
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
 * Native MC 26.1.2 / NeoForge 26.1.2 EntityModel for prop_taixu_stele (v2).
 * UV Space: 128x128 mapped to 256x256 PNG (32px/block).
 * Note: super.setupAnim(state) in MC 26.1.2 resets all ModelPart poses automatically.
 */
public class TaixuSteleModel extends EntityModel<TaixuSteleRenderState> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
        Identifier.fromNamespaceAndPath("realmbridge", "prop_taixu_stele"), "main"
    );

    private final ModelPart root;


    private final KeyframeAnimation idleAnimation;
    private final KeyframeAnimation pulseSlashAnimation;

    public TaixuSteleModel(ModelPart root) {
        super(root);
        this.root = root.getChild("root");


        this.idleAnimation = TaixuSteleAnimations.IDLE.bake(root);
        this.pulseSlashAnimation = TaixuSteleAnimations.PULSE_SLASH.bake(root);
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
                .texOffs(1, 26).addBox(-9.0F, -3.0F, -7.0F, 18.0F, 3.0F, 14.0F)
                .texOffs(66, 26).addBox(-7.0F, -6.0F, -5.0F, 14.0F, 3.0F, 10.0F)
            , PartPose.offset(0.0F, 0.0F, 0.0F)
        );

        PartDefinition rubble_rock_r_part = base.addOrReplaceChild(
            "rubble_rock_r_part",
            CubeListBuilder.create()
                .texOffs(107, 44).addBox(-2.0F, -2.0F, -2.0F, 4.0F, 4.0F, 4.0F)
            , PartPose.offsetAndRotation(-8.0F, -2.0F, -4.0F, -0.1047F, -0.3142F, -0.1745F)
        );

        PartDefinition rubble_rock_l_part = base.addOrReplaceChild(
            "rubble_rock_l_part",
            CubeListBuilder.create()
                .texOffs(61, 44).addBox(-2.0F, -2.5F, -2.5F, 4.0F, 5.0F, 5.0F)
            , PartPose.offsetAndRotation(8.0F, -2.5F, 3.5F, 0.1396F, 0.384F, 0.2094F)
        );

        PartDefinition embedded_sword = base.addOrReplaceChild(
            "embedded_sword",
            CubeListBuilder.create()
                .texOffs(89, 44).addBox(-1.0F, -6.0F, -0.5F, 2.0F, 9.0F, 1.0F)
                .texOffs(61, 56).addBox(-2.0F, -7.5F, -1.0F, 4.0F, 2.0F, 2.0F)
                .texOffs(56, 56).addBox(-0.5F, -11.5F, -0.5F, 1.0F, 4.0F, 1.0F)
            , PartPose.offsetAndRotation(-6.5F, -5.0F, -4.5F, 0.384F, -0.3142F, -0.4887F)
        );

        PartDefinition stele_body = base.addOrReplaceChild(
            "stele_body",
            CubeListBuilder.create()
                .texOffs(1, 1).addBox(-5.5F, -18.0F, -3.0F, 11.0F, 18.0F, 6.0F)
                .texOffs(36, 1).addBox(-5.0F, -33.0F, -2.5F, 10.0F, 15.0F, 5.0F)
                .texOffs(80, 44).addBox(-1.0F, -38.0F, -1.0F, 2.0F, 8.0F, 2.0F)
                .texOffs(22, 44).addBox(-6.0F, -19.5F, -3.5F, 12.0F, 3.0F, 7.0F)
                .texOffs(74, 56).addBox(-1.5F, -19.8F, -4.0F, 3.0F, 3.0F, 1.0F)
            , PartPose.offsetAndRotation(0.0F, -6.0F, 0.0F, 0.0F, 0.0F, -0.0524F)
        );

        PartDefinition stele_crest_l_part = stele_body.addOrReplaceChild(
            "stele_crest_l_part",
            CubeListBuilder.create()
                .texOffs(1, 44).addBox(-3.0F, -6.5F, -2.0F, 6.0F, 7.0F, 4.0F)
            , PartPose.offsetAndRotation(1.5F, -33.0F, 0.0F, 0.0F, 0.0F, 0.1745F)
        );

        PartDefinition stele_crest_r_part = stele_body.addOrReplaceChild(
            "stele_crest_r_part",
            CubeListBuilder.create()
                .texOffs(1, 56).addBox(-2.0F, -3.5F, -2.0F, 4.0F, 4.0F, 4.0F)
            , PartPose.offsetAndRotation(-2.5F, -33.0F, 0.0F, 0.0F, 0.0F, -0.2443F)
        );

        PartDefinition talisman_1 = stele_body.addOrReplaceChild(
            "talisman_1",
            CubeListBuilder.create()
                .texOffs(96, 44).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 8.0F, 1.0F, new CubeDeformation(-0.24F))
            , PartPose.offsetAndRotation(3.2F, -17.0F, -4.1F, -0.1396F, 0.0F, 0.1047F)
        );

        PartDefinition talisman_2 = talisman_1.addOrReplaceChild(
            "talisman_2",
            CubeListBuilder.create()
                .texOffs(18, 56).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 7.0F, 1.0F, new CubeDeformation(-0.24F))
            , PartPose.offsetAndRotation(0.0F, 8.0F, 0.0F, -0.1745F, 0.0F, 0.1047F)
        );

        PartDefinition crown_shards = stele_body.addOrReplaceChild(
            "crown_shards",
            CubeListBuilder.create()
            , PartPose.offset(0.0F, -37.0F, 0.0F)
        );

        PartDefinition shard_1_part = crown_shards.addOrReplaceChild(
            "shard_1_part",
            CubeListBuilder.create()
                .texOffs(29, 56).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 4.0F, 2.0F)
            , PartPose.offsetAndRotation(-5.5F, -1.0F, 0.0F, -0.2443F, -0.384F, -0.3142F)
        );

        PartDefinition shard_2_part = crown_shards.addOrReplaceChild(
            "shard_2_part",
            CubeListBuilder.create()
                .texOffs(38, 56).addBox(-1.0F, -1.5F, -1.0F, 2.0F, 3.0F, 2.0F)
            , PartPose.offsetAndRotation(5.5F, -2.0F, 2.5F, 0.2793F, 0.3142F, 0.384F)
        );

        PartDefinition shard_3_part = crown_shards.addOrReplaceChild(
            "shard_3_part",
            CubeListBuilder.create()
                .texOffs(47, 56).addBox(-1.0F, -1.5F, -1.0F, 2.0F, 3.0F, 2.0F)
            , PartPose.offsetAndRotation(-0.5F, -4.5F, -0.5F, -0.4189F, -0.7854F, 0.2094F)
        );

        return LayerDefinition.create(meshDefinition, 128, 128);
    }

    @Override
    public void setupAnim(TaixuSteleRenderState state) {
        super.setupAnim(state);
        this.idleAnimation.apply(state.idleState, state.ageInTicks);
        this.pulseSlashAnimation.apply(state.pulseSlashState, state.ageInTicks);


    }
}
