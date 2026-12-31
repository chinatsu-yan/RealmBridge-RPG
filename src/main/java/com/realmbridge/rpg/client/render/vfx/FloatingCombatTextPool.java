package com.realmbridge.rpg.client.render.vfx;

import com.realmbridge.rpg.common.network.S2C_CombatFeedbackPacket.FeedbackType;
import java.util.Locale;

/**
 * Zero-GC fixed-size 128-slot ring buffer for 3D Floating Combat Text (docs/06 §3.2 & docs/08 §5.2).
 * Pure logic without {@code net.minecraft.client.*} dependencies so ring wrap-around, parabolic motion,
 * crit pop scale, alpha decay, and Esc-pause world-tick math are directly JUnit-tested.
 */
public final class FloatingCombatTextPool {
    public static final int CAPACITY = 128;
    public static final int STANDARD_DURATION_TICKS = 22;
    public static final int EMPHASIS_DURATION_TICKS = 30;

    public static final class Entry {
        public boolean active;
        public FeedbackType feedbackType = FeedbackType.DAMAGE_PHYSICAL;
        public String text = "";
        public int rgbColor = 0xFFFFFF;
        public double originX;
        public double originY;
        public double originZ;
        public double velX;
        public double velY;
        public double velZ;
        public double gravity;
        public long startWorldTick;
        public int durationTicks;
        public float baseScale;
        public boolean emphasisPop;

        public boolean isAliveAt(double smoothWorldTick) {
            if (!this.active) {
                return false;
            }
            double age = smoothWorldTick - this.startWorldTick;
            return age >= 0.0 && age < this.durationTicks;
        }

        public double computeX(double smoothWorldTick) {
            double age = Math.max(0.0, smoothWorldTick - this.startWorldTick);
            return this.originX + this.velX * age;
        }

        public double computeY(double smoothWorldTick) {
            double age = Math.max(0.0, smoothWorldTick - this.startWorldTick);
            return this.originY + this.velY * age - 0.5 * this.gravity * age * age;
        }

        public double computeZ(double smoothWorldTick) {
            double age = Math.max(0.0, smoothWorldTick - this.startWorldTick);
            return this.originZ + this.velZ * age;
        }

        public float computeScale(double smoothWorldTick) {
            double age = Math.max(0.0, smoothWorldTick - this.startWorldTick);
            if (this.emphasisPop && age < 5.0) {
                // Punchy pop-in for Crits, Stagger Break, and Perfect Dodge
                float pop = (float) (1.0 - (age / 5.0));
                return this.baseScale * (1.0F + 0.55F * pop);
            }
            return this.baseScale;
        }

        public float computeAlpha(double smoothWorldTick) {
            double age = Math.max(0.0, smoothWorldTick - this.startWorldTick);
            double t = age / Math.max(1, this.durationTicks);
            if (t >= 1.0) {
                return 0.0F;
            }
            if (t <= 0.62) {
                return 1.0F;
            }
            double fade = (t - 0.62) / 0.38;
            return (float) Math.max(0.0, 1.0 - fade * fade);
        }

        public int computeArgbColor(double smoothWorldTick) {
            float alpha = computeAlpha(smoothWorldTick);
            int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
            return (a << 24) | (this.rgbColor & 0x00FFFFFF);
        }
    }

    private final Entry[] slots = new Entry[CAPACITY];
    private int writeCursor = 0;
    private long totalSpawned = 0L;

    public FloatingCombatTextPool() {
        for (int i = 0; i < CAPACITY; i++) {
            this.slots[i] = new Entry();
        }
    }

