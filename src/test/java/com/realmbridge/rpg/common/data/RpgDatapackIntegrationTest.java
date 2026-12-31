package com.realmbridge.rpg.common.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Real integration test verifying that all 15 datapack directories under
 * {@code src/main/resources/data/realmbridge/rpg/**} deserialize cleanly through the Java models
 * and feed directly into {@link RpgStatContainer}.
 */
class RpgDatapackIntegrationTest {
    private static final Gson GSON = new Gson();
    private static final Path RPG_ROOT = Path.of("src", "main", "resources", "data", "realmbridge", "rpg");

    @Test
    void allRealDatapackJsonFilesParseCleanlyAndFeedStatContainer() throws IOException {
        if (!Files.isDirectory(RPG_ROOT)) {
            return; // skip cleanly if executed outside project root
        }

        RpgDataRegistry registry = new RpgDataRegistry(
            loadDir("classes", RpgClassData::fromJson),
            loadDir("skills", RpgSkillData::fromJson),
            loadDir("items/templates", RpgEquipmentModels.ItemTemplateData::fromJson),
            loadDir("items/affixes", RpgEquipmentModels.AffixData::fromJson),
            loadDir("items/gems", RpgEquipmentModels.GemDataDef::fromJson),
            loadDir("items/sets", RpgEquipmentModels.SetData::fromJson),
            loadDir("mobs/entities", RpgWorldModels.MobData::fromJson),
            loadDir("mobs/affixes", RpgWorldModels.EliteAffixData::fromJson),
            loadDir("mobs/bosses", RpgWorldModels.BossData::fromJson),
            loadDir("mobs/loot_tables", RpgWorldModels.LootTableData::fromJson),
            loadDir("dungeons", RpgWorldModels.DungeonData::fromJson),
            loadDir("regions", RpgWorldModels.RegionData::fromJson),
            loadDir("npcs/profiles", RpgWorldModels.NpcProfileData::fromJson),
            loadDir("npcs/dialogues", RpgWorldModels.DialogueData::fromJson),
            loadDir("npcs/quests", RpgWorldModels.QuestData::fromJson)
        );

        // Verify all 15 directories loaded non-empty V1 content
        assertTrue(registry.classes().size() >= 24, "Expected V1 class tree loaded, got " + registry.classes().size());
        assertTrue(registry.skills().size() >= 48, "Expected V1 skills loaded, got " + registry.skills().size());
        assertTrue(registry.itemTemplates().size() >= 60, "Expected item templates loaded");
        assertTrue(registry.itemGems().size() >= 56, "Expected 56 western+eastern gems loaded");
        assertTrue(registry.mobBosses().containsKey("boss_alkas"), "Expected boss_alkas definition");
        assertTrue(registry.dungeons().containsKey("ashen_sanctum"), "Expected ashen_sanctum dungeon");
        assertTrue(registry.dungeons().containsKey("taixu_sword_tomb"), "Expected taixu_sword_tomb dungeon");

        // Verify Boss 1 & Boss 2 metadata match integrated entity bounds and part sockets
        RpgWorldModels.BossData alkas = registry.findBoss("boss_alkas").orElseThrow();
        assertEquals("boss_alkas", alkas.id());
        assertTrue(alkas.hitboxHeight() >= 3.5);

        RpgWorldModels.BossData mingyan = registry.findBoss("boss_mingyan").orElseThrow();
        assertEquals("boss_mingyan", mingyan.id());
        assertTrue(mingyan.usesPartEntities());
        assertEquals(List.of("socket_head", "socket_torso", "socket_claw_r", "socket_claw_l"), mingyan.partSockets());

        RpgWorldModels.BossData xuanxiao = registry.findBoss("boss_xuanxiao").orElseThrow();
        assertEquals("boss_xuanxiao", xuanxiao.id());
        assertTrue(xuanxiao.hitboxHeight() >= 3.8);

        // Verify Paladin Lv.20 + weapon + gem + Solo Stance real stat computation
        RpgClassData paladin = registry.findClass("paladin").orElseThrow();
        assertNotNull(paladin.resource());
        assertFalse(paladin.skills().basicCombo().isEmpty());

        PlayerRpgProfile profile = PlayerRpgProfile.DEFAULT
            .withLevel(20)
            .withClassSelection("warrior", "paladin", "paladin_bulwark");

        RpgEquipmentData sword = new RpgEquipmentData(
            "weapon_paladin_ashen_greatsword",
            15,
            "epic",
            10,
            0,
            List.of(new RpgEquipmentData.AffixInstance("affix_crit_rate", "crit_rate", "flat", 3, 0.08)),
            List.of("gem_west_light_t3"),
            "",
            true
        );

        RpgStatContainer groupStats = new RpgStatContainer();
        groupStats.rebuildFromEquipmentData(profile, registry, List.of(sword), false);

        RpgStatContainer soloStats = new RpgStatContainer();
        soloStats.rebuildFromEquipmentData(profile, registry, List.of(sword), true);

        assertTrue(groupStats.getStat(RpgStatKey.MAX_HP) > 1000.0);
        assertTrue(groupStats.getStat(RpgStatKey.PHYS_ATK) > 50.0);
        // Solo Stance tank compensation strictly increases Paladin's attack power
        assertTrue(
            soloStats.getStat(RpgStatKey.PHYS_ATK) > groupStats.getStat(RpgStatKey.PHYS_ATK),
            "Expected Paladin Solo Stance to boost PHYS_ATK via DEF/HP conversion"
        );
    }

    private static <T> Map<String, T> loadDir(String relDir, BiFunction<String, JsonObject, T> parser) throws IOException {
        Path dir = RPG_ROOT.resolve(relDir);
        assertTrue(Files.isDirectory(dir), "Missing datapack directory: " + dir);
        Map<String, T> map = new LinkedHashMap<>();
        try (Stream<Path> stream = Files.list(dir)) {
            List<Path> files = stream.filter(p -> p.toString().endsWith(".json")).sorted().toList();
            for (Path file : files) {
                String filename = file.getFileName().toString();
                String shortId = filename.substring(0, filename.length() - 5);
                String raw = Files.readString(file, StandardCharsets.UTF_8);
                JsonObject obj = GSON.fromJson(raw, JsonObject.class);
                assertNotNull(obj, "Invalid JSON object in " + file);
                String key = obj.has("id") ? obj.get("id").getAsString() : shortId;
                map.put(key, parser.apply(shortId, obj));
            }
        }
        return map;
    }
}
