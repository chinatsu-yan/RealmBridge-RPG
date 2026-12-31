package com.realmbridge.rpg.client.render.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Renders native vertical rarity light beams above Rare (Blue), Epic (Purple), and Legendary (Gold-Orange)
 * personal loot drops using {@link RenderTypes#beaconBeam(Identifier, boolean)} (100% shader-safe, docs/08 §5.2).
 */
public final class LootBeamRenderer {
    private static final Identifier LOOT_BEAM_TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/vfx/beam/loot_beam.png"
    );
    private static final Identifier GROUND_RING_TEXTURE = Identifier.fromNamespaceAndPath(
        RpgMod.MOD_ID, "textures/vfx/shield/stagger_ring.png"
    );

    private static final double MAX_BEAM_DISTANCE_SQ = 48.0 * 48.0;

    private LootBeamRenderer() {}

    public static void render(
        ClientLevel level,
        PoseStack poseStack,
        MultiBufferSource.BufferSource bufferSource,
        Vec3 camPos,
        double smoothWorldTick,
        float partialTick
    ) {
        RenderType beamType = RenderTypes.beaconBeam(LOOT_BEAM_TEXTURE, true);
        RenderType ringType = RenderTypes.entityTranslucentEmissive(GROUND_RING_TEXTURE);

        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof ItemEntity itemEntity) || !itemEntity.isAlive()) {
                continue;
            }
            RpgRarity rarity = resolveDropRarity(itemEntity.getItem());
            if (rarity == null) {
                continue;
            }

            double ix = Mth.lerp(partialTick, itemEntity.xo, itemEntity.getX());
            double iy = Mth.lerp(partialTick, itemEntity.yo, itemEntity.getY());
            double iz = Mth.lerp(partialTick, itemEntity.zo, itemEntity.getZ());
            double dx = ix - camPos.x;
            double dy = iy - camPos.y;
            double dz = iz - camPos.z;
            if ((dx * dx + dy * dy + dz * dz) > MAX_BEAM_DISTANCE_SQ) {
                continue;
            }

            float beamHeight = switch (rarity) {
                case LEGENDARY -> 8.0F;
                case EPIC -> 5.5F;
                default -> 3.5F; // RARE
            };
            float coreRadius = switch (rarity) {
                case LEGENDARY -> 0.14F;
                case EPIC -> 0.11F;
                default -> 0.085F;
            };
            float haloRadius = coreRadius * 2.15F;
            int rgb = rarity.colorRgb();

            float spinDeg = (float) ((smoothWorldTick * 2.2) % 360.0);
            float vScroll = (float) (-(smoothWorldTick * 0.04) % 1.0);

            poseStack.pushPose();
            poseStack.translate(dx, dy + 0.06, dz);

            // Inner bright core pillar
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(spinDeg));
            VertexConsumer beamVc = bufferSource.getBuffer(beamType);
            int coreArgb = (0xCC << 24) | rgb;
            int coreTopArgb = (0x18 << 24) | rgb;
            emitBeamColumn(beamVc, poseStack.last(), coreRadius, beamHeight, coreArgb, coreTopArgb, vScroll);
            poseStack.popPose();

            // Outer translucent halo pillar rotating counter-clockwise
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(-spinDeg * 0.65F));
            int haloArgb = (0x55 << 24) | rgb;
            int haloTopArgb = (0x04 << 24) | rgb;
            emitBeamColumn(beamVc, poseStack.last(), haloRadius, beamHeight * 0.88F, haloArgb, haloTopArgb, vScroll * 0.7F);
            poseStack.popPose();

            // Subtle pulsing ground halo ring at the item's feet
            float ringRadius = coreRadius * 4.5F + 0.06F * Mth.sin((float) (smoothWorldTick * 0.16));
            int ringArgb = (0x99 << 24) | rgb;
            emitGroundRing(bufferSource.getBuffer(ringType), poseStack.last(), ringRadius, ringArgb);

            poseStack.popPose();
        }
    }

    /**
     * Returns {@link RpgRarity} for Rare / Epic / Legendary equipment or high-tier gems,
     * or {@code null} for Common / Uncommon / non-RPG items.
     */
    public static RpgRarity resolveDropRarity(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        RpgEquipmentData equip = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
        if (equip != null && !equip.rarity().isBlank()) {
            RpgRarity rarity = RpgRarity.fromId(equip.rarity());
            if (rarity == RpgRarity.RARE || rarity == RpgRarity.EPIC || rarity == RpgRarity.LEGENDARY) {
                return rarity;
            }
            return null;
        }
        RpgEquipmentData.GemData gem = stack.get(RpgDataComponents.GEM_DATA.get());
        if (gem != null) {
            if (gem.tier() >= 4) {
                return RpgRarity.LEGENDARY;
            }
            if (gem.tier() == 3) {
                return RpgRarity.EPIC;
            }
            if (gem.tier() == 2) {
                return RpgRarity.RARE;
            }
        }
        return null;
    }

    private static void emitBeamColumn(
        VertexConsumer vc,
        PoseStack.Pose pose,
        float r,
        float height,
        int bottomArgb,
        int topArgb,
        float vScroll
    ) {
        float v0 = vScroll;
        float v1 = vScroll + height * 0.5F;
        // 4 faces of square prism (beaconBeam style)
        emitBeamFace(vc, pose, -r, -r, r, -r, height, bottomArgb, topArgb, v0, v1);
        emitBeamFace(vc, pose, r, -r, r, r, height, bottomArgb, topArgb, v0, v1);
        emitBeamFace(vc, pose, r, r, -r, r, height, bottomArgb, topArgb, v0, v1);
        emitBeamFace(vc, pose, -r, r, -r, -r, height, bottomArgb, topArgb, v0, v1);
    }

    private static void emitBeamFace(
        VertexConsumer vc,
        PoseStack.Pose pose,
        float x0, float z0,
        float x1, float z1,
        float height,
        int bottomArgb,
        int topArgb,
        float v0, float v1
    ) {
        vc.addVertex(pose, x0, 0.0F, z0).setColor(bottomArgb).setUv(0.0F, v0)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(pose, x1, 0.0F, z1).setColor(bottomArgb).setUv(1.0F, v0)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(pose, x1, height, z1).setColor(topArgb).setUv(1.0F, v1)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(pose, x0, height, z0).setColor(topArgb).setUv(0.0F, v1)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    private static void emitGroundRing(VertexConsumer vc, PoseStack.Pose pose, float r, int argb) {
        float y = 0.02F;
        vc.addVertex(pose, -r, y, -r).setColor(argb).setUv(0.0F, 0.0F)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(pose, r, y, -r).setColor(argb).setUv(1.0F, 0.0F)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(pose, r, y, r).setColor(argb).setUv(1.0F, 1.0F)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(pose, -r, y, r).setColor(argb).setUv(0.0F, 1.0F)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
