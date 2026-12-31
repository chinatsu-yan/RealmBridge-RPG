package com.realmbridge.rpg.common.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * Data-driven skill definition aligned 1:1 with docs/09-datapack-schema.md §2.2
 * (data/realmbridge/rpg/skills/*.json). All timings are integer Game Ticks (20t = 1.0s).
 */
public record RpgSkillData(
    String id,
    String ownerType,
    String branchId,
    String slotType,
    int unlockLevel,
    String nameKey,
    String descKey,
    String icon,
    String system,
    RpgElement element,
    String damageType,
    String castType,
    int windupTicks,
    int activeTicks,
    int recoveryTicks,
    boolean dodgeCancelable,
    int comboWindowTicks,
    int cooldownTicks,
    double staminaCost,
    double resourceCost,
    double resourceGain,
    double damageMultiplier,
    double healMultiplier,
    int hitCount,
    double staggerDamage,
    boolean grantsSuperArmor,
    int iframeTicks,
    double dashDistance,
    HitboxDef hitbox,
    TelegraphDef telegraph,
    JsonArray effects,
    String vfxId,
    String soundId,
    String animationId,
    JsonObject rawJson
) {
    public record HitboxDef(
        String shape,
        double range,
        double radius,
        double innerRadius,
        double width,
        double angleDeg,
        double projectileSpeed,
        boolean piercing,
        int maxTargets
    ) {
        public static final HitboxDef DEFAULT_MELEE = new HitboxDef(
            "cone", 3.8, 3.8, 0.0, 0.0, 110.0, 0.0, false, 6
        );
    }

    public record TelegraphDef(
        String shape,
        int durationTicks,
        int lockTicksBeforeEnd,
        String dangerLevel,
        String style
    ) {}

    public boolean isMagical() {
        return "magical".equalsIgnoreCase(this.damageType);
    }

    public boolean isHeal() {
        return "heal".equalsIgnoreCase(this.damageType) || this.healMultiplier > 0.0;
    }

    public static RpgSkillData fromJson(String fallbackId, JsonObject obj) {
        String id = RpgJsonUtil.str(obj, "id", fallbackId);
        HitboxDef hitbox = HitboxDef.DEFAULT_MELEE;
        if (obj.has("hitbox") && obj.get("hitbox").isJsonObject()) {
            JsonObject hb = obj.getAsJsonObject("hitbox");
            hitbox = new HitboxDef(
                RpgJsonUtil.str(hb, "shape", "cone"),
                RpgJsonUtil.dbl(hb, "range", 3.8),
                RpgJsonUtil.dbl(hb, "radius", 3.8),
                RpgJsonUtil.dbl(hb, "inner_radius", 0.0),
                RpgJsonUtil.dbl(hb, "width", 1.5),
                RpgJsonUtil.dbl(hb, "angle_deg", 110.0),
                RpgJsonUtil.dbl(hb, "projectile_speed", 0.0),
                RpgJsonUtil.bool(hb, "piercing", false),
                RpgJsonUtil.integer(hb, "max_targets", 8)
            );
        }

        TelegraphDef telegraph = null;
        if (obj.has("telegraph") && obj.get("telegraph").isJsonObject()) {
            JsonObject tg = obj.getAsJsonObject("telegraph");
            telegraph = new TelegraphDef(
                RpgJsonUtil.str(tg, "shape", "circle"),
                RpgJsonUtil.integer(tg, "duration_ticks", 30),
                RpgJsonUtil.integer(tg, "lock_ticks_before_end", 0),
                RpgJsonUtil.str(tg, "danger_level", "normal"),
                RpgJsonUtil.str(tg, "style", "western_rune")
            );
        }

        JsonArray effects = (obj.has("effects") && obj.get("effects").isJsonArray())
            ? obj.getAsJsonArray("effects").deepCopy()
            : new JsonArray();

        return new RpgSkillData(
            id,
            RpgJsonUtil.str(obj, "owner_type", "player"),
            RpgJsonUtil.str(obj, "branch_id", ""),
            RpgJsonUtil.str(obj, "slot_type", "active_z"),
            RpgJsonUtil.integer(obj, "unlock_level", 1),
            RpgJsonUtil.str(obj, "name_key", "realmbridge.skill." + id + ".name"),
            RpgJsonUtil.str(obj, "desc_key", "realmbridge.skill." + id + ".desc"),
            RpgJsonUtil.str(obj, "icon", "skill_" + id),
            RpgJsonUtil.str(obj, "system", "western"),
            RpgElement.fromId(RpgJsonUtil.str(obj, "element", "physical")),
            RpgJsonUtil.str(obj, "damage_type", "physical"),
            RpgJsonUtil.str(obj, "cast_type", "instant"),
            RpgJsonUtil.integer(obj, "windup_ticks", 0),
            RpgJsonUtil.integer(obj, "active_ticks", 4),
            RpgJsonUtil.integer(obj, "recovery_ticks", 6),
            RpgJsonUtil.bool(obj, "dodge_cancelable", true),
            RpgJsonUtil.integer(obj, "combo_window_ticks", 24),
            RpgJsonUtil.integer(obj, "cooldown_ticks", 0),
            RpgJsonUtil.dbl(obj, "stamina_cost", 0.0),
            RpgJsonUtil.dbl(obj, "resource_cost", 0.0),
            RpgJsonUtil.dbl(obj, "resource_gain", 0.0),
            RpgJsonUtil.dbl(obj, "damage_multiplier", 1.0),
            RpgJsonUtil.dbl(obj, "heal_multiplier", 0.0),
            Math.max(1, RpgJsonUtil.integer(obj, "hit_count", 1)),
            RpgJsonUtil.dbl(obj, "stagger_damage", 10.0),
            RpgJsonUtil.bool(obj, "grants_super_armor", false),
            RpgJsonUtil.integer(obj, "iframe_ticks", 0),
            RpgJsonUtil.dbl(obj, "dash_distance", 0.0),
            hitbox,
            telegraph,
            effects,
            RpgJsonUtil.str(obj, "vfx_id", ""),
            RpgJsonUtil.str(obj, "sound_id", ""),
            RpgJsonUtil.str(obj, "animation_id", ""),
            obj.deepCopy()
        );
    }
}
