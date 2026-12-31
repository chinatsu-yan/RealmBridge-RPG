package com.realmbridge.rpg.m4;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgWorldModels;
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

/**
 * Shared test fixture loading the real V1 datapack JSONs for M4 unit tests.
 */
final class M4TestFixtures {
    private static final Gson GSON = new Gson();
    private static final Path RPG_ROOT = Path.of("src", "main", "resources", "data", "realmbridge", "rpg");

    private M4TestFixtures() {}

    static RpgDataRegistry loadRealM4Registry() throws IOException {
        return new RpgDataRegistry(
            Map.of(),
            Map.of(),
            loadDir("items/templates", RpgEquipmentModels.ItemTemplateData::fromJson),
            Map.of(),
            loadDir("items/gems", RpgEquipmentModels.GemDataDef::fromJson),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            loadDir("regions", RpgWorldModels.RegionData::fromJson),
            loadDir("npcs/profiles", RpgWorldModels.NpcProfileData::fromJson),
            loadDir("npcs/dialogues", RpgWorldModels.DialogueData::fromJson),
            loadDir("npcs/quests", RpgWorldModels.QuestData::fromJson)
        );
    }

    static PlayerRpgProfile profileWithCurrencies(int level, long gold, int ashenCrests, int taixuTokens) {
        PlayerRpgProfile.Basics basics = new PlayerRpgProfile.Basics(
            level, 0L, gold, ashenCrests, taixuTokens, 0, 100L
        );
        return new PlayerRpgProfile(
            basics,
            PlayerRpgProfile.ClassProgress.DEFAULT,
            PlayerRpgProfile.FlaskProgress.DEFAULT,
            PlayerRpgProfile.EquipmentExtras.DEFAULT,
            PlayerRpgProfile.QuestState.DEFAULT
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
        return map;
    }
}
