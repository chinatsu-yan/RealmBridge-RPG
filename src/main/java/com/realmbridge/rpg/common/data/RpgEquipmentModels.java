package com.realmbridge.rpg.common.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Data-driven equipment, affix, gem, and set schemas aligned with docs/09-datapack-schema.md §2.3-§2.6.
 */
public final class RpgEquipmentModels {
    private RpgEquipmentModels() {}

    public record ItemTemplateData(
        String id,
        String category,
        String slot,
        String system,
        String nameKey,
        String descKey,
        String itemModel,
        String weaponType,
        String offhandType,
        String armorWeight,
        int requiredLevel,
        int itemLevel,
        String requiredBranch,
        RpgRarity baseRarity,
        String bindType,
        Map<RpgStatKey, Double> baseStats,
        List<String> affixPoolTags,
        String setId,
        int sellPriceGold,
        int stackSize,
        JsonObject rawJson
    ) {
        public static ItemTemplateData fromJson(String fallbackId, JsonObject obj) {
            String id = RpgJsonUtil.str(obj, "id", fallbackId);
            return new ItemTemplateData(
                id,
                RpgJsonUtil.str(obj, "category", "material"),
                RpgJsonUtil.str(obj, "slot", "none"),
                RpgJsonUtil.str(obj, "system", "universal"),
                RpgJsonUtil.str(obj, "name_key", "realmbridge.item." + id + ".name"),
                RpgJsonUtil.str(obj, "desc_key", "realmbridge.item." + id + ".desc"),
                RpgJsonUtil.str(obj, "item_model", id),
                RpgJsonUtil.str(obj, "weapon_type", ""),
                RpgJsonUtil.str(obj, "offhand_type", ""),
                RpgJsonUtil.str(obj, "armor_weight", "none"),
                RpgJsonUtil.integer(obj, "required_level", 1),
                RpgJsonUtil.integer(obj, "item_level", 1),
                RpgJsonUtil.str(obj, "required_branch", ""),
                RpgRarity.fromId(RpgJsonUtil.str(obj, "base_rarity", "common")),
                RpgJsonUtil.str(obj, "bind_type", "none"),
                RpgJsonUtil.statMap(obj, "base_stats"),
                RpgJsonUtil.strList(obj, "affix_pool_tags"),
                RpgJsonUtil.str(obj, "set_id", ""),
                RpgJsonUtil.integer(obj, "sell_price_gold", 0),
                RpgJsonUtil.integer(obj, "stack_size", 1),
                obj.deepCopy()
            );
        }
    }

    public record AffixTier(int tier, int minIlvl, int maxIlvl, int weight, double minValue, double maxValue) {}

