package com.realmbridge.rpg.client.render.telegraph;

import java.util.Locale;

/**
 * Pure, client-bootstrap-free mathematical helpers for ground telegraph progress,
 * tracking lock windows, pulse highlights, style/shape normalization, and danger palettes.
 * Directly unit-tested in JUnit 5 without requiring LWJGL/Minecraft initialization.
 */
public final class TelegraphMath {
    public static final double PULSE_THRESHOLD = 0.88;
    public static final float BASE_Y_OFFSET = 0.04F;
    public static final float FILL_Y_DELTA = 0.006F;

    public enum Shape {
        CIRCLE,
        CONE,
        LINE,
        RING,
        TARGETED_CIRCLE
    }

    public enum Style {
        WESTERN,
        EASTERN,
        FUSION
    }

    public enum DangerLevel {
        NORMAL,
        HIGH,
        LETHAL
    }

    private TelegraphMath() {}

    public static Shape normalizeShape(String shape) {
        if (shape == null || shape.isBlank()) {
            return Shape.CIRCLE;
        }
        return switch (shape.toLowerCase(Locale.ROOT)) {
            case "cone", "sector", "fan" -> Shape.CONE;
            case "line", "rect", "rectangle" -> Shape.LINE;
            case "ring", "annulus", "donut" -> Shape.RING;
            case "targeted_circle", "tracking_circle", "track" -> Shape.TARGETED_CIRCLE;
            default -> Shape.CIRCLE;
        };
    }

    public static Style normalizeStyle(String style) {
        if (style == null || style.isBlank()) {
            return Style.WESTERN;
        }
        String lower = style.toLowerCase(Locale.ROOT);
        if (lower.contains("fusion") || lower.contains("rift") || lower.contains("dual")) {
            return Style.FUSION;
        }
        if (lower.contains("east") || lower.contains("bagua") || lower.contains("dao") || lower.contains("sword")) {
            return Style.EASTERN;
        }
        return Style.WESTERN;
    }

    public static DangerLevel normalizeDanger(String dangerLevel) {
        if (dangerLevel == null || dangerLevel.isBlank()) {
            return DangerLevel.NORMAL;
        }
        return switch (dangerLevel.toLowerCase(Locale.ROOT)) {
            case "high", "danger", "heavy" -> DangerLevel.HIGH;
            case "lethal", "fatal", "ultimate", "wipe" -> DangerLevel.LETHAL;
            default -> DangerLevel.NORMAL;
        };
    }

    /**
     * Computes normalized fill progress in {@code [0.0, 1.0]} strictly from world ticks + partialTick
     * (Esc-pause invariant).
     */
    public static double computeProgress(long startWorldTick, int durationTicks, double currentTickWithPartial) {
        if (durationTicks <= 0) {
            return 1.0;
        }
        double raw = (currentTickWithPartial - startWorldTick) / durationTicks;
        return Math.max(0.0, Math.min(1.0, raw));
    }

    public static boolean isExpired(long startWorldTick, int durationTicks, double currentTickWithPartial) {
        return currentTickWithPartial >= (startWorldTick + Math.max(1, durationTicks));
    }

    /**
     * Determines whether a {@code targeted_circle} telegraph has entered its pre-detonation lock phase,
     * freezing its tracked world position and flashing to signal the Perfect Dodge timing window.
     */
    public static boolean isTrackingLocked(
        long startWorldTick,
        int durationTicks,
        int lockTicksBeforeEnd,
        double currentTickWithPartial
    ) {
        if (lockTicksBeforeEnd <= 0) {
            return false;
        }
        double remaining = (startWorldTick + durationTicks) - currentTickWithPartial;
        return remaining <= lockTicksBeforeEnd;
    }

    /**
     * Computes alpha multiplier with high-frequency pulse once progress reaches {@code >= 0.88}
     * or while a targeted circle is locked before detonation.
     */
    public static float computePulseAlpha(
        double progress,
        boolean trackingLocked,
        double currentTickWithPartial,
        float baseAlpha
    ) {
        if (trackingLocked) {
            float flash = 0.55F + 0.45F * (float) Math.abs(Math.sin(currentTickWithPartial * 1.1));
            return Math.min(1.0F, baseAlpha * (0.95F + 0.35F * flash));
        }
        if (progress >= PULSE_THRESHOLD) {
            float pulse = 0.5F + 0.5F * (float) Math.sin(currentTickWithPartial * 0.95);
            return Math.min(1.0F, baseAlpha * (0.90F + 0.35F * pulse));
        }
        return Math.max(0.0F, Math.min(1.0F, baseAlpha));
    }

    /**
     * Resolves distinct ARGB tint colors isolating Western (gothic crimson/ember gold) vs
     * Eastern (cinnabar vermilion/azure-jade) vs Fusion (rift violet-ember) palettes across
     * {@code normal / high / lethal} danger tiers.
     */
    public static int resolveDangerColorArgb(Style style, DangerLevel danger, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        int rgb = switch (style) {
            case EASTERN -> switch (danger) {
                case NORMAL -> 0xE04F3E; // Cinnabar vermilion
                case HIGH -> 0xF59E0B;   // Golden Daoist seal
                case LETHAL -> 0x14B8A6; // Lethal jade-cyan lightning surge
            };
            case FUSION -> switch (danger) {
                case NORMAL -> 0xB83280; // Rift magenta
                case HIGH -> 0xFF6418;   // Molten ember
                case LETHAL -> 0xA855F7; // Abyssal dual-rift violet
            };
            case WESTERN -> switch (danger) {
                case NORMAL -> 0xDC2626; // Gothic crimson
                case HIGH -> 0xFF6418;   // Fiery ember-orange
                case LETHAL -> 0xE11D48; // Lethal scarlet-rose
            };
        };
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    public static int resolveDangerColorArgb(String style, String dangerLevel, float alpha) {
        return resolveDangerColorArgb(normalizeStyle(style), normalizeDanger(dangerLevel), alpha);
    }
}
