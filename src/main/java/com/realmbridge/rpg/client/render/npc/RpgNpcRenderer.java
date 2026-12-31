package com.realmbridge.rpg.client.render.npc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.entity.npc.RpgNpcEntity;
import com.realmbridge.rpg.common.network.m4.ClientM4State;
import com.realmbridge.rpg.common.network.m4.NpcQuestMarker;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

/**
 * Native MC 26.1.2 renderer for the 9 core RealmBridge RPG NPCs.
 * Renders clean wide/slim humanoid body + held 3D weapon + faction-colored title nameplate
 * + dynamic bobbing full-bright golden {@code !} / {@code ?} quest markers using {@link LightCoordsUtil#FULL_BRIGHT}.
 */
public class RpgNpcRenderer extends LivingEntityRenderer<RpgNpcEntity, RpgNpcRenderState, HumanoidModel<RpgNpcRenderState>> {
    private static final double OVERHEAD_RENDER_DIST_SQ = 48.0 * 48.0;

    private static final Identifier[] WIDE_FALLBACK_SKINS = {
        Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png"),
        Identifier.withDefaultNamespace("textures/entity/player/wide/ari.png"),
        Identifier.withDefaultNamespace("textures/entity/player/wide/efe.png"),
        Identifier.withDefaultNamespace("textures/entity/player/wide/kai.png"),
        Identifier.withDefaultNamespace("textures/entity/player/wide/noor.png"),
        Identifier.withDefaultNamespace("textures/entity/player/wide/sunny.png"),
        Identifier.withDefaultNamespace("textures/entity/player/wide/zuri.png")
    };

    private static final Identifier[] SLIM_FALLBACK_SKINS = {
        Identifier.withDefaultNamespace("textures/entity/player/slim/alex.png"),
        Identifier.withDefaultNamespace("textures/entity/player/slim/makena.png"),
        Identifier.withDefaultNamespace("textures/entity/player/slim/ari.png"),
        Identifier.withDefaultNamespace("textures/entity/player/slim/sunny.png"),
        Identifier.withDefaultNamespace("textures/entity/player/slim/zuri.png")
    };

    private static final Map<String, Identifier> RESOLVED_SKIN_CACHE = new ConcurrentHashMap<>();

    private final HumanoidModel<RpgNpcRenderState> wideModel;
    private final HumanoidModel<RpgNpcRenderState> slimModel;

