package com.realmbridge.rpg.common.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Data-driven 3-tier class definition aligned 1:1 with docs/09-datapack-schema.md §2.1
 * (data/realmbridge/rpg/classes/*.json).
 */
public record RpgClassData(
    String id,
    String layer,
    String system,
    boolean enabledInV1,
    int unlockLevel,
    String parentId,
    String nameKey,
    String descKey,
    String icon,
    String role,
    RpgElement primaryElement,
    List<String> allowedWeaponTypes,
    List<String> allowedOffhandTypes,
    List<String> allowedArmorWeights,
    List<String> branchIds,
    List<String> specializationIds,
    Map<RpgStatKey, Double> baseStatsLv1,
    Map<RpgStatKey, Double> growthPerLevel,
    Map<String, Map<RpgStatKey, Double>> tierMilestoneBonuses,
    Map<RpgStatKey, Double> statBonuses,
    ResourceDef resource,
    SkillLoadout skills,
    SoloStanceDef soloStance,
    JsonObject rawJson
) {
    public record ResourceDef(
        String id,
        String nameKey,
        String colorHex,
        double maxValue,
        double initialValue,
        double regenPerSecCombat,
        double regenPerSecIdle,
        int decayDelayTicks,
        List<Double> gainOnBasicHit,
        double gainOnPerfectDodge
    ) {
        public static final ResourceDef DEFAULT = new ResourceDef(
            "spirit", "realmbridge.resource.spirit.name", "#67E8F9",
            100.0, 0.0, 2.0, -2.0, 100, List.of(8.0, 10.0, 16.0), 18.0
        );
    }

    public record SkillLoadout(
        List<String> basicCombo,
        String slotZ,
        String slotX,
        String slotC,
        String slotV,
        String slotR
    ) {
        public static final SkillLoadout EMPTY = new SkillLoadout(List.of(), "", "", "", "", "");

        public String slotByIndex(int slotIndex) {
            return switch (slotIndex) {
                case 0 -> this.slotZ;
                case 1 -> this.slotX;
                case 2 -> this.slotC;
                case 3 -> this.slotV;
                case 4 -> this.slotR;
                default -> "";
            };
        }
    }

    public record StatConversion(
        RpgStatKey fromStat,
        RpgStatKey toStat,
        double ratio
    ) {}

    public record SoloStanceDef(
        boolean enabled,
        double detectRadiusBlocks,
        List<StatConversion> statConversions,
        Map<RpgStatKey, Double> flatBonuses,
        double tauntAoeDamageMult,
        double healToDamageRatio,
        double perfectDodgeStaminaBonus,
        double perfectDodgeResourceBonus
    ) {
        public static final SoloStanceDef DEFAULT = new SoloStanceDef(
            true, 48.0, List.of(), Map.of(), 1.0, 0.0, 10.0, 10.0
        );
    }

    public static RpgClassData fromJson(String fallbackId, JsonObject obj) {
        String id = RpgJsonUtil.str(obj, "id", fallbackId);
        String layer = RpgJsonUtil.str(obj, "layer", "archetype");
        String system = RpgJsonUtil.str(obj, "system", "western");
        boolean enabledInV1 = RpgJsonUtil.bool(obj, "enabled_in_v1", true);
        int unlockLevel = RpgJsonUtil.integer(obj, "unlock_level", 1);
        String parentId = RpgJsonUtil.str(obj, "parent_id", "");
        String nameKey = RpgJsonUtil.str(obj, "name_key", "realmbridge.class." + id + ".name");
        String descKey = RpgJsonUtil.str(obj, "desc_key", "realmbridge.class." + id + ".desc");
        String icon = RpgJsonUtil.str(obj, "icon", "class_" + id);
        String role = RpgJsonUtil.str(obj, "role", "melee_dps");
        RpgElement primaryElement = RpgElement.fromId(RpgJsonUtil.str(obj, "primary_element", "physical"));

        List<String> weaponTypes = RpgJsonUtil.strList(obj, "allowed_weapon_types");
        List<String> offhandTypes = RpgJsonUtil.strList(obj, "allowed_offhand_types");
        List<String> armorWeights = RpgJsonUtil.strList(obj, "allowed_armor_weights");
        List<String> branchIds = RpgJsonUtil.strList(obj, "branch_ids");
        List<String> specIds = RpgJsonUtil.strList(obj, "specialization_ids");

        Map<RpgStatKey, Double> baseStatsLv1 = RpgJsonUtil.statMap(obj, "base_stats_lv1");
        Map<RpgStatKey, Double> growthPerLevel = RpgJsonUtil.statMap(obj, "growth_per_level");
        Map<RpgStatKey, Double> statBonuses = RpgJsonUtil.statMap(obj, "stat_bonuses");

        Map<String, Map<RpgStatKey, Double>> milestones = new LinkedHashMap<>();
        if (obj.has("tier_milestone_bonuses") && obj.get("tier_milestone_bonuses").isJsonObject()) {
            JsonObject mObj = obj.getAsJsonObject("tier_milestone_bonuses");
            for (String key : mObj.keySet()) {
                if (mObj.get(key).isJsonObject()) {
                    milestones.put(key, RpgJsonUtil.parseStatObject(mObj.getAsJsonObject(key)));
                }
            }
        }

        ResourceDef resource = parseResource(obj.has("resource") && obj.get("resource").isJsonObject()
            ? obj.getAsJsonObject("resource") : null);
        SkillLoadout skills = parseSkills(obj.has("skills") && obj.get("skills").isJsonObject()
            ? obj.getAsJsonObject("skills") : null);
        SoloStanceDef soloStance = parseSoloStance(obj.has("solo_stance") && obj.get("solo_stance").isJsonObject()
            ? obj.getAsJsonObject("solo_stance") : null);

        return new RpgClassData(
            id, layer, system, enabledInV1, unlockLevel, parentId, nameKey, descKey, icon, role,
            primaryElement, weaponTypes, offhandTypes, armorWeights, branchIds, specIds,
            baseStatsLv1, growthPerLevel, Collections.unmodifiableMap(milestones), statBonuses,
            resource, skills, soloStance, obj.deepCopy()
        );
    }

    private static ResourceDef parseResource(JsonObject res) {
        if (res == null) {
            return null;
        }
        List<Double> gainBasic = new ArrayList<>();
        if (res.has("gain_on_basic_hit") && res.get("gain_on_basic_hit").isJsonArray()) {
            for (JsonElement el : res.getAsJsonArray("gain_on_basic_hit")) {
                if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
                    gainBasic.add(el.getAsDouble());
                }
            }
        }
        if (gainBasic.isEmpty()) {
            gainBasic = List.of(8.0, 10.0, 16.0);
        }
        return new ResourceDef(
            RpgJsonUtil.str(res, "id", "spirit"),
            RpgJsonUtil.str(res, "name_key", "realmbridge.resource.spirit.name"),
            RpgJsonUtil.str(res, "color_hex", "#67E8F9"),
            RpgJsonUtil.dbl(res, "max_value", 100.0),
            RpgJsonUtil.dbl(res, "initial_value", 0.0),
            RpgJsonUtil.dbl(res, "regen_per_sec_combat", 2.0),
            RpgJsonUtil.dbl(res, "regen_per_sec_idle", -2.0),
            RpgJsonUtil.integer(res, "decay_delay_ticks", 100),
            List.copyOf(gainBasic),
            RpgJsonUtil.dbl(res, "gain_on_perfect_dodge", 18.0)
        );
    }

    private static SkillLoadout parseSkills(JsonObject sk) {
        if (sk == null) {
            return SkillLoadout.EMPTY;
        }
        return new SkillLoadout(
            RpgJsonUtil.strList(sk, "basic_combo"),
            RpgJsonUtil.str(sk, "slot_z", ""),
            RpgJsonUtil.str(sk, "slot_x", ""),
            RpgJsonUtil.str(sk, "slot_c", ""),
            RpgJsonUtil.str(sk, "slot_v", ""),
            RpgJsonUtil.str(sk, "slot_r", "")
        );
    }

    private static SoloStanceDef parseSoloStance(JsonObject ss) {
        if (ss == null) {
            return null;
        }
        List<StatConversion> conversions = new ArrayList<>();
        if (ss.has("stat_conversions") && ss.get("stat_conversions").isJsonArray()) {
            JsonArray arr = ss.getAsJsonArray("stat_conversions");
            for (JsonElement el : arr) {
                if (el.isJsonObject()) {
                    JsonObject cObj = el.getAsJsonObject();
                    var from = RpgStatKey.fromKey(RpgJsonUtil.str(cObj, "from_stat", ""));
                    var to = RpgStatKey.fromKey(RpgJsonUtil.str(cObj, "to_stat", ""));
                    double ratio = RpgJsonUtil.dbl(cObj, "ratio", 0.0);
                    if (from.isPresent() && to.isPresent() && ratio != 0.0) {
                        conversions.add(new StatConversion(from.get(), to.get(), ratio));
                    }
                }
            }
        }
        return new SoloStanceDef(
            RpgJsonUtil.bool(ss, "enabled", true),
            RpgJsonUtil.dbl(ss, "detect_radius_blocks", 48.0),
            List.copyOf(conversions),
            RpgJsonUtil.statMap(ss, "flat_bonuses"),
            RpgJsonUtil.dbl(ss, "taunt_aoe_damage_mult", 1.0),
            RpgJsonUtil.dbl(ss, "heal_to_damage_ratio", 0.0),
            RpgJsonUtil.dbl(ss, "perfect_dodge_stamina_bonus", 10.0),
            RpgJsonUtil.dbl(ss, "perfect_dodge_resource_bonus", 10.0)
        );
    }
}
