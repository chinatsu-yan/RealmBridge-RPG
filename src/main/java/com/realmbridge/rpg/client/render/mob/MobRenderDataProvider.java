package com.realmbridge.rpg.client.render.mob;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.AnimationState;

/**
 * Decoupled client rendering contract for data-driven RPG mobs (V1 24+ mob/elite variants).
 * Implement directly on {@code RpgMobEntity}, OR adapt any {@link net.minecraft.world.entity.Mob}
 * via {@link RpgMobArchetypeRenderer.MobRenderStateExtractor} in {@link MobArchetypeClientRegistrar}.
 */
public interface MobRenderDataProvider {
    /** Exact datapack mob ID (e.g. {@code "mob_goblin_scout"}, {@code "mob_blackflame_inquisitor"}). */
    String getMobId();

    /**
     * Model archetype ID — accepts both datapack short IDs ({@code "small_agile"}, {@code "quadruped"},
     * {@code "humanoid"}, {@code "floating_construct"}, {@code "prop"}) and canonical IDs
     * ({@code "mob_agile_small"}, {@code "mob_quadruped_beast"}, {@code "mob_humanoid_fighter"},
     * {@code "mob_floating_construct"}).
     */
    String getArchetypeId();

    /** Tier label: {@code "normal"}, {@code "veteran"}, {@code "elite"}, or {@code "prop"}. */
    default String getMobTier() {
        return "normal";
    }

    /** Numeric tier: 0 = normal, 1 = veteran, 2 = elite, 3 = prop. */
    default int getEliteTier() {
        return RpgMobArchetypeRenderState.tierToInt(this.getMobTier());
    }

    /** Visual render scale (e.g. 1.0F normal, 1.07F veteran, 1.15F elite). */
    default float getEliteScale() {
        return RpgMobArchetypeRenderState.defaultScaleForTier(this.getEliteTier());
    }

    /** Primary element ID ({@code fire}, {@code ice}, {@code lightning}, {@code nature}, {@code light}, {@code dark}, {@code physical}). */
    default String getElementId() {
        return "physical";
    }

    /** Whether the mob is currently in toughness-broken staggered state. */
    default boolean isStaggered() {
        return false;
    }

    /**
     * Normalized attack animation progress in {@code [0, 1]}, or {@code < 0} to fall back to
     * {@link net.minecraft.world.entity.LivingEntity#getAttackAnim(float)}.
     */
    default float getAttackAnimProgress(float partialTick) {
        return -1.0F;
    }

    /** Optional explicit diffuse texture override (null uses {@code realmbridge:textures/entity/mob/<mobId>.png}). */
    default Identifier getTextureOverride() {
        return null;
    }

    /** Optional explicit emissive texture override (null uses {@code realmbridge:textures/entity/mob/<mobId>_emissive.png}). */
    default Identifier getEmissiveTextureOverride() {
        return null;
    }

    default AnimationState getIdleAnimationState() {
        return null;
    }

    default AnimationState getAttackAnimationState() {
        return null;
    }

    default AnimationState getHurtAnimationState() {
        return null;
    }

    default AnimationState getDeathAnimationState() {
        return null;
    }
}
