package com.realmbridge.rpg.client.render.mob;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.render.mob.RpgMobArchetypeModels.Archetype;
import java.util.Locale;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.AnimationState;

/**
 * Decoupled MC 26.1.2 client RenderState shared by all 4 V1 Mob Archetypes and 24+ texture variants.
 */
public class RpgMobArchetypeRenderState extends LivingEntityRenderState {
    public String mobId = "mob_humanoid_fighter";
    public String archetypeId = Archetype.MOB_HUMANOID_FIGHTER.canonicalId();
    public Identifier textureId = Archetype.MOB_HUMANOID_FIGHTER.defaultTexture();
    public Identifier emissiveTextureId = Archetype.MOB_HUMANOID_FIGHTER.defaultEmissiveTexture();
    public int eliteTier = 0;
    public String tierName = "normal";
    public float eliteScale = 1.0F;
    public String elementId = "physical";
    public float attackAnimProgress = 0.0F;
    public float hurtAnimProgress = 0.0F;
    public boolean staggered = false;
    public float emissivePulse = 1.0F;
    public int emissiveArgbTint = 0xFFFFFFFF;
    public int eliteAuraArgbTint = 0;
    public int bodyTintArgb = 0xFFFFFFFF;

    public final AnimationState idleState = new AnimationState();
    public final AnimationState attackState = new AnimationState();
    public final AnimationState hurtState = new AnimationState();
    public final AnimationState deathState = new AnimationState();

    public static int tierToInt(String tier) {
        if (tier == null || tier.isBlank()) {
            return 0;
        }
        return switch (tier.trim().toLowerCase(Locale.ROOT)) {
            case "veteran" -> 1;
            case "elite", "miniboss" -> 2;
            case "prop" -> 3;
            default -> 0;
        };
    }

    public static float defaultScaleForTier(int eliteTier) {
        return switch (eliteTier) {
            case 1 -> 1.06F;
            case 2 -> 1.15F;
            default -> 1.00F;
        };
    }

    public static Identifier resolveMobTexture(String mobId, Archetype fallbackArchetype) {
        if (mobId == null || mobId.isBlank()) {
            return fallbackArchetype.defaultTexture();
        }
        String sanitized = mobId.trim().toLowerCase(Locale.ROOT);
        int colon = sanitized.indexOf(':');
        if (colon >= 0 && colon + 1 < sanitized.length()) {
            sanitized = sanitized.substring(colon + 1);
        }
        return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "textures/entity/mob/" + sanitized + ".png");
    }

    public static Identifier resolveMobEmissiveTexture(String mobId, Archetype fallbackArchetype) {
        if (mobId == null || mobId.isBlank()) {
            return fallbackArchetype.defaultEmissiveTexture();
        }
        String sanitized = mobId.trim().toLowerCase(Locale.ROOT);
        int colon = sanitized.indexOf(':');
        if (colon >= 0 && colon + 1 < sanitized.length()) {
            sanitized = sanitized.substring(colon + 1);
        }
        return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "textures/entity/mob/" + sanitized + "_emissive.png");
    }

    /**
     * Convenience helper for {@link RpgMobArchetypeRenderer.MobRenderStateExtractor} lambdas to
     * populate identity, canonical archetype, default 32px diffuse/emissive textures, and elite scale.
     */
    public void applyMobIdentity(String mobId, String archetypeId, String tier, String elementId, boolean staggered) {
        Archetype arch = Archetype.fromId(archetypeId);
        this.archetypeId = arch.canonicalId();
        this.mobId = (mobId != null && !mobId.isBlank()) ? mobId.trim().toLowerCase(Locale.ROOT) : arch.canonicalId();
        this.tierName = (tier != null && !tier.isBlank()) ? tier.trim().toLowerCase(Locale.ROOT) : "normal";
        this.eliteTier = tierToInt(this.tierName);
        this.eliteScale = defaultScaleForTier(this.eliteTier);
        this.elementId = (elementId != null && !elementId.isBlank()) ? elementId.trim().toLowerCase(Locale.ROOT) : "physical";
        this.staggered = staggered;
        this.textureId = resolveMobTexture(this.mobId, arch);
        this.emissiveTextureId = resolveMobEmissiveTexture(this.mobId, arch);
    }

    public static String defaultElementForMob(String mobId) {
        if (mobId == null || mobId.isBlank()) {
            return "physical";
        }
        String id = mobId.trim().toLowerCase(Locale.ROOT);
        if (id.contains("flame") || id.contains("ashen") || id.contains("arcane_golem") || id.contains("holy_flame")) {
            return "fire";
        }
        if (id.contains("talisman") || id.contains("array_guardian") || id.contains("rift_void")) {
            return "lightning";
        }
        if (id.contains("mountain_spirit")) {
            return "nature";
        }
        if (id.contains("bagua")) {
            return "light";
        }
        if (id.contains("wolf") || id.contains("skeleton") || id.contains("bamboo") || id.contains("yin_sword") || id.contains("dual_warden")) {
            return "dark";
        }
        return "physical";
    }

    public void applyMobIdentity(String mobId, String archetypeId, String tier, boolean staggered) {
        this.applyMobIdentity(mobId, archetypeId, tier, defaultElementForMob(mobId), staggered);
    }

    public void resetMobState() {
        Archetype fallback = Archetype.MOB_HUMANOID_FIGHTER;
        this.mobId = fallback.canonicalId();
        this.archetypeId = fallback.canonicalId();
        this.textureId = fallback.defaultTexture();
        this.emissiveTextureId = fallback.defaultEmissiveTexture();
        this.eliteTier = 0;
        this.tierName = "normal";
        this.eliteScale = 1.0F;
        this.elementId = "physical";
        this.attackAnimProgress = 0.0F;
        this.hurtAnimProgress = 0.0F;
        this.staggered = false;
        this.emissivePulse = 1.0F;
        this.emissiveArgbTint = 0xFFFFFFFF;
        this.eliteAuraArgbTint = 0;
        this.bodyTintArgb = 0xFFFFFFFF;
        this.idleState.stop();
        this.attackState.stop();
        this.hurtState.stop();
        this.deathState.stop();
    }
}
