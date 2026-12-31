package com.realmbridge.rpg.client.render.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.Vec3;

/**
 * Zero-entity-allocation Dodge Afterimage Renderer (docs/08 §5.2).
 * Captures lightweight player pose snapshots (position, body/head rot, 6-limb angles) during dodge windows
 * and renders 0.35s (7-tick) fading translucent silhouettes via shared {@link PlayerModel} +
 * {@link RenderTypes#entityTranslucentEmissive(Identifier)} ({@code depthWrite=false}).
 */
public final class DodgeAfterimageRenderer {
    public static final int DEFAULT_DURATION_TICKS = 7; // 0.35 seconds at 20 TPS
    public static final int MAX_ACTIVE_GHOSTS = 20;
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    public record AfterimageSnapshot(
        double x,
        double y,
        double z,
        float bodyYaw,
        float headRelYawRad,
        float headPitchRad,
        float rightArmXRot,
        float leftArmXRot,
        float rightLegXRot,
        float leftLegXRot,
        boolean slim,
        Identifier skinTexture,
        long startWorldTick,
        int durationTicks,
        float startAlpha,
        int tintRgb
    ) {}

    private record PendingTrail(
        int entityId,
        long startTick,
        int intervalTicks,
        int remainingSamples,
        float startAlpha,
        int tintRgb
    ) {}

    private static final Deque<AfterimageSnapshot> GHOSTS = new ArrayDeque<>(MAX_ACTIVE_GHOSTS);
    private static final Deque<PendingTrail> TRAILS = new ArrayDeque<>();

    private static PlayerModel wideModel;
    private static PlayerModel slimModel;

    private DodgeAfterimageRenderer() {}

    public static void startTrail(
        ClientLevel level,
        int entityId,
        long currentWorldTick,
        int sampleIntervalTicks,
        int maxGhosts,
        float startAlpha,
        int tintRgb
    ) {
        captureFromEntityId(level, entityId, currentWorldTick, startAlpha, tintRgb);
        int extra = Math.max(0, Math.min(4, maxGhosts - 1));
        if (extra > 0) {
            TRAILS.addLast(new PendingTrail(
                entityId,
                currentWorldTick,
                Math.max(1, sampleIntervalTicks),
                extra,
                startAlpha,
                tintRgb
            ));
        }
    }

    public static void tick(ClientLevel level, long currentWorldTick) {
        // Sample scheduled multi-ghost trails
        if (!TRAILS.isEmpty()) {
            int pendingCount = TRAILS.size();
            for (int i = 0; i < pendingCount; i++) {
                PendingTrail trail = TRAILS.pollFirst();
                if (trail == null) {
                    continue;
                }
                long elapsed = currentWorldTick - trail.startTick();
                if (elapsed > 0 && elapsed % trail.intervalTicks() == 0) {
                    captureFromEntityId(level, trail.entityId(), currentWorldTick, trail.startAlpha() * 0.92F, trail.tintRgb());
                    int rem = trail.remainingSamples() - 1;
                    if (rem > 0) {
                        TRAILS.addLast(new PendingTrail(
                            trail.entityId(), currentWorldTick, trail.intervalTicks(),
                            rem, trail.startAlpha() * 0.92F, trail.tintRgb()
                        ));
                    }
                } else {
                    TRAILS.addLast(trail);
                }
            }
        }

        // Prune expired ghosts
        Iterator<AfterimageSnapshot> iter = GHOSTS.iterator();
        while (iter.hasNext()) {
            AfterimageSnapshot ghost = iter.next();
            if (currentWorldTick >= ghost.startWorldTick() + ghost.durationTicks()) {
                iter.remove();
            }
        }
    }

