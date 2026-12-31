package com.realmbridge.rpg.client.render.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import com.realmbridge.rpg.client.render.layer.RpgEmissiveLayer;
import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeModels.AgileSmallModel;
import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeModels.Archetype;
import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeModels.ArchetypeModel;
import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeModels.FloatingConstructModel;
import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeModels.HumanoidFighterModel;
import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeModels.QuadrupedBeastModel;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Mob;

/**
 * Unified MC 26.1.2 / NeoForge 26.1.2 Multi-Archetype Mob Renderer.
 * Dispatches all 4 reusable 32px/block skeletons ({@link Archetype}) and 24+ variant diffuse/emissive
 * textures from a single renderer, reusing {@link RpgEmissiveLayer} with {@link LightCoordsUtil#FULL_BRIGHT},
 * dynamic World-Tick pulsing, elite scaling & golden/elemental aura tinting, and stagger-break coloring.
 */
public class RpgMobArchetypeRenderer<T extends Mob>
    extends LivingEntityRenderer<T, RpgMobArchetypeRenderState, ArchetypeModel> {

    /**
     * Optional adapter lambda allowing {@code RpgModClient} to bind any concrete {@link Mob}
     * (such as {@code RpgMobEntity}) without requiring hard interface coupling.
     */
    @FunctionalInterface
    public interface MobRenderStateExtractor<T extends Mob> {
        void populate(T entity, RpgMobArchetypeRenderState state, float partialTick);
    }

    private final EnumMap<Archetype, ArchetypeModel> archetypeModels = new EnumMap<>(Archetype.class);
    private final MobRenderStateExtractor<T> customExtractor;

    public RpgMobArchetypeRenderer(EntityRendererProvider.Context context) {
        this(context, null);
    }

    public RpgMobArchetypeRenderer(EntityRendererProvider.Context context, MobRenderStateExtractor<T> customExtractor) {
        super(
            context,
            new HumanoidFighterModel(context.bakeLayer(HumanoidFighterModel.LAYER_LOCATION)),
            Archetype.MOB_HUMANOID_FIGHTER.shadowRadius()
        );
        this.customExtractor = customExtractor;

        this.archetypeModels.put(
            Archetype.MOB_AGILE_SMALL,
            new AgileSmallModel(context.bakeLayer(AgileSmallModel.LAYER_LOCATION))
        );
        this.archetypeModels.put(
            Archetype.MOB_QUADRUPED_BEAST,
            new QuadrupedBeastModel(context.bakeLayer(QuadrupedBeastModel.LAYER_LOCATION))
        );
        this.archetypeModels.put(
            Archetype.MOB_HUMANOID_FIGHTER,
            this.model
        );
        this.archetypeModels.put(
            Archetype.MOB_FLOATING_CONSTRUCT,
            new FloatingConstructModel(context.bakeLayer(FloatingConstructModel.LAYER_LOCATION))
        );

        this.addLayer(new DynamicMobEmissiveLayer(this));
    }

    @Override
    public RpgMobArchetypeRenderState createRenderState() {
        return new RpgMobArchetypeRenderState();
    }

    @Override
    public void extractRenderState(T entity, RpgMobArchetypeRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.resetMobState();

        if (this.customExtractor != null) {
            this.customExtractor.populate(entity, state, partialTick);
        } else if (entity instanceof MobRenderDataProvider provider) {
            state.applyMobIdentity(
                provider.getMobId(),
                provider.getArchetypeId(),
                provider.getMobTier(),
                provider.getElementId(),
                provider.isStaggered()
            );
            state.eliteTier = provider.getEliteTier();
            state.eliteScale = provider.getEliteScale();

            Identifier texOverride = provider.getTextureOverride();
            if (texOverride != null) {
                state.textureId = texOverride;
            }
            Identifier emisOverride = provider.getEmissiveTextureOverride();
            if (emisOverride != null) {
                state.emissiveTextureId = emisOverride;
            }

            float customAtk = provider.getAttackAnimProgress(partialTick);
            if (customAtk >= 0.0F) {
                state.attackAnimProgress = Mth.clamp(customAtk, 0.0F, 1.0F);
            }
            copyStateIfPresent(provider.getIdleAnimationState(), state.idleState);
            copyStateIfPresent(provider.getAttackAnimationState(), state.attackState);
            copyStateIfPresent(provider.getHurtAnimationState(), state.hurtState);
            copyStateIfPresent(provider.getDeathAnimationState(), state.deathState);
        }

        // Canonicalize & ensure valid non-null texture paths
        Archetype arch = Archetype.fromId(state.archetypeId);
        state.archetypeId = arch.canonicalId();
        if (state.textureId == null) {
            state.textureId = RpgMobArchetypeRenderState.resolveMobTexture(state.mobId, arch);
        }
        if (state.emissiveTextureId == null) {
            state.emissiveTextureId = RpgMobArchetypeRenderState.resolveMobEmissiveTexture(state.mobId, arch);
        }

        // Automatic fallback extraction from vanilla Mob swing & hurt timers
        if (state.attackAnimProgress <= 0.0001F && !state.attackState.isStarted()) {
            state.attackAnimProgress = Mth.clamp(entity.getAttackAnim(partialTick), 0.0F, 1.0F);
        }
        if (entity.hurtTime > 0 && !state.hurtState.isStarted()) {
            float dur = Math.max(1.0F, (float) entity.hurtDuration);
            state.hurtAnimProgress = Mth.clamp(1.0F - ((entity.hurtTime - partialTick) / dur), 0.0F, 1.0F);
        }

        // World-Tick driven emissive breathing, elite golden/elemental aura & stagger tinting
        // (pauses cleanly during singleplayer Esc pause!)
        float tickAge = entity.tickCount + partialTick;
        boolean isElite = state.eliteTier >= 2;
        boolean isDying = state.deathTime > 0.0F;

        if (isDying) {
            float fade = Mth.clamp(1.0F - (state.deathTime / 18.0F), 0.0F, 1.0F);
            state.emissivePulse = fade;
            state.emissiveArgbTint = ARGB.color(Math.round(fade * 255.0F), 255, 255, 255);
            state.eliteAuraArgbTint = 0;
            state.bodyTintArgb = 0xFFFFFFFF;
        } else if (state.staggered) {
            // Dimmed rapid flicker emissive + golden-white stagger break body tint
            float flicker = 0.28F + 0.14F * Mth.sin(tickAge * 0.42F);
            state.emissivePulse = Mth.clamp(flicker, 0.15F, 0.50F);
            state.emissiveArgbTint = ARGB.color(Math.round(state.emissivePulse * 255.0F), 255, 224, 172);
            state.eliteAuraArgbTint = 0;
            float flash = 0.5F + 0.5F * Mth.sin(tickAge * 0.35F);
            state.bodyTintArgb = ARGB.srgbLerp(0.18F + 0.14F * flash, 0xFFFFFFFF, 0xFFFFDDA0);
        } else {
            float base = isElite ? 0.90F : 0.80F;
            float amp = isElite ? 0.10F : 0.14F;
            float speed = isElite ? 0.16F : 0.10F;
            state.emissivePulse = Mth.clamp(base + amp * Mth.sin(tickAge * speed), 0.20F, 1.0F);
            int alpha = Mth.clamp(Math.round(state.emissivePulse * 255.0F), 0, 255);
            state.emissiveArgbTint = ARGB.color(alpha, 255, 255, 255);

            if (isElite) {
                int auraRgb = resolveEliteElementRgb(state.elementId);
                float auraWave = 0.36F + 0.24F * Mth.sin(tickAge * 0.18F);
                state.eliteAuraArgbTint = ARGB.color(Math.round(auraWave * 255.0F), auraRgb);
                state.bodyTintArgb = ARGB.srgbLerp(0.08F, 0xFFFFFFFF, ARGB.opaque(auraRgb));
            } else {
                state.eliteAuraArgbTint = 0;
                state.bodyTintArgb = 0xFFFFFFFF;
            }
        }
    }

    @Override
    public void submit(
        RpgMobArchetypeRenderState state,
        PoseStack poseStack,
        SubmitNodeCollector submitNodeCollector,
        CameraRenderState camera
    ) {
        Archetype archetype = Archetype.fromId(state.archetypeId);
        this.model = this.archetypeModels.get(archetype);
        this.shadowRadius = archetype.shadowRadius() * Mth.clamp(state.eliteScale, 0.5F, 2.5F);
        super.submit(state, poseStack, submitNodeCollector, camera);
    }

    @Override
    protected void scale(RpgMobArchetypeRenderState state, PoseStack poseStack) {
        float s = Mth.clamp(state.eliteScale, 0.5F, 2.5F);
        if (Math.abs(s - 1.0F) > 1.0E-4F) {
            poseStack.scale(s, s, s);
        }
    }

    @Override
    protected int getModelTint(RpgMobArchetypeRenderState state) {
        return state.bodyTintArgb;
    }

    @Override
    protected float getFlipDegrees() {
        // Custom skeletal death animations handle ground collapse cleanly without vanilla sideways flop
        return 0.0F;
    }


    @Override
    protected boolean shouldShowName(T entity, double distanceToCameraSq) {
        return super.shouldShowName(entity, distanceToCameraSq)
            && (entity.shouldShowName() || (entity.hasCustomName() && entity == this.entityRenderDispatcher.crosshairPickEntity));
    }

    @Override
    public Identifier getTextureLocation(RpgMobArchetypeRenderState state) {
        if (state.textureId != null) {
            return state.textureId;
        }
        return Archetype.fromId(state.archetypeId).defaultTexture();
    }

    private static void copyStateIfPresent(AnimationState source, AnimationState target) {
        if (source != null) {
            target.copyFrom(source);
        }
    }

    private static int resolveEliteElementRgb(String elementId) {
        if (elementId == null) {
            return 0xF4D584;
        }
        return switch (elementId.toLowerCase(Locale.ROOT)) {
            case "fire" -> 0xFF8C32;
            case "ice" -> 0x76D8FF;
            case "lightning" -> 0x6EC8FF;
            case "nature" -> 0x52E6B8;
            case "light" -> 0xFFE68A;
            case "dark" -> 0xC474FF;
            default -> 0xF4D584; // Antique elite gold
        };
    }

    /**
     * Reuses {@link RpgEmissiveLayer} per variant texture ID (supporting all 24+ datapack variants)
     * plus an optional secondary golden/elemental glow boost for Elite-tier mobs using
     * {@link LightCoordsUtil#FULL_BRIGHT}.
     */
    private static final class DynamicMobEmissiveLayer
        extends RenderLayer<RpgMobArchetypeRenderState, ArchetypeModel> {

        private final RenderLayerParent<RpgMobArchetypeRenderState, ArchetypeModel> parent;
        private final Map<Identifier, RpgEmissiveLayer<RpgMobArchetypeRenderState, ArchetypeModel>> layerCache =
            new HashMap<>();

        DynamicMobEmissiveLayer(RenderLayerParent<RpgMobArchetypeRenderState, ArchetypeModel> parent) {
            super(parent);
            this.parent = parent;
        }

        @Override
        public void submit(
            PoseStack poseStack,
            SubmitNodeCollector collector,
            int packedLight,
            RpgMobArchetypeRenderState state,
            float yRot,
            float xRot
        ) {
            if (state.isInvisible || state.emissiveTextureId == null) {
                return;
            }
            RpgEmissiveLayer<RpgMobArchetypeRenderState, ArchetypeModel> delegate = this.layerCache.computeIfAbsent(
                state.emissiveTextureId,
                tex -> new RpgEmissiveLayer<>(this.parent, tex, s -> s.emissiveArgbTint)
            );
            delegate.submit(poseStack, collector, packedLight, state, yRot, xRot);

            // Secondary golden / elemental radiant halo overlay for Elite-tier mobs
            if ((state.eliteAuraArgbTint >>> 24) > 0) {
                collector.order(2).submitModel(
                    this.getParentModel(),
                    state,
                    poseStack,
                    RenderTypes.entityTranslucentEmissive(state.emissiveTextureId),
                    LightCoordsUtil.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    state.eliteAuraArgbTint,
                    null,
                    state.outlineColor,
                    null
                );
            }
        }
    }
}
