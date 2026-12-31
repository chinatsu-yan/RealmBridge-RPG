package com.realmbridge.rpg.client.render.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Coordinates world-space native rendering for:
 * <ul>
 *   <li>Dual-layer anti-washout slash arc ribbons</li>
 *   <li>Expanding ground shockwave rings &amp; zero-shader CPU Fresnel shield domes</li>
 *   <li>Skill energy beams</li>
 *   <li>Personal Loot Beams ({@link LootBeamRenderer})</li>
 *   <li>Dodge Afterimage pose ghosts ({@link DodgeAfterimageRenderer})</li>
 *   <li>3D Floating Combat Text ({@link FloatingCombatTextRenderer}) rendered after translucent particles</li>
 * </ul>
 */
public final class VfxWorldRenderer {
    private static final int ARC_SEGMENTS = 18;
    private static final int RING_SEGMENTS = 28;
    private static final int SPHERE_RINGS = 8;
    private static final int SPHERE_SECTORS = 14;

    private VfxWorldRenderer() {}

    public static void onRenderAfterTranslucentBlocks(RenderLevelStageEvent.AfterTranslucentBlocks event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float partialTick = mc.isPaused() ? 0.0F : mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double smoothTick = level.getGameTime() + partialTick;
        CameraRenderState cameraState = event.getLevelRenderState().cameraRenderState;
        Vec3 camPos = cameraState.pos;
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        // 1. Personal Loot Beams (Rare / Epic / Legendary)
        LootBeamRenderer.render(level, poseStack, bufferSource, camPos, smoothTick, partialTick);

        // 2. Dodge Afterimages
        DodgeAfterimageRenderer.render(poseStack, bufferSource, camPos, smoothTick);

        // 3. Dual-layer Anti-Washout Slash Arcs
        renderSlashArcs(poseStack, bufferSource, camPos, smoothTick);

        // 4. Shockwave Rings & CPU-Fresnel Shield Domes
        renderShockwavesAndShields(poseStack, bufferSource, camPos, smoothTick);

        // 5. Skill Energy Beams
        renderEnergyBeams(poseStack, bufferSource, camPos, smoothTick);
    }

    public static void onRenderAfterTranslucentParticles(RenderLevelStageEvent.AfterTranslucentParticles event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float partialTick = mc.isPaused() ? 0.0F : mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double smoothTick = level.getGameTime() + partialTick;
        CameraRenderState cameraState = event.getLevelRenderState().cameraRenderState;
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        FloatingCombatTextRenderer.render(poseStack, bufferSource, cameraState, smoothTick);
        bufferSource.endBatch();
    }

    private static void renderSlashArcs(
        PoseStack poseStack,
        MultiBufferSource.BufferSource bufferSource,
        Vec3 camPos,
        double smoothTick
    ) {
        if (VfxEngine.getActiveSlashArcs().isEmpty()) {
            return;
        }

        for (VfxEngine.ActiveSlashArc arc : VfxEngine.getActiveSlashArcs()) {
            double age = smoothTick - arc.startWorldTick();
            if (age < 0.0 || age >= arc.durationTicks()) {
                continue;
            }
            float t = (float) (age / arc.durationTicks());
            float easeOut = 1.0F - (1.0F - t) * (1.0F - t);
            float alpha = Mth.clamp((1.0F - t) * 1.15F, 0.0F, 1.0F);
            if (alpha < 0.03F) {
                continue;
            }

            float outerR = arc.radius() * (0.72F + 0.34F * easeOut);
            float innerR = outerR * 0.42F;
            float halfArcRad = (float) Math.toRadians(arc.arcDegrees() * 0.5F);
            float sweepOffsetRad = arc.reverseSweep()
                ? (0.5F - easeOut) * 0.48F
                : (easeOut - 0.5F) * 0.48F;
            float clampedPitch = Mth.clamp(arc.pitchDegrees() * 0.50F, -28.0F, 28.0F);

            poseStack.pushPose();
            poseStack.translate(arc.x() - camPos.x, arc.y() - camPos.y, arc.z() - camPos.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(-arc.yawDegrees()));
            poseStack.mulPose(Axis.XP.rotationDegrees(clampedPitch));
            poseStack.mulPose(Axis.ZP.rotationDegrees(arc.rollTiltDegrees()));

            PoseStack.Pose pose = poseStack.last();
            VertexConsumer vc = bufferSource.getBuffer(RenderTypes.entityTranslucentEmissive(arc.texture()));

            // Layer 1 (Anti-washout dark backing silhouette for daytime readability, docs/08 §5.2)
            if (arc.dualLayerAntiWashout()) {
                int darkRgb = darkenRgb(arc.primaryRgb(), 0.24F);
                int backingArgb = (Math.round(alpha * 0.65F * 255.0F) << 24) | darkRgb;
                emitArcRibbon(vc, pose, innerR * 0.92F, outerR * 1.07F, -0.025F, halfArcRad, sweepOffsetRad, arc.reverseSweep(), backingArgb);
            }

            // Layer 2 (Luminous blade core)
            int coreArgb = (Math.round(alpha * 0.95F * 255.0F) << 24) | (arc.secondaryRgb() & 0x00FFFFFF);
            emitArcRibbon(vc, pose, innerR, outerR, 0.0F, halfArcRad, sweepOffsetRad, arc.reverseSweep(), coreArgb);

            poseStack.popPose();
        }
    }

