package com.realmbridge.rpg.common.data;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;

/**
 * Data-driven mob, boss, loot, dungeon, region, NPC, dialogue, and quest definitions
 * aligned 1:1 with docs/09-datapack-schema.md §2.7-§2.15.
 * Each record preserves {@code rawJson} for Wave 2 systems to read specialized sub-blocks seamlessly.
 */
public final class RpgWorldModels {
    private RpgWorldModels() {}

    public record MobData(
        String id,
        String nameKey,
        String system,
        String tier,
        String modelArchetype,
        String entityModelId,
        RpgElement element,
        int baseLevel,
        Map<RpgStatKey, Double> baseStats,
        double toughness,
        double aggroRadius,
        double leashRadius,
        List<String> fixedAffixes,
        List<String> skillIds,
        int xpReward,
        String lootTableId,
        JsonObject rawJson
    ) {
        public static MobData fromJson(String fallbackId, JsonObject obj) {
            String id = RpgJsonUtil.str(obj, "id", fallbackId);
            double toughness = 0.0;
            if (obj.has("base_stats") && obj.get("base_stats").isJsonObject()) {
                toughness = RpgJsonUtil.dbl(obj.getAsJsonObject("base_stats"), "toughness", 0.0);
            }
            return new MobData(
                id,
                RpgJsonUtil.str(obj, "name_key", "realmbridge.mob." + id + ".name"),
                RpgJsonUtil.str(obj, "system", "western"),
                RpgJsonUtil.str(obj, "tier", "normal"),
                RpgJsonUtil.str(obj, "model_archetype", "humanoid"),
                RpgJsonUtil.str(obj, "entity_model_id", id),
                RpgElement.fromId(RpgJsonUtil.str(obj, "element", "physical")),
                RpgJsonUtil.integer(obj, "base_level", 1),
                RpgJsonUtil.statMap(obj, "base_stats"),
                toughness,
                RpgJsonUtil.dbl(obj, "aggro_radius", 16.0),
                RpgJsonUtil.dbl(obj, "leash_radius", 28.0),
                RpgJsonUtil.strList(obj, "fixed_affixes"),
                RpgJsonUtil.strList(obj, "skill_ids"),
                RpgJsonUtil.integer(obj, "xp_reward", 10),
                RpgJsonUtil.str(obj, "loot_table_id", ""),
                obj.deepCopy()
            );
        }
    }

    public record EliteAffixData(
        String id,
        String nameKey,
        String descKey,
        String flavor,
        RpgElement element,
        String colorHex,
        String triggerType,
        int intervalTicks,
        double hpThreshold,
        String vfxId,
        JsonObject rawJson
    ) {
        public static EliteAffixData fromJson(String fallbackId, JsonObject obj) {
            String id = RpgJsonUtil.str(obj, "id", fallbackId);
            return new EliteAffixData(
                id,
                RpgJsonUtil.str(obj, "name_key", "realmbridge.elite_affix." + id + ".name"),
                RpgJsonUtil.str(obj, "desc_key", "realmbridge.elite_affix." + id + ".desc"),
                RpgJsonUtil.str(obj, "flavor", "universal"),
                RpgElement.fromId(RpgJsonUtil.str(obj, "element", "physical")),
                RpgJsonUtil.str(obj, "color_hex", "#FFAA00"),
                RpgJsonUtil.str(obj, "trigger_type", "periodic"),
                RpgJsonUtil.integer(obj, "interval_ticks", 120),
                RpgJsonUtil.dbl(obj, "hp_threshold", 0.0),
                RpgJsonUtil.str(obj, "vfx_id", ""),
                obj.deepCopy()
            );
        }
    }

    public record BossData(
        String id,
        String nameKey,
        String titleKey,
        String system,
        String entityModelId,
        String emissiveTexture,
        double hitboxWidth,
        double hitboxHeight,
        boolean usesPartEntities,
        List<String> partSockets,
        String encounterType,
        boolean dynamicParticipantScaling,
        int xpReward,
        JsonObject rawJson
    ) {
        public static BossData fromJson(String fallbackId, JsonObject obj) {
            String id = RpgJsonUtil.str(obj, "id", fallbackId);
            return new BossData(
                id,
                RpgJsonUtil.str(obj, "name_key", "realmbridge.boss." + id + ".name"),
                RpgJsonUtil.str(obj, "title_key", "realmbridge.boss." + id + ".title"),
                RpgJsonUtil.str(obj, "system", "western"),
                RpgJsonUtil.str(obj, "entity_model_id", id),
                RpgJsonUtil.str(obj, "emissive_texture", ""),
                RpgJsonUtil.dbl(obj, "hitbox_width", 1.5),
                RpgJsonUtil.dbl(obj, "hitbox_height", 3.8),
                RpgJsonUtil.bool(obj, "uses_part_entities", false),
                RpgJsonUtil.strList(obj, "part_sockets"),
                RpgJsonUtil.str(obj, "encounter_type", "dungeon_boss"),
                RpgJsonUtil.bool(obj, "dynamic_participant_scaling", false),
                RpgJsonUtil.integer(obj, "xp_reward", 500),
                obj.deepCopy()
            );
        }
    }

    public record LootTableData(
        String id,
        boolean personalLoot,
        double smartWeaponClassBias,
        JsonObject rawJson
    ) {
        public static LootTableData fromJson(String fallbackId, JsonObject obj) {
            return new LootTableData(
                RpgJsonUtil.str(obj, "id", fallbackId),
                RpgJsonUtil.bool(obj, "personal_loot", true),
                RpgJsonUtil.dbl(obj, "smart_weapon_class_bias", 0.70),
                obj.deepCopy()
            );
        }
    }

