package com.realmbridge.rpg.m3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgWorldModels;
import com.realmbridge.rpg.server.mob.PersonalLootManager;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for Personal Loot: 70% Smart Loot class weapon/offhand bias, guaranteed Boss pity tokens,
 * conditional quest item drops, and World-Tick daily double reset rules.
 */
class PersonalLootTest {
    private static final Gson GSON = new Gson();
    private static final Path RPG_ROOT = Path.of("src", "main", "resources", "data", "realmbridge", "rpg");

    @Test
    void smartLootBiasesWeaponsTowardPlayerClassAt70Percent() throws IOException {
        if (!Files.isDirectory(RPG_ROOT)) {
            return;
        }
        RpgDataRegistry registry = loadMiniRegistry();
        RpgWorldModels.LootTableData alkasLoot = registry.mobLootTables().get("loot_boss_alkas_normal");
        assertTrue(alkasLoot != null, "Expected loot_boss_alkas_normal");

        Random rand = new Random(42_026L);
        int samples = 2000;
        int paladinMatched = 0;
        int weaponRolls = 0;

        for (int i = 0; i < samples; i++) {
            PersonalLootManager.LootRollResult res = PersonalLootManager.rollLootPure(
                alkasLoot, registry, "paladin", Set.of(), false, 1.0, rand
            );
            // Pity token is ALWAYS guaranteed (zero empty-run frustration)
            assertEquals("token_ashen_crest", res.pityTokenId());
            assertEquals(3, res.pityTokenCount());
            assertTrue(res.gold() >= 350L && res.gold() <= 520L);

            for (PersonalLootManager.RolledItem item : res.items()) {
                if (item.itemId().startsWith("weapon_") || item.itemId().startsWith("offhand_")) {
                    weaponRolls++;
                    if (item.itemId().contains("_paladin_")) {
                        paladinMatched++;
                    }
                }
            }
        }

        assertEquals(samples, weaponRolls, "Expected 1 guaranteed weapon/offhand roll per Alkas clear");
        double matchRate = (double) paladinMatched / weaponRolls;
        assertTrue(matchRate >= 0.65 && matchRate <= 0.76,
            "Expected ~70% Smart Loot match rate for paladin, got " + matchRate);
    }

    @Test
    void dailyDoubleDoublesGoldAndAddsPityBonusTokens() throws IOException {
        if (!Files.isDirectory(RPG_ROOT)) {
            return;
        }
        RpgDataRegistry registry = loadMiniRegistry();
        RpgWorldModels.LootTableData xuanxiaoHard = registry.mobLootTables().get("loot_boss_xuanxiao_hard");
        assertTrue(xuanxiaoHard != null);

        PersonalLootManager.LootRollResult normalRun = PersonalLootManager.rollLootPure(
            xuanxiaoHard, registry, "blade_duelist", Set.of(), false, 1.0, new Random(7L)
        );
        PersonalLootManager.LootRollResult doubleRun = PersonalLootManager.rollLootPure(
            xuanxiaoHard, registry, "blade_duelist", Set.of(), true, 1.35, new Random(7L)
        );

        assertEquals("token_taixu_token", normalRun.pityTokenId());
        assertEquals(5, normalRun.pityTokenCount());
        assertEquals(10, doubleRun.pityTokenCount(), "Daily double must add daily_bonus_count (+5 -> 10)");
        assertTrue(doubleRun.gold() > normalRun.gold() * 2.0, "Daily double + S-grade 1.35x must exceed 2x base gold");
        assertTrue(doubleRun.dailyDoubleApplied());
    }

    @Test
    void questGuaranteedDropsOnlyTriggerWhenQuestActive() throws IOException {
        if (!Files.isDirectory(RPG_ROOT)) {
            return;
        }
        RpgDataRegistry registry = loadMiniRegistry();
        RpgWorldModels.LootTableData r1 = registry.mobLootTables().get("loot_region1_normal");
        assertTrue(r1 != null);

        boolean droppedWithoutQuest = false;
        boolean droppedWithQuest = false;
        Random rA = new Random(123L);
        Random rB = new Random(123L);

        for (int i = 0; i < 40; i++) {
            var noQuest = PersonalLootManager.rollLootPure(r1, registry, "paladin", Set.of(), false, 1.0, rA);
            for (var item : noQuest.items()) {
                if ("quest_corrupted_wolf_fang".equals(item.itemId())) {
                    droppedWithoutQuest = true;
                }
            }
            var withQuest = PersonalLootManager.rollLootPure(r1, registry, "paladin", Set.of("quest_main_04"), false, 1.0, rB);
            for (var item : withQuest.items()) {
                if ("quest_corrupted_wolf_fang".equals(item.itemId())) {
                    droppedWithQuest = true;
                }
            }
        }
        assertFalse(droppedWithoutQuest, "Quest item must NOT drop when quest is not active");
        assertTrue(droppedWithQuest, "Quest item must drop when quest_main_04 is active");
    }

    @Test
    void dailyDoubleResetsCleanlyOnNewGameDayAndInnRest() {
        PlayerRpgProfile usedAll = new PlayerRpgProfile(
            new PlayerRpgProfile.Basics(15, 0L, 500L, 10, 0, 3, 5L),
            PlayerRpgProfile.ClassProgress.DEFAULT,
            PlayerRpgProfile.FlaskProgress.DEFAULT,
            PlayerRpgProfile.EquipmentExtras.DEFAULT,
            PlayerRpgProfile.QuestState.DEFAULT
        );

        // Same game day: counter preserved
        PlayerRpgProfile sameDay = PersonalLootManager.normalizeDailyReset(usedAll, 5L);
        assertEquals(3, sameDay.basics().dailyDoubleUsed());

        // Next game day: counter reset to 0
        PlayerRpgProfile nextDay = PersonalLootManager.normalizeDailyReset(usedAll, 6L);
        assertEquals(0, nextDay.basics().dailyDoubleUsed());
        assertEquals(6L, nextDay.basics().lastDailyResetEpochDay());

        // Explicit singleplayer rest reset on same day
        PlayerRpgProfile rested = PersonalLootManager.forceResetDailyDouble(usedAll, 5L);
        assertEquals(0, rested.basics().dailyDoubleUsed());
    }

    private static RpgDataRegistry loadMiniRegistry() throws IOException {
        return new RpgDataRegistry(
            loadDir("classes", RpgClassData::fromJson),
            Map.of(),
            loadDir("items/templates", RpgEquipmentModels.ItemTemplateData::fromJson),
            Map.of(),
            loadDir("items/gems", RpgEquipmentModels.GemDataDef::fromJson),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            loadDir("mobs/loot_tables", RpgWorldModels.LootTableData::fromJson),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of()
        );
    }

    private static <T> Map<String, T> loadDir(String relDir, BiFunction<String, JsonObject, T> parser) throws IOException {
        Path dir = RPG_ROOT.resolve(relDir);
        Map<String, T> map = new LinkedHashMap<>();
        try (Stream<Path> stream = Files.list(dir)) {
            for (Path file : stream.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                String name = file.getFileName().toString();
                String shortId = name.substring(0, name.length() - 5);
                JsonObject obj = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), JsonObject.class);
                String key = obj.has("id") ? obj.get("id").getAsString() : shortId;
                map.put(key, parser.apply(shortId, obj));
            }
        }
        return map;
    }
}