    private static void emitArcRibbon(
        VertexConsumer vc,
        PoseStack.Pose pose,
        float innerR,
        float outerR,
        float yOffset,
        float halfArcRad,
        float angleOffsetRad,
        boolean reverseSweep,
        int argb
    ) {
        // Local forward is +Z after rotating by -yawDegrees around Y.
        // Emit BOTH upper (+Y normal) and lower (-Y normal, reversed winding) quads so diagonal
        // slash arcs stay crisp and visible from above & below even under strict shader-pack culling.
        float underY = yOffset - 0.002F;
        for (int i = 0; i < ARC_SEGMENTS; i++) {
            float f0 = (float) i / ARC_SEGMENTS;
            float f1 = (float) (i + 1) / ARC_SEGMENTS;
            float a0 = -halfArcRad + (2.0F * halfArcRad * f0) + angleOffsetRad;
            float a1 = -halfArcRad + (2.0F * halfArcRad * f1) + angleOffsetRad;
            float u0 = reverseSweep ? (1.0F - f0) : f0;
            float u1 = reverseSweep ? (1.0F - f1) : f1;

            float sin0 = Mth.sin(a0);
            float cos0 = Mth.cos(a0);
            float sin1 = Mth.sin(a1);
            float cos1 = Mth.cos(a1);

            float ix0 = sin0 * innerR;
            float iz0 = cos0 * innerR;
            float ox0 = sin0 * outerR;
            float oz0 = cos0 * outerR;
            float ox1 = sin1 * outerR;
            float oz1 = cos1 * outerR;
            float ix1 = sin1 * innerR;
            float iz1 = cos1 * innerR;

            // Top face (+Y normal)
            emitEntityQuadVertex(vc, pose, ix0, yOffset, iz0, argb, u0, 1.0F, 0.0F, 1.0F, 0.0F);
            emitEntityQuadVertex(vc, pose, ox0, yOffset, oz0, argb, u0, 0.0F, 0.0F, 1.0F, 0.0F);
            emitEntityQuadVertex(vc, pose, ox1, yOffset, oz1, argb, u1, 0.0F, 0.0F, 1.0F, 0.0F);
            emitEntityQuadVertex(vc, pose, ix1, yOffset, iz1, argb, u1, 1.0F, 0.0F, 1.0F, 0.0F);

            // Bottom face (-Y normal, reversed winding)
            emitEntityQuadVertex(vc, pose, ix1, underY, iz1, argb, u1, 1.0F, 0.0F, -1.0F, 0.0F);
            emitEntityQuadVertex(vc, pose, ox1, underY, oz1, argb, u1, 0.0F, 0.0F, -1.0F, 0.0F);
            emitEntityQuadVertex(vc, pose, ox0, underY, oz0, argb, u0, 0.0F, 0.0F, -1.0F, 0.0F);
            emitEntityQuadVertex(vc, pose, ix0, underY, iz0, argb, u0, 1.0F, 0.0F, -1.0F, 0.0F);
        }
    }

