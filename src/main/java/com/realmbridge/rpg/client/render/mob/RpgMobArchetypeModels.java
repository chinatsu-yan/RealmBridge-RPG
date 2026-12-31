package com.realmbridge.rpg.client.render.mob;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeAnimations.HotReloadableClip;
import java.util.Locale;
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
 * Generated MC 26.1.2 / NeoForge 26.1.2 V1 Reusable Mob Archetype EntityModels (4 Archetypes).
 * All 4 skeletons use 128x128 UV -> 256x256 PNG (32px/block density) and support per-mob
 * toggleable feature bone silhouettes, NeoForge JSON hot-reload animations, and stagger droop.
 * Note: super.setupAnim(state) in MC 26.1.2 automatically resets all ModelPart poses.
 */
public final class RpgMobArchetypeModels {
    private RpgMobArchetypeModels() {}

    public enum Archetype {
        MOB_AGILE_SMALL("mob_agile_small", 0.42F),
        MOB_QUADRUPED_BEAST("mob_quadruped_beast", 0.62F),
        MOB_HUMANOID_FIGHTER("mob_humanoid_fighter", 0.58F),
        MOB_FLOATING_CONSTRUCT("mob_floating_construct", 0.56F);

        private final String canonicalId;
        private final float shadowRadius;

        Archetype(String canonicalId, float shadowRadius) {
            this.canonicalId = canonicalId;
            this.shadowRadius = shadowRadius;
        }

        public String canonicalId() {
            return this.canonicalId;
        }

        public float shadowRadius() {
            return this.shadowRadius;
        }

        public Identifier defaultTexture() {
            return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "textures/entity/mob/" + this.canonicalId + ".png");
        }

