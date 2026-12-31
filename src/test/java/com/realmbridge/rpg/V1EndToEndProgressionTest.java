package com.realmbridge.rpg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgElement;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.data.RpgSkillData;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.data.RpgWorldModels;
import com.realmbridge.rpg.common.math.RpgDamageFormula;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.server.clazz.ClassProgressionService;
import com.realmbridge.rpg.server.item.RpgEquipmentGenerator;
import com.realmbridge.rpg.server.item.SetBonusEvaluator;
import com.realmbridge.rpg.server.mob.MobScalingRules;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * V1.0.0 End-to-End Progression, Solo Boss Balance (TTK &amp; Stagger), and Full Content Coverage Suite.
 * Runs cleanly against the real V1 datapack &amp; bundled asset resources without bootstrapping Minecraft registries.
 */
class V1EndToEndProgressionTest {
    private static final Gson GSON = new Gson();
    private static final Path RPG_ROOT = Path.of("src", "main", "resources", "data", "realmbridge", "rpg");
    private static final Path ASSETS_ROOT = Path.of("src", "main", "resources", "assets", "realmbridge");

    private static final Set<String> VALID_MOB_ARCHETYPES = Set.of(
        "small_agile", "quadruped", "humanoid", "floating_construct", "prop"
    );

    @Test
    void fullSoloWesternAndEasternLv1To30ProgressionWithGearEnhancementAndRiftMixSets() throws IOException {
        if (!Files.isDirectory(RPG_ROOT)) {
            return;
        }
        RpgDataRegistry registry = loadRealDatapack();
        ClassProgressionService progression = ClassProgressionService.getInstance();
        Random rng = new Random(2026_0501L);

        // ---------- 1. Western Solo Path: warrior -> paladin -> paladin_crusader ----------
        PlayerRpgProfile west = PlayerRpgProfile.DEFAULT;
        var wArch = progression.selectArchetype(west, registry, "warrior");
        assertTrue(wArch.success(), "Western warrior archetype selection must succeed");
        west = wArch.updatedProfile();
        assertEquals("western", west.flaskProgress().style());

        // Level 1 -> 10 via real XP curve
        west = levelUpTo(progression, west, 10);
        assertEquals(10, west.level());
        var wBranch = progression.selectBranch(west, registry, "paladin");
        assertTrue(wBranch.success(), "Lv.10 paladin branch must unlock");
        west = wBranch.updatedProfile();

        // Level 10 -> 20 -> unlock paladin_crusader specialization
        west = levelUpTo(progression, west, 20);
        var wSpec = progression.selectSpecialization(west, registry, "paladin_crusader");
        assertTrue(wSpec.success(), "Lv.20 paladin_crusader specialization must unlock");
        west = wSpec.updatedProfile();

        // Level 20 -> 30 and unlock all 3 specialization talents
        west = levelUpTo(progression, west, 30);
        assertEquals(30, west.level());
        assertEquals(3, west.classProgress().availableTalentPoints());
        for (String tid : List.of("paladin_crusader_t1", "paladin_crusader_t2", "paladin_crusader_t3")) {
            var unlock = progression.unlockTalent(west, registry, tid);
            assertTrue(unlock.success(), "Expected talent unlock success: " + tid);
            west = unlock.updatedProfile();
        }
        assertEquals(0, west.classProgress().availableTalentPoints());

        // Equip T3 +10 weapon/offhand + 3+1 Rift Mix (3 Radiant Vow + 1 Rift Heavy Chest) + 2pc Rift Harmony accessories
        List<RpgEquipmentData> westGear = List.of(
            genEnhanced(registry, "weapon_paladin_dawnbreaker_greatsword", RpgRarity.LEGENDARY, 28, 10, rng),
            genEnhanced(registry, "offhand_paladin_ember_bulwark", RpgRarity.LEGENDARY, 28, 10, rng),
            genEnhanced(registry, "armor_radiant_helmet", RpgRarity.EPIC, 22, 10, rng),
            genEnhanced(registry, "armor_rift_heavy_chestplate", RpgRarity.EPIC, 24, 10, rng),
            genEnhanced(registry, "armor_radiant_leggings", RpgRarity.EPIC, 22, 10, rng),
            genEnhanced(registry, "armor_radiant_boots", RpgRarity.EPIC, 22, 10, rng),
            genEnhanced(registry, "acc_rift_yinyang_necklace", RpgRarity.EPIC, 24, 10, rng),
            genEnhanced(registry, "acc_rift_spirit_ring", RpgRarity.EPIC, 24, 10, rng),
            genEnhanced(registry, "relic_ember_insignia", RpgRarity.EPIC, 22, 10, rng)
        );
        SetBonusEvaluator.EvaluationResult westSets = SetBonusEvaluator.evaluate(westGear, registry);
        assertEquals(3, westSets.equippedPiecesOf("set_radiant_vow"));
        assertTrue(westSets.isBonusActive("set_radiant_vow", 2));
        assertFalse(westSets.isBonusActive("set_radiant_vow", 4));
        assertTrue(westSets.isBonusActive("set_rift_harmony", 2));

        RpgStatContainer westSoloStats = buildStatsWithTalents(west, registry, westGear, true);
        RpgStatContainer westPartyStats = buildStatsWithTalents(west, registry, westGear, false);
        assertTrue(westSoloStats.getStat(RpgStatKey.MAX_HP) > 4500.0, "Lv.30 +10 Paladin HP should exceed 4500");
        assertTrue(westSoloStats.getStat(RpgStatKey.PHYS_ATK) > westPartyStats.getStat(RpgStatKey.PHYS_ATK),
            "Paladin Solo Stance must convert DEF/HP into extra PHYS_ATK");

        // ---------- 2. Eastern Solo Path: sword_cultivator -> blade_duelist -> blade_duelist_iaido ----------
        PlayerRpgProfile east = PlayerRpgProfile.DEFAULT;
        var eArch = progression.selectArchetype(east, registry, "sword_cultivator");
        assertTrue(eArch.success(), "Eastern sword_cultivator archetype selection must succeed");
        east = eArch.updatedProfile();
        assertEquals("eastern", east.flaskProgress().style());

        east = levelUpTo(progression, east, 10);
        var eBranch = progression.selectBranch(east, registry, "blade_duelist");
        assertTrue(eBranch.success(), "Lv.10 blade_duelist branch must unlock");
        east = eBranch.updatedProfile();

        east = levelUpTo(progression, east, 20);
        var eSpec = progression.selectSpecialization(east, registry, "blade_duelist_iaido");
        assertTrue(eSpec.success(), "Lv.20 blade_duelist_iaido specialization must unlock");
        east = eSpec.updatedProfile();

        east = levelUpTo(progression, east, 30);
        for (String tid : List.of("blade_duelist_iaido_t1", "blade_duelist_iaido_t2", "blade_duelist_iaido_t3")) {
            var unlock = progression.unlockTalent(east, registry, tid);
            assertTrue(unlock.success(), "Expected talent unlock success: " + tid);
            east = unlock.updatedProfile();
        }

        // Equip T3 +10 Jian/Sword Case + 3+1 Rift Mix (3 Taixu Sword + 1 Rift Heavy Chest) + 2pc Rift Harmony accessories
        List<RpgEquipmentData> eastGear = List.of(
            genEnhanced(registry, "weapon_blade_taixu_lotus_jian", RpgRarity.LEGENDARY, 28, 10, rng),
            genEnhanced(registry, "offhand_blade_celestial_sword_case", RpgRarity.LEGENDARY, 28, 10, rng),
            genEnhanced(registry, "armor_taixu_helmet", RpgRarity.LEGENDARY, 27, 10, rng),
            genEnhanced(registry, "armor_rift_heavy_chestplate", RpgRarity.EPIC, 24, 10, rng),
            genEnhanced(registry, "armor_taixu_leggings", RpgRarity.LEGENDARY, 27, 10, rng),
            genEnhanced(registry, "armor_taixu_boots", RpgRarity.LEGENDARY, 27, 10, rng),
            genEnhanced(registry, "acc_rift_yinyang_necklace", RpgRarity.EPIC, 24, 10, rng),
            genEnhanced(registry, "acc_rift_spirit_ring", RpgRarity.EPIC, 24, 10, rng),
            genEnhanced(registry, "relic_taixu_mirror", RpgRarity.LEGENDARY, 30, 10, rng)
        );
        SetBonusEvaluator.EvaluationResult eastSets = SetBonusEvaluator.evaluate(eastGear, registry);
        assertEquals(3, eastSets.equippedPiecesOf("set_taixu_sword"));
        assertTrue(eastSets.isBonusActive("set_taixu_sword", 2));
        assertTrue(eastSets.isBonusActive("set_rift_harmony", 2));

        RpgStatContainer eastSoloStats = buildStatsWithTalents(east, registry, eastGear, true);
        assertTrue(eastSoloStats.getStat(RpgStatKey.PHYS_ATK) > 700.0,
            "Lv.30 +10 Iaido Blade Duelist should exceed 700 PHYS_ATK, got " + eastSoloStats.getStat(RpgStatKey.PHYS_ATK));
        assertTrue(eastSoloStats.getStat(RpgStatKey.CRIT_RATE) >= 0.25,
            "Lv.30 Blade Duelist should have strong crit rate");
        assertTrue(eastSoloStats.getStat(RpgStatKey.CRIT_DMG) >= 2.0,
            "Lv.30 Iaido Blade Duelist with Taixu Mirror should reach >= 2.0x crit damage");
    }

