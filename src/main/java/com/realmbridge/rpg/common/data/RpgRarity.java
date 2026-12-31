package com.realmbridge.rpg.common.data;

import java.util.Locale;

/**
 * Five-tier equipment rarity specification (see docs/02 §3.1 & docs/09 §1.1).
 */
public enum RpgRarity {
    COMMON("common", 1.00, 0, 1, 0, 0xFFFFFF),
    UNCOMMON("uncommon", 1.12, 1, 2, 0, 0x55FF55),
    RARE("rare", 1.28, 2, 3, 1, 0x5599FF),
    EPIC("epic", 1.48, 3, 4, 1, 0xBB55FF),
    LEGENDARY("legendary", 1.70, 4, 4, 2, 0xFF9922);

    private final String id;
    private final double primaryStatMultiplier;
    private final int minAffixes;
    private final int maxAffixes;
    private final int minSockets;
    private final int colorRgb;

    RpgRarity(String id, double primaryStatMultiplier, int minAffixes, int maxAffixes, int minSockets, int colorRgb) {
        this.id = id;
        this.primaryStatMultiplier = primaryStatMultiplier;
        this.minAffixes = minAffixes;
        this.maxAffixes = maxAffixes;
        this.minSockets = minSockets;
        this.colorRgb = colorRgb;
    }

    public String id() {
        return this.id;
    }

    public double primaryStatMultiplier() {
        return this.primaryStatMultiplier;
    }

    public int minAffixes() {
        return this.minAffixes;
    }

    public int maxAffixes() {
        return this.maxAffixes;
    }

    public int minSockets() {
        return this.minSockets;
    }

    public int colorRgb() {
        return this.colorRgb;
    }

    public static RpgRarity fromId(String id) {
        if (id == null || id.isBlank()) {
            return COMMON;
        }
        String normalized = id.toLowerCase(Locale.ROOT);
        for (RpgRarity rarity : values()) {
            if (rarity.id.equals(normalized)) {
                return rarity;
            }
        }
        return COMMON;
    }
}