    public record AffixData(
        String id,
        String nameKey,
        RpgStatKey statKey,
        String operation,
        List<String> allowedSlots,
        Map<String, Integer> slotWeights,
        List<AffixTier> tiers,
        JsonObject rawJson
    ) {
        public static AffixData fromJson(String fallbackId, JsonObject obj) {
            String id = RpgJsonUtil.str(obj, "id", fallbackId);
            RpgStatKey statKey = RpgStatKey.fromKey(RpgJsonUtil.str(obj, "stat_key", "phys_atk"))
                .orElse(RpgStatKey.PHYS_ATK);

            Map<String, Integer> weights = new LinkedHashMap<>();
            if (obj.has("slot_weights") && obj.get("slot_weights").isJsonObject()) {
                JsonObject wObj = obj.getAsJsonObject("slot_weights");
                for (String key : wObj.keySet()) {
                    weights.put(key, RpgJsonUtil.integer(wObj, key, 1));
                }
            }

            List<AffixTier> tiers = new ArrayList<>();
            if (obj.has("tiers") && obj.get("tiers").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("tiers")) {
                    if (el.isJsonObject()) {
                        JsonObject t = el.getAsJsonObject();
                        tiers.add(new AffixTier(
                            RpgJsonUtil.integer(t, "tier", 1),
                            RpgJsonUtil.integer(t, "min_ilvl", 1),
                            RpgJsonUtil.integer(t, "max_ilvl", 30),
                            RpgJsonUtil.integer(t, "weight", 10),
                            RpgJsonUtil.dbl(t, "min_value", 0.0),
                            RpgJsonUtil.dbl(t, "max_value", 0.0)
                        ));
                    }
                }
            }

            return new AffixData(
                id,
                RpgJsonUtil.str(obj, "name_key", "realmbridge.affix." + id + ".name"),
                statKey,
                RpgJsonUtil.str(obj, "operation", "flat"),
                RpgJsonUtil.strList(obj, "allowed_slots"),
                Collections.unmodifiableMap(weights),
                List.copyOf(tiers),
                obj.deepCopy()
            );
        }
    }

    public record GemDataDef(
        String id,
        String nameKey,
        String descKey,
        String itemModel,
        String system,
        RpgElement element,
        int tier,
        RpgRarity rarity,
        Map<RpgStatKey, Double> stats,
        int upgradeCostCount,
        int upgradeCostGold,
        String upgradeResultId,
        int unsocketCostGold,
        JsonObject rawJson
    ) {
        public static GemDataDef fromJson(String fallbackId, JsonObject obj) {
            String id = RpgJsonUtil.str(obj, "id", fallbackId);
            return new GemDataDef(
                id,
                RpgJsonUtil.str(obj, "name_key", "realmbridge.gem." + id + ".name"),
                RpgJsonUtil.str(obj, "desc_key", "realmbridge.gem." + id + ".desc"),
                RpgJsonUtil.str(obj, "item_model", id),
                RpgJsonUtil.str(obj, "system", "western"),
                RpgElement.fromId(RpgJsonUtil.str(obj, "element", "fire")),
                RpgJsonUtil.integer(obj, "tier", 1),
                RpgRarity.fromId(RpgJsonUtil.str(obj, "rarity", "common")),
                RpgJsonUtil.statMap(obj, "stats"),
                RpgJsonUtil.integer(obj, "upgrade_cost_count", 0),
                RpgJsonUtil.integer(obj, "upgrade_cost_gold", 0),
                RpgJsonUtil.str(obj, "upgrade_result_id", ""),
                RpgJsonUtil.integer(obj, "unsocket_cost_gold", 0),
                obj.deepCopy()
            );
        }
    }

    public record SetBonus(
        int requiredPieces,
        String descKey,
        Map<RpgStatKey, Double> stats,
        JsonObject procEffect
    ) {}

    public record SetData(
        String id,
        String nameKey,
        String descKey,
        String system,
        List<String> pieceTemplateIds,
        List<SetBonus> bonuses,
        JsonObject rawJson
    ) {
        public static SetData fromJson(String fallbackId, JsonObject obj) {
            String id = RpgJsonUtil.str(obj, "id", fallbackId);
            List<SetBonus> bonuses = new ArrayList<>();
            if (obj.has("bonuses") && obj.get("bonuses").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("bonuses")) {
                    if (el.isJsonObject()) {
                        JsonObject b = el.getAsJsonObject();
                        JsonObject proc = b.has("proc_effect") && b.get("proc_effect").isJsonObject()
                            ? b.getAsJsonObject("proc_effect").deepCopy()
                            : null;
                        bonuses.add(new SetBonus(
                            RpgJsonUtil.integer(b, "required_pieces", 2),
                            RpgJsonUtil.str(b, "desc_key", ""),
                            RpgJsonUtil.statMap(b, "stats"),
                            proc
                        ));
                    }
                }
            }
            return new SetData(
                id,
                RpgJsonUtil.str(obj, "name_key", "realmbridge.set." + id + ".name"),
                RpgJsonUtil.str(obj, "desc_key", "realmbridge.set." + id + ".desc"),
                RpgJsonUtil.str(obj, "system", "western"),
                RpgJsonUtil.strList(obj, "piece_template_ids"),
                List.copyOf(bonuses),
                obj.deepCopy()
            );
        }
    }
}