        public Identifier defaultEmissiveTexture() {
            return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "textures/entity/mob/" + this.canonicalId + "_emissive.png");
        }

        /**
         * Resolves both datapack short IDs ("small_agile", "quadruped", "humanoid", "floating_construct", "prop")
         * and canonical model IDs ("mob_agile_small", "mob_quadruped_beast", "mob_humanoid_fighter", "mob_floating_construct").
         */
        public static Archetype fromId(String id) {
            if (id == null || id.isBlank()) {
                return MOB_HUMANOID_FIGHTER;
            }
            return switch (id.trim().toLowerCase(Locale.ROOT)) {
                case "small_agile", "agile_small", "mob_agile_small" -> MOB_AGILE_SMALL;
                case "quadruped", "quadruped_beast", "mob_quadruped_beast" -> MOB_QUADRUPED_BEAST;
                case "floating_construct", "construct", "mob_floating_construct", "prop" -> MOB_FLOATING_CONSTRUCT;
                default -> MOB_HUMANOID_FIGHTER;
            };
        }
    }

    public abstract static class ArchetypeModel extends EntityModel<RpgMobArchetypeRenderState> {
        protected final HotReloadableClip idleClip;
        protected final HotReloadableClip walkClip;
        protected final HotReloadableClip attackClip;
        protected final HotReloadableClip hurtClip;
        protected final HotReloadableClip deathClip;

        protected ArchetypeModel(
            ModelPart root,
            String archetypeId,
            net.minecraft.client.animation.AnimationDefinition idleDef,
            net.minecraft.client.animation.AnimationDefinition walkDef,
            net.minecraft.client.animation.AnimationDefinition attackDef,
            net.minecraft.client.animation.AnimationDefinition hurtDef,
            net.minecraft.client.animation.AnimationDefinition deathDef
        ) {
            super(root);
            this.idleClip = new HotReloadableClip(root, archetypeId, "idle", idleDef);
            this.walkClip = new HotReloadableClip(root, archetypeId, "walk", walkDef);
            this.attackClip = new HotReloadableClip(root, archetypeId, "attack", attackDef);
            this.hurtClip = new HotReloadableClip(root, archetypeId, "hurt", hurtDef);
            this.deathClip = new HotReloadableClip(root, archetypeId, "death", deathDef);
        }

        protected void applyStandardLifecycleAnimations(RpgMobArchetypeRenderState state) {
            if (state.deathState.isStarted()) {
                this.deathClip.resolve().apply(state.deathState, state.ageInTicks);
                return;
            }
            if (state.deathTime > 0.0F) {
                float progress = Mth.clamp(state.deathTime / 20.0F, 0.0F, 1.0F);
                long ms = (long) (progress * this.deathClip.lengthInSeconds() * 1000.0F);
                this.deathClip.resolve().apply(ms, 1.0F);
                return;
            }

            float idleWeight = Mth.clamp(1.0F - state.walkAnimationSpeed * 1.25F, 0.25F, 1.0F);
            if (state.idleState.isStarted()) {
                this.idleClip.resolve().apply(state.idleState, state.ageInTicks);
            } else {
                this.idleClip.resolve().apply((long) (state.ageInTicks * 50.0F), idleWeight);
            }

            if (state.walkAnimationSpeed > 0.01F) {
                this.walkClip.resolve().applyWalk(state.walkAnimationPos, state.walkAnimationSpeed, 1.75F, 2.4F);
            }

            if (state.attackState.isStarted()) {
                this.attackClip.resolve().apply(state.attackState, state.ageInTicks);
            } else if (state.attackAnimProgress > 0.001F) {
                long ms = (long) (Mth.clamp(state.attackAnimProgress, 0.0F, 1.0F) * this.attackClip.lengthInSeconds() * 1000.0F);
                this.attackClip.resolve().apply(ms, 1.0F);
            }

            if (state.hurtState.isStarted()) {
                this.hurtClip.resolve().apply(state.hurtState, state.ageInTicks);
            } else if (state.hurtAnimProgress > 0.001F) {
                long ms = (long) (Mth.clamp(state.hurtAnimProgress, 0.0F, 1.0F) * this.hurtClip.lengthInSeconds() * 1000.0F);
                this.hurtClip.resolve().apply(ms, 1.0F);
            }
        }
    }

    // =========================================================================
    // 1. MOB_AGILE_SMALL (Goblin Scout / Flame Imp Servant / Mountain Spirit)
    // =========================================================================
    public static final class AgileSmallModel extends ArchetypeModel {
        public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "mob_agile_small"), "main"
        );

        private final ModelPart torso;
        private final ModelPart head;
        private final ModelPart featHood;
        private final ModelPart featHorns;
        private final ModelPart featMask;
        private final ModelPart weaponDagger;
        private final ModelPart weaponOrb;

        public AgileSmallModel(ModelPart root) {
            super(
                root,
                "mob_agile_small",
                RpgMobArchetypeAnimations.AGILE_SMALL_IDLE,
                RpgMobArchetypeAnimations.AGILE_SMALL_WALK,
                RpgMobArchetypeAnimations.AGILE_SMALL_ATTACK,
                RpgMobArchetypeAnimations.AGILE_SMALL_HURT,
                RpgMobArchetypeAnimations.AGILE_SMALL_DEATH
            );
            this.torso = root.getChild("root").getChild("pelvis").getChild("torso");
            this.head = root.getChild("root").getChild("pelvis").getChild("torso").getChild("head");
            this.featHood = root.getChild("root").getChild("pelvis").getChild("torso").getChild("head").getChild("feat_hood");
            this.featHorns = root.getChild("root").getChild("pelvis").getChild("torso").getChild("head").getChild("feat_horns");
            this.featMask = root.getChild("root").getChild("pelvis").getChild("torso").getChild("head").getChild("feat_mask");
            this.weaponDagger = root.getChild("root").getChild("pelvis").getChild("torso").getChild("right_arm").getChild("right_forearm").getChild("weapon_dagger");
            this.weaponOrb = root.getChild("root").getChild("pelvis").getChild("torso").getChild("left_arm").getChild("left_forearm").getChild("weapon_orb");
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
                    .texOffs(1, 25).addBox(-3.5F, -1.5F, -3.0F, 7.0F, 3.0F, 5.0F)
                    .texOffs(98, 15).addBox(-4.0F, -1.5F, -3.5F, 8.0F, 2.0F, 6.0F)
                    .texOffs(19, 55).addBox(-1.0F, -1.0F, -4.2F, 2.0F, 2.0F, 1.0F)
                , PartPose.offset(0.0F, -9.5F, 1.0F)
            );
            PartDefinition loin_front_part = pelvis.addOrReplaceChild(
                "loin_front_part",
                CubeListBuilder.create()
                    .texOffs(80, 42).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, -3.3F, -0.1396F, 0.0F, 0.0F)
            );
            PartDefinition tail_sash = pelvis.addOrReplaceChild(
                "tail_sash",
                CubeListBuilder.create()
                    .texOffs(54, 42).addBox(-0.5F, 0.0F, -0.2F, 1.0F, 1.0F, 5.0F)
                , PartPose.offsetAndRotation(0.0F, 2.0F, 2.4F, 0.1396F, 0.0F, 0.0F)
            );
            PartDefinition tail_sash_2_part = tail_sash.addOrReplaceChild(
                "tail_sash_2_part",
                CubeListBuilder.create()
                    .texOffs(67, 42).addBox(-1.0F, -1.5F, -0.2F, 2.0F, 2.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 4.8F, -0.4189F, 0.0F, 0.0F)
            );
            PartDefinition right_leg = pelvis.addOrReplaceChild(
                "right_leg",
                CubeListBuilder.create()
                    .texOffs(54, 15).addBox(-1.5F, 0.0F, -2.0F, 3.0F, 5.0F, 4.0F)
                    .texOffs(69, 34).addBox(-1.5F, 1.2F, -2.5F, 3.0F, 3.0F, 4.0F, new CubeDeformation(0.1F))
                , PartPose.offsetAndRotation(-3.0F, 0.5F, -0.2F, -0.3142F, 0.1396F, 0.0873F)
            );
            PartDefinition right_shin = right_leg.addOrReplaceChild(
                "right_shin",
                CubeListBuilder.create()
                    .texOffs(108, 34).addBox(-1.0F, -0.5F, -1.3F, 2.0F, 4.0F, 3.0F)
                    .texOffs(37, 34).addBox(-1.5F, 2.5F, -3.8F, 3.0F, 2.0F, 5.0F)
                    .texOffs(10, 55).addBox(-1.0F, 3.5F, -5.3F, 2.0F, 1.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 4.5F, 0.0F, 0.3142F, 0.0F, -0.0873F)
            );
            PartDefinition right_knee_part = right_shin.addOrReplaceChild(
                "right_knee_part",
                CubeListBuilder.create()
                    .texOffs(102, 49).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, -1.8F, 0.2094F, 0.0F, 0.0F)
            );
            PartDefinition left_leg = pelvis.addOrReplaceChild(
                "left_leg",
                CubeListBuilder.create()
                    .texOffs(39, 15).addBox(-1.5F, 0.0F, -2.0F, 3.0F, 5.0F, 4.0F)
                    .texOffs(54, 34).addBox(-1.5F, 1.2F, -2.5F, 3.0F, 3.0F, 4.0F, new CubeDeformation(0.1F))
                , PartPose.offsetAndRotation(3.0F, 0.5F, -0.2F, -0.3142F, -0.1396F, -0.0873F)
            );
            PartDefinition left_shin = left_leg.addOrReplaceChild(
                "left_shin",
                CubeListBuilder.create()
                    .texOffs(97, 34).addBox(-1.0F, -0.5F, -1.3F, 2.0F, 4.0F, 3.0F)
                    .texOffs(20, 34).addBox(-1.5F, 2.5F, -3.8F, 3.0F, 2.0F, 5.0F)
                    .texOffs(1, 55).addBox(-1.0F, 3.5F, -5.3F, 2.0F, 1.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 4.5F, 0.0F, 0.3142F, 0.0F, 0.0873F)
            );
            PartDefinition left_knee_part = left_shin.addOrReplaceChild(
                "left_knee_part",
                CubeListBuilder.create()
                    .texOffs(93, 49).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, -1.8F, 0.2094F, 0.0F, 0.0F)
            );
            PartDefinition torso = pelvis.addOrReplaceChild(
                "torso",
                CubeListBuilder.create()
                    .texOffs(30, 1).addBox(-3.5F, -7.0F, -3.0F, 7.0F, 7.0F, 5.0F)
                    .texOffs(88, 1).addBox(-4.0F, -6.0F, -3.7F, 8.0F, 4.0F, 6.0F)
                    .texOffs(26, 55).addBox(-1.0F, -5.0F, -4.2F, 2.0F, 2.0F, 1.0F)
                    .texOffs(69, 15).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 2.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, -1.0F, 0.0F, 0.2793F, 0.0F, 0.0F)
            );
            PartDefinition pauldron_r_part = torso.addOrReplaceChild(
                "pauldron_r_part",
                CubeListBuilder.create()
                    .texOffs(20, 15).addBox(-2.7F, -0.8F, -3.0F, 3.0F, 3.0F, 6.0F)
                , PartPose.offsetAndRotation(-3.5F, -6.7F, -0.8F, 0.0F, 0.0F, -0.3491F)
            );
            PartDefinition pauldron_l_part = torso.addOrReplaceChild(
                "pauldron_l_part",
                CubeListBuilder.create()
                    .texOffs(1, 15).addBox(-0.3F, -0.8F, -3.0F, 3.0F, 3.0F, 6.0F)
                , PartPose.offsetAndRotation(3.5F, -6.7F, -0.8F, 0.0F, 0.0F, 0.3491F)
            );
            PartDefinition cape_1 = torso.addOrReplaceChild(
                "cape_1",
                CubeListBuilder.create()
                    .texOffs(22, 42).addBox(-4.0F, 0.0F, -0.2F, 8.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -6.5F, 2.4F, 0.384F, 0.0F, 0.0F)
            );
            PartDefinition cape_2 = cape_1.addOrReplaceChild(
                "cape_2",
                CubeListBuilder.create()
                    .texOffs(1, 42).addBox(-4.5F, 0.0F, -0.2F, 9.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 5.0F, 0.0F, 0.2443F, 0.0F, 0.0F)
            );
            PartDefinition head = torso.addOrReplaceChild(
                "head",
                CubeListBuilder.create()
                    .texOffs(1, 1).addBox(-3.5F, -6.0F, -4.0F, 7.0F, 6.0F, 7.0F)
                , PartPose.offsetAndRotation(0.0F, -7.0F, -1.5F, -0.2094F, 0.0F, 0.0F)
            );
            PartDefinition brow_ridge_part = head.addOrReplaceChild(
                "brow_ridge_part",
                CubeListBuilder.create()
                    .texOffs(1, 49).addBox(-4.0F, -1.0F, -1.4F, 8.0F, 2.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, -5.0F, -3.3F, 0.1745F, 0.0F, 0.0F)
            );
            PartDefinition snout_chin_part = head.addOrReplaceChild(
                "snout_chin_part",
                CubeListBuilder.create()
                    .texOffs(80, 49).addBox(-2.0F, -1.0F, -1.1F, 4.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -1.0F, -4.0F, -0.1396F, 0.0F, 0.0F)
            );
            PartDefinition ear_right = head.addOrReplaceChild(
                "ear_right",
                CubeListBuilder.create()
                    .texOffs(65, 49).addBox(-5.0F, -1.0F, -1.0F, 5.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(-3.2F, -3.7F, -0.5F, -0.1047F, 0.4887F, 0.384F)
            );
            PartDefinition ear_r_tip_part = ear_right.addOrReplaceChild(
                "ear_r_tip_part",
                CubeListBuilder.create()
                    .texOffs(53, 55).addBox(-2.8F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F)
                , PartPose.offsetAndRotation(-4.8F, 0.0F, 0.0F, 0.0F, 0.2443F, 0.2443F)
            );
            PartDefinition ear_left = head.addOrReplaceChild(
                "ear_left",
                CubeListBuilder.create()
                    .texOffs(50, 49).addBox(0.0F, -1.0F, -1.0F, 5.0F, 2.0F, 2.0F)
                , PartPose.offsetAndRotation(3.2F, -3.7F, -0.5F, -0.1047F, -0.4887F, -0.384F)
            );
            PartDefinition ear_l_tip_part = ear_left.addOrReplaceChild(
                "ear_l_tip_part",
                CubeListBuilder.create()
                    .texOffs(44, 55).addBox(-0.2F, -0.5F, -0.5F, 3.0F, 1.0F, 1.0F)
                , PartPose.offsetAndRotation(4.8F, 0.0F, 0.0F, 0.0F, -0.2443F, -0.2443F)
            );
            PartDefinition feat_hood = head.addOrReplaceChild(
                "feat_hood",
                CubeListBuilder.create()
                , PartPose.offset(0.0F, -5.5F, -0.5F)
            );
            PartDefinition hood_top_part = feat_hood.addOrReplaceChild(
                "hood_top_part",
                CubeListBuilder.create()
                    .texOffs(55, 1).addBox(-4.0F, -1.0F, -4.0F, 8.0F, 2.0F, 8.0F)
                , PartPose.offsetAndRotation(0.0F, -0.5F, 0.0F, 0.1396F, 0.0F, 0.0F)
            );
            PartDefinition hood_tail_part = feat_hood.addOrReplaceChild(
                "hood_tail_part",
                CubeListBuilder.create()
                    .texOffs(1, 34).addBox(-2.5F, -1.0F, -0.3F, 5.0F, 3.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.5F, 3.8F, 0.4189F, 0.0F, 0.0F)
            );
            PartDefinition feat_horns = head.addOrReplaceChild(
                "feat_horns",
                CubeListBuilder.create()
                , PartPose.offset(0.0F, -5.5F, -1.0F)
            );
            PartDefinition imp_horn_r1_part = feat_horns.addOrReplaceChild(
                "imp_horn_r1_part",
                CubeListBuilder.create()
                    .texOffs(100, 42).addBox(-1.0F, -3.5F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(-3.2F, 0.0F, -1.0F, -0.3142F, 0.2094F, -0.4887F)
            );
            PartDefinition imp_horn_r2_part = feat_horns.addOrReplaceChild(
                "imp_horn_r2_part",
                CubeListBuilder.create()
                    .texOffs(40, 49).addBox(-0.5F, -3.5F, -0.5F, 1.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(-4.3F, -3.0F, 0.5F, -0.5934F, 0.0F, -0.2793F)
            );
            PartDefinition imp_horn_l1_part = feat_horns.addOrReplaceChild(
                "imp_horn_l1_part",
                CubeListBuilder.create()
                    .texOffs(91, 42).addBox(-1.0F, -3.5F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(3.2F, 0.0F, -1.0F, -0.3142F, -0.2094F, 0.4887F)
            );
            PartDefinition imp_horn_l2_part = feat_horns.addOrReplaceChild(
                "imp_horn_l2_part",
                CubeListBuilder.create()
                    .texOffs(35, 49).addBox(-0.5F, -3.5F, -0.5F, 1.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(4.3F, -3.0F, 0.5F, -0.5934F, 0.0F, 0.2793F)
            );
            PartDefinition feat_mask = head.addOrReplaceChild(
                "feat_mask",
                CubeListBuilder.create()
                    .texOffs(26, 25).addBox(-4.0F, -3.7F, -0.9F, 8.0F, 7.0F, 1.0F)
                    .texOffs(118, 49).addBox(-1.0F, -6.3F, -0.6F, 2.0F, 3.0F, 1.0F)
                , PartPose.offset(0.0F, -3.0F, -5.1F)
            );
            PartDefinition spirit_antler_r_part = feat_mask.addOrReplaceChild(
                "spirit_antler_r_part",
                CubeListBuilder.create()
                    .texOffs(114, 42).addBox(-0.5F, -4.5F, -0.5F, 1.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(-3.0F, -3.5F, 1.1F, -0.1745F, 0.0F, -0.4887F)
            );
            PartDefinition spirit_antler_l_part = feat_mask.addOrReplaceChild(
                "spirit_antler_l_part",
                CubeListBuilder.create()
                    .texOffs(109, 42).addBox(-0.5F, -4.5F, -0.5F, 1.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(3.0F, -3.5F, 1.1F, -0.1745F, 0.0F, 0.4887F)
            );
            PartDefinition right_arm = torso.addOrReplaceChild(
                "right_arm",
                CubeListBuilder.create()
                    .texOffs(99, 25).addBox(-2.0F, 0.0F, -1.5F, 3.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(-4.8F, -6.0F, -0.8F, 0.2094F, 0.0F, 0.2443F)
            );
            PartDefinition right_forearm = right_arm.addOrReplaceChild(
                "right_forearm",
                CubeListBuilder.create()
                    .texOffs(86, 25).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(-0.5F, 5.0F, 0.0F, -0.4887F, 0.0F, -0.1047F)
            );
            PartDefinition weapon_dagger = right_forearm.addOrReplaceChild(
                "weapon_dagger",
                CubeListBuilder.create()
                    .texOffs(84, 34).addBox(-0.5F, -1.0F, -2.5F, 1.0F, 2.0F, 5.0F)
                    .texOffs(111, 49).addBox(-1.0F, -1.5F, -3.5F, 2.0F, 3.0F, 1.0F)
                    .texOffs(45, 25).addBox(-0.5F, -1.0F, -9.5F, 1.0F, 2.0F, 6.0F)
                    .texOffs(24, 49).addBox(-0.5F, -0.5F, -13.5F, 1.0F, 1.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 4.3F, -0.7F, -0.0698F, 0.1745F, 0.0F)
            );
            PartDefinition left_arm = torso.addOrReplaceChild(
                "left_arm",
                CubeListBuilder.create()
                    .texOffs(73, 25).addBox(-1.0F, 0.0F, -1.5F, 3.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(4.8F, -6.0F, -0.8F, 0.1396F, 0.0F, -0.2443F)
            );
            PartDefinition left_forearm = left_arm.addOrReplaceChild(
                "left_forearm",
                CubeListBuilder.create()
                    .texOffs(60, 25).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(0.5F, 5.0F, 0.0F, -0.5934F, 0.0F, 0.1047F)
            );
            PartDefinition weapon_orb = left_forearm.addOrReplaceChild(
                "weapon_orb",
                CubeListBuilder.create()
                , PartPose.offset(0.0F, 4.5F, -3.7F)
            );
            PartDefinition orb_core_part = weapon_orb.addOrReplaceChild(
                "orb_core_part",
                CubeListBuilder.create()
                    .texOffs(41, 42).addBox(-1.5F, -1.5F, -1.5F, 3.0F, 3.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.6109F, -0.7854F, 0.0F)
            );
            PartDefinition orb_cage_1_part = weapon_orb.addOrReplaceChild(
                "orb_cage_1_part",
                CubeListBuilder.create()
                    .texOffs(33, 55).addBox(-2.0F, -0.5F, -0.5F, 4.0F, 1.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.6109F, 0.4363F)
            );
            PartDefinition orb_cage_2_part = weapon_orb.addOrReplaceChild(
                "orb_cage_2_part",
                CubeListBuilder.create()
                    .texOffs(45, 49).addBox(-0.5F, -2.0F, -2.0F, 1.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.4363F, 0.0F, -0.4363F)
            );
            return LayerDefinition.create(meshDefinition, 128, 128);
        }

        @Override
        public void setupAnim(RpgMobArchetypeRenderState state) {
            super.setupAnim(state);
            this.applyStandardLifecycleAnimations(state);

            String id = state.mobId != null ? state.mobId : "";
            boolean isImp = id.contains("imp");
            boolean isSpirit = id.contains("mountain_spirit") || id.contains("spirit");
            this.featHood.visible = !isImp && !isSpirit;
            this.featHorns.visible = isImp;
            this.featMask.visible = isSpirit;
            this.weaponDagger.visible = !isImp;
            this.weaponOrb.visible = isImp || isSpirit;

            if (state.deathTime <= 0.0F) {
                this.head.yRot += state.yRot * Mth.DEG_TO_RAD * 0.55F;
                this.head.xRot += state.xRot * Mth.DEG_TO_RAD * 0.45F;
                if (state.staggered) {
                    this.torso.xRot += 0.32F;
                    this.head.xRot += 0.28F;
                    this.torso.zRot += Mth.sin(state.ageInTicks * 0.22F) * 0.09F;
                }
            }
        }
    }

    // =========================================================================
    // 2. MOB_QUADRUPED_BEAST (Corrupted Wolf / Demon Wolf / Twilight Alpha Wolf)
    // =========================================================================
    public static final class QuadrupedBeastModel extends ArchetypeModel {
        public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "mob_quadruped_beast"), "main"
        );

        private final ModelPart neck;
        private final ModelPart head;
        private final ModelPart featBeastHorns;
        private final ModelPart featAlphaCrest;

        public QuadrupedBeastModel(ModelPart root) {
            super(
                root,
                "mob_quadruped_beast",
                RpgMobArchetypeAnimations.QUADRUPED_BEAST_IDLE,
                RpgMobArchetypeAnimations.QUADRUPED_BEAST_WALK,
                RpgMobArchetypeAnimations.QUADRUPED_BEAST_ATTACK,
                RpgMobArchetypeAnimations.QUADRUPED_BEAST_HURT,
                RpgMobArchetypeAnimations.QUADRUPED_BEAST_DEATH
            );
            this.neck = root.getChild("root").getChild("body").getChild("neck");
            this.head = root.getChild("root").getChild("body").getChild("neck").getChild("head");
            this.featBeastHorns = root.getChild("root").getChild("body").getChild("neck").getChild("head").getChild("feat_beast_horns");
            this.featAlphaCrest = root.getChild("root").getChild("body").getChild("feat_alpha_crest");
        }

        public static LayerDefinition createBodyLayer() {
            MeshDefinition meshDefinition = new MeshDefinition();
            PartDefinition partDefinition = meshDefinition.getRoot();
            PartDefinition root = partDefinition.addOrReplaceChild(
                "root",
                CubeListBuilder.create()
                , PartPose.offset(0.0F, 24.0F, 0.0F)
            );
            PartDefinition body = root.addOrReplaceChild(
                "body",
                CubeListBuilder.create()
                    .texOffs(1, 1).addBox(-5.0F, -5.0F, -9.0F, 10.0F, 8.0F, 9.0F)
                    .texOffs(40, 1).addBox(-3.5F, -4.0F, 0.0F, 7.0F, 6.0F, 8.0F)
                    .texOffs(60, 19).addBox(-4.5F, -4.0F, 6.0F, 9.0F, 6.0F, 5.0F)
                , PartPose.offset(0.0F, -12.0F, 0.0F)
            );
            PartDefinition mane_upper_part = body.addOrReplaceChild(
                "mane_upper_part",
                CubeListBuilder.create()
                    .texOffs(71, 1).addBox(-5.5F, -2.5F, -3.5F, 11.0F, 5.0F, 7.0F)
                , PartPose.offsetAndRotation(0.0F, -4.5F, -6.5F, 0.2094F, 0.0F, 0.0F)
            );
            PartDefinition mane_chest_part = body.addOrReplaceChild(
                "mane_chest_part",
                CubeListBuilder.create()
                    .texOffs(14, 32).addBox(-4.5F, -2.5F, -1.5F, 9.0F, 6.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, 0.5F, -9.0F, -0.2443F, 0.0F, 0.0F)
            );
            PartDefinition dorsal_tuft_0_part = body.addOrReplaceChild(
                "dorsal_tuft_0_part",
                CubeListBuilder.create()
                    .texOffs(99, 52).addBox(-1.0F, -3.0F, -1.5F, 2.0F, 3.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, -4.5F, 0.4887F, 0.0F, 0.0F)
            );
            PartDefinition dorsal_tuft_1_part = body.addOrReplaceChild(
                "dorsal_tuft_1_part",
                CubeListBuilder.create()
                    .texOffs(110, 52).addBox(-1.0F, -3.0F, -1.5F, 2.0F, 3.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, 0.0F, 0.4887F, 0.0F, 0.0F)
            );
            PartDefinition dorsal_tuft_2_part = body.addOrReplaceChild(
                "dorsal_tuft_2_part",
                CubeListBuilder.create()
                    .texOffs(37, 59).addBox(-1.0F, -2.0F, -1.5F, 2.0F, 2.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, 4.5F, 0.4887F, 0.0F, 0.0F)
            );
            PartDefinition feat_alpha_crest = body.addOrReplaceChild(
                "feat_alpha_crest",
                CubeListBuilder.create()
                , PartPose.offset(0.0F, -4.5F, -3.0F)
            );
            PartDefinition alpha_spine_0_part = feat_alpha_crest.addOrReplaceChild(
                "alpha_spine_0_part",
                CubeListBuilder.create()
                    .texOffs(81, 43).addBox(-0.5F, -5.0F, -1.0F, 1.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.5F, -3.0F, 0.4538F, 0.0F, 0.0F)
            );
            PartDefinition alpha_spine_1_part = feat_alpha_crest.addOrReplaceChild(
                "alpha_spine_1_part",
                CubeListBuilder.create()
                    .texOffs(19, 43).addBox(-0.5F, -6.0F, -1.0F, 1.0F, 6.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.5F, 2.0F, 0.5585F, 0.0F, 0.0F)
            );
            PartDefinition alpha_spine_2_part = feat_alpha_crest.addOrReplaceChild(
                "alpha_spine_2_part",
                CubeListBuilder.create()
                    .texOffs(88, 43).addBox(-0.5F, -5.0F, -1.0F, 1.0F, 5.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.5F, 7.5F, 0.6632F, 0.0F, 0.0F)
            );
            PartDefinition alpha_shoulder_r_part = feat_alpha_crest.addOrReplaceChild(
                "alpha_shoulder_r_part",
                CubeListBuilder.create()
                    .texOffs(10, 43).addBox(-0.6F, -4.0F, -1.5F, 1.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(-5.2F, 1.0F, -3.5F, 0.4189F, 0.0F, -0.4887F)
            );
            PartDefinition alpha_shoulder_l_part = feat_alpha_crest.addOrReplaceChild(
                "alpha_shoulder_l_part",
                CubeListBuilder.create()
                    .texOffs(1, 43).addBox(-0.4F, -4.0F, -1.5F, 1.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(5.2F, 1.0F, -3.5F, 0.4189F, 0.0F, 0.4887F)
            );
            PartDefinition neck = body.addOrReplaceChild(
                "neck",
                CubeListBuilder.create()
                    .texOffs(89, 19).addBox(-3.5F, -4.0F, -4.5F, 7.0F, 6.0F, 5.0F)
                    .texOffs(1, 52).addBox(-4.0F, -3.0F, -3.5F, 8.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, -8.5F, 0.384F, 0.0F, 0.0F)
            );
            PartDefinition head = neck.addOrReplaceChild(
                "head",
                CubeListBuilder.create()
                    .texOffs(1, 19).addBox(-4.0F, -4.0F, -5.5F, 8.0F, 6.0F, 6.0F)
                    .texOffs(26, 43).addBox(-2.0F, -0.7F, -10.5F, 4.0F, 2.0F, 5.0F)
                    .texOffs(96, 59).addBox(-1.0F, -0.5F, -11.2F, 2.0F, 1.0F, 1.0F)
                    .texOffs(63, 59).addBox(-1.8F, 0.7F, -9.8F, 1.0F, 2.0F, 1.0F)
                    .texOffs(58, 59).addBox(0.8F, 0.7F, -9.8F, 1.0F, 2.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -2.5F, -3.5F, -0.384F, 0.0F, 0.0F)
            );
            PartDefinition brow_crest_part = head.addOrReplaceChild(
                "brow_crest_part",
                CubeListBuilder.create()
                    .texOffs(95, 43).addBox(-4.5F, -1.1F, -2.0F, 9.0F, 2.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, -4.0F, -4.0F, 0.1396F, 0.0F, 0.0F)
            );
            PartDefinition cheek_ruff_r_part = head.addOrReplaceChild(
                "cheek_ruff_r_part",
                CubeListBuilder.create()
                    .texOffs(113, 32).addBox(-1.5F, -2.0F, -2.0F, 2.0F, 4.0F, 4.0F)
                , PartPose.offsetAndRotation(-4.0F, 0.0F, -1.5F, 0.0F, 0.2793F, -0.2094F)
            );
            PartDefinition cheek_ruff_l_part = head.addOrReplaceChild(
                "cheek_ruff_l_part",
                CubeListBuilder.create()
                    .texOffs(100, 32).addBox(-0.5F, -2.0F, -2.0F, 2.0F, 4.0F, 4.0F)
                , PartPose.offsetAndRotation(4.0F, 0.0F, -1.5F, 0.0F, -0.2793F, 0.2094F)
            );
            PartDefinition jaw = head.addOrReplaceChild(
                "jaw",
                CubeListBuilder.create()
                    .texOffs(22, 52).addBox(-1.5F, 0.4F, -5.0F, 3.0F, 1.0F, 5.0F)
                    .texOffs(108, 59).addBox(-1.5F, -0.4F, -4.3F, 1.0F, 1.0F, 1.0F)
                    .texOffs(103, 59).addBox(0.5F, -0.4F, -4.3F, 1.0F, 1.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 1.7F, -5.0F, -0.1047F, 0.0F, 0.0F)
            );
            PartDefinition ear_right = head.addOrReplaceChild(
                "ear_right",
                CubeListBuilder.create()
                    .texOffs(28, 59).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(-3.0F, -3.7F, -1.5F, 0.2443F, 0.2443F, -0.2793F)
            );
            PartDefinition ear_left = head.addOrReplaceChild(
                "ear_left",
                CubeListBuilder.create()
                    .texOffs(19, 59).addBox(-1.0F, -4.0F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(3.0F, -3.7F, -1.5F, 0.2443F, -0.2443F, 0.2793F)
            );
            PartDefinition feat_beast_horns = head.addOrReplaceChild(
                "feat_beast_horns",
                CubeListBuilder.create()
                , PartPose.offset(0.0F, -3.7F, -2.0F)
            );
            PartDefinition bhorn_r1_part = feat_beast_horns.addOrReplaceChild(
                "bhorn_r1_part",
                CubeListBuilder.create()
                    .texOffs(10, 59).addBox(-1.0F, -3.5F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(-3.5F, 0.2F, 0.0F, -0.6283F, 0.2094F, -0.4538F)
            );
            PartDefinition bhorn_r2_part = feat_beast_horns.addOrReplaceChild(
                "bhorn_r2_part",
                CubeListBuilder.create()
                    .texOffs(53, 59).addBox(-0.5F, -3.5F, -0.5F, 1.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(-4.5F, -2.3F, 2.5F, -0.8378F, 0.0F, -0.2793F)
            );
            PartDefinition bhorn_l1_part = feat_beast_horns.addOrReplaceChild(
                "bhorn_l1_part",
                CubeListBuilder.create()
                    .texOffs(1, 59).addBox(-1.0F, -3.5F, -1.0F, 2.0F, 4.0F, 2.0F)
                , PartPose.offsetAndRotation(3.5F, 0.2F, 0.0F, -0.6283F, -0.2094F, 0.4538F)
            );
            PartDefinition bhorn_l2_part = feat_beast_horns.addOrReplaceChild(
                "bhorn_l2_part",
                CubeListBuilder.create()
                    .texOffs(48, 59).addBox(-0.5F, -3.5F, -0.5F, 1.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(4.5F, -2.3F, 2.5F, -0.8378F, 0.0F, 0.2793F)
            );
            PartDefinition front_right_leg = body.addOrReplaceChild(
                "front_right_leg",
                CubeListBuilder.create()
                    .texOffs(1, 32).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 7.0F, 3.0F)
                , PartPose.offsetAndRotation(-4.2F, 0.5F, -6.5F, 0.1047F, 0.0F, 0.0524F)
            );
            PartDefinition front_right_shin = front_right_leg.addOrReplaceChild(
                "front_right_shin",
                CubeListBuilder.create()
                    .texOffs(72, 43).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                    .texOffs(84, 52).addBox(-1.5F, 3.5F, -3.0F, 3.0F, 2.0F, 4.0F)
                    .texOffs(89, 59).addBox(-1.0F, 4.5F, -4.0F, 2.0F, 1.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 6.0F, 0.0F, -0.1047F, 0.0F, -0.0524F)
            );
            PartDefinition back_right_leg = body.addOrReplaceChild(
                "back_right_leg",
                CubeListBuilder.create()
                    .texOffs(45, 19).addBox(-1.5F, -1.5F, -2.0F, 3.0F, 8.0F, 4.0F)
                , PartPose.offsetAndRotation(-4.2F, 0.0F, 8.0F, -0.2443F, 0.0F, 0.0524F)
            );
            PartDefinition back_right_shin = back_right_leg.addOrReplaceChild(
                "back_right_shin",
                CubeListBuilder.create()
                    .texOffs(54, 43).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 5.0F, 2.0F)
                    .texOffs(54, 52).addBox(-1.5F, 3.5F, -2.5F, 3.0F, 2.0F, 4.0F)
                    .texOffs(75, 59).addBox(-1.0F, 4.5F, -3.5F, 2.0F, 1.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 6.5F, 0.0F, 0.2443F, 0.0F, -0.0524F)
            );
            PartDefinition front_left_leg = body.addOrReplaceChild(
                "front_left_leg",
                CubeListBuilder.create()
                    .texOffs(114, 19).addBox(-1.5F, -1.0F, -1.5F, 3.0F, 7.0F, 3.0F)
                , PartPose.offsetAndRotation(4.2F, 0.5F, -6.5F, 0.1047F, 0.0F, -0.0524F)
            );
            PartDefinition front_left_shin = front_left_leg.addOrReplaceChild(
                "front_left_shin",
                CubeListBuilder.create()
                    .texOffs(63, 43).addBox(-1.0F, -1.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                    .texOffs(69, 52).addBox(-1.5F, 3.5F, -3.0F, 3.0F, 2.0F, 4.0F)
                    .texOffs(82, 59).addBox(-1.0F, 4.5F, -4.0F, 2.0F, 1.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 6.0F, 0.0F, -0.1047F, 0.0F, 0.0524F)
            );
            PartDefinition back_left_leg = body.addOrReplaceChild(
                "back_left_leg",
                CubeListBuilder.create()
                    .texOffs(30, 19).addBox(-1.5F, -1.5F, -2.0F, 3.0F, 8.0F, 4.0F)
                , PartPose.offsetAndRotation(4.2F, 0.0F, 8.0F, -0.2443F, 0.0F, -0.0524F)
            );
            PartDefinition back_left_shin = back_left_leg.addOrReplaceChild(
                "back_left_shin",
                CubeListBuilder.create()
                    .texOffs(45, 43).addBox(-1.0F, -1.0F, -0.5F, 2.0F, 5.0F, 2.0F)
                    .texOffs(39, 52).addBox(-1.5F, 3.5F, -2.5F, 3.0F, 2.0F, 4.0F)
                    .texOffs(68, 59).addBox(-1.0F, 4.5F, -3.5F, 2.0F, 1.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 6.5F, 0.0F, 0.2443F, 0.0F, 0.0524F)
            );
            PartDefinition tail_1 = body.addOrReplaceChild(
                "tail_1",
                CubeListBuilder.create()
                    .texOffs(39, 32).addBox(-2.0F, -1.5F, -0.3F, 4.0F, 3.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, -2.0F, 10.8F, -0.3142F, 0.0F, 0.0F)
            );
            PartDefinition tail_2 = tail_1.addOrReplaceChild(
                "tail_2",
                CubeListBuilder.create()
                    .texOffs(60, 32).addBox(-2.0F, -1.5F, -0.2F, 4.0F, 3.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 5.4F, 0.2443F, 0.0F, 0.0F)
            );
            PartDefinition tail_3 = tail_2.addOrReplaceChild(
                "tail_3",
                CubeListBuilder.create()
                    .texOffs(81, 32).addBox(-1.5F, -1.0F, -0.3F, 3.0F, 2.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 5.6F, 0.3142F, 0.0F, 0.0F)
            );
            return LayerDefinition.create(meshDefinition, 128, 128);
        }

        @Override
        public void setupAnim(RpgMobArchetypeRenderState state) {
            super.setupAnim(state);
            this.applyStandardLifecycleAnimations(state);

            String id = state.mobId != null ? state.mobId : "";
            boolean isAlpha = state.eliteTier >= 2 || id.contains("alpha");
            boolean hasHorns = isAlpha || id.contains("demon_wolf");
            this.featAlphaCrest.visible = isAlpha;
            this.featBeastHorns.visible = hasHorns;

            if (state.deathTime <= 0.0F) {
                this.head.yRot += state.yRot * Mth.DEG_TO_RAD * 0.55F;
                this.head.xRot += state.xRot * Mth.DEG_TO_RAD * 0.40F;
                if (state.staggered) {
                    this.neck.xRot += 0.34F;
                    this.head.zRot += Mth.sin(state.ageInTicks * 0.24F) * 0.11F;
                }
            }
        }
    }

    // =========================================================================
    // 3. MOB_HUMANOID_FIGHTER (12 Western / Eastern / Hybrid Warriors & Elites)
    // =========================================================================
    public static final class HumanoidFighterModel extends ArchetypeModel {
        public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "mob_humanoid_fighter"), "main"
        );

        private final ModelPart torso;
        private final ModelPart head;
        private final ModelPart featHelmCrest;
        private final ModelPart featDaoistCrown;
        private final ModelPart featTalismanSeal;
        private final ModelPart weaponGreatsword;
        private final ModelPart weaponJian;
        private final ModelPart weaponStaffBow;
        private final ModelPart offhandShield;
        private final ModelPart offhandFocus;

        public HumanoidFighterModel(ModelPart root) {
            super(
                root,
                "mob_humanoid_fighter",
                RpgMobArchetypeAnimations.HUMANOID_FIGHTER_IDLE,
                RpgMobArchetypeAnimations.HUMANOID_FIGHTER_WALK,
                RpgMobArchetypeAnimations.HUMANOID_FIGHTER_ATTACK,
                RpgMobArchetypeAnimations.HUMANOID_FIGHTER_HURT,
                RpgMobArchetypeAnimations.HUMANOID_FIGHTER_DEATH
            );
            this.torso = root.getChild("root").getChild("pelvis").getChild("torso");
            this.head = root.getChild("root").getChild("pelvis").getChild("torso").getChild("head");
            this.featHelmCrest = root.getChild("root").getChild("pelvis").getChild("torso").getChild("head").getChild("feat_helm_crest");
            this.featDaoistCrown = root.getChild("root").getChild("pelvis").getChild("torso").getChild("head").getChild("feat_daoist_crown");
            this.featTalismanSeal = root.getChild("root").getChild("pelvis").getChild("torso").getChild("head").getChild("feat_talisman_seal");
            this.weaponGreatsword = root.getChild("root").getChild("pelvis").getChild("torso").getChild("right_arm").getChild("right_forearm").getChild("weapon_main").getChild("weapon_greatsword");
            this.weaponJian = root.getChild("root").getChild("pelvis").getChild("torso").getChild("right_arm").getChild("right_forearm").getChild("weapon_main").getChild("weapon_jian");
            this.weaponStaffBow = root.getChild("root").getChild("pelvis").getChild("torso").getChild("right_arm").getChild("right_forearm").getChild("weapon_main").getChild("weapon_staff_bow");
            this.offhandShield = root.getChild("root").getChild("pelvis").getChild("torso").getChild("left_arm").getChild("left_forearm").getChild("weapon_off").getChild("offhand_shield");
            this.offhandFocus = root.getChild("root").getChild("pelvis").getChild("torso").getChild("left_arm").getChild("left_forearm").getChild("weapon_off").getChild("offhand_focus");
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
                    .texOffs(70, 68).addBox(-4.0F, -1.5F, -2.5F, 8.0F, 3.0F, 5.0F)
                    .texOffs(10, 68).addBox(-4.5F, -1.5F, -3.0F, 9.0F, 2.0F, 6.0F)
                    .texOffs(118, 95).addBox(-1.0F, -2.0F, -3.6F, 2.0F, 3.0F, 1.0F)
                , PartPose.offset(0.0F, -17.0F, 0.0F)
            );
            PartDefinition front_tabard = pelvis.addOrReplaceChild(
                "front_tabard",
                CubeListBuilder.create()
                    .texOffs(92, 36).addBox(-2.0F, 0.0F, -0.5F, 4.0F, 9.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.5F, -3.2F, -0.1396F, 0.0F, 0.0F)
            );
            PartDefinition right_tasset = pelvis.addOrReplaceChild(
                "right_tasset",
                CubeListBuilder.create()
                    .texOffs(14, 36).addBox(-0.8F, 0.0F, -2.5F, 1.0F, 6.0F, 5.0F)
                , PartPose.offsetAndRotation(-4.4F, 0.0F, 0.0F, 0.0F, 0.1047F, -0.2793F)
            );
            PartDefinition right_leg = pelvis.addOrReplaceChild(
                "right_leg",
                CubeListBuilder.create()
                    .texOffs(41, 23).addBox(-1.5F, 0.0F, -2.0F, 3.0F, 8.0F, 4.0F)
                    .texOffs(98, 87).addBox(-1.5F, 1.5F, -2.6F, 3.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(-2.6F, 0.5F, 0.0F, 0.0F, 0.1047F, 0.0698F)
            );
            PartDefinition right_shin = right_leg.addOrReplaceChild(
                "right_shin",
                CubeListBuilder.create()
                    .texOffs(73, 23).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 7.0F, 4.0F)
                    .texOffs(22, 78).addBox(-2.0F, 6.5F, -3.5F, 4.0F, 2.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, 8.0F, 0.0F, 0.0F, 0.0F, -0.0698F)
            );
            PartDefinition right_knee_part = right_shin.addOrReplaceChild(
                "right_knee_part",
                CubeListBuilder.create()
                    .texOffs(50, 95).addBox(-1.5F, -1.5F, -1.0F, 3.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -0.5F, -2.2F, 0.2443F, 0.0F, 0.0F)
            );
            PartDefinition left_tasset = pelvis.addOrReplaceChild(
                "left_tasset",
                CubeListBuilder.create()
                    .texOffs(1, 36).addBox(-0.2F, 0.0F, -2.5F, 1.0F, 6.0F, 5.0F)
                , PartPose.offsetAndRotation(4.4F, 0.0F, 0.0F, 0.0F, -0.1047F, 0.2793F)
            );
            PartDefinition left_leg = pelvis.addOrReplaceChild(
                "left_leg",
                CubeListBuilder.create()
                    .texOffs(26, 23).addBox(-1.5F, 0.0F, -2.0F, 3.0F, 8.0F, 4.0F)
                    .texOffs(89, 87).addBox(-1.5F, 1.5F, -2.6F, 3.0F, 5.0F, 1.0F)
                , PartPose.offsetAndRotation(2.6F, 0.5F, 0.0F, 0.0F, -0.1047F, -0.0698F)
            );
            PartDefinition left_shin = left_leg.addOrReplaceChild(
                "left_shin",
                CubeListBuilder.create()
                    .texOffs(56, 23).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 7.0F, 4.0F)
                    .texOffs(1, 78).addBox(-2.0F, 6.5F, -3.5F, 4.0F, 2.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, 8.0F, 0.0F, 0.0F, 0.0F, 0.0698F)
            );
            PartDefinition left_knee_part = left_shin.addOrReplaceChild(
                "left_knee_part",
                CubeListBuilder.create()
                    .texOffs(39, 95).addBox(-1.5F, -1.5F, -1.0F, 3.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, -0.5F, -2.2F, 0.2443F, 0.0F, 0.0F)
            );
            PartDefinition torso = pelvis.addOrReplaceChild(
                "torso",
                CubeListBuilder.create()
                    .texOffs(88, 48).addBox(-4.0F, -4.0F, -2.5F, 8.0F, 4.0F, 5.0F)
                    .texOffs(91, 1).addBox(-5.5F, -11.0F, -3.0F, 11.0F, 7.0F, 6.0F)
                    .texOffs(61, 95).addBox(-1.5F, -9.0F, -4.2F, 3.0F, 4.0F, 1.0F)
                    .texOffs(1, 68).addBox(-1.5F, -10.5F, 2.8F, 3.0F, 8.0F, 1.0F)
                , PartPose.offset(0.0F, -1.0F, 0.0F)
            );
            PartDefinition pectoral_r_part = torso.addOrReplaceChild(
                "pectoral_r_part",
                CubeListBuilder.create()
                    .texOffs(58, 78).addBox(-5.0F, -3.0F, -1.0F, 5.0F, 6.0F, 2.0F)
                , PartPose.offsetAndRotation(-0.8F, -7.2F, -3.5F, 0.1047F, 0.3142F, -0.0873F)
            );
            PartDefinition pectoral_l_part = torso.addOrReplaceChild(
                "pectoral_l_part",
                CubeListBuilder.create()
                    .texOffs(43, 78).addBox(0.0F, -3.0F, -1.0F, 5.0F, 6.0F, 2.0F)
                , PartPose.offsetAndRotation(0.8F, -7.2F, -3.5F, 0.1047F, -0.3142F, 0.0873F)
            );
            PartDefinition gorget_collar_part = torso.addOrReplaceChild(
                "gorget_collar_part",
                CubeListBuilder.create()
                    .texOffs(1, 48).addBox(-4.0F, -1.5F, -3.4F, 8.0F, 2.0F, 7.0F)
                , PartPose.offsetAndRotation(0.0F, -11.0F, 0.0F, -0.1396F, 0.0F, 0.0F)
            );
            PartDefinition right_pauldron = torso.addOrReplaceChild(
                "right_pauldron",
                CubeListBuilder.create()
                    .texOffs(52, 36).addBox(-4.3F, -1.0F, -3.5F, 5.0F, 3.0F, 7.0F)
                , PartPose.offsetAndRotation(-5.5F, -10.5F, 0.0F, 0.0F, 0.0F, -0.3142F)
            );
            PartDefinition right_pauldron_low_part = right_pauldron.addOrReplaceChild(
                "right_pauldron_low_part",
                CubeListBuilder.create()
                    .texOffs(47, 58).addBox(-3.3F, -0.2F, -3.0F, 4.0F, 3.0F, 6.0F)
                , PartPose.offsetAndRotation(-1.0F, 1.7F, 0.0F, 0.0F, 0.0F, -0.2094F)
            );
            PartDefinition left_pauldron = torso.addOrReplaceChild(
                "left_pauldron",
                CubeListBuilder.create()
                    .texOffs(27, 36).addBox(-0.7F, -1.0F, -3.5F, 5.0F, 3.0F, 7.0F)
                , PartPose.offsetAndRotation(5.5F, -10.5F, 0.0F, 0.0F, 0.0F, 0.3142F)
            );
            PartDefinition left_pauldron_low_part = left_pauldron.addOrReplaceChild(
                "left_pauldron_low_part",
                CubeListBuilder.create()
                    .texOffs(26, 58).addBox(-0.7F, -0.2F, -3.0F, 4.0F, 3.0F, 6.0F)
                , PartPose.offsetAndRotation(1.0F, 1.7F, 0.0F, 0.0F, 0.0F, 0.2094F)
            );
            PartDefinition cape_1 = torso.addOrReplaceChild(
                "cape_1",
                CubeListBuilder.create()
                    .texOffs(97, 68).addBox(-4.5F, 0.0F, -0.2F, 9.0F, 7.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -10.5F, 3.4F, 0.2094F, 0.0F, 0.0F)
            );
            PartDefinition cape_2 = cape_1.addOrReplaceChild(
                "cape_2",
                CubeListBuilder.create()
                    .texOffs(1, 58).addBox(-5.5F, 0.0F, -0.2F, 11.0F, 8.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 7.0F, 0.0F, 0.1047F, 0.0F, 0.0F)
            );
            PartDefinition cape_3 = cape_2.addOrReplaceChild(
                "cape_3",
                CubeListBuilder.create()
                    .texOffs(61, 48).addBox(-6.0F, 0.0F, -0.2F, 12.0F, 8.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 8.0F, 0.0F, 0.0873F, 0.0F, 0.0F)
            );
            PartDefinition head = torso.addOrReplaceChild(
                "head",
                CubeListBuilder.create()
                    .texOffs(46, 87).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 2.0F, 4.0F)
                    .texOffs(1, 23).addBox(-3.0F, -6.5F, -3.0F, 6.0F, 6.0F, 6.0F)
                , PartPose.offset(0.0F, -11.5F, 0.0F)
            );
            PartDefinition feat_helm_crest = head.addOrReplaceChild(
                "feat_helm_crest",
                CubeListBuilder.create()
                    .texOffs(85, 58).addBox(-0.5F, -5.5F, -3.0F, 1.0F, 3.0F, 6.0F)
                , PartPose.offset(0.0F, -3.5F, 0.0F)
            );
            PartDefinition helm_brow_part = feat_helm_crest.addOrReplaceChild(
                "helm_brow_part",
                CubeListBuilder.create()
                    .texOffs(1, 95).addBox(-3.5F, -1.0F, -1.2F, 7.0F, 2.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, -2.5F, -2.8F, 0.2094F, 0.0F, 0.0F)
            );
            PartDefinition helm_beak_r_part = feat_helm_crest.addOrReplaceChild(
                "helm_beak_r_part",
                CubeListBuilder.create()
                    .texOffs(109, 95).addBox(-3.0F, -1.5F, 0.0F, 3.0F, 3.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 1.3F, -4.3F, -0.1396F, 0.4887F, 0.0F)
            );
            PartDefinition helm_beak_l_part = feat_helm_crest.addOrReplaceChild(
                "helm_beak_l_part",
                CubeListBuilder.create()
                    .texOffs(100, 95).addBox(0.0F, -1.5F, 0.0F, 3.0F, 3.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 1.3F, -4.3F, -0.1396F, -0.4887F, 0.0F)
            );
            PartDefinition helm_horn_r_part = feat_helm_crest.addOrReplaceChild(
                "helm_horn_r_part",
                CubeListBuilder.create()
                    .texOffs(41, 87).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F)
                , PartPose.offsetAndRotation(-3.1F, -2.0F, -0.5F, -0.4189F, 0.0F, -0.4887F)
            );
            PartDefinition helm_horn_l_part = feat_helm_crest.addOrReplaceChild(
                "helm_horn_l_part",
                CubeListBuilder.create()
                    .texOffs(36, 87).addBox(-0.5F, -5.5F, -0.5F, 1.0F, 6.0F, 1.0F)
                , PartPose.offsetAndRotation(3.1F, -2.0F, -0.5F, -0.4189F, 0.0F, 0.4887F)
            );
            PartDefinition feat_daoist_crown = head.addOrReplaceChild(
                "feat_daoist_crown",
                CubeListBuilder.create()
                    .texOffs(41, 68).addBox(-3.5F, -0.7F, -3.5F, 7.0F, 1.0F, 7.0F)
                    .texOffs(63, 87).addBox(-1.5F, -3.5F, -1.5F, 3.0F, 3.0F, 3.0F)
                    .texOffs(1, 101).addBox(-0.5F, -5.3F, -0.5F, 1.0F, 2.0F, 1.0F)
                    .texOffs(6, 101).addBox(-5.0F, -2.7F, -0.5F, 10.0F, 1.0F, 1.0F)
                , PartPose.offset(0.0F, -6.0F, 0.0F)
            );
            PartDefinition crown_ribbon_r_part = feat_daoist_crown.addOrReplaceChild(
                "crown_ribbon_r_part",
                CubeListBuilder.create()
                    .texOffs(87, 78).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 7.0F, 1.0F)
                , PartPose.offsetAndRotation(-2.7F, 0.0F, 2.7F, 0.3142F, 0.0F, -0.2443F)
            );
            PartDefinition crown_ribbon_l_part = feat_daoist_crown.addOrReplaceChild(
                "crown_ribbon_l_part",
                CubeListBuilder.create()
                    .texOffs(82, 78).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 7.0F, 1.0F)
                , PartPose.offsetAndRotation(2.7F, 0.0F, 2.7F, 0.3142F, 0.0F, 0.2443F)
            );
            PartDefinition feat_talisman_seal = head.addOrReplaceChild(
                "feat_talisman_seal",
                CubeListBuilder.create()
                    .texOffs(32, 48).addBox(-3.5F, -1.5F, -0.1F, 7.0F, 2.0F, 7.0F)
                    .texOffs(29, 101).addBox(-4.0F, -3.0F, 7.2F, 8.0F, 1.0F, 1.0F)
                    .texOffs(97, 78).addBox(-4.5F, -3.0F, 7.2F, 1.0F, 7.0F, 1.0F)
                    .texOffs(92, 78).addBox(3.5F, -3.0F, 7.2F, 1.0F, 7.0F, 1.0F)
                , PartPose.offset(0.0F, -6.0F, -3.4F)
            );
            PartDefinition forehead_talisman_part = feat_talisman_seal.addOrReplaceChild(
                "forehead_talisman_part",
                CubeListBuilder.create()
                    .texOffs(29, 87).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 6.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, -0.5F, -0.1396F, 0.0F, 0.0F)
            );
            PartDefinition right_arm = torso.addOrReplaceChild(
                "right_arm",
                CubeListBuilder.create()
                    .texOffs(113, 58).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 6.0F, 3.0F)
                , PartPose.offsetAndRotation(-6.5F, -9.5F, 0.0F, 0.1396F, 0.0F, 0.1745F)
            );
            PartDefinition right_forearm = right_arm.addOrReplaceChild(
                "right_forearm",
                CubeListBuilder.create()
                    .texOffs(105, 23).addBox(-1.5F, -0.5F, -2.0F, 3.0F, 7.0F, 4.0F, new CubeDeformation(0.2F))
                , PartPose.offsetAndRotation(0.0F, 6.0F, 0.0F, -0.4189F, 0.0F, -0.0698F)
            );
            PartDefinition weapon_main = right_forearm.addOrReplaceChild(
                "weapon_main",
                CubeListBuilder.create()
                , PartPose.offsetAndRotation(0.0F, 5.5F, -1.0F, 0.2094F, 0.1745F, 0.0F)
            );
            PartDefinition weapon_greatsword = weapon_main.addOrReplaceChild(
                "weapon_greatsword",
                CubeListBuilder.create()
                    .texOffs(68, 58).addBox(-0.5F, -1.0F, -3.0F, 1.0F, 2.0F, 7.0F)
                    .texOffs(70, 95).addBox(-1.0F, -1.5F, 4.0F, 2.0F, 3.0F, 2.0F)
                    .texOffs(73, 78).addBox(-1.0F, -3.0F, -4.5F, 2.0F, 6.0F, 2.0F)
                    .texOffs(29, 1).addBox(-0.5F, -1.5F, -18.5F, 1.0F, 3.0F, 14.0F)
                    .texOffs(16, 87).addBox(-0.5F, -1.0F, -23.5F, 1.0F, 2.0F, 5.0F)
                , PartPose.offset(0.0F, 0.0F, 0.0F)
            );
            PartDefinition weapon_jian = weapon_main.addOrReplaceChild(
                "weapon_jian",
                CubeListBuilder.create()
                    .texOffs(1, 87).addBox(-0.5F, -0.5F, -2.5F, 1.0F, 1.0F, 6.0F)
                    .texOffs(88, 95).addBox(-1.0F, -2.0F, -3.5F, 2.0F, 4.0F, 1.0F)
                    .texOffs(60, 1).addBox(-0.5F, -1.0F, -17.5F, 1.0F, 2.0F, 14.0F)
                    .texOffs(112, 78).addBox(-0.5F, -0.5F, -23.5F, 1.0F, 1.0F, 6.0F)
                , PartPose.offset(0.0F, 0.0F, 0.0F)
            );
            PartDefinition jn_tassel_part = weapon_jian.addOrReplaceChild(
                "jn_tassel_part",
                CubeListBuilder.create()
                    .texOffs(95, 95).addBox(-0.5F, -0.5F, -0.5F, 1.0F, 4.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 4.0F, 0.2443F, 0.0F, 0.0F)
            );
            PartDefinition weapon_staff_bow = weapon_main.addOrReplaceChild(
                "weapon_staff_bow",
                CubeListBuilder.create()
                    .texOffs(24, 1).addBox(-0.5F, -9.0F, -2.5F, 1.0F, 18.0F, 1.0F)
                    .texOffs(79, 95).addBox(-1.0F, -15.5F, -5.8F, 2.0F, 3.0F, 2.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.4887F, 0.0F, 0.0F)
            );
            PartDefinition sb_limb_up_part = weapon_staff_bow.addOrReplaceChild(
                "sb_limb_up_part",
                CubeListBuilder.create()
                    .texOffs(107, 78).addBox(-0.5F, -6.5F, -1.0F, 1.0F, 7.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, -8.5F, -2.0F, 0.4538F, 0.0F, 0.0F)
            );
            PartDefinition sb_limb_dn_part = weapon_staff_bow.addOrReplaceChild(
                "sb_limb_dn_part",
                CubeListBuilder.create()
                    .texOffs(102, 78).addBox(-0.5F, -0.5F, -1.0F, 1.0F, 7.0F, 1.0F)
                , PartPose.offsetAndRotation(0.0F, 8.5F, -2.0F, -0.4538F, 0.0F, 0.0F)
            );
            PartDefinition left_arm = torso.addOrReplaceChild(
                "left_arm",
                CubeListBuilder.create()
                    .texOffs(100, 58).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 6.0F, 3.0F)
                , PartPose.offsetAndRotation(6.5F, -9.5F, 0.0F, 0.1047F, 0.0F, -0.1745F)
            );
            PartDefinition left_forearm = left_arm.addOrReplaceChild(
                "left_forearm",
                CubeListBuilder.create()
                    .texOffs(90, 23).addBox(-1.5F, -0.5F, -2.0F, 3.0F, 7.0F, 4.0F, new CubeDeformation(0.2F))
                , PartPose.offsetAndRotation(0.0F, 6.0F, 0.0F, -0.4538F, 0.0F, 0.1047F)
            );
            PartDefinition weapon_off = left_forearm.addOrReplaceChild(
                "weapon_off",
                CubeListBuilder.create()
                , PartPose.offset(1.0F, 5.0F, -1.5F)
            );
            PartDefinition offhand_shield = weapon_off.addOrReplaceChild(
                "offhand_shield",
                CubeListBuilder.create()
                    .texOffs(1, 1).addBox(0.2F, -6.0F, -5.0F, 1.0F, 11.0F, 10.0F)
                    .texOffs(77, 36).addBox(0.2F, 5.0F, -3.0F, 1.0F, 4.0F, 6.0F)
                    .texOffs(107, 87).addBox(0.8F, -2.0F, -1.5F, 1.0F, 3.0F, 3.0F)
                , PartPose.offsetAndRotation(0.7F, 0.0F, 0.0F, 0.0F, 0.2793F, 0.0F)
            );
            PartDefinition offhand_focus = weapon_off.addOrReplaceChild(
                "offhand_focus",
                CubeListBuilder.create()
                    .texOffs(116, 87).addBox(-0.5F, 1.5F, -0.5F, 1.0F, 5.0F, 1.0F)
                , PartPose.offset(-0.5F, 0.5F, -3.0F)
            );
            PartDefinition focus_core_part = offhand_focus.addOrReplaceChild(
                "focus_core_part",
                CubeListBuilder.create()
                    .texOffs(76, 87).addBox(-1.5F, -1.5F, -1.5F, 3.0F, 3.0F, 3.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.6109F, -0.7854F, 0.0F)
            );
            PartDefinition focus_ring_part = offhand_focus.addOrReplaceChild(
                "focus_ring_part",
                CubeListBuilder.create()
                    .texOffs(22, 95).addBox(-2.0F, -0.5F, -2.0F, 4.0F, 1.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.4189F, 0.0F, 0.3142F)
            );
            return LayerDefinition.create(meshDefinition, 128, 128);
        }

        @Override
        public void setupAnim(RpgMobArchetypeRenderState state) {
            super.setupAnim(state);
            this.applyStandardLifecycleAnimations(state);

            String id = state.mobId != null ? state.mobId : "";
            boolean isSkeleton = id.contains("skeleton");
            boolean isBandit = id.contains("bandit");
            boolean isTalismanPuppet = id.contains("talisman_puppet");
            boolean isArrayGuardian = id.contains("array_guardian");
            boolean isInquisitor = id.contains("inquisitor");
            boolean isBambooGeneral = id.contains("bamboo_demon");
            boolean isEasternBlade = id.contains("cultivator") || id.contains("sword_wraith") || id.contains("sword_puppet") || isBambooGeneral || isArrayGuardian;
            boolean isWesternKnight = id.contains("knight") || isInquisitor || id.contains("dual_warden");

            this.featHelmCrest.visible = isWesternKnight;
            this.featTalismanSeal.visible = isTalismanPuppet || isArrayGuardian;
            this.featDaoistCrown.visible = !isWesternKnight && !isSkeleton && !this.featTalismanSeal.visible;

            this.weaponStaffBow.visible = isBandit || isTalismanPuppet;
            this.weaponJian.visible = isEasternBlade && !this.weaponStaffBow.visible;
            this.weaponGreatsword.visible = !this.weaponJian.visible && !this.weaponStaffBow.visible;

            this.offhandFocus.visible = isInquisitor || isTalismanPuppet || isArrayGuardian || isBambooGeneral;
            this.offhandShield.visible = isSkeleton || (isWesternKnight && !isInquisitor);

            if (state.deathTime <= 0.0F) {
                this.head.yRot += state.yRot * Mth.DEG_TO_RAD * 0.50F;
                this.head.xRot += state.xRot * Mth.DEG_TO_RAD * 0.40F;
                if (state.staggered) {
                    this.torso.xRot += 0.36F;
                    this.head.xRot += 0.30F;
                    this.torso.zRot += Mth.sin(state.ageInTicks * 0.20F) * 0.08F;
                }
            }
        }
    }

    // =========================================================================
    // 4. MOB_FLOATING_CONSTRUCT (Arcane Golem / Talisman Wisp / Rift Construct)
    // =========================================================================
    public static final class FloatingConstructModel extends ArchetypeModel {
        public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "mob_floating_construct"), "main"
        );

        private final ModelPart chassis;
        private final ModelPart coreCrystal;
        private final ModelPart ringInner;
        private final ModelPart ringOuter;
        private final ModelPart featTalismanStreamers;
        private final ModelPart featArcaneCannons;

        public FloatingConstructModel(ModelPart root) {
            super(
                root,
                "mob_floating_construct",
                RpgMobArchetypeAnimations.FLOATING_CONSTRUCT_IDLE,
                RpgMobArchetypeAnimations.FLOATING_CONSTRUCT_WALK,
                RpgMobArchetypeAnimations.FLOATING_CONSTRUCT_ATTACK,
                RpgMobArchetypeAnimations.FLOATING_CONSTRUCT_HURT,
                RpgMobArchetypeAnimations.FLOATING_CONSTRUCT_DEATH
            );
            this.chassis = root.getChild("root").getChild("chassis");
            this.coreCrystal = root.getChild("root").getChild("chassis").getChild("core_crystal");
            this.ringInner = root.getChild("root").getChild("chassis").getChild("ring_inner");
            this.ringOuter = root.getChild("root").getChild("chassis").getChild("ring_outer");
            this.featTalismanStreamers = root.getChild("root").getChild("chassis").getChild("feat_talisman_streamers");
            this.featArcaneCannons = root.getChild("root").getChild("chassis").getChild("feat_arcane_cannons");
        }

        public static LayerDefinition createBodyLayer() {
            MeshDefinition meshDefinition = new MeshDefinition();
            PartDefinition partDefinition = meshDefinition.getRoot();
            PartDefinition root = partDefinition.addOrReplaceChild(
                "root",
                CubeListBuilder.create()
                , PartPose.offset(0.0F, 24.0F, 0.0F)
            );
            PartDefinition chassis = root.addOrReplaceChild(
                "chassis",
                CubeListBuilder.create()
                , PartPose.offset(0.0F, -21.0F, 0.0F)
            );
            PartDefinition core_crystal = chassis.addOrReplaceChild(
                "core_crystal",
                CubeListBuilder.create()
                , PartPose.offset(0.0F, 0.0F, 0.0F)
            );
            PartDefinition core_diamond_a_part = core_crystal.addOrReplaceChild(
                "core_diamond_a_part",
                CubeListBuilder.create()
                    .texOffs(103, 1).addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.6109F, -0.7854F, 0.0F)
            );
            PartDefinition core_diamond_b_part = core_crystal.addOrReplaceChild(
                "core_diamond_b_part",
                CubeListBuilder.create()
                    .texOffs(38, 1).addBox(-2.0F, -5.0F, -2.0F, 4.0F, 10.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.7854F, 0.0F)
            );
            PartDefinition core_collar_part = core_crystal.addOrReplaceChild(
                "core_collar_part",
                CubeListBuilder.create()
                    .texOffs(22, 29).addBox(-3.5F, -1.0F, -3.5F, 7.0F, 2.0F, 7.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.0F, -0.7854F, 0.0F)
            );
            PartDefinition mantle_upper = chassis.addOrReplaceChild(
                "mantle_upper",
                CubeListBuilder.create()
                    .texOffs(1, 1).addBox(-4.5F, -4.0F, -4.5F, 9.0F, 5.0F, 9.0F)
                    .texOffs(29, 16).addBox(-3.5F, -7.0F, -3.5F, 7.0F, 3.0F, 7.0F)
                    .texOffs(112, 29).addBox(-1.5F, -9.5F, -1.5F, 3.0F, 3.0F, 3.0F)
                , PartPose.offset(0.0F, -6.5F, 0.0F)
            );
            PartDefinition crown_fin_r_part = mantle_upper.addOrReplaceChild(
                "crown_fin_r_part",
                CubeListBuilder.create()
                    .texOffs(99, 29).addBox(-2.5F, -4.0F, -1.5F, 3.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(-4.5F, -1.5F, 0.0F, 0.0F, 0.0F, -0.4189F)
            );
            PartDefinition crown_fin_l_part = mantle_upper.addOrReplaceChild(
                "crown_fin_l_part",
                CubeListBuilder.create()
                    .texOffs(86, 29).addBox(-0.5F, -4.0F, -1.5F, 3.0F, 5.0F, 3.0F)
                , PartPose.offsetAndRotation(4.5F, -1.5F, 0.0F, 0.0F, 0.0F, 0.4189F)
            );
            PartDefinition mantle_lower = chassis.addOrReplaceChild(
                "mantle_lower",
                CubeListBuilder.create()
                    .texOffs(58, 16).addBox(-3.5F, -1.0F, -3.5F, 7.0F, 3.0F, 7.0F)
                    .texOffs(69, 29).addBox(-2.0F, 1.5F, -2.0F, 4.0F, 4.0F, 4.0F)
                    .texOffs(12, 47).addBox(-1.0F, 5.5F, -1.0F, 2.0F, 3.0F, 2.0F)
                , PartPose.offset(0.0F, 7.0F, 0.0F)
            );
            PartDefinition ring_inner = chassis.addOrReplaceChild(
                "ring_inner",
                CubeListBuilder.create()
                    .texOffs(89, 40).addBox(-7.5F, -0.5F, -2.0F, 1.0F, 1.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, -0.384F, 0.0F, 0.2793F)
            );
            PartDefinition in_arc_1_part = ring_inner.addOrReplaceChild(
                "in_arc_1_part",
                CubeListBuilder.create()
                    .texOffs(100, 40).addBox(-0.5F, -0.5F, -2.0F, 1.0F, 1.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 7.0F, 0.0F, 1.5708F, 0.0F)
            );
            PartDefinition in_arc_2_part = ring_inner.addOrReplaceChild(
                "in_arc_2_part",
                CubeListBuilder.create()
                    .texOffs(111, 40).addBox(-0.5F, -0.5F, -2.0F, 1.0F, 1.0F, 4.0F)
                , PartPose.offsetAndRotation(7.0F, 0.0F, 0.0F, 0.0F, 3.1416F, 0.0F)
            );
            PartDefinition in_arc_3_part = ring_inner.addOrReplaceChild(
                "in_arc_3_part",
                CubeListBuilder.create()
                    .texOffs(1, 47).addBox(-0.5F, -0.5F, -2.0F, 1.0F, 1.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, -7.0F, 0.0F, 4.7124F, 0.0F)
            );
            PartDefinition ring_outer = chassis.addOrReplaceChild(
                "ring_outer",
                CubeListBuilder.create()
                    .texOffs(1, 40).addBox(-10.7F, -1.0F, -2.0F, 1.0F, 2.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.3142F, 0.0F, -0.2443F)
            );
            PartDefinition out_arc_1_part = ring_outer.addOrReplaceChild(
                "out_arc_1_part",
                CubeListBuilder.create()
                    .texOffs(12, 40).addBox(-0.5F, -1.0F, -2.0F, 1.0F, 2.0F, 4.0F)
                , PartPose.offsetAndRotation(-7.2125F, 0.0F, 7.2125F, 0.0F, 0.7854F, 0.0F)
            );
            PartDefinition out_arc_2_part = ring_outer.addOrReplaceChild(
                "out_arc_2_part",
                CubeListBuilder.create()
                    .texOffs(23, 40).addBox(-0.5F, -1.0F, -2.0F, 1.0F, 2.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, 10.2F, 0.0F, 1.5708F, 0.0F)
            );
            PartDefinition out_arc_3_part = ring_outer.addOrReplaceChild(
                "out_arc_3_part",
                CubeListBuilder.create()
                    .texOffs(34, 40).addBox(-0.5F, -1.0F, -2.0F, 1.0F, 2.0F, 4.0F)
                , PartPose.offsetAndRotation(7.2125F, 0.0F, 7.2125F, 0.0F, 2.3562F, 0.0F)
            );
            PartDefinition out_arc_4_part = ring_outer.addOrReplaceChild(
                "out_arc_4_part",
                CubeListBuilder.create()
                    .texOffs(45, 40).addBox(-0.5F, -1.0F, -2.0F, 1.0F, 2.0F, 4.0F)
                , PartPose.offsetAndRotation(10.2F, 0.0F, 0.0F, 0.0F, 3.1416F, 0.0F)
            );
            PartDefinition out_arc_5_part = ring_outer.addOrReplaceChild(
                "out_arc_5_part",
                CubeListBuilder.create()
                    .texOffs(56, 40).addBox(-0.5F, -1.0F, -2.0F, 1.0F, 2.0F, 4.0F)
                , PartPose.offsetAndRotation(7.2125F, 0.0F, -7.2125F, 0.0F, 3.927F, 0.0F)
            );
            PartDefinition out_arc_6_part = ring_outer.addOrReplaceChild(
                "out_arc_6_part",
                CubeListBuilder.create()
                    .texOffs(67, 40).addBox(-0.5F, -1.0F, -2.0F, 1.0F, 2.0F, 4.0F)
                , PartPose.offsetAndRotation(0.0F, 0.0F, -10.2F, 0.0F, 4.7124F, 0.0F)
            );
            PartDefinition out_arc_7_part = ring_outer.addOrReplaceChild(
                "out_arc_7_part",
                CubeListBuilder.create()
                    .texOffs(78, 40).addBox(-0.5F, -1.0F, -2.0F, 1.0F, 2.0F, 4.0F)
                , PartPose.offsetAndRotation(-7.2125F, 0.0F, -7.2125F, 0.0F, 5.4978F, 0.0F)
            );
            PartDefinition wing_right = chassis.addOrReplaceChild(
                "wing_right",
                CubeListBuilder.create()
                    .texOffs(70, 1).addBox(-4.0F, -6.5F, -1.0F, 5.0F, 12.0F, 2.0F)
                    .texOffs(60, 29).addBox(-3.0F, -4.5F, -1.7F, 3.0F, 8.0F, 1.0F)
                , PartPose.offsetAndRotation(-9.5F, -2.0F, 2.5F, 0.0F, 0.4189F, -0.1745F)
            );
            PartDefinition wing_right_blade = wing_right.addOrReplaceChild(
                "wing_right_blade",
                CubeListBuilder.create()
                    .texOffs(94, 1).addBox(-2.5F, -11.0F, -0.5F, 3.0F, 13.0F, 1.0F)
                    .texOffs(8, 16).addBox(-2.0F, 2.0F, -0.5F, 2.0F, 11.0F, 1.0F)
                , PartPose.offsetAndRotation(-4.0F, -1.0F, 0.0F, 0.0F, 0.2443F, -0.3142F)
            );
            PartDefinition wing_left = chassis.addOrReplaceChild(
                "wing_left",
                CubeListBuilder.create()
                    .texOffs(55, 1).addBox(-1.0F, -6.5F, -1.0F, 5.0F, 12.0F, 2.0F)
                    .texOffs(51, 29).addBox(0.0F, -4.5F, -1.7F, 3.0F, 8.0F, 1.0F)
                , PartPose.offsetAndRotation(9.5F, -2.0F, 2.5F, 0.0F, -0.4189F, 0.1745F)
            );
            PartDefinition wing_left_blade = wing_left.addOrReplaceChild(
                "wing_left_blade",
                CubeListBuilder.create()
                    .texOffs(85, 1).addBox(-0.5F, -11.0F, -0.5F, 3.0F, 13.0F, 1.0F)
                    .texOffs(1, 16).addBox(0.0F, 2.0F, -0.5F, 2.0F, 11.0F, 1.0F)
                , PartPose.offsetAndRotation(4.0F, -1.0F, 0.0F, 0.0F, -0.2443F, 0.3142F)
            );
            PartDefinition feat_talisman_streamers = chassis.addOrReplaceChild(
                "feat_talisman_streamers",
                CubeListBuilder.create()
                , PartPose.offset(0.0F, 5.0F, 1.0F)
            );
            PartDefinition streamer_r_part = feat_talisman_streamers.addOrReplaceChild(
                "streamer_r_part",
                CubeListBuilder.create()
                    .texOffs(22, 16).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 10.0F, 1.0F)
                , PartPose.offsetAndRotation(-7.5F, 0.0F, 0.0F, 0.1396F, 0.2094F, -0.1047F)
            );
            PartDefinition streamer_l_part = feat_talisman_streamers.addOrReplaceChild(
                "streamer_l_part",
                CubeListBuilder.create()
                    .texOffs(15, 16).addBox(-1.0F, 0.0F, -0.5F, 2.0F, 10.0F, 1.0F)
                , PartPose.offsetAndRotation(7.5F, 0.0F, 0.0F, 0.1396F, -0.2094F, 0.1047F)
            );
            PartDefinition feat_arcane_cannons = chassis.addOrReplaceChild(
                "feat_arcane_cannons",
                CubeListBuilder.create()
                    .texOffs(30, 47).addBox(-9.0F, -1.0F, -6.0F, 2.0F, 2.0F, 2.0F)
                    .texOffs(21, 47).addBox(7.0F, -1.0F, -6.0F, 2.0F, 2.0F, 2.0F)
                , PartPose.offset(0.0F, 0.0F, -4.5F)
            );
            PartDefinition cannon_body_r_part = feat_arcane_cannons.addOrReplaceChild(
                "cannon_body_r_part",
                CubeListBuilder.create()
                    .texOffs(1, 29).addBox(-1.5F, -1.5F, -4.0F, 3.0F, 3.0F, 7.0F)
                , PartPose.offsetAndRotation(-8.0F, 0.0F, 0.0F, 0.0F, 0.1047F, 0.0F)
            );
            PartDefinition cannon_body_l_part = feat_arcane_cannons.addOrReplaceChild(
                "cannon_body_l_part",
                CubeListBuilder.create()
                    .texOffs(87, 16).addBox(-1.5F, -1.5F, -4.0F, 3.0F, 3.0F, 7.0F)
                , PartPose.offsetAndRotation(8.0F, 0.0F, 0.0F, 0.0F, -0.1047F, 0.0F)
            );
            return LayerDefinition.create(meshDefinition, 128, 128);
        }

        @Override
        public void setupAnim(RpgMobArchetypeRenderState state) {
            super.setupAnim(state);
            this.applyStandardLifecycleAnimations(state);

            String id = state.mobId != null ? state.mobId : "";
            boolean isWisp = id.contains("talisman_wisp") || id.contains("bagua");
            boolean isVoid = id.contains("rift_void");
            boolean isArcane = id.contains("arcane_golem");
            this.featTalismanStreamers.visible = isWisp || isVoid;
            this.featArcaneCannons.visible = isArcane || isVoid;

            if (state.deathTime <= 0.0F) {
                // Smooth World-Tick driven procedural spin (pauses cleanly in singleplayer Esc!)
                float speedMul = state.staggered ? 0.20F : (state.attackAnimProgress > 0.05F ? 2.4F : 1.0F);
                this.coreCrystal.yRot += state.ageInTicks * 0.055F * speedMul;
                this.ringInner.yRot -= state.ageInTicks * 0.038F * speedMul;
                this.ringOuter.yRot += state.ageInTicks * 0.022F * speedMul;
                if (state.staggered) {
                    this.chassis.y += 4.5F;
                    this.chassis.zRot += Mth.sin(state.ageInTicks * 0.25F) * 0.22F;
                }
            }
        }
    }
}
