package com.realmbridge.rpg.client.render.vfx;

import com.realmbridge.rpg.common.registry.RpgParticleTypes;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/**
 * Registers animated flipbook {@link ParticleProvider} implementations for all 11
 * {@link RpgParticleTypes} aligned 1:1 with {@code assets/realmbridge/particles/*.json}.
 */
public final class RpgParticleProviders {
    private static final RpgAnimatedParticle.Style STYLE_RPG_VFX = new RpgAnimatedParticle.Style(
        8, 14, 0.22F, 0.55F, 0.0F, 0.92F, 0.14F, 0.92F, 0.55F, false
    );
    private static final RpgAnimatedParticle.Style STYLE_BLACK_FLAME_SPARK = new RpgAnimatedParticle.Style(
        10, 18, 0.24F, 0.40F, -0.025F, 0.94F, 0.18F, 0.96F, 0.50F, false
    );
    private static final RpgAnimatedParticle.Style STYLE_HOLY_STARBURST = new RpgAnimatedParticle.Style(
        9, 15, 0.26F, 1.35F, -0.01F, 0.90F, 0.10F, 0.95F, 0.55F, false
    );
    private static final RpgAnimatedParticle.Style STYLE_FROST_SHARD = new RpgAnimatedParticle.Style(
        12, 20, 0.22F, 0.65F, 0.045F, 0.95F, 0.22F, 0.92F, 0.60F, true
    );
    private static final RpgAnimatedParticle.Style STYLE_LIGHTNING_ARC = new RpgAnimatedParticle.Style(
        5, 10, 0.30F, 1.25F, 0.0F, 0.86F, 0.35F, 1.0F, 0.45F, false
    );
    private static final RpgAnimatedParticle.Style STYLE_INK_SWORD_DROP = new RpgAnimatedParticle.Style(
        10, 16, 0.24F, 0.50F, 0.02F, 0.91F, 0.16F, 0.90F, 0.55F, false
    );
    private static final RpgAnimatedParticle.Style STYLE_AZURE_LOTUS_PETAL = new RpgAnimatedParticle.Style(
        14, 24, 0.24F, 0.80F, 0.012F, 0.95F, 0.12F, 0.92F, 0.62F, false
    );
    private static final RpgAnimatedParticle.Style STYLE_PILLFIRE_MIST = new RpgAnimatedParticle.Style(
        14, 24, 0.32F, 1.50F, -0.02F, 0.96F, 0.06F, 0.78F, 0.50F, false
    );
    private static final RpgAnimatedParticle.Style STYLE_BLOOD_SPEAR_SPARK = new RpgAnimatedParticle.Style(
        8, 14, 0.25F, 0.45F, 0.015F, 0.90F, 0.24F, 0.96F, 0.50F, false
    );
    private static final RpgAnimatedParticle.Style STYLE_PERFECT_DODGE_FLASH = new RpgAnimatedParticle.Style(
        7, 12, 0.36F, 1.65F, 0.0F, 0.88F, 0.15F, 1.0F, 0.45F, false
    );
    private static final RpgAnimatedParticle.Style STYLE_TALISMAN_SEAL = new RpgAnimatedParticle.Style(
        14, 22, 0.30F, 1.15F, -0.008F, 0.93F, 0.08F, 0.95F, 0.60F, false
    );

    private RpgParticleProviders() {}

    public static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(RpgParticleTypes.RPG_VFX.get(), sprites -> new Provider(sprites, STYLE_RPG_VFX));
        event.registerSpriteSet(RpgParticleTypes.BLACK_FLAME_SPARK.get(), sprites -> new Provider(sprites, STYLE_BLACK_FLAME_SPARK));
        event.registerSpriteSet(RpgParticleTypes.HOLY_STARBURST.get(), sprites -> new Provider(sprites, STYLE_HOLY_STARBURST));
        event.registerSpriteSet(RpgParticleTypes.FROST_SHARD.get(), sprites -> new Provider(sprites, STYLE_FROST_SHARD));
        event.registerSpriteSet(RpgParticleTypes.LIGHTNING_ARC.get(), sprites -> new Provider(sprites, STYLE_LIGHTNING_ARC));
        event.registerSpriteSet(RpgParticleTypes.INK_SWORD_DROP.get(), sprites -> new Provider(sprites, STYLE_INK_SWORD_DROP));
        event.registerSpriteSet(RpgParticleTypes.AZURE_LOTUS_PETAL.get(), sprites -> new Provider(sprites, STYLE_AZURE_LOTUS_PETAL));
        event.registerSpriteSet(RpgParticleTypes.PILLFIRE_MIST.get(), sprites -> new Provider(sprites, STYLE_PILLFIRE_MIST));
        event.registerSpriteSet(RpgParticleTypes.BLOOD_SPEAR_SPARK.get(), sprites -> new Provider(sprites, STYLE_BLOOD_SPEAR_SPARK));
        event.registerSpriteSet(RpgParticleTypes.PERFECT_DODGE_FLASH.get(), sprites -> new Provider(sprites, STYLE_PERFECT_DODGE_FLASH));
        event.registerSpriteSet(RpgParticleTypes.TALISMAN_SEAL.get(), sprites -> new Provider(sprites, STYLE_TALISMAN_SEAL));
    }

    private static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;
        private final RpgAnimatedParticle.Style style;

        private Provider(SpriteSet sprites, RpgAnimatedParticle.Style style) {
            this.sprites = sprites;
            this.style = style;
        }

        @Override
        public Particle createParticle(
            SimpleParticleType options,
            ClientLevel level,
            double x,
            double y,
            double z,
            double xAux,
            double yAux,
            double zAux,
            RandomSource random
        ) {
            return new RpgAnimatedParticle(level, x, y, z, xAux, yAux, zAux, this.sprites, this.style);
        }
    }
}