    public record DungeonData(
        String id,
        String nameKey,
        String descKey,
        String system,
        String structureTemplate,
        int slotSize,
        int slotStride,
        String entryRegionId,
        int targetDurationTicks,
        int timeLimitTicks,
        JsonObject rawJson
    ) {
        public static DungeonData fromJson(String fallbackId, JsonObject obj) {
            String id = RpgJsonUtil.str(obj, "id", fallbackId);
            return new DungeonData(
                id,
                RpgJsonUtil.str(obj, "name_key", "realmbridge.dungeon." + id + ".name"),
                RpgJsonUtil.str(obj, "desc_key", "realmbridge.dungeon." + id + ".desc"),
                RpgJsonUtil.str(obj, "system", "western"),
                RpgJsonUtil.str(obj, "structure_template", ""),
                RpgJsonUtil.integer(obj, "slot_size", 256),
                RpgJsonUtil.integer(obj, "slot_stride", 1024),
                RpgJsonUtil.str(obj, "entry_region_id", ""),
                RpgJsonUtil.integer(obj, "target_duration_ticks", 14400),
                RpgJsonUtil.integer(obj, "time_limit_ticks", 36000),
                obj.deepCopy()
            );
        }
    }

    public record RegionData(
        String id,
        String nameKey,
        String descKey,
        String system,
        String regionType,
        String dimension,
        int minLevel,
        int maxLevel,
        JsonObject rawJson
    ) {
        public static RegionData fromJson(String fallbackId, JsonObject obj) {
            String id = RpgJsonUtil.str(obj, "id", fallbackId);
            int minLv = 1;
            int maxLv = 30;
            if (obj.has("level_range") && obj.get("level_range").isJsonObject()) {
                JsonObject lr = obj.getAsJsonObject("level_range");
                minLv = RpgJsonUtil.integer(lr, "min", 1);
                maxLv = RpgJsonUtil.integer(lr, "max", 30);
            }
            return new RegionData(
                id,
                RpgJsonUtil.str(obj, "name_key", "realmbridge.region." + id + ".name"),
                RpgJsonUtil.str(obj, "desc_key", "realmbridge.region." + id + ".desc"),
                RpgJsonUtil.str(obj, "system", "hybrid"),
                RpgJsonUtil.str(obj, "region_type", "wild_zone"),
                RpgJsonUtil.str(obj, "dimension", "minecraft:overworld"),
                minLv,
                maxLv,
                obj.deepCopy()
            );
        }
    }

    public record NpcProfileData(
        String id,
        String nameKey,
        String titleKey,
        String system,
        String role,
        String regionId,
        String dialogueId,
        List<String> services,
        JsonObject rawJson
    ) {
        public static NpcProfileData fromJson(String fallbackId, JsonObject obj) {
            String id = RpgJsonUtil.str(obj, "id", fallbackId);
            return new NpcProfileData(
                id,
                RpgJsonUtil.str(obj, "name_key", "realmbridge.npc." + id + ".name"),
                RpgJsonUtil.str(obj, "title_key", "realmbridge.npc." + id + ".title"),
                RpgJsonUtil.str(obj, "system", "hybrid"),
                RpgJsonUtil.str(obj, "role", "guide"),
                RpgJsonUtil.str(obj, "region_id", ""),
                RpgJsonUtil.str(obj, "dialogue_id", ""),
                RpgJsonUtil.strList(obj, "services"),
                obj.deepCopy()
            );
        }
    }

    public record DialogueData(
        String id,
        String npcId,
        String entryNodeId,
        JsonObject rawJson
    ) {
        public static DialogueData fromJson(String fallbackId, JsonObject obj) {
            return new DialogueData(
                RpgJsonUtil.str(obj, "id", fallbackId),
                RpgJsonUtil.str(obj, "npc_id", ""),
                RpgJsonUtil.str(obj, "entry_node_id", "root"),
                obj.deepCopy()
            );
        }
    }

    public record QuestData(
        String id,
        String questType,
        int chapter,
        String nameKey,
        String descKey,
        String summaryKey,
        String regionId,
        String giverNpcId,
        String turnInNpcId,
        int requiredLevel,
        int maxLevel,
        List<String> prereqQuestIds,
        boolean repeatable,
        boolean soloCompletable,
        JsonObject rawJson
    ) {
        public static QuestData fromJson(String fallbackId, JsonObject obj) {
            String id = RpgJsonUtil.str(obj, "id", fallbackId);
            return new QuestData(
                id,
                RpgJsonUtil.str(obj, "quest_type", "main"),
                RpgJsonUtil.integer(obj, "chapter", 0),
                RpgJsonUtil.str(obj, "name_key", "realmbridge.quest." + id + ".name"),
                RpgJsonUtil.str(obj, "desc_key", "realmbridge.quest." + id + ".desc"),
                RpgJsonUtil.str(obj, "summary_key", "realmbridge.quest." + id + ".summary"),
                RpgJsonUtil.str(obj, "region_id", ""),
                RpgJsonUtil.str(obj, "giver_npc_id", ""),
                RpgJsonUtil.str(obj, "turn_in_npc_id", ""),
                RpgJsonUtil.integer(obj, "required_level", 1),
                RpgJsonUtil.integer(obj, "max_level", 30),
                RpgJsonUtil.strList(obj, "prereq_quest_ids"),
                RpgJsonUtil.bool(obj, "repeatable", false),
                RpgJsonUtil.bool(obj, "solo_completable", true),
                obj.deepCopy()
            );
        }
    }
}
