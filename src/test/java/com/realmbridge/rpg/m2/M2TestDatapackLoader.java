package com.realmbridge.rpg.m2;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgSkillData;
import com.realmbridge.rpg.common.data.RpgWorldModels;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.stream.Stream;

/**
 * Shared test helper loading the real V1 datapack from {@code src/main/resources/data/realmbridge/rpg}
 * without bootstrapping Minecraft registries.
 */
final class M2TestDatapackLoader {
    private static final Gson GSON = new Gson();
    private static final Path RPG_ROOT = Path.of("src", "main", "resources", "data", "realmbridge", "rpg");
    private static RpgDataRegistry cached;

    private M2TestDatapackLoader() {}

    static synchronized RpgDataRegistry loadRealDatapack() {
        if (cached != null) {
            return cached;
        }
        try {
            cached = new RpgDataRegistry(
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
            return cached;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load real V1 datapack for M2 tests", ex);
        }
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