    public RpgNpcRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        this.wideModel = this.model;
        this.slimModel = new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM));
        this.addLayer(new ItemInHandLayer<>(this));
    }

    @Override
    public RpgNpcRenderState createRenderState() {
        return new RpgNpcRenderState();
    }

    @Override
    public void extractRenderState(RpgNpcEntity entity, RpgNpcRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partialTicks, this.itemModelResolver);

        state.npcId = entity.getNpcId();
        state.system = entity.getSystem();
        state.role = entity.getRole();
        state.skinTexture = entity.getSkinTexture();
        state.slimArms = entity.isSlimArms();
        state.questMarker = ClientM4State.getNpcMarker(state.npcId);
        // World-tick driven bobbing pauses cleanly on singleplayer Esc
        state.bobPhase = (entity.tickCount + partialTicks) * 0.14F;

        String titleKey = entity.getTitleKey();
        if (titleKey != null && !titleKey.isBlank()) {
            state.titleComponent = Component.literal("⟨")
                .append(Component.translatableWithFallback(titleKey, state.role))
                .append(Component.literal("⟩"));
        } else {
            state.titleComponent = null;
        }
    }

    @Override
    public void submit(
        RpgNpcRenderState state,
        PoseStack poseStack,
        SubmitNodeCollector submitNodeCollector,
        CameraRenderState camera
    ) {
        this.model = state.slimArms ? this.slimModel : this.wideModel;
        super.submit(state, poseStack, submitNodeCollector, camera);

        if (state.distanceToCameraSq <= OVERHEAD_RENDER_DIST_SQ) {
            submitOverheadBadges(state, poseStack, submitNodeCollector, camera);
        }
    }

    private void submitOverheadBadges(
        RpgNpcRenderState state,
        PoseStack poseStack,
        SubmitNodeCollector submitNodeCollector,
        CameraRenderState camera
    ) {
        Font font = this.getFont();
        double anchorX = state.nameTagAttachment != null ? state.nameTagAttachment.x : 0.0;
        double anchorY = state.nameTagAttachment != null ? state.nameTagAttachment.y : state.boundingBoxHeight;
        double anchorZ = state.nameTagAttachment != null ? state.nameTagAttachment.z : 0.0;

        // 1. Faction-colored Title line just above the vanilla name tag
        if (state.titleComponent != null) {
            poseStack.pushPose();
            poseStack.translate(anchorX, anchorY + 0.78, anchorZ);
            poseStack.mulPose(camera.orientation);
            poseStack.scale(0.019F, -0.019F, 0.019F);
            var seq = state.titleComponent.getVisualOrderText();
            float x = -font.width(seq) / 2.0F;
            int titleColor = factionColor(state.system);
            submitNodeCollector.submitText(
                poseStack, x, 0.0F, seq, true,
                Font.DisplayMode.NORMAL, LightCoordsUtil.FULL_BRIGHT, titleColor, 0x5512151E, 0
            );
            poseStack.popPose();
        }

        // 2. Dynamic full-bright bobbing quest status marker (! / ?)
        NpcQuestMarker marker = state.questMarker;
        if (marker != null && marker != NpcQuestMarker.NONE) {
            float bobY = Mth.sin(state.bobPhase) * 0.10F;
            float pulseScale = 0.058F + Mth.sin(state.bobPhase * 1.5F) * 0.005F;

            poseStack.pushPose();
            poseStack.translate(anchorX, anchorY + 1.32 + bobY, anchorZ);
            poseStack.mulPose(camera.orientation);
            poseStack.scale(pulseScale, -pulseScale, pulseScale);

            Component markerComp = Component.literal(marker.symbol());
            var markerSeq = markerComp.getVisualOrderText();
            float mx = -font.width(markerSeq) / 2.0F;

            // Render crisp dark outline halo + full-bright golden/azure/silver glyph
            submitNodeCollector.submitText(
                poseStack, mx, -4.0F, markerSeq, true,
                Font.DisplayMode.NORMAL, LightCoordsUtil.FULL_BRIGHT,
                marker.argbColor(), 0x66161822, 0xFF1A140A
            );
            poseStack.popPose();
        }
    }

    @Override
    protected boolean shouldShowName(RpgNpcEntity entity, double distanceToCameraSq) {
        return distanceToCameraSq <= OVERHEAD_RENDER_DIST_SQ && entity.hasCustomName();
    }

    @Override
    public Identifier getTextureLocation(RpgNpcRenderState state) {
        String cacheKey = state.npcId + "|" + state.skinTexture + "|" + state.slimArms;
        return RESOLVED_SKIN_CACHE.computeIfAbsent(cacheKey, k -> resolveNpcSkin(state));
    }

    private static Identifier resolveNpcSkin(RpgNpcRenderState state) {
        if (state.skinTexture != null && !state.skinTexture.isBlank()) {
            Identifier custom = state.skinTexture.contains(":")
                ? Identifier.parse(state.skinTexture)
                : Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, state.skinTexture);
            if (Minecraft.getInstance().getResourceManager().getResource(custom).isPresent()) {
                return custom;
            }
        }
        // Deterministic, visually distinct vanilla player skin fallback when custom NPC PNGs are not bundled yet
        Identifier[] pool = state.slimArms ? SLIM_FALLBACK_SKINS : WIDE_FALLBACK_SKINS;
        int idx = Math.floorMod(state.npcId.hashCode(), pool.length);
        return pool[idx];
    }

    private static int factionColor(String system) {
        if ("western".equalsIgnoreCase(system)) {
            return 0xFFF4D584; // Western Gothic Gold
        }
        if ("eastern".equalsIgnoreCase(system)) {
            return 0xFF7DE2D1; // Eastern Spirit Jade
        }
        return 0xFFD0C4FF; // Starwave Hybrid Lilac
    }
}
