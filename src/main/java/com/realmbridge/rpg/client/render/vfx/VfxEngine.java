package com.realmbridge.rpg.client.render.vfx;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.hud.RpgHudRenderer;
import com.realmbridge.rpg.client.state.ClientRpgState;
import com.realmbridge.rpg.common.math.TelegraphGeometry;
import com.realmbridge.rpg.common.network.S2C_CombatFeedbackPacket;
import com.realmbridge.rpg.common.registry.RpgParticleTypes;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Central client VFX driver draining {@link ClientRpgState#pollFeedback()} on each unpaused world tick.
 * Routes {@code vfxId} via {@link VfxDefinitionManager} to:
 * <ul>
 *   <li>Local particle emitters ({@code burst / cone / line / ring / sphere / spiral / trail}) across all 11 {@link RpgParticleTypes}</li>
 *   <li>Dual-layer anti-washout slash arc ribbons ({@code textures/vfx/slash/*.png})</li>
 *   <li>Ground shockwave rings and CPU-Fresnel shield domes ({@code textures/vfx/shield/*.png})</li>
 *   <li>Energy beams ({@code textures/vfx/beam/*.png})</li>
 *   <li>Dodge afterimage snapshot trails ({@link DodgeAfterimageRenderer})</li>
 *   <li>3D Floating Combat Text ({@link FloatingCombatTextRenderer}) and gentle damped screen shake</li>
 * </ul>
 */
public final class VfxEngine {
    private static final int MAX_ACTIVE_SLASH_ARCS = 32;
    private static final int MAX_ACTIVE_SHOCKWAVES = 24;
    private static final int MAX_ACTIVE_BEAMS = 16;
    private static final int MAX_PARTICLES_PER_TICK = 180;
    private static final float MAX_CAMERA_SHAKE_DEG = 2.4F;
    private static final float CRIT_CAMERA_PUNCH_DEG = 0.45F;
    private static final float STAGGER_CAMERA_PUNCH_DEG = 1.20F;
    private static final float PERFECT_DODGE_CAMERA_PUNCH_DEG = 0.60F;
    private static final float FINISHER_CAMERA_PUNCH_DEG = 0.35F;

    public record ActiveSlashArc(
        double x,
        double y,
        double z,
        float yawDegrees,
        float pitchDegrees,
        float rollTiltDegrees,
        boolean reverseSweep,
        float radius,
        float arcDegrees,
        Identifier texture,
        boolean dualLayerAntiWashout,
        int primaryRgb,
        int secondaryRgb,
        long startWorldTick,
        int durationTicks
    ) {}

    public record ActiveShockwave(
        double x,
        double y,
        double z,
        float maxRadius,
        Identifier texture,
        float fresnelPower,
        boolean isRingOnly,
        int primaryRgb,
        int secondaryRgb,
        long startWorldTick,
        int durationTicks
    ) {}

    public record ActiveVfxBeam(
        double x,
        double y,
        double z,
        float width,
        float height,
        Identifier texture,
        int primaryRgb,
        int secondaryRgb,
        long startWorldTick,
        int durationTicks
    ) {}

    private static final Deque<ActiveSlashArc> SLASH_ARCS = new ArrayDeque<>(MAX_ACTIVE_SLASH_ARCS);
    private static final Deque<ActiveShockwave> SHOCKWAVES = new ArrayDeque<>(MAX_ACTIVE_SHOCKWAVES);
    private static final Deque<ActiveVfxBeam> BEAMS = new ArrayDeque<>(MAX_ACTIVE_BEAMS);

    private static float shakeAmplitude = 0.0F;
    private static long shakeStartTick = 0L;
    private static int shakeDurationTicks = 0;
    private static int fallbackSlashCycle = 0;

    private VfxEngine() {}

    public static Deque<ActiveSlashArc> getActiveSlashArcs() {
        return SLASH_ARCS;
    }

    public static Deque<ActiveShockwave> getActiveShockwaves() {
        return SHOCKWAVES;
    }

    public static Deque<ActiveVfxBeam> getActiveBeams() {
        return BEAMS;
    }

    public static void clear() {
        SLASH_ARCS.clear();
        SHOCKWAVES.clear();
        BEAMS.clear();
        shakeAmplitude = 0.0F;
        shakeDurationTicks = 0;
        fallbackSlashCycle = 0;
    }

    public static void onClientTickPost(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused()) {
            return;
        }

        long worldTick = level.getGameTime();

        // 1. Prune expired telegraphs, FCT, afterimages, and active geometric VFX
        ClientRpgState.pruneExpiredTelegraphs(worldTick);
        FloatingCombatTextRenderer.tick(worldTick);
        DodgeAfterimageRenderer.tick(level, worldTick);
        pruneActiveVfx(worldTick);

        // 2. Drain combat feedback & VFX trigger queue (with per-tick particle budget guard)
        int particlesSpawnedThisTick = 0;
        S2C_CombatFeedbackPacket pkt;
        while ((pkt = ClientRpgState.pollFeedback()) != null) {
            FloatingCombatTextRenderer.spawnFromPacket(pkt, worldTick);

            switch (pkt.feedbackType()) {
                case PERFECT_DODGE -> {
                    RpgHudRenderer.triggerPerfectDodgeFlash(worldTick);
                    applyCameraShakeImpulse(pkt.x(), pkt.y(), pkt.z(), PERFECT_DODGE_CAMERA_PUNCH_DEG, 6, worldTick);
                }
                case STAGGER_BREAK ->
                    applyCameraShakeImpulse(pkt.x(), pkt.y(), pkt.z(), STAGGER_CAMERA_PUNCH_DEG, 9, worldTick);
                case DAMAGE_CRIT -> {
                    applyCameraShakeImpulse(pkt.x(), pkt.y(), pkt.z(), CRIT_CAMERA_PUNCH_DEG, 5, worldTick);
                    if ((pkt.vfxId() == null || pkt.vfxId().isBlank()) && particlesSpawnedThisTick < MAX_PARTICLES_PER_TICK) {
                        int sparkCount = Math.min(5, MAX_PARTICLES_PER_TICK - particlesSpawnedThisTick);
                        spawnSimpleBurst(level, resolveElementHitSpark(pkt.elementId()), pkt.x(), pkt.y(), pkt.z(), sparkCount, 0.22, 0.30);
                        particlesSpawnedThisTick += sparkCount;
                    }
                }
                default -> {
                }
            }

            if (pkt.vfxId() != null && !pkt.vfxId().isBlank()) {
                particlesSpawnedThisTick += triggerVfx(
                    level,
                    pkt,
                    worldTick,
                    Math.max(0, MAX_PARTICLES_PER_TICK - particlesSpawnedThisTick)
                );
            }
        }
    }

    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (shakeDurationTicks <= 0 || shakeAmplitude <= 0.001F) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        double smoothTick = mc.level.getGameTime() + event.getPartialTick();
        double elapsed = smoothTick - shakeStartTick;
        if (elapsed < 0.0 || elapsed >= shakeDurationTicks) {
            shakeAmplitude = 0.0F;
            shakeDurationTicks = 0;
            return;
        }
        float decay = (float) (1.0 - elapsed / shakeDurationTicks);
        float strength = shakeAmplitude * decay * decay;
        float yawJitter = (float) Math.sin(smoothTick * 2.7) * strength;
        float pitchJitter = (float) Math.cos(smoothTick * 3.3) * strength * 0.75F;
        float rollJitter = (float) Math.sin(smoothTick * 2.1) * strength * 0.5F;

        event.setYaw(event.getYaw() + yawJitter);
        event.setPitch(event.getPitch() + pitchJitter);
        event.setRoll(event.getRoll() + rollJitter);
    }

    private static int triggerVfx(
        ClientLevel level,
        S2C_CombatFeedbackPacket pkt,
        long worldTick,
        int remainingParticleBudget
    ) {
        VfxDefinition def = VfxDefinitionManager.getDefinition(pkt.vfxId()).orElse(null);
        Entity sourceEntity = pkt.targetEntityId() >= 0 ? level.getEntity(pkt.targetEntityId()) : null;
        float yaw = sourceEntity != null
            ? sourceEntity.getYRot()
            : (Minecraft.getInstance().player != null ? Minecraft.getInstance().player.getYRot() : 0.0F);
        float pitch = sourceEntity != null ? sourceEntity.getXRot() : 0.0F;

        if (def == null) {
            // Graceful fallback burst if client reload hasn't loaded this ID yet
            if (remainingParticleBudget > 0) {
                spawnSimpleBurst(level, RpgParticleTypes.RPG_VFX.get(), pkt.x(), pkt.y(), pkt.z(), Math.min(6, remainingParticleBudget), 0.18, 0.45);
                return Math.min(6, remainingParticleBudget);
            }
            return 0;
        }

        // 1. Spawn configured particle emitters
        int spawned = 0;
        for (VfxDefinition.EmitterDef emitter : def.emitters()) {
            int budgetLeft = remainingParticleBudget - spawned;
            if (budgetLeft <= 0) {
                break;
            }
            spawned += spawnEmitter(level, emitter, pkt.x(), pkt.y(), pkt.z(), yaw, budgetLeft);
        }

        // 2. Dual-layer anti-washout Slash Arc ribbon with combo-alternating sweep angles
        if (def.slashArc() != null) {
            VfxDefinition.SlashArcDef sa = def.slashArc();
            while (SLASH_ARCS.size() >= MAX_ACTIVE_SLASH_ARCS) {
                SLASH_ARCS.pollFirst();
            }
            int slashStep = resolveSlashStep(pkt);
            float rollTilt;
            boolean reverseSweep;
            float radiusScale;
            switch (slashStep) {
                case 2 -> {
                    // Hit 2: left-to-right reverse diagonal
                    rollTilt = 20.0F;
                    reverseSweep = true;
                    radiusScale = 1.04F;
                }
                case 3 -> {
                    // Hit 3 / Finisher: wide heavy horizontal cleave + subtle camera punch
                    rollTilt = 0.0F;
                    reverseSweep = false;
                    radiusScale = 1.18F;
                    applyCameraShakeImpulse(pkt.x(), pkt.y(), pkt.z(), FINISHER_CAMERA_PUNCH_DEG, 4, worldTick);
                }
                default -> {
                    // Hit 1: right-to-left diagonal
                    rollTilt = -18.0F;
                    reverseSweep = false;
                    radiusScale = 1.0F;
                }
            }
            SLASH_ARCS.addLast(new ActiveSlashArc(
                pkt.x(), pkt.y(), pkt.z(),
                yaw, pitch, rollTilt, reverseSweep,
                Math.max(1.2F, sa.radius() * radiusScale),
                Mth.clamp(sa.arcDegrees() * (slashStep == 3 ? 1.12F : 1.0F), 30.0F, 360.0F),
                parseTextureId(sa.texture(), "textures/vfx/slash/slash_west_steel.png"),
                sa.dualLayerAntiWashout(),
                def.primaryColorRgb(),
                def.secondaryColorRgb(),
                worldTick,
                Math.max(4, sa.durationTicks())
            ));
        }

        // 3. Shield Dome or Expanding Ground Shockwave Ring
        if (def.shield() != null) {
            VfxDefinition.ShieldDef sh = def.shield();
            while (SHOCKWAVES.size() >= MAX_ACTIVE_SHOCKWAVES) {
                SHOCKWAVES.pollFirst();
            }
            boolean isRingOnly = sh.texture().toLowerCase(Locale.ROOT).contains("stagger_ring");
            SHOCKWAVES.addLast(new ActiveShockwave(
                pkt.x(), pkt.y(), pkt.z(),
                isRingOnly ? 4.8F : 1.75F,
                parseTextureId(sh.texture(), "textures/vfx/shield/stagger_ring.png"),
                Math.max(0.5F, sh.fresnelPower()),
                isRingOnly,
                def.primaryColorRgb(),
                def.secondaryColorRgb(),
                worldTick,
                Math.max(6, sh.durationTicks())
            ));
        }

        // 4. Vertical Energy Beam
        if (def.beam() != null) {
            VfxDefinition.BeamDef bm = def.beam();
            while (BEAMS.size() >= MAX_ACTIVE_BEAMS) {
                BEAMS.pollFirst();
            }
            BEAMS.addLast(new ActiveVfxBeam(
                pkt.x(), pkt.y(), pkt.z(),
                Math.max(0.25F, bm.width()),
                10.0F,
                parseTextureId(bm.texture(), "textures/vfx/beam/holy_beam.png"),
                def.primaryColorRgb(),
                def.secondaryColorRgb(),
                worldTick,
                Math.max(6, bm.durationTicks())
            ));
        }

        // 5. Dodge Afterimage Snapshot Trail
        if (def.afterimage() != null && pkt.targetEntityId() >= 0) {
            VfxDefinition.AfterimageDef ai = def.afterimage();
            DodgeAfterimageRenderer.startTrail(
                level,
                pkt.targetEntityId(),
                worldTick,
                ai.sampleIntervalTicks(),
                ai.maxGhosts(),
                ai.startAlpha(),
                ai.tintRgb()
            );
        }

        // 6. Mild Damped Camera Shake (distance attenuated so distant allies don't shake local screen)
        if (def.cameraShake() > 0.01F) {
            applyCameraShakeImpulse(
                pkt.x(), pkt.y(), pkt.z(),
                def.cameraShake() * 3.0F,
                Math.max(4, Math.min(12, def.durationTicks() / 2 + 4)),
                worldTick
            );
        }

        return spawned;
    }

    private static int resolveSlashStep(S2C_CombatFeedbackPacket pkt) {
        if (pkt.feedbackType() == S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER) {
            int encoded = Math.round(pkt.amount());
            if (encoded >= 1 && encoded <= 3) {
                return encoded;
            }
        }
        fallbackSlashCycle = (fallbackSlashCycle % 3) + 1;
        return fallbackSlashCycle;
    }

    private static void applyCameraShakeImpulse(
        double x,
        double y,
        double z,
        float baseAmplitudeDeg,
        int durationTicks,
        long worldTick
    ) {
        if (baseAmplitudeDeg <= 0.001F || durationTicks <= 0) {
            return;
        }
        Entity camEntity = Minecraft.getInstance().getCameraEntity();
        double distSq = camEntity != null ? camEntity.distanceToSqr(x, y, z) : 0.0;
        if (distSq >= 28.0 * 28.0) {
            return;
        }
        float atten = (float) (1.0 - Math.sqrt(distSq) / 28.0);
        float nextAmp = Math.min(MAX_CAMERA_SHAKE_DEG, baseAmplitudeDeg * atten);
        if (nextAmp >= shakeAmplitude * 0.55F) {
            shakeAmplitude = nextAmp;
            shakeStartTick = worldTick;
            shakeDurationTicks = Math.max(3, Math.min(12, durationTicks));
        }
    }

    private static SimpleParticleType resolveElementHitSpark(String elementId) {
        if (elementId == null || elementId.isBlank()) {
            return RpgParticleTypes.HOLY_STARBURST.get();
        }
        return switch (elementId.toLowerCase(Locale.ROOT)) {
            case "fire" -> RpgParticleTypes.BLACK_FLAME_SPARK.get();
            case "ice" -> RpgParticleTypes.FROST_SHARD.get();
            case "lightning" -> RpgParticleTypes.LIGHTNING_ARC.get();
            case "dark" -> RpgParticleTypes.INK_SWORD_DROP.get();
            case "nature" -> RpgParticleTypes.AZURE_LOTUS_PETAL.get();
            case "physical" -> RpgParticleTypes.BLOOD_SPEAR_SPARK.get();
            default -> RpgParticleTypes.HOLY_STARBURST.get();
        };
    }

    private static int spawnEmitter(
        ClientLevel level,
        VfxDefinition.EmitterDef emitter,
        double ox,
        double oy,
        double oz,
        float yawDegrees,
        int budget
    ) {
        SimpleParticleType type = resolveParticleType(emitter.particle());
        int count = Math.min(budget, Math.max(1, emitter.count()));
        RandomSource rng = level.getRandom();
        double speed = emitter.speed();
        double spread = Math.max(0.05, emitter.spread());
        double[] fwd = TelegraphGeometry.forwardXZ(yawDegrees);
        double rightX = -fwd[1];
        double rightZ = fwd[0];

        String shape = emitter.type().toLowerCase(Locale.ROOT);
        for (int i = 0; i < count; i++) {
            double frac = (double) i / count;
            double px = ox;
            double py = oy;
            double pz = oz;
            double vx = 0.0;
            double vy = 0.0;
            double vz = 0.0;

            switch (shape) {
                case "ring" -> {
                    double angle = frac * Math.PI * 2.0;
                    double cx = Math.cos(angle);
                    double cz = Math.sin(angle);
                    px += cx * spread * 0.6;
                    pz += cz * spread * 0.6;
                    vx = cx * speed;
                    vy = 0.03 + rng.nextDouble() * 0.04;
                    vz = cz * speed;
                }
                case "spiral" -> {
                    double angle = frac * Math.PI * 4.0;
                    double r = spread * (0.35 + frac * 0.9);
                    px += Math.cos(angle) * r;
                    py += frac * 1.4;
                    pz += Math.sin(angle) * r;
                    vx = -Math.sin(angle) * speed * 0.6;
                    vy = speed * 0.45;
                    vz = Math.cos(angle) * speed * 0.6;
                }
                case "cone" -> {
                    double coneAngle = (rng.nextDouble() - 0.5) * Math.toRadians(100.0);
                    double cosA = Math.cos(coneAngle);
                    double sinA = Math.sin(coneAngle);
                    double dx = fwd[0] * cosA - fwd[1] * sinA;
                    double dz = fwd[1] * cosA + fwd[0] * sinA;
                    double dist = 0.3 + rng.nextDouble() * spread * 2.0;
                    px += dx * dist;
                    py += (rng.nextDouble() - 0.3) * 0.6;
                    pz += dz * dist;
                    vx = dx * speed;
                    vy = (rng.nextDouble() - 0.25) * speed * 0.4;
                    vz = dz * speed;
                }
                case "line" -> {
                    double along = frac * (spread * 5.0 + 1.5);
                    double lat = (rng.nextDouble() - 0.5) * spread;
                    px += fwd[0] * along + rightX * lat;
                    py += (rng.nextDouble() - 0.5) * 0.4;
                    pz += fwd[1] * along + rightZ * lat;
                    vx = fwd[0] * speed * 0.8;
                    vy = 0.02 + rng.nextDouble() * 0.04;
                    vz = fwd[1] * speed * 0.8;
                }
                case "sphere" -> {
                    double theta = rng.nextDouble() * Math.PI * 2.0;
                    double phi = Math.acos(2.0 * rng.nextDouble() - 1.0);
                    double sx = Math.sin(phi) * Math.cos(theta);
                    double sy = Math.cos(phi);
                    double sz = Math.sin(phi) * Math.sin(theta);
                    px += sx * spread;
                    py += sy * spread;
                    pz += sz * spread;
                    vx = sx * speed * 0.65;
                    vy = sy * speed * 0.65;
                    vz = sz * speed * 0.65;
                }
                case "trail" -> {
                    double along = (frac - 0.5) * spread * 2.4;
                    px += fwd[0] * along + (rng.nextDouble() - 0.5) * 0.45;
                    py += (rng.nextDouble() - 0.3) * 0.8;
                    pz += fwd[1] * along + (rng.nextDouble() - 0.5) * 0.45;
                    vx = -fwd[0] * speed * 0.35 + (rng.nextDouble() - 0.5) * 0.05;
                    vy = 0.03 + rng.nextDouble() * 0.05;
                    vz = -fwd[1] * speed * 0.35 + (rng.nextDouble() - 0.5) * 0.05;
                }
                default -> { // burst
                    double theta = rng.nextDouble() * Math.PI * 2.0;
                    double elev = (rng.nextDouble() - 0.3) * Math.PI * 0.6;
                    double dx = Math.cos(elev) * Math.cos(theta);
                    double dy = Math.sin(elev);
                    double dz = Math.cos(elev) * Math.sin(theta);
                    px += (rng.nextDouble() - 0.5) * spread * 0.5;
                    py += (rng.nextDouble() - 0.5) * spread * 0.5;
                    pz += (rng.nextDouble() - 0.5) * spread * 0.5;
                    double vScale = speed * (0.5 + rng.nextDouble() * 0.7);
                    vx = dx * vScale;
                    vy = dy * vScale;
                    vz = dz * vScale;
                }
            }

            level.addParticle(type, px, py, pz, vx, vy, vz);
        }
        return count;
    }

    private static void spawnSimpleBurst(
        ClientLevel level,
        SimpleParticleType type,
        double ox,
        double oy,
        double oz,
        int count,
        double speed,
        double spread
    ) {
        RandomSource rng = level.getRandom();
        for (int i = 0; i < count; i++) {
            double vx = (rng.nextDouble() - 0.5) * speed * 2.0;
            double vy = rng.nextDouble() * speed;
            double vz = (rng.nextDouble() - 0.5) * speed * 2.0;
            level.addParticle(
                type,
                ox + (rng.nextDouble() - 0.5) * spread,
                oy + (rng.nextDouble() - 0.5) * spread,
                oz + (rng.nextDouble() - 0.5) * spread,
                vx, vy, vz
            );
        }
    }

    private static void pruneActiveVfx(long worldTick) {
        pruneQueue(SLASH_ARCS, s -> worldTick >= s.startWorldTick() + s.durationTicks());
        pruneQueue(SHOCKWAVES, s -> worldTick >= s.startWorldTick() + s.durationTicks());
        pruneQueue(BEAMS, b -> worldTick >= b.startWorldTick() + b.durationTicks());
    }

    private static <T> void pruneQueue(Deque<T> deque, java.util.function.Predicate<T> expired) {
        Iterator<T> iter = deque.iterator();
        while (iter.hasNext()) {
            if (expired.test(iter.next())) {
                iter.remove();
            }
        }
    }

    public static SimpleParticleType resolveParticleType(String particleId) {
        if (particleId == null || particleId.isBlank()) {
            return RpgParticleTypes.RPG_VFX.get();
        }
        String path = particleId.contains(":")
            ? particleId.substring(particleId.indexOf(':') + 1).toLowerCase(Locale.ROOT)
            : particleId.toLowerCase(Locale.ROOT);
        return switch (path) {
            case "black_flame_spark" -> RpgParticleTypes.BLACK_FLAME_SPARK.get();
            case "holy_starburst" -> RpgParticleTypes.HOLY_STARBURST.get();
            case "frost_shard" -> RpgParticleTypes.FROST_SHARD.get();
            case "lightning_arc" -> RpgParticleTypes.LIGHTNING_ARC.get();
            case "ink_sword_drop" -> RpgParticleTypes.INK_SWORD_DROP.get();
            case "azure_lotus_petal" -> RpgParticleTypes.AZURE_LOTUS_PETAL.get();
            case "pillfire_mist" -> RpgParticleTypes.PILLFIRE_MIST.get();
            case "blood_spear_spark" -> RpgParticleTypes.BLOOD_SPEAR_SPARK.get();
            case "perfect_dodge_flash" -> RpgParticleTypes.PERFECT_DODGE_FLASH.get();
            case "talisman_seal" -> RpgParticleTypes.TALISMAN_SEAL.get();
            default -> RpgParticleTypes.RPG_VFX.get();
        };
    }

    private static Identifier parseTextureId(String raw, String fallbackPath) {
        if (raw == null || raw.isBlank()) {
            return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, fallbackPath);
        }
        int colon = raw.indexOf(':');
        if (colon > 0 && colon < raw.length() - 1) {
            return Identifier.fromNamespaceAndPath(raw.substring(0, colon), raw.substring(colon + 1));
        }
        return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, raw);
    }
}