    @Test
    void soloBossTtkAndStaggerWindowsAreHealthyAcrossAllThreeV1Bosses() throws IOException {
        if (!Files.isDirectory(RPG_ROOT)) {
            return;
        }
        RpgDataRegistry registry = loadRealDatapack();
        ClassProgressionService progression = ClassProgressionService.getInstance();
        Random rng = new Random(99_001L);

        // 1. Lv.15 Solo Paladin (+5 T2 gear) vs Boss 1 Alkas (Normal Solo)
        PlayerRpgProfile lv15Paladin = progression.selectBranch(
            levelUpTo(progression, progression.selectArchetype(PlayerRpgProfile.DEFAULT, registry, "warrior").updatedProfile(), 15),
            registry, "paladin"
        ).updatedProfile();
        List<RpgEquipmentData> lv15Gear = List.of(
            genEnhanced(registry, "weapon_paladin_ashen_greatsword", RpgRarity.RARE, 15, 5, rng),
            genEnhanced(registry, "offhand_paladin_radiant_aegis", RpgRarity.RARE, 15, 5, rng),
            genEnhanced(registry, "armor_novice_heavy_helmet", RpgRarity.UNCOMMON, 12, 5, rng),
            genEnhanced(registry, "armor_novice_heavy_chestplate", RpgRarity.UNCOMMON, 12, 5, rng),
            genEnhanced(registry, "armor_novice_heavy_leggings", RpgRarity.UNCOMMON, 12, 5, rng),
            genEnhanced(registry, "armor_novice_heavy_boots", RpgRarity.UNCOMMON, 12, 5, rng)
        );
        RpgStatContainer paladin15Stats = buildStatsWithTalents(lv15Paladin, registry, lv15Gear, true);
        BossBalanceReport alkasReport = evaluateSoloBossMatchup(
            registry, lv15Paladin, paladin15Stats, RpgElement.LIGHT, "boss_alkas", "normal"
        );
        assertHealthySoloBossFight("Lv.15 Paladin vs Boss 1 Alkas (Normal)", alkasReport);

        // 2. Lv.20 Solo Crusader Paladin (+5/+6 T2 Radiant gear) vs Boss 2 Mingyan (World Solo)
        PlayerRpgProfile lv20Paladin = progression.selectSpecialization(
            levelUpTo(progression, lv15Paladin, 20), registry, "paladin_crusader"
        ).updatedProfile();
        lv20Paladin = progression.unlockTalent(lv20Paladin, registry, "paladin_crusader_t1").updatedProfile();
        List<RpgEquipmentData> lv20Gear = List.of(
            genEnhanced(registry, "weapon_paladin_ashen_greatsword", RpgRarity.RARE, 18, 6, rng),
            genEnhanced(registry, "offhand_paladin_radiant_aegis", RpgRarity.RARE, 18, 6, rng),
            genEnhanced(registry, "armor_radiant_helmet", RpgRarity.RARE, 18, 5, rng),
            genEnhanced(registry, "armor_radiant_chestplate", RpgRarity.RARE, 18, 5, rng),
            genEnhanced(registry, "armor_radiant_leggings", RpgRarity.RARE, 18, 5, rng),
            genEnhanced(registry, "armor_radiant_boots", RpgRarity.RARE, 18, 5, rng),
            genEnhanced(registry, "relic_ember_insignia", RpgRarity.RARE, 18, 5, rng)
        );
        RpgStatContainer paladin20Stats = buildStatsWithTalents(lv20Paladin, registry, lv20Gear, true);
        BossBalanceReport mingyanReport = evaluateSoloBossMatchup(
            registry, lv20Paladin, paladin20Stats, RpgElement.LIGHT, "boss_mingyan", "world"
        );
        assertHealthySoloBossFight("Lv.20 Paladin vs Boss 2 Mingyan (World)", mingyanReport);

        // 3. Lv.25 Solo Sword Cultivator (+6 T2/Rift gear) vs Boss 3 Xuanxiao (Normal Solo)
        PlayerRpgProfile lv25Sword = progression.selectSpecialization(
            levelUpTo(progression,
                progression.selectBranch(
                    levelUpTo(progression,
                        progression.selectArchetype(PlayerRpgProfile.DEFAULT, registry, "sword_cultivator").updatedProfile(), 10),
                    registry, "blade_duelist"
                ).updatedProfile(), 25),
            registry, "blade_duelist_iaido"
        ).updatedProfile();
        lv25Sword = progression.unlockTalent(lv25Sword, registry, "blade_duelist_iaido_t1").updatedProfile();
        lv25Sword = progression.unlockTalent(lv25Sword, registry, "blade_duelist_iaido_t2").updatedProfile();
        List<RpgEquipmentData> lv25Gear = List.of(
            genEnhanced(registry, "weapon_blade_liuguang_jian", RpgRarity.EPIC, 22, 6, rng),
            genEnhanced(registry, "offhand_blade_azure_sword_case", RpgRarity.EPIC, 22, 6, rng),
            genEnhanced(registry, "armor_ashen_helmet", RpgRarity.EPIC, 22, 6, rng),
            genEnhanced(registry, "armor_rift_heavy_chestplate", RpgRarity.EPIC, 22, 6, rng),
            genEnhanced(registry, "armor_ashen_leggings", RpgRarity.EPIC, 22, 6, rng),
            genEnhanced(registry, "armor_ashen_boots", RpgRarity.EPIC, 22, 6, rng),
            genEnhanced(registry, "acc_rift_yinyang_necklace", RpgRarity.EPIC, 22, 5, rng),
            genEnhanced(registry, "acc_rift_spirit_ring", RpgRarity.EPIC, 22, 5, rng)
        );
        RpgStatContainer sword25Stats = buildStatsWithTalents(lv25Sword, registry, lv25Gear, true);
        BossBalanceReport xuanxiaoNormalReport = evaluateSoloBossMatchup(
            registry, lv25Sword, sword25Stats, RpgElement.PHYSICAL, "boss_xuanxiao", "normal"
        );
        assertHealthySoloBossFight("Lv.25 Blade Duelist vs Boss 3 Xuanxiao (Normal)", xuanxiaoNormalReport);

        // 4. Lv.30 Solo Sword Cultivator (pre-Hard Epic +8 T2/Rift gear) vs Boss 3 Xuanxiao (Hard Solo)
        PlayerRpgProfile lv30Sword = levelUpTo(progression, lv25Sword, 30);
        lv30Sword = progression.unlockTalent(lv30Sword, registry, "blade_duelist_iaido_t3").updatedProfile();
        List<RpgEquipmentData> lv30Gear = List.of(
            genEnhanced(registry, "weapon_blade_liuguang_jian", RpgRarity.EPIC, 26, 8, rng),
            genEnhanced(registry, "offhand_blade_azure_sword_case", RpgRarity.EPIC, 26, 8, rng),
            genEnhanced(registry, "armor_ashen_helmet", RpgRarity.EPIC, 26, 8, rng),
            genEnhanced(registry, "armor_rift_heavy_chestplate", RpgRarity.EPIC, 26, 8, rng),
            genEnhanced(registry, "armor_ashen_leggings", RpgRarity.EPIC, 26, 8, rng),
            genEnhanced(registry, "armor_ashen_boots", RpgRarity.EPIC, 26, 8, rng),
            genEnhanced(registry, "acc_rift_yinyang_necklace", RpgRarity.EPIC, 26, 8, rng),
            genEnhanced(registry, "acc_rift_spirit_ring", RpgRarity.EPIC, 26, 8, rng),
            genEnhanced(registry, "relic_ember_insignia", RpgRarity.EPIC, 26, 8, rng)
        );
        RpgStatContainer sword30Stats = buildStatsWithTalents(lv30Sword, registry, lv30Gear, true);
        BossBalanceReport xuanxiaoHardReport = evaluateSoloBossMatchup(
            registry, lv30Sword, sword30Stats, RpgElement.PHYSICAL, "boss_xuanxiao", "hard"
        );
        assertHealthySoloBossFight("Lv.30 Blade Duelist vs Boss 3 Xuanxiao (Hard)", xuanxiaoHardReport);
        assertTrue(xuanxiaoHardReport.bossHp() > xuanxiaoNormalReport.bossHp(),
            "Hard Xuanxiao must have higher HP pool than Normal");
    }

