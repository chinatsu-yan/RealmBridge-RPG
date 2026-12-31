package com.realmbridge.rpg.client.render.vfx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

/**
 * Full-bright animated flipbook {@link SingleQuadParticle} for all 11 RealmBridge RPG particle types.
 * Uses {@link SingleQuadParticle.Layer#TRANSLUCENT} and {@link LightCoordsUtil#FULL_BRIGHT} for
 * crisp self-illuminated combat VFX with zero Iris/Sodium shader conflicts (docs/08 §5.2 & §5.4).
 */
public final class RpgAnimatedParticle extends SingleQuadParticle {
    public record Style(
        int minLifetimeTicks,
        int maxLifetimeTicks,
        float baseQuadSize,
        float endScaleFactor,
        float gravity,
        float friction,
        float spinSpeedRad,
        float startAlpha,
        float fadeStartFraction,
        boolean hasPhysics
    ) {}

    private final SpriteSet sprites;
    private final float baseSize;
    private final float endScaleFactor;
    private final float spinSpeed;
    private final float startAlpha;
    private final float fadeStartFraction;

    public RpgAnimatedParticle(
        ClientLevel level,
        double x,
        double y,
        double z,
        double xd,
        double yd,
        double zd,
        SpriteSet sprites,
        Style style
    ) {
        super(level, x, y, z, xd, yd, zd, sprites.first());
        this.sprites = sprites;

        // Preserve exact emitter velocity without vanilla Particle(x,y,z,xa,ya,za) jitter damping
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;

        int span = Math.max(1, style.maxLifetimeTicks() - style.minLifetimeTicks() + 1);
        this.lifetime = Math.max(2, style.minLifetimeTicks() + this.random.nextInt(span));
        this.baseSize = style.baseQuadSize() * (0.85F + this.random.nextFloat() * 0.30F);
        this.quadSize = this.baseSize;
        this.endScaleFactor = style.endScaleFactor();
        this.gravity = style.gravity();
        this.friction = style.friction();
        this.spinSpeed = style.spinSpeedRad() * (this.random.nextBoolean() ? 1.0F : -1.0F);
        this.startAlpha = style.startAlpha();
        this.fadeStartFraction = style.fadeStartFraction();
        this.hasPhysics = style.hasPhysics();
        this.roll = this.random.nextFloat() * Mth.TWO_PI;
        this.oRoll = this.roll;
        this.alpha = this.startAlpha;
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        this.oRoll = this.roll;
        this.roll += this.spinSpeed;
        super.tick();
        if (!this.removed) {
            this.setSpriteFromAge(this.sprites);
            float t = (float) this.age / Math.max(1, this.lifetime);
            if (t >= this.fadeStartFraction) {
                float fadeT = (t - this.fadeStartFraction) / Math.max(0.05F, 1.0F - this.fadeStartFraction);
                this.alpha = Mth.clamp(this.startAlpha * (1.0F - fadeT), 0.0F, 1.0F);
            }
        }
    }

    @Override
    public float getQuadSize(float partialTick) {
        float t = Mth.clamp((this.age + partialTick) / Math.max(1, this.lifetime), 0.0F, 1.0F);
        return this.baseSize * Mth.lerp(t, 1.0F, this.endScaleFactor);
    }

    @Override
    public SingleQuadParticle.Layer getLayer() {
        return SingleQuadParticle.Layer.TRANSLUCENT;
    }

    @Override
    public int getLightCoords(float partialTick) {
        return LightCoordsUtil.FULL_BRIGHT;
    }
}
