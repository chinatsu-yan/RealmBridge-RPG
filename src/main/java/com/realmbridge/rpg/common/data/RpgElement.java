package com.realmbridge.rpg.common.data;

import java.util.Locale;

/**
 * Unified 7-element system shared by Western and Eastern systems (see docs/02 §1.2 & docs/09 §1.1).
 */
public enum RpgElement {
    FIRE("fire", RpgStatKey.FIRE_DMG, RpgStatKey.FIRE_RES),
    ICE("ice", RpgStatKey.ICE_DMG, RpgStatKey.ICE_RES),
    LIGHTNING("lightning", RpgStatKey.LIGHTNING_DMG, RpgStatKey.LIGHTNING_RES),
    NATURE("nature", RpgStatKey.NATURE_DMG, RpgStatKey.NATURE_RES),
    LIGHT("light", RpgStatKey.LIGHT_DMG, RpgStatKey.LIGHT_RES),
    DARK("dark", RpgStatKey.DARK_DMG, RpgStatKey.DARK_RES),
    PHYSICAL("physical", RpgStatKey.PHYSICAL_DMG, RpgStatKey.PHYSICAL_RES);

    private final String id;
    private final RpgStatKey damageStatKey;
    private final RpgStatKey resistanceStatKey;

    RpgElement(String id, RpgStatKey damageStatKey, RpgStatKey resistanceStatKey) {
        this.id = id;
        this.damageStatKey = damageStatKey;
        this.resistanceStatKey = resistanceStatKey;
    }

    public String id() {
        return this.id;
    }

    public RpgStatKey damageStatKey() {
        return this.damageStatKey;
    }

    public RpgStatKey resistanceStatKey() {
        return this.resistanceStatKey;
    }

    public static RpgElement fromId(String id) {
        if (id == null || id.isBlank()) {
            return PHYSICAL;
        }
        String normalized = id.toLowerCase(Locale.ROOT);
        for (RpgElement element : values()) {
            if (element.id.equals(normalized)) {
                return element;
            }
        }
        return PHYSICAL;
    }
}