    @Test
    void fullV1ContentCoverageIntegrityAcrossMobsAffixesDungeonsNpcsAndQuests() throws IOException {
        if (!Files.isDirectory(RPG_ROOT)) {
            return;
        }
        RpgDataRegistry registry = loadRealDatapack();

        // 1. All 24 mob entities have valid archetypes and existing loot tables
        assertEquals(24, registry.mobEntities().size(), "Expected all 24 V1 mob/prop entities");
        for (RpgWorldModels.MobData mob : registry.mobEntities().values()) {
            assertTrue(VALID_MOB_ARCHETYPES.contains(mob.modelArchetype()),
                "Invalid model_archetype on " + mob.id() + ": " + mob.modelArchetype());
            assertTrue(registry.mobLootTables().containsKey(mob.lootTableId()),
                "Missing loot table '" + mob.lootTableId() + "' referenced by mob " + mob.id());
        }

        // 2. All 8 elite affixes parse cleanly with valid trigger types
        assertEquals(8, registry.mobAffixes().size(), "Expected all 8 V1 elite affixes");
        for (RpgWorldModels.EliteAffixData affix : registry.mobAffixes().values()) {
            assertFalse(affix.id().isBlank());
            assertFalse(affix.triggerType().isBlank());
            assertFalse(affix.vfxId().isBlank());
        }

        // 3. Both dungeons (ashen_sanctum & taixu_sword_tomb): 3 rooms + checkpoints + S/A/B/C thresholds + valid boss IDs
        assertEquals(2, registry.dungeons().size(), "Expected 2 V1 core dungeons");
        for (String dungeonId : List.of("ashen_sanctum", "taixu_sword_tomb")) {
            RpgWorldModels.DungeonData dungeon = registry.dungeons().get(dungeonId);
            assertNotNull(dungeon, "Missing dungeon: " + dungeonId);
            JsonObject raw = dungeon.rawJson();

            JsonArray rooms = raw.getAsJsonArray("rooms");
            assertEquals(3, rooms.size(), dungeonId + " must have exactly 3 rooms");
            JsonArray checkpoints = raw.getAsJsonArray("checkpoints");
            assertTrue(checkpoints.size() >= 2, dungeonId + " must have >= 2 checkpoints");

            JsonObject grading = raw.getAsJsonObject("grading_thresholds");
            for (String grade : List.of("S", "A", "B", "C")) {
                assertTrue(grading.has(grade), dungeonId + " missing grade threshold: " + grade);
            }

            JsonObject diffs = raw.getAsJsonObject("difficulties");
            for (String diffKey : List.of("normal", "hard")) {
                assertTrue(diffs.has(diffKey), dungeonId + " missing difficulty: " + diffKey);
                String bossId = diffs.getAsJsonObject(diffKey).get("boss_id").getAsString();
                assertTrue(registry.findBoss(bossId).isPresent(),
                    dungeonId + " references unknown boss_id: " + bossId);
            }
        }

        // 4. All 9 NPCs have non-empty skin_texture matching real bundled 64x64 PNG files
        assertEquals(9, registry.npcProfiles().size(), "Expected all 9 V1 NPC profiles");
        for (RpgWorldModels.NpcProfileData npc : registry.npcProfiles().values()) {
            JsonObject appearance = npc.rawJson().getAsJsonObject("appearance");
            assertNotNull(appearance, "Missing appearance block on NPC " + npc.id());
            String skinTex = appearance.get("skin_texture").getAsString();
            assertFalse(skinTex.isBlank(), "Empty skin_texture on NPC " + npc.id());
            Path pngPath = ASSETS_ROOT.resolve(skinTex);
            assertTrue(Files.isRegularFile(pngPath),
                "Missing bundled NPC skin PNG for " + npc.id() + ": " + pngPath);
        }

        // 5. All 37 quests exist, all prerequisites resolve, and the 16-chapter main quest chain is strictly acyclic
        assertEquals(37, registry.npcQuests().size(), "Expected all 37 V1 quests");
        Map<String, RpgWorldModels.QuestData> quests = registry.npcQuests();
        List<RpgWorldModels.QuestData> mainQuests = new ArrayList<>();
        Map<String, Integer> inDegree = new HashMap<>();
        Map<String, List<String>> edges = new HashMap<>();

        for (RpgWorldModels.QuestData q : quests.values()) {
            inDegree.putIfAbsent(q.id(), 0);
            edges.putIfAbsent(q.id(), new ArrayList<>());
            if ("main".equalsIgnoreCase(q.questType())) {
                mainQuests.add(q);
            }
            for (String prereq : q.prereqQuestIds()) {
                assertTrue(quests.containsKey(prereq),
                    "Quest " + q.id() + " references missing prerequisite: " + prereq);
                edges.computeIfAbsent(prereq, k -> new ArrayList<>()).add(q.id());
                inDegree.merge(q.id(), 1, Integer::sum);
            }
        }
        assertEquals(16, mainQuests.size(), "Expected 16 main story quests");

        // Kahn's topological sort confirms 0 cycles across the entire 37-quest dependency DAG
        Queue<String> ready = new ArrayDeque<>();
        for (var e : inDegree.entrySet()) {
            if (e.getValue() == 0) {
                ready.add(e.getKey());
            }
        }
        int visited = 0;
        while (!ready.isEmpty()) {
            String cur = ready.poll();
            visited++;
            for (String next : edges.getOrDefault(cur, List.of())) {
                int rem = inDegree.merge(next, -1, Integer::sum);
                if (rem == 0) {
                    ready.add(next);
                }
            }
        }
        assertEquals(quests.size(), visited, "Quest prerequisite graph must be 100% acyclic");
    }

