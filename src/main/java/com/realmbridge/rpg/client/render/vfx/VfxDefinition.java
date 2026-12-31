package com.realmbridge.rpg.client.render.vfx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgJsonUtil;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure immutable data model and Gson parser for client data-driven VFX recipes under
 * {@code assets/realmbridge/vfx/*.json} (69 recipes, docs/08 §5.1).
 * Intentionally free of {@code net.minecraft.client.*} imports so all 69 JSON files
 * can be validated in pure JUnit 5 tests.
 */
public record VfxDefinition(
    String id,
    String system,
    String element,
    int priority,
    int durationTicks,
    int primaryColorRgb,
    int secondaryColorRgb,
    String shaderSafeMode,
    boolean depthWrite,
    List<EmitterDef> emitters,
    float cameraShake,
    SlashArcDef slashArc,
    BeamDef beam,
    ShieldDef shield,
    AfterimageDef afterimage,
    TelegraphVisualDef telegraph
) {
    public record EmitterDef(
        String type,
        String particle,
        int count,
        double speed,
        double spread,
        int lifetimeTicks,
        float scale,
        boolean fullBright
    ) {}

    public record SlashArcDef(
        String texture,
        boolean dualLayerAntiWashout,
        float arcDegrees,
        float radius,
        int durationTicks
    ) {}

    public record BeamDef(
        String texture,
        float width,
        int durationTicks
    ) {}

    public record ShieldDef(
        String texture,
        float fresnelPower,
        int durationTicks
    ) {}

    public record AfterimageDef(
        int sampleIntervalTicks,
        int maxGhosts,
        float startAlpha,
        int tintRgb
    ) {}

    public record TelegraphVisualDef(
        String outlineTexture,
        String fillTexture,
        float yOffsetOutline,
        float yOffsetFill,
        float pulseThreshold
    ) {}

    public static VfxDefinition fromJson(String fallbackId, JsonObject root) {
        String id = RpgJsonUtil.str(root, "id", fallbackId);
        String system = RpgJsonUtil.str(root, "system", "universal");
        String element = RpgJsonUtil.str(root, "element", "physical");
        int priority = RpgJsonUtil.integer(root, "priority", 2);
        int durationTicks = Math.max(1, RpgJsonUtil.integer(root, "duration_ticks", 12));

        int primaryRgb = 0xFFFFFF;
        int secondaryRgb = 0xE2E8F0;
        if (root.has("palette") && root.get("palette").isJsonObject()) {
            JsonObject pal = root.getAsJsonObject("palette");
            primaryRgb = parseHexRgb(RpgJsonUtil.str(pal, "primary", "#FFFFFF"), 0xFFFFFF);
            secondaryRgb = parseHexRgb(RpgJsonUtil.str(pal, "secondary", "#E2E8F0"), 0xE2E8F0);
        }

        String shaderSafeMode = "entity_translucent_emissive";
        boolean depthWrite = false;
        if (root.has("render_layers") && root.get("render_layers").isJsonObject()) {
            JsonObject rl = root.getAsJsonObject("render_layers");
            shaderSafeMode = RpgJsonUtil.str(rl, "shader_safe_mode", shaderSafeMode);
            depthWrite = RpgJsonUtil.bool(rl, "depth_write", false);
        }

        List<EmitterDef> emitters = new ArrayList<>();
        if (root.has("emitters") && root.get("emitters").isJsonArray()) {
            JsonArray arr = root.getAsJsonArray("emitters");
            for (JsonElement el : arr) {
                if (el.isJsonObject()) {
                    JsonObject e = el.getAsJsonObject();
                    emitters.add(new EmitterDef(
                        RpgJsonUtil.str(e, "type", "burst"),
                        RpgJsonUtil.str(e, "particle", "realmbridge:rpg_vfx"),
                        Math.max(1, RpgJsonUtil.integer(e, "count", 8)),
                        RpgJsonUtil.dbl(e, "speed", 0.2),
                        RpgJsonUtil.dbl(e, "spread", 0.6),
                        Math.max(1, RpgJsonUtil.integer(e, "lifetime_ticks", durationTicks)),
                        (float) RpgJsonUtil.dbl(e, "scale", 1.0),
                        RpgJsonUtil.bool(e, "full_bright", true)
                    ));
                }
            }
        }

        float cameraShake = (float) Math.max(0.0, RpgJsonUtil.dbl(root, "camera_shake", 0.0));

        SlashArcDef slashArc = null;
        if (root.has("slash_arc") && root.get("slash_arc").isJsonObject()) {
            JsonObject s = root.getAsJsonObject("slash_arc");
            slashArc = new SlashArcDef(
                RpgJsonUtil.str(s, "texture", "realmbridge:textures/vfx/slash/slash_west_steel.png"),
                RpgJsonUtil.bool(s, "dual_layer_anti_washout", true),
                (float) RpgJsonUtil.dbl(s, "arc_degrees", 120.0),
                (float) RpgJsonUtil.dbl(s, "radius", 3.0),
                Math.max(1, RpgJsonUtil.integer(s, "duration_ticks", durationTicks))
            );
        }

        BeamDef beam = null;
        if (root.has("beam") && root.get("beam").isJsonObject()) {
            JsonObject b = root.getAsJsonObject("beam");
            beam = new BeamDef(
                RpgJsonUtil.str(b, "texture", "realmbridge:textures/vfx/beam/holy_beam.png"),
                (float) RpgJsonUtil.dbl(b, "width", 0.8),
                Math.max(1, RpgJsonUtil.integer(b, "duration_ticks", durationTicks))
            );
        }

        ShieldDef shield = null;
        if (root.has("shield") && root.get("shield").isJsonObject()) {
            JsonObject sh = root.getAsJsonObject("shield");
            shield = new ShieldDef(
                RpgJsonUtil.str(sh, "texture", "realmbridge:textures/vfx/shield/barrier_hex.png"),
                (float) RpgJsonUtil.dbl(sh, "fresnel_power", 2.0),
                Math.max(1, RpgJsonUtil.integer(sh, "duration_ticks", durationTicks))
            );
        }

        AfterimageDef afterimage = null;
        if (root.has("afterimage") && root.get("afterimage").isJsonObject()) {
            JsonObject ai = root.getAsJsonObject("afterimage");
            afterimage = new AfterimageDef(
                Math.max(1, RpgJsonUtil.integer(ai, "sample_interval_ticks", 2)),
                Math.max(1, RpgJsonUtil.integer(ai, "max_ghosts", 4)),
                (float) Math.max(0.05, Math.min(1.0, RpgJsonUtil.dbl(ai, "start_alpha", 0.55))),
                parseHexRgb(RpgJsonUtil.str(ai, "tint", "#94A3B8"), primaryRgb)
            );
        }

        TelegraphVisualDef telegraph = null;
        if (root.has("telegraph") && root.get("telegraph").isJsonObject()) {
            JsonObject tg = root.getAsJsonObject("telegraph");
            telegraph = new TelegraphVisualDef(
                RpgJsonUtil.str(tg, "outline_texture", "realmbridge:textures/vfx/telegraph/telegraph_west_circle.png"),
                RpgJsonUtil.str(tg, "fill_texture", "realmbridge:textures/vfx/telegraph/telegraph_west_circle_fill.png"),
                (float) RpgJsonUtil.dbl(tg, "y_offset_outline", 0.025),
                (float) RpgJsonUtil.dbl(tg, "y_offset_fill", 0.03),
                (float) RpgJsonUtil.dbl(tg, "pulse_threshold", 0.88)
            );
        }

        return new VfxDefinition(
            id, system, element, priority, durationTicks,
            primaryRgb, secondaryRgb, shaderSafeMode, depthWrite,
            List.copyOf(emitters), cameraShake,
            slashArc, beam, shield, afterimage, telegraph
        );
    }

    public static int parseHexRgb(String hex, int fallback) {
        if (hex == null || hex.isBlank()) {
            return fallback;
        }
        String trimmed = hex.trim();
        if (trimmed.startsWith("#")) {
            trimmed = trimmed.substring(1);
        } else if (trimmed.startsWith("0x") || trimmed.startsWith("0X")) {
            trimmed = trimmed.substring(2);
        }
        try {
            return Integer.parseUnsignedInt(trimmed, 16) & 0x00FFFFFF;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
