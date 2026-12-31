package com.realmbridge.rpg.common.data;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Canonical 36 RPG stat keys aligned 1:1 with docs/02 §1.1 and docs/09 §1.1.
 * Ratio stats use decimal representation (e.g. 0.15 = +15%, crit_dmg base = 1.50, cdr hard cap = 0.45).
 */
public enum RpgStatKey {
    // Survival
    MAX_HP("max_hp", false, 200.0, 1.0, Double.MAX_VALUE),
    PHYS_DEF("phys_def", false, 15.0, 0.0, Double.MAX_VALUE),
    MAGIC_DEF("magic_def", false, 15.0, 0.0, Double.MAX_VALUE),
    HEAL_RECEIVED("heal_received", true, 1.0, 0.10, 5.0),
    HEAL_POWER("heal_power", true, 1.0, 0.10, 5.0),
    SHIELD_POWER("shield_power", true, 1.0, 0.10, 5.0),
    DMG_REDUCTION("dmg_reduction", true, 0.0, 0.0, 0.75),
    LIFESTEAL("lifesteal", true, 0.0, 0.0, 0.50),

    // Offense
    PHYS_ATK("phys_atk", false, 20.0, 0.0, Double.MAX_VALUE),
    MAGIC_ATK("magic_atk", false, 20.0, 0.0, Double.MAX_VALUE),
    CRIT_RATE("crit_rate", true, 0.05, 0.0, 1.0),
    CRIT_DMG("crit_dmg", true, 1.50, 1.0, 5.0),
    HASTE("haste", true, 0.0, -0.50, 1.50),
    CDR("cdr", true, 0.0, 0.0, 0.45),
    PHYS_PEN("phys_pen", false, 0.0, 0.0, Double.MAX_VALUE),
    MAGIC_PEN("magic_pen", false, 0.0, 0.0, Double.MAX_VALUE),

    // Action
    STAGGER_POWER("stagger_power", true, 1.0, 0.10, 5.0),
    MOVE_SPEED("move_speed", true, 1.0, 0.30, 2.50),
    MAX_STAMINA("max_stamina", false, 100.0, 30.0, 500.0),
    STAMINA_REGEN("stamina_regen", false, 18.0, 1.0, 200.0),

    // Elemental Damage Bonuses (additive multipliers, 0.0 = +0%)
    FIRE_DMG("fire_dmg", true, 0.0, -0.50, 5.0),
    ICE_DMG("ice_dmg", true, 0.0, -0.50, 5.0),
    LIGHTNING_DMG("lightning_dmg", true, 0.0, -0.50, 5.0),
    NATURE_DMG("nature_dmg", true, 0.0, -0.50, 5.0),
    LIGHT_DMG("light_dmg", true, 0.0, -0.50, 5.0),
    DARK_DMG("dark_dmg", true, 0.0, -0.50, 5.0),
    PHYSICAL_DMG("physical_dmg", true, 0.0, -0.50, 5.0),
    ALL_ELEM_DMG("all_elem_dmg", true, 0.0, -0.50, 5.0),

    // Elemental Resistances (0.0 = 0%, hard cap 0.75)
    FIRE_RES("fire_res", true, 0.0, -0.50, 0.75),
    ICE_RES("ice_res", true, 0.0, -0.50, 0.75),
    LIGHTNING_RES("lightning_res", true, 0.0, -0.50, 0.75),
    NATURE_RES("nature_res", true, 0.0, -0.50, 0.75),
    LIGHT_RES("light_res", true, 0.0, -0.50, 0.75),
    DARK_RES("dark_res", true, 0.0, -0.50, 0.75),
    PHYSICAL_RES("physical_res", true, 0.0, -0.50, 0.75),
    ALL_ELEM_RES("all_elem_res", true, 0.0, -0.50, 0.75);

    private static final Map<String, RpgStatKey> BY_KEY = new HashMap<>();

    static {
        for (RpgStatKey stat : values()) {
            BY_KEY.put(stat.key, stat);
        }
    }

    private final String key;
    private final boolean percentage;
    private final double defaultBase;
    private final double minValue;
    private final double maxValue;

    RpgStatKey(String key, boolean percentage, double defaultBase, double minValue, double maxValue) {
        this.key = key;
        this.percentage = percentage;
        this.defaultBase = defaultBase;
        this.minValue = minValue;
        this.maxValue = maxValue;
    }

    public String key() {
        return this.key;
    }

    public boolean isPercentage() {
        return this.percentage;
    }

    public double defaultBase() {
        return this.defaultBase;
    }

    public double minValue() {
        return this.minValue;
    }

    public double maxValue() {
        return this.maxValue;
    }

    public double clamp(double value) {
        if (value < this.minValue) {
            return this.minValue;
        }
        return Math.min(value, this.maxValue);
    }

    public static Optional<RpgStatKey> fromKey(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_KEY.get(key.toLowerCase(Locale.ROOT)));
    }
}
