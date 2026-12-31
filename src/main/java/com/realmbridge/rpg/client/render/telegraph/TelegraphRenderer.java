package com.realmbridge.rpg.client.render.telegraph;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.client.state.ClientRpgState;
import com.realmbridge.rpg.common.math.TelegraphGeometry;
import com.realmbridge.rpg.common.network.S2C_TelegraphSpawnPacket;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Native MC 26.1.2 5-Shape Ground Telegraph Renderer hooked at {@link RenderLevelStageEvent.AfterTranslucentBlocks}.
 * Renders {@code circle}, {@code cone}, {@code line}, {@code ring}, and {@code targeted_circle}
 * telegraphs with Western (gothic runes) / Eastern (bagua & lotus) / Fusion textures, danger tinting,
 * ground-hugging {@code +0.04} anti-Z-fighting offset, fixed outer boundary, and smooth world-tick expanding fill.
 * 100% shader-safe via {@link RenderTypes#entityTranslucentEmissive(Identifier)} ({@code depthWrite=false}).
 */
public final class TelegraphRenderer {
    // Western Textures
    private static final Identifier TEX_WEST_CIRCLE = tex("telegraph_west_circle.png");
    private static final Identifier TEX_WEST_CIRCLE_FILL = tex("telegraph_west_circle_fill.png");
    private static final Identifier TEX_WEST_CONE = tex("telegraph_west_cone.png");
    private static final Identifier TEX_WEST_LINE = tex("telegraph_west_line.png");
    private static final Identifier TEX_WEST_RING = tex("telegraph_west_ring.png");
    private static final Identifier TEX_WEST_TRACK = tex("telegraph_west_track.png");

    // Eastern Textures
    private static final Identifier TEX_EAST_CIRCLE = tex("telegraph_east_circle.png");
    private static final Identifier TEX_EAST_CIRCLE_FILL = tex("telegraph_east_circle_fill.png");
    private static final Identifier TEX_EAST_CONE = tex("telegraph_east_cone.png");
    private static final Identifier TEX_EAST_LINE = tex("telegraph_east_line.png");
    private static final Identifier TEX_EAST_RING = tex("telegraph_east_ring.png");
    private static final Identifier TEX_EAST_TRACK = tex("telegraph_east_track.png");

    // Fusion Texture
    private static final Identifier TEX_FUSION_RIFT = tex("telegraph_fusion_rift.png");

    private static final int CIRCLE_SEGMENTS = 36;
    private static final double MAX_SLOPE_SNAP_DELTA = 1.5;

    /** Caches live/frozen world origin for {@code targeted_circle} telegraphs keyed by telegraphId. */
    private static final Map<Integer, Vec3> TRACKED_ORIGINS = new HashMap<>();

    private TelegraphRenderer() {}

    public static void clear() {
        TRACKED_ORIGINS.clear();
    }

    public static void onRenderLevelStage(RenderLevelStageEvent.AfterTranslucentBlocks event) {
        Collection<S2C_TelegraphSpawnPacket> telegraphs = ClientRpgState.getActiveTelegraphs();
        if (telegraphs.isEmpty()) {
            TRACKED_ORIGINS.clear();
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        float partialTick = mc.isPaused() ? 0.0F : mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double smoothTick = level.getGameTime() + partialTick;
        Vec3 camPos = event.getLevelRenderState().cameraRenderState.pos;
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        Set<Integer> liveIds = new HashSet<>();

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);

        for (S2C_TelegraphSpawnPacket tg : telegraphs) {
            if (TelegraphMath.isExpired(tg.startWorldTick(), tg.durationTicks(), smoothTick)) {
                continue;
            }
            liveIds.add(tg.telegraphId());
            renderTelegraph(level, poseStack, bufferSource, tg, smoothTick, partialTick);
        }

        poseStack.popPose();
        TRACKED_ORIGINS.keySet().retainAll(liveIds);
    }

    private static void renderTelegraph(
        ClientLevel level,
        PoseStack poseStack,
        MultiBufferSource.BufferSource bufferSource,
        S2C_TelegraphSpawnPacket tg,
        double smoothTick,
        float partialTick
    ) {
        TelegraphMath.Shape shape = TelegraphMath.normalizeShape(tg.shape());
        TelegraphMath.Style style = TelegraphMath.normalizeStyle(tg.style());
        TelegraphMath.DangerLevel danger = TelegraphMath.normalizeDanger(tg.dangerLevel());

        double progress = TelegraphMath.computeProgress(tg.startWorldTick(), tg.durationTicks(), smoothTick);
        boolean locked = shape == TelegraphMath.Shape.TARGETED_CIRCLE
            && TelegraphMath.isTrackingLocked(tg.startWorldTick(), tg.durationTicks(), tg.lockTicksBeforeEnd(), smoothTick);

        Vec3 origin = resolveOrigin(level, tg, shape, locked, partialTick);
        float outlineAlpha = TelegraphMath.computePulseAlpha(progress, locked, smoothTick, 0.78F);
        float fillAlpha = TelegraphMath.computePulseAlpha(progress, locked, smoothTick, 0.44F);

        int outlineColor = TelegraphMath.resolveDangerColorArgb(style, danger, outlineAlpha);
        int fillColor = TelegraphMath.resolveDangerColorArgb(style, danger, fillAlpha);
        if (locked) {
            // Bright white-gold lock flash highlighting Perfect Dodge window
            float flashMix = (float) Math.abs(Math.sin(smoothTick * 1.15));
            if (flashMix > 0.65F) {
                outlineColor = (Math.round(outlineAlpha * 255.0F) << 24) | 0xFFF3B0;
            }
        }

        Identifier outlineTex = resolveOutlineTexture(style, shape);
        Identifier fillTex = resolveFillTexture(style, shape);
        PoseStack.Pose pose = poseStack.last();

        switch (shape) {
            case CIRCLE -> {
                float radius = Math.max(0.5F, tg.radius());
                renderTexturedDisc(level, pose, bufferSource, outlineTex, origin, radius, 0.0F, TelegraphMath.BASE_Y_OFFSET, outlineColor);
                float fillRadius = (float) (radius * progress);
                if (fillRadius > 0.05F) {
                    renderTexturedDisc(level, pose, bufferSource, fillTex, origin, fillRadius, 0.0F, TelegraphMath.BASE_Y_OFFSET + TelegraphMath.FILL_Y_DELTA, fillColor);
                }
            }
            case TARGETED_CIRCLE -> {
                float radius = Math.max(0.5F, tg.radius());
                float spinRad = locked ? 0.0F : (float) (smoothTick * 0.06);
                renderTexturedDisc(level, pose, bufferSource, outlineTex, origin, radius, spinRad, TelegraphMath.BASE_Y_OFFSET, outlineColor);
                float fillRadius = (float) (radius * progress);
                if (fillRadius > 0.05F) {
                    renderTexturedDisc(level, pose, bufferSource, fillTex, origin, fillRadius, 0.0F, TelegraphMath.BASE_Y_OFFSET + TelegraphMath.FILL_Y_DELTA, fillColor);
                }
            }
            case CONE -> {
                float radius = Math.max(0.8F, tg.radius());
                float angleDeg = tg.angleDeg() > 1.0F ? tg.angleDeg() : 90.0F;
                renderConeSector(level, pose, bufferSource, outlineTex, origin, tg.yaw(), radius, angleDeg, TelegraphMath.BASE_Y_OFFSET, outlineColor);
                float fillRadius = (float) (radius * progress);
                if (fillRadius > 0.05F) {
                    renderConeSector(level, pose, bufferSource, fillTex, origin, tg.yaw(), fillRadius, angleDeg, TelegraphMath.BASE_Y_OFFSET + TelegraphMath.FILL_Y_DELTA, fillColor);
                }
            }
            case LINE -> {
                float length = Math.max(1.0F, tg.length() > 0.0F ? tg.length() : tg.radius());
                float width = Math.max(0.8F, tg.width() > 0.0F ? tg.width() : 2.5F);
                renderLineRect(level, pose, bufferSource, outlineTex, origin, tg.yaw(), length, width, TelegraphMath.BASE_Y_OFFSET, outlineColor);
                float fillLen = (float) (length * progress);
                if (fillLen > 0.05F) {
                    renderLineRect(level, pose, bufferSource, fillTex, origin, tg.yaw(), fillLen, width, TelegraphMath.BASE_Y_OFFSET + TelegraphMath.FILL_Y_DELTA, fillColor);
                }
            }
            case RING -> {
                float outer = Math.max(1.5F, tg.radius());
                float inner = Mth.clamp(tg.innerRadius(), 0.25F, outer - 0.35F);
                renderAnnulusRing(level, pose, bufferSource, outlineTex, origin, inner, outer, TelegraphMath.BASE_Y_OFFSET, outlineColor);
                float fillOuter = inner + (float) ((outer - inner) * progress);
                if (fillOuter > inner + 0.05F) {
                    renderAnnulusRing(level, pose, bufferSource, fillTex, origin, inner, fillOuter, TelegraphMath.BASE_Y_OFFSET + TelegraphMath.FILL_Y_DELTA, fillColor);
                }
            }
        }
    }

    private static Vec3 resolveOrigin(
        ClientLevel level,
        S2C_TelegraphSpawnPacket tg,
        TelegraphMath.Shape shape,
        boolean locked,
        float partialTick
    ) {
        if (shape != TelegraphMath.Shape.TARGETED_CIRCLE) {
            return new Vec3(tg.originX(), tg.originY(), tg.originZ());
        }
        if (locked) {
            return TRACKED_ORIGINS.getOrDefault(tg.telegraphId(), new Vec3(tg.originX(), tg.originY(), tg.originZ()));
        }
        if (tg.trackingTargetEntityId() >= 0) {
            Entity target = level.getEntity(tg.trackingTargetEntityId());
            if (target != null) {
                double tx = Mth.lerp(partialTick, target.xo, target.getX());
                double ty = Mth.lerp(partialTick, target.yo, target.getY());
                double tz = Mth.lerp(partialTick, target.zo, target.getZ());
                Vec3 livePos = new Vec3(tx, ty, tz);
                TRACKED_ORIGINS.put(tg.telegraphId(), livePos);
                return livePos;
            }
        }
        Vec3 fallback = new Vec3(tg.originX(), tg.originY(), tg.originZ());
        TRACKED_ORIGINS.putIfAbsent(tg.telegraphId(), fallback);
        return TRACKED_ORIGINS.get(tg.telegraphId());
    }

    private static void renderTexturedDisc(
        ClientLevel level,
        PoseStack.Pose pose,
        MultiBufferSource bufferSource,
        Identifier texture,
        Vec3 origin,
        float radius,
        float spinRad,
        float yOffset,
        int argb
    ) {
        RenderType rt = RenderTypes.entityTranslucentEmissive(texture);
        VertexConsumer vc = bufferSource.getBuffer(rt);

        float centerY = (float) sampleGroundY(level, origin.x, origin.y, origin.z) + yOffset;
        double step = (Math.PI * 2.0) / CIRCLE_SEGMENTS;

        for (int i = 0; i < CIRCLE_SEGMENTS; i++) {
            double a0 = i * step;
            double a1 = (i + 1) * step;

            double x0 = origin.x + Math.cos(a0) * radius;
            double z0 = origin.z + Math.sin(a0) * radius;
            double x1 = origin.x + Math.cos(a1) * radius;
            double z1 = origin.z + Math.sin(a1) * radius;

            float y0 = (float) sampleGroundY(level, x0, origin.y, z0) + yOffset;
            float y1 = (float) sampleGroundY(level, x1, origin.y, z1) + yOffset;

            float u0 = 0.5F + 0.5F * (float) Math.cos(a0 + spinRad);
            float v0 = 0.5F + 0.5F * (float) Math.sin(a0 + spinRad);
            float u1 = 0.5F + 0.5F * (float) Math.cos(a1 + spinRad);
            float v1 = 0.5F + 0.5F * (float) Math.sin(a1 + spinRad);

            // Emit degenerate quad fan wedge (valid for VertexFormat.Mode.QUADS)
            emitVertex(vc, pose, (float) origin.x, centerY, (float) origin.z, argb, 0.5F, 0.5F);
            emitVertex(vc, pose, (float) x0, y0, (float) z0, argb, u0, v0);
            emitVertex(vc, pose, (float) x1, y1, (float) z1, argb, u1, v1);
            emitVertex(vc, pose, (float) origin.x, centerY, (float) origin.z, argb, 0.5F, 0.5F);
        }
    }

    private static void renderConeSector(
        ClientLevel level,
        PoseStack.Pose pose,
        MultiBufferSource bufferSource,
        Identifier texture,
        Vec3 origin,
        float yawDegrees,
        float radius,
        float angleDeg,
        float yOffset,
        int argb
    ) {
        RenderType rt = RenderTypes.entityTranslucentEmissive(texture);
        VertexConsumer vc = bufferSource.getBuffer(rt);

        double[] fwd = TelegraphGeometry.forwardXZ(yawDegrees);
        double centerAngle = Math.atan2(fwd[1], fwd[0]);
        double halfRad = Math.toRadians(Mth.clamp(angleDeg, 5.0F, 360.0F) * 0.5);
        int segments = Math.max(6, Math.round(angleDeg / 6.0F));

        float centerY = (float) sampleGroundY(level, origin.x, origin.y, origin.z) + yOffset;

        for (int i = 0; i < segments; i++) {
            float f0 = (float) i / segments;
            float f1 = (float) (i + 1) / segments;
            double a0 = centerAngle - halfRad + (2.0 * halfRad * f0);
            double a1 = centerAngle - halfRad + (2.0 * halfRad * f1);

            double x0 = origin.x + Math.cos(a0) * radius;
            double z0 = origin.z + Math.sin(a0) * radius;
            double x1 = origin.x + Math.cos(a1) * radius;
            double z1 = origin.z + Math.sin(a1) * radius;

            float y0 = (float) sampleGroundY(level, x0, origin.y, z0) + yOffset;
            float y1 = (float) sampleGroundY(level, x1, origin.y, z1) + yOffset;

            emitVertex(vc, pose, (float) origin.x, centerY, (float) origin.z, argb, 0.5F, 1.0F);
            emitVertex(vc, pose, (float) x0, y0, (float) z0, argb, f0, 0.0F);
            emitVertex(vc, pose, (float) x1, y1, (float) z1, argb, f1, 0.0F);
            emitVertex(vc, pose, (float) origin.x, centerY, (float) origin.z, argb, 0.5F, 1.0F);
        }
    }

    private static void renderLineRect(
        ClientLevel level,
        PoseStack.Pose pose,
        MultiBufferSource bufferSource,
        Identifier texture,
        Vec3 origin,
        float yawDegrees,
        float length,
        float width,
        float yOffset,
        int argb
    ) {
        RenderType rt = RenderTypes.entityTranslucentEmissive(texture);
        VertexConsumer vc = bufferSource.getBuffer(rt);

        double[] fwd = TelegraphGeometry.forwardXZ(yawDegrees);
        double rightX = -fwd[1];
        double rightZ = fwd[0];
        double halfW = width * 0.5;
        int steps = Math.max(2, Math.min(24, (int) Math.ceil(length)));

        for (int i = 0; i < steps; i++) {
            float t0 = (float) i / steps;
            float t1 = (float) (i + 1) / steps;
            double d0 = t0 * length;
            double d1 = t1 * length;

            double cx0 = origin.x + fwd[0] * d0;
            double cz0 = origin.z + fwd[1] * d0;
            double cx1 = origin.x + fwd[0] * d1;
            double cz1 = origin.z + fwd[1] * d1;

            double lx0 = cx0 - rightX * halfW;
            double lz0 = cz0 - rightZ * halfW;
            double rx0 = cx0 + rightX * halfW;
            double rz0 = cz0 + rightZ * halfW;

            double lx1 = cx1 - rightX * halfW;
            double lz1 = cz1 - rightZ * halfW;
            double rx1 = cx1 + rightX * halfW;
            double rz1 = cz1 + rightZ * halfW;

            float ly0 = (float) sampleGroundY(level, lx0, origin.y, lz0) + yOffset;
            float ry0 = (float) sampleGroundY(level, rx0, origin.y, rz0) + yOffset;
            float ly1 = (float) sampleGroundY(level, lx1, origin.y, lz1) + yOffset;
            float ry1 = (float) sampleGroundY(level, rx1, origin.y, rz1) + yOffset;

            emitVertex(vc, pose, (float) lx0, ly0, (float) lz0, argb, 0.0F, 1.0F - t0);
            emitVertex(vc, pose, (float) rx0, ry0, (float) rz0, argb, 1.0F, 1.0F - t0);
            emitVertex(vc, pose, (float) rx1, ry1, (float) rz1, argb, 1.0F, 1.0F - t1);
            emitVertex(vc, pose, (float) lx1, ly1, (float) lz1, argb, 0.0F, 1.0F - t1);
        }
    }

    private static void renderAnnulusRing(
        ClientLevel level,
        PoseStack.Pose pose,
        MultiBufferSource bufferSource,
        Identifier texture,
        Vec3 origin,
        float innerRadius,
        float outerRadius,
        float yOffset,
        int argb
    ) {
        RenderType rt = RenderTypes.entityTranslucentEmissive(texture);
        VertexConsumer vc = bufferSource.getBuffer(rt);

        double step = (Math.PI * 2.0) / CIRCLE_SEGMENTS;
        for (int i = 0; i < CIRCLE_SEGMENTS; i++) {
            double a0 = i * step;
            double a1 = (i + 1) * step;
            float u0 = (float) i / CIRCLE_SEGMENTS;
            float u1 = (float) (i + 1) / CIRCLE_SEGMENTS;

            double cos0 = Math.cos(a0);
            double sin0 = Math.sin(a0);
            double cos1 = Math.cos(a1);
            double sin1 = Math.sin(a1);

            double ix0 = origin.x + cos0 * innerRadius;
            double iz0 = origin.z + sin0 * innerRadius;
            double ox0 = origin.x + cos0 * outerRadius;
            double oz0 = origin.z + sin0 * outerRadius;

            double ox1 = origin.x + cos1 * outerRadius;
            double oz1 = origin.z + sin1 * outerRadius;
            double ix1 = origin.x + cos1 * innerRadius;
            double iz1 = origin.z + sin1 * innerRadius;

            float iy0 = (float) sampleGroundY(level, ix0, origin.y, iz0) + yOffset;
            float oy0 = (float) sampleGroundY(level, ox0, origin.y, oz0) + yOffset;
            float oy1 = (float) sampleGroundY(level, ox1, origin.y, oz1) + yOffset;
            float iy1 = (float) sampleGroundY(level, ix1, origin.y, iz1) + yOffset;

            emitVertex(vc, pose, (float) ix0, iy0, (float) iz0, argb, u0, 1.0F);
            emitVertex(vc, pose, (float) ox0, oy0, (float) oz0, argb, u0, 0.0F);
            emitVertex(vc, pose, (float) ox1, oy1, (float) oz1, argb, u1, 0.0F);
            emitVertex(vc, pose, (float) ix1, iy1, (float) iz1, argb, u1, 1.0F);
        }
    }

    /**
     * Samples terrain surface height near {@code refY} to conform smoothly to stairs/slopes while
     * clamping cliff drops greater than {@link #MAX_SLOPE_SNAP_DELTA} blocks to prevent vertical stretching.
     */
    private static double sampleGroundY(ClientLevel level, double x, double refY, double z) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int startY = Mth.floor(refY + 1.0);
        int minY = Mth.floor(refY - MAX_SLOPE_SNAP_DELTA);

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = startY; y >= minY; y--) {
            cursor.set(bx, y, bz);
            BlockState state = level.getBlockState(cursor);
            if (!state.isAir()) {
                VoxelShape shape = state.getCollisionShape(level, cursor);
                if (!shape.isEmpty()) {
                    double surfaceY = y + shape.max(Direction.Axis.Y);
                    if (Math.abs(surfaceY - refY) <= MAX_SLOPE_SNAP_DELTA) {
                        return surfaceY;
                    }
                    break;
                }
            }
        }
        return refY;
    }

    private static void emitVertex(
        VertexConsumer vc,
        PoseStack.Pose pose,
        float x,
        float y,
        float z,
        int argb,
        float u,
        float v
    ) {
        vc.addVertex(pose, x, y, z)
            .setColor(argb)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightCoordsUtil.FULL_BRIGHT)
            .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    private static Identifier resolveOutlineTexture(TelegraphMath.Style style, TelegraphMath.Shape shape) {
        if (style == TelegraphMath.Style.FUSION) {
            return TEX_FUSION_RIFT;
        }
        boolean east = (style == TelegraphMath.Style.EASTERN);
        return switch (shape) {
            case CONE -> east ? TEX_EAST_CONE : TEX_WEST_CONE;
            case LINE -> east ? TEX_EAST_LINE : TEX_WEST_LINE;
            case RING -> east ? TEX_EAST_RING : TEX_WEST_RING;
            case TARGETED_CIRCLE -> east ? TEX_EAST_TRACK : TEX_WEST_TRACK;
            case CIRCLE -> east ? TEX_EAST_CIRCLE : TEX_WEST_CIRCLE;
        };
    }

    private static Identifier resolveFillTexture(TelegraphMath.Style style, TelegraphMath.Shape shape) {
        if (style == TelegraphMath.Style.FUSION) {
            return TEX_FUSION_RIFT;
        }
        boolean east = (style == TelegraphMath.Style.EASTERN);
        return switch (shape) {
            case CONE -> east ? TEX_EAST_CONE : TEX_WEST_CONE;
            case LINE -> east ? TEX_EAST_LINE : TEX_WEST_LINE;
            case RING -> east ? TEX_EAST_RING : TEX_WEST_RING;
            case CIRCLE, TARGETED_CIRCLE -> east ? TEX_EAST_CIRCLE_FILL : TEX_WEST_CIRCLE_FILL;
        };
    }

    private static Identifier tex(String fileName) {
        return Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "textures/vfx/telegraph/" + fileName);
    }
}