    private static void renderShockwavesAndShields(
        PoseStack poseStack,
        MultiBufferSource.BufferSource bufferSource,
        Vec3 camPos,
        double smoothTick
    ) {
        if (VfxEngine.getActiveShockwaves().isEmpty()) {
            return;
        }

        for (VfxEngine.ActiveShockwave sw : VfxEngine.getActiveShockwaves()) {
            double age = smoothTick - sw.startWorldTick();
            if (age < 0.0 || age >= sw.durationTicks()) {
                continue;
            }
            float t = (float) (age / sw.durationTicks());
            float alpha = Mth.clamp(1.0F - t * t, 0.0F, 1.0F);
            if (alpha < 0.03F) {
                continue;
            }

            RenderType rt = RenderTypes.entityTranslucentEmissive(sw.texture());
            VertexConsumer vc = bufferSource.getBuffer(rt);

            poseStack.pushPose();
            poseStack.translate(sw.x() - camPos.x, sw.y() - camPos.y, sw.z() - camPos.z);
            PoseStack.Pose pose = poseStack.last();

            if (sw.isRingOnly()) {
                // Expanding horizontal ground shockwave ring (e.g. Stagger Break)
                float easeOut = 1.0F - (1.0F - t) * (1.0F - t);
                float outerR = Math.max(0.5F, sw.maxRadius() * (0.20F + 0.80F * easeOut));
                float innerR = Math.max(0.1F, outerR * (0.52F + 0.30F * easeOut));
                int argb = (Math.round(alpha * 0.90F * 255.0F) << 24) | (sw.primaryRgb() & 0x00FFFFFF);

                double step = (Math.PI * 2.0) / RING_SEGMENTS;
                for (int i = 0; i < RING_SEGMENTS; i++) {
                    double a0 = i * step;
                    double a1 = (i + 1) * step;
                    float u0 = (float) i / RING_SEGMENTS;
                    float u1 = (float) (i + 1) / RING_SEGMENTS;

                    float c0 = (float) Math.cos(a0);
                    float s0 = (float) Math.sin(a0);
                    float c1 = (float) Math.cos(a1);
                    float s1 = (float) Math.sin(a1);

                    emitEntityQuadVertex(vc, pose, c0 * innerR, 0.06F, s0 * innerR, argb, u0, 1.0F, 0.0F, 1.0F, 0.0F);
                    emitEntityQuadVertex(vc, pose, c0 * outerR, 0.06F, s0 * outerR, argb, u0, 0.0F, 0.0F, 1.0F, 0.0F);
                    emitEntityQuadVertex(vc, pose, c1 * outerR, 0.06F, s1 * outerR, argb, u1, 0.0F, 0.0F, 1.0F, 0.0F);
                    emitEntityQuadVertex(vc, pose, c1 * innerR, 0.06F, s1 * innerR, argb, u1, 1.0F, 0.0F, 1.0F, 0.0F);
                }
            } else {
                // Zero-Shader CPU-Fresnel UV Sphere Shield (docs/08 §5.2)
                float radius = sw.maxRadius() * (0.92F + 0.08F * Mth.sin((float) (smoothTick * 0.25)));
                Vec3 viewDir = new Vec3(camPos.x - sw.x(), camPos.y - sw.y(), camPos.z - sw.z()).normalize();
                emitFresnelSphere(vc, pose, radius, sw.primaryRgb(), alpha * 0.85F, sw.fresnelPower(), viewDir);
            }

            poseStack.popPose();
        }
    }

    private static void emitFresnelSphere(
        VertexConsumer vc,
        PoseStack.Pose pose,
        float radius,
        int rgb,
        float baseAlpha,
        float fresnelPower,
        Vec3 viewDir
    ) {
        for (int r = 0; r < SPHERE_RINGS; r++) {
            float v0 = (float) r / SPHERE_RINGS;
            float v1 = (float) (r + 1) / SPHERE_RINGS;
            float phi0 = (float) (v0 * Math.PI);
            float phi1 = (float) (v1 * Math.PI);

            for (int s = 0; s < SPHERE_SECTORS; s++) {
                float u0 = (float) s / SPHERE_SECTORS;
                float u1 = (float) (s + 1) / SPHERE_SECTORS;
                float th0 = (float) (u0 * Math.PI * 2.0);
                float th1 = (float) (u1 * Math.PI * 2.0);

                emitSphereVert(vc, pose, radius, phi0, th0, u0, v0, rgb, baseAlpha, fresnelPower, viewDir);
                emitSphereVert(vc, pose, radius, phi1, th0, u0, v1, rgb, baseAlpha, fresnelPower, viewDir);
                emitSphereVert(vc, pose, radius, phi1, th1, u1, v1, rgb, baseAlpha, fresnelPower, viewDir);
                emitSphereVert(vc, pose, radius, phi0, th1, u1, v0, rgb, baseAlpha, fresnelPower, viewDir);
            }
        }
    }