    // ==================== Helpers ====================

    private record BossBalanceReport(
        double bossHp,
        double bossToughness,
        double singleBasicHitDamage,
        double effectiveSoloDps,
        double estimatedSoloTtkSec,
        double estimatedStaggerBreakSec
    ) {}

    private static void assertHealthySoloBossFight(String label, BossBalanceReport report) {
        assertTrue(report.singleBasicHitDamage() < report.bossHp() * 0.20,
            label + " must not be trivially burst/one-shotted (basic hit=" + report.singleBasicHitDamage()
                + ", hp=" + report.bossHp() + ")");
        assertTrue(report.estimatedSoloTtkSec() >= 8.0 && report.estimatedSoloTtkSec() <= 240.0,
            label + " solo TTK must sit in a healthy ARPG window [8s..240s], got "
                + String.format("%.1fs", report.estimatedSoloTtkSec()));
        assertTrue(report.estimatedStaggerBreakSec() >= 3.0 && report.estimatedStaggerBreakSec() <= 90.0,
            label + " solo stagger break window must be achievable [3s..90s], got "
                + String.format("%.1fs", report.estimatedStaggerBreakSec()));
    }

    private static BossBalanceReport evaluateSoloBossMatchup(
        RpgDataRegistry registry,
        PlayerRpgProfile profile,
        RpgStatContainer stats,
        RpgElement primaryElement,
        String bossId,
        String difficulty
    ) {
        RpgWorldModels.BossData boss = registry.findBoss(bossId).orElseThrow();
        JsonObject diffObj = boss.rawJson().getAsJsonObject("difficulties").getAsJsonObject(difficulty);
        int bossLevel = diffObj.get("level").getAsInt();
        JsonObject bs = diffObj.getAsJsonObject("base_stats");

        MobScalingRules.PartyScale soloScale = MobScalingRules.resolvePartyScale(boss.rawJson(), 1);
        assertEquals(1.0, soloScale.hpMult(), 1e-6, "Solo scaling must preserve 1.0x HP baseline");

        double bossHp = bs.get("max_hp").getAsDouble() * soloScale.hpMult();
        double bossDef = bs.get("phys_def").getAsDouble();
        double bossToughness = bs.get("toughness").getAsDouble() * soloScale.toughnessMult();

        double atk = stats.getStat(RpgStatKey.PHYS_ATK);
        double pen = stats.getStat(RpgStatKey.PHYS_PEN);
        double elemBonus = stats.getElementalDamageBonus(primaryElement);
        double critRate = Math.max(0.0, Math.min(1.0, stats.getStat(RpgStatKey.CRIT_RATE)));
        double critDmg = stats.getStat(RpgStatKey.CRIT_DMG);
        double haste = Math.max(0.0, stats.getStat(RpgStatKey.HASTE));
        double staggerPower = stats.getStat(RpgStatKey.STAGGER_POWER);

        // Compute single normal basic attack & critical hit via real RpgDamageFormula
        RpgDamageFormula.DamageResult nonCritHit = RpgDamageFormula.calculateDamage(new RpgDamageFormula.DamageInput(
            atk, 1.0, bossDef, pen, profile.level(), bossLevel, elemBonus, 0.0, false, critDmg, false, 0.0
        ));
        RpgDamageFormula.DamageResult critHit = RpgDamageFormula.calculateDamage(new RpgDamageFormula.DamageInput(
            atk, 1.0, bossDef, pen, profile.level(), bossLevel, elemBonus, 0.0, true, critDmg, false, 0.0
        ));

        double expected1xHit = (1.0 - critRate) * nonCritHit.finalDamage() + critRate * critHit.finalDamage();
        // Realistic solo ARPG rotation: average 1.35x skill multiplier/sec scaled by haste, with 40% active uptime
        // (accounting for dodging telegraphs, breaking pillars/Bagua nodes, and skill recovery) + 20% stagger uptime.
        double activeUptime = 0.40;
        double staggerExpectedMult = 0.80 * 1.0 + 0.20 * RpgDamageFormula.STAGGER_VULNERABILITY_MULT;
        double effectiveDps = expected1xHit * 1.35 * (1.0 + haste * 0.4) * activeUptime * staggerExpectedMult;
        double ttkSec = bossHp / Math.max(1.0, effectiveDps);

        // Realistic solo stagger throughput: ~24 base stagger/sec * staggerPower * 0.65 active combat uptime
        double staggerDps = 24.0 * Math.max(0.8, staggerPower) * 0.65;
        double staggerBreakSec = bossToughness / Math.max(1.0, staggerDps);

        return new BossBalanceReport(
            bossHp, bossToughness, nonCritHit.finalDamage(), effectiveDps, ttkSec, staggerBreakSec
        );
    }

