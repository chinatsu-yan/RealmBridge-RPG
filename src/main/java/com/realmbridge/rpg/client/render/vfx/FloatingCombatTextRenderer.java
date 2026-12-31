package com.realmbridge.rpg.client.render.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.realmbridge.rpg.common.network.S2C_CombatFeedbackPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 3D World-space Floating Combat Text Renderer backed by a 128-slot ring pool ({@link FloatingCombatTextPool}).
 * Always faces the camera, floats upward along a smooth world-tick parabola, and renders at
 * {@link LightCoordsUtil#FULL_BRIGHT}.
 */
public final class FloatingCombatTextRenderer {
    private static final float BASE_WORLD_TEXT_SCALE = 0.026F;
    private static final double MAX_RENDER_DISTANCE_SQ = 48.0 * 48.0;

    private static final FloatingCombatTextPool POOL = new FloatingCombatTextPool();

    private FloatingCombatTextRenderer() {}

    public static FloatingCombatTextPool getPool() {
        return POOL;
    }

    public static void spawnFromPacket(S2C_CombatFeedbackPacket pkt, long currentWorldTick) {
        if (pkt.feedbackType() == S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER) {
            return;
        }
        String customLabel = switch (pkt.feedbackType()) {
            case STAGGER_BREAK -> I18n.exists("realmbridge.hud.stagger_break")
                ? I18n.get("realmbridge.hud.stagger_break")
                : "STAGGER!";
            case PERFECT_DODGE -> I18n.exists("realmbridge.hud.perfect_dodge")
                ? I18n.get("realmbridge.hud.perfect_dodge")
                : "PERFECT DODGE!";
            default -> null;
        };
        POOL.spawn(
            pkt.feedbackType(),
            pkt.x(), pkt.y(), pkt.z(),
            pkt.amount(),
            pkt.elementId(),
            currentWorldTick,
            customLabel
        );
    }

    public static void tick(long currentWorldTick) {
        POOL.pruneExpired(currentWorldTick);
    }

    public static void clear() {
        POOL.clear();
    }

    public static void render(
        PoseStack poseStack,
        MultiBufferSource.BufferSource bufferSource,
        CameraRenderState cameraState,
        double smoothWorldTick
    ) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        Vec3 camPos = cameraState.pos;

        for (FloatingCombatTextPool.Entry entry : POOL.rawSlots()) {
            if (!entry.isAliveAt(smoothWorldTick)) {
                continue;
            }
            int argb = entry.computeArgbColor(smoothWorldTick);
            if ((argb >>> 24) < 8) {
                continue;
            }

            double wx = entry.computeX(smoothWorldTick);
            double wy = entry.computeY(smoothWorldTick);
            double wz = entry.computeZ(smoothWorldTick);
            double dx = wx - camPos.x;
            double dy = wy - camPos.y;
            double dz = wz - camPos.z;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq > MAX_RENDER_DISTANCE_SQ) {
                continue;
            }

            float distScale = 1.0F + (float) Math.sqrt(distSq) * 0.025F;
            float scale = BASE_WORLD_TEXT_SCALE * entry.computeScale(smoothWorldTick) * distScale;

            poseStack.pushPose();
            poseStack.translate(dx, dy, dz);
            poseStack.mulPose(cameraState.orientation);
            poseStack.scale(scale, -scale, scale);

            Matrix4f poseMatrix = poseStack.last().pose();
            float halfW = -font.width(entry.text) * 0.5F;
            font.drawInBatch(
                entry.text,
                halfW,
                0.0F,
                argb,
                true,
                poseMatrix,
                bufferSource,
                Font.DisplayMode.SEE_THROUGH,
                0,
                LightCoordsUtil.FULL_BRIGHT
            );
            poseStack.popPose();
        }
    }
}