    private static void captureFromEntityId(
        ClientLevel level,
        int entityId,
        long currentWorldTick,
        float startAlpha,
        int tintRgb
    ) {
        Entity entity = level.getEntity(entityId);
        if (!(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        PlayerSkin skin = player.getSkin();
        boolean slim = skin.model() == PlayerModelType.SLIM;
        Identifier skinTex = skin.body().texturePath();

        float limbPos = player.walkAnimation.position();
        float limbSpeed = Math.min(1.0F, Math.max(0.45F, player.walkAnimation.speed()));
        float rightLegX = Mth.cos(limbPos * 0.6662F) * 1.4F * limbSpeed;
        float leftLegX = Mth.cos(limbPos * 0.6662F + (float) Math.PI) * 1.4F * limbSpeed;
        float rightArmX = Mth.cos(limbPos * 0.6662F + (float) Math.PI) * 1.1F * limbSpeed;
        float leftArmX = Mth.cos(limbPos * 0.6662F) * 1.1F * limbSpeed;

        float headRelYaw = Mth.wrapDegrees(player.yHeadRot - player.yBodyRot) * DEG_TO_RAD;
        float headPitch = player.getXRot() * DEG_TO_RAD;

        while (GHOSTS.size() >= MAX_ACTIVE_GHOSTS) {
            GHOSTS.pollFirst();
        }
        GHOSTS.addLast(new AfterimageSnapshot(
            player.getX(),
            player.getY(),
            player.getZ(),
            player.yBodyRot,
            headRelYaw,
            headPitch,
            rightArmX,
            leftArmX,
            rightLegX,
            leftLegX,
            slim,
            skinTex,
            currentWorldTick,
            DEFAULT_DURATION_TICKS,
            startAlpha,
            tintRgb
        ));
    }

    public static void render(
        PoseStack poseStack,
        MultiBufferSource.BufferSource bufferSource,
        Vec3 camPos,
        double smoothWorldTick
    ) {
        if (GHOSTS.isEmpty()) {
            return;
        }
        ensureModelsLoaded();
        if (wideModel == null || slimModel == null) {
            return;
        }

        for (AfterimageSnapshot snap : GHOSTS) {
            double age = smoothWorldTick - snap.startWorldTick();
            if (age < 0.0 || age >= snap.durationTicks()) {
                continue;
            }
            float t = (float) (age / snap.durationTicks());
            float alpha = snap.startAlpha() * (1.0F - t) * (1.0F - t * 0.35F);
            int aByte = Mth.clamp(Math.round(alpha * 255.0F), 0, 255);
            if (aByte < 6) {
                continue;
            }
            int argb = (aByte << 24) | (snap.tintRgb() & 0x00FFFFFF);

            PlayerModel model = snap.slim() ? slimModel : wideModel;
            applySnapshotPose(model, snap);

            poseStack.pushPose();
            poseStack.translate(snap.x() - camPos.x, snap.y() - camPos.y, snap.z() - camPos.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - snap.bodyYaw()));
            poseStack.scale(-0.9375F, -0.9375F, 0.9375F);
            poseStack.translate(0.0F, -1.501F, 0.0F);

            VertexConsumer vc = bufferSource.getBuffer(RenderTypes.entityTranslucentEmissive(snap.skinTexture()));
            model.renderToBuffer(poseStack, vc, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, argb);
            poseStack.popPose();
        }
    }

    private static void applySnapshotPose(PlayerModel model, AfterimageSnapshot snap) {
        model.resetPose();
        // Hide outer clothing overlays to keep ghost silhouette clean without double-alpha overlap
        model.hat.visible = false;
        model.jacket.visible = false;
        model.leftSleeve.visible = false;
        model.rightSleeve.visible = false;
        model.leftPants.visible = false;
        model.rightPants.visible = false;

        model.head.yRot = snap.headRelYawRad();
        model.head.xRot = snap.headPitchRad();
        model.body.xRot = 0.24F; // Forward dash lean
        model.rightArm.xRot = snap.rightArmXRot() - 0.35F;
        model.leftArm.xRot = snap.leftArmXRot() - 0.35F;
        model.rightLeg.xRot = snap.rightLegXRot();
        model.leftLeg.xRot = snap.leftLegXRot();
    }

    private static void ensureModelsLoaded() {
        if (wideModel != null && slimModel != null) {
            return;
        }
        var models = Minecraft.getInstance().getEntityModels();
        wideModel = new PlayerModel(models.bakeLayer(ModelLayers.PLAYER), false);
        slimModel = new PlayerModel(models.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    public static void clear() {
        GHOSTS.clear();
        TRAILS.clear();
    }
}