    private static PlayerRpgProfile levelUpTo(
        ClassProgressionService service,
        PlayerRpgProfile current,
        int targetLevel
    ) {
        PlayerRpgProfile p = current;
        while (p.level() < targetLevel) {
            long needed = ClassProgressionService.xpRequiredForNextLevel(p.level());
            assertTrue(needed > 0L);
            p = service.grantXp(p, needed).updatedProfile();
        }
        return p;
    }

    private static RpgEquipmentData genEnhanced(
        RpgDataRegistry registry,
        String templateId,
        RpgRarity rarity,
        int itemLevel,
        int enhanceLevel,
        Random rng
    ) {
        RpgEquipmentModels.ItemTemplateData tpl = registry.findItemTemplate(templateId).orElseThrow(
            () -> new IllegalStateException("Missing item template: " + templateId)
        );
        return RpgEquipmentGenerator.generateEquipmentData(tpl, rarity, itemLevel, registry, rng)
            .withEnhanceLevel(enhanceLevel);
    }

    private static RpgStatContainer buildStatsWithTalents(
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        List<RpgEquipmentData> gear,
        boolean soloStance
    ) {
        RpgStatContainer container = new RpgStatContainer();
        container.rebuildFromEquipmentData(profile, registry, gear, soloStance);
        container.setSourceModifiers(
            ClassProgressionService.TALENT_STAT_SOURCE,
            ClassProgressionService.computeTalentStatModifiers(profile, registry)
        );
        container.recalculateIfDirty();
        return container;
    }

    private static RpgDataRegistry loadRealDatapack() throws IOException {
        return new RpgDataRegistry(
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
    }

    private static <T> Map<String, T> loadDir(String relDir, BiFunction<String, JsonObject, T> parser) throws IOException {
        Path dir = RPG_ROOT.resolve(relDir);
        Map<String, T> map = new LinkedHashMap<>();
        try (Stream<Path> stream = Files.list(dir)) {
            List<Path> files = stream.filter(p -> p.toString().endsWith(".json")).sorted().toList();
            for (Path file : files) {
                String filename = file.getFileName().toString();
                String shortId = filename.substring(0, filename.length() - 5);
                String raw = Files.readString(file, StandardCharsets.UTF_8);
                JsonObject obj = GSON.fromJson(raw, JsonObject.class);
                String key = obj.has("id") ? obj.get("id").getAsString() : shortId;
                map.put(key, parser.apply(shortId, obj));
            }
        }
        return RpgDataRegistry.immutableCopy(map);
    }
}