    public Entry spawn(
        FeedbackType type,
        double x,
        double y,
        double z,
        float amount,
        String elementId,
        long currentWorldTick,
        String customLabel
    ) {
        Entry slot = this.slots[this.writeCursor];
        int slotIdx = this.writeCursor;
        this.writeCursor = (this.writeCursor + 1) & (CAPACITY - 1);
        this.totalSpawned++;

        boolean emphasis = type == FeedbackType.DAMAGE_CRIT
            || type == FeedbackType.STAGGER_BREAK
            || type == FeedbackType.PERFECT_DODGE;

        // Deterministic golden-angle XZ scatter so overlapping multi-hits remain legible
        double angle = (slotIdx * 2.399963229728653);
        double horizSpeed = emphasis ? 0.018 : 0.024;

        slot.active = true;
        slot.feedbackType = type;
        slot.text = (customLabel != null && !customLabel.isBlank())
            ? customLabel
            : formatDefaultText(type, amount);
        slot.rgbColor = resolveRgbColor(type, elementId);
        slot.originX = x + Math.cos(angle) * 0.22;
        slot.originY = y + (emphasis ? 0.25 : 0.10);
        slot.originZ = z + Math.sin(angle) * 0.22;
        slot.velX = Math.cos(angle) * horizSpeed;
        slot.velY = emphasis ? 0.095 : 0.078;
        slot.velZ = Math.sin(angle) * horizSpeed;
        slot.gravity = emphasis ? 0.0038 : 0.0046;
        slot.startWorldTick = currentWorldTick;
        slot.durationTicks = emphasis ? EMPHASIS_DURATION_TICKS : STANDARD_DURATION_TICKS;
        slot.baseScale = switch (type) {
            case DAMAGE_CRIT -> 1.38F;
            case STAGGER_BREAK, PERFECT_DODGE -> 1.45F;
            case HEAL -> 1.05F;
            case DODGE_IFRAME, IMMUNE -> 0.95F;
            default -> 1.0F;
        };
        slot.emphasisPop = emphasis;
        return slot;
    }

    public void pruneExpired(long currentWorldTick) {
        for (Entry entry : this.slots) {
            if (entry.active && currentWorldTick >= entry.startWorldTick + entry.durationTicks) {
                entry.active = false;
            }
        }
    }

    public Entry[] rawSlots() {
        return this.slots;
    }

    public int countActive(double smoothWorldTick) {
        int count = 0;
        for (Entry entry : this.slots) {
            if (entry.isAliveAt(smoothWorldTick)) {
                count++;
            }
        }
        return count;
    }

    public long getTotalSpawned() {
        return this.totalSpawned;
    }

    public void clear() {
        for (Entry entry : this.slots) {
            entry.active = false;
            entry.text = "";
        }
        this.writeCursor = 0;
    }

    public static String formatDefaultText(FeedbackType type, float amount) {
        int rounded = Math.max(1, Math.round(Math.abs(amount)));
        return switch (type) {
            case DAMAGE_CRIT -> rounded + "!";
            case HEAL -> "+" + rounded;
            case STAGGER_BREAK -> "STAGGER!";
            case PERFECT_DODGE -> "PERFECT DODGE!";
            case DODGE_IFRAME -> "DODGE";
            case IMMUNE -> "IMMUNE";
            default -> String.valueOf(rounded);
        };
    }

    public static int resolveRgbColor(FeedbackType type, String elementId) {
        return switch (type) {
            case DAMAGE_CRIT -> 0xFFB020;       // Gold-orange crit
            case HEAL -> 0x4ADE80;              // Emerald heal
            case STAGGER_BREAK -> 0x67E8F9;     // Cyan stagger break
            case PERFECT_DODGE -> 0x38BDF8;     // Radiant sky-cyan
            case DODGE_IFRAME, IMMUNE -> 0xCBD5E1; // Silver-gray
            case DAMAGE_MAGICAL -> resolveElementRgb(elementId);
            default -> 0xFFFFFF;                // Crisp white physical
        };
    }

    private static int resolveElementRgb(String elementId) {
        if (elementId == null || elementId.isBlank()) {
            return 0x93C5FD;
        }
        return switch (elementId.toLowerCase(Locale.ROOT)) {
            case "fire" -> 0xFF8A3D;
            case "ice" -> 0x67E8F9;
            case "lightning" -> 0xC084FC;
            case "light" -> 0xFDE047;
            case "dark" -> 0xA855F7;
            case "nature" -> 0x34D399;
            default -> 0x93C5FD;
        };
    }
}