    private static void emitSphereVert(
        VertexConsumer vc,
        PoseStack.Pose pose,
        float radius,
        float phi,
        float theta,
        float u,
        float v,
        int rgb,
        float baseAlpha,
        float fresnelPower,
        Vec3 viewDir
    ) {
        float nx = Mth.sin(phi) * Mth.cos(theta);
        float ny = Mth.cos(phi);
        float nz = Mth.sin(phi) * Mth.sin(theta);

        // CPU Fresnel rim glow: pow(1 - |dot(N, V)|, fresnelPower)
        double dot = Math.abs(nx * viewDir.x + ny * viewDir.y + nz * viewDir.z);
        float rim = (float) Math.pow(Mth.clamp(1.0 - dot, 0.0, 1.0), fresnelPower);
        float vertexAlpha = Mth.clamp(baseAlpha * (0.14F + 0.86F * rim), 0.0F, 1.0F);
        int argb = (Math.round(vertexAlpha * 255.0F) << 24) | (rgb & 0x00FFFFFF);

        emitEntityQuadVertex(vc, pose, nx * radius, ny * radius, nz * radius, argb, u, v, nx, ny, nz);
    }

    private static void renderEnergyBeams(
        PoseStack poseStack,
        MultiBufferSource.BufferSource bufferSource,
        Vec3 camPos,
        double smoothTick
    ) {
        if (VfxEngine.getActiveBeams().isEmpty()) {
            return;
        }

        for (VfxEngine.ActiveVfxBeam beam : VfxEngine.getActiveBeams()) {
            double age = smoothTick - beam.startWorldTick();
            if (age < 0.0 || age >= beam.durationTicks()) {
                continue;
            }
            float t = (float) (age / beam.durationTicks());
            float alpha = Mth.clamp((1.0F - t) * 1.2F, 0.0F, 1.0F);
            float halfW = beam.width() * 0.5F * (1.0F - t * 0.35F);
            float spinDeg = (float) ((smoothTick * 6.0) % 360.0);
            float vScroll = (float) (-(smoothTick * 0.08) % 1.0);

            int bottomArgb = (Math.round(alpha * 0.88F * 255.0F) << 24) | (beam.primaryRgb() & 0x00FFFFFF);
            int topArgb = (Math.round(alpha * 0.12F * 255.0F) << 24) | (beam.secondaryRgb() & 0x00FFFFFF);

            poseStack.pushPose();
            poseStack.translate(beam.x() - camPos.x, beam.y() - camPos.y, beam.z() - camPos.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(spinDeg));
            PoseStack.Pose pose = poseStack.last();

            VertexConsumer vc = bufferSource.getBuffer(RenderTypes.beaconBeam(beam.texture(), true));
            emitBeamQuad(vc, pose, -halfW, -halfW, halfW, -halfW, beam.height(), bottomArgb, topArgb, vScroll);
            emitBeamQuad(vc, pose, halfW, -halfW, halfW, halfW, beam.height(), bottomArgb, topArgb, vScroll);
            emitBeamQuad(vc, pose, halfW, halfW, -halfW, halfW, beam.height(), bottomArgb, topArgb, vScroll);
            emitBeamQuad(vc, pose, -halfW, halfW, -halfW, -halfW, beam.height(), bottomArgb, topArgb, vScroll);
            poseStack.popPose();
        }
    }

    private static void emitBeamQuad(
        VertexConsumer vc,
        PoseStack.Pose pose,
        float x0, float z0,
        float x1, float z1,
        float height,
        int bottomArgb,
        int topArgb,
        float vScroll
    ) {
        float v1 = vScroll + height * 0.4F;
        emitEntityQuadVertex(vc, pose, x0, 0.0F, z0, bottomArgb, 0.0F, vScroll, 0.0F, 1.0F, 0.0F);
        emitEntityQuadVertex(vc, pose, x1, 0.0F, z1, bottomArgb, 1.0F, vScroll, 0.0F, 1.0F, 0.0F);
        emitEntityQuadVertex(vc, pose, x1, height, z1, topArgb, 1.0F, v1, 0.0F, 1.0F, 0.0F);
        emitEntityQuadVertex(vc, pose, x0, height, z0, topArgb, 0.0F, v1, 0.0F, 1.0F, 0.0F);
    }

    private static void emitEntityQuadVertex(
        VertexConsumer vc,
        PoseStack.Pose pose,
        float x,
        float y,
        float z,
        int argb,
        float u,
        float v,
        float nx,
        float ny,
        float nz
    ) {
        vc.addVertex(pose, x, y, z)
            .setColor(argb)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightCoordsUtil.FULL_BRIGHT)
            .setNormal(pose, nx, ny, nz);
    }

    private static int darkenRgb(int rgb, float factor) {
        int r = Mth.clamp(Math.round(((rgb >> 16) & 0xFF) * factor), 0, 255);
        int g = Mth.clamp(Math.round(((rgb >> 8) & 0xFF) * factor), 0, 255);
        int b = Mth.clamp(Math.round((rgb & 0xFF) * factor), 0, 255);
        return (r << 16) | (g << 8) | b;
    }
}
