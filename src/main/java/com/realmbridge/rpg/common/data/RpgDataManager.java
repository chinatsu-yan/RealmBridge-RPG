package com.realmbridge.rpg.common.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgEquipmentModels.AffixData;
import com.realmbridge.rpg.common.data.RpgEquipmentModels.GemDataDef;
import com.realmbridge.rpg.common.data.RpgEquipmentModels.ItemTemplateData;
import com.realmbridge.rpg.common.data.RpgEquipmentModels.SetData;
import com.realmbridge.rpg.common.data.RpgWorldModels.BossData;
import com.realmbridge.rpg.common.data.RpgWorldModels.DialogueData;
import com.realmbridge.rpg.common.data.RpgWorldModels.DungeonData;
import com.realmbridge.rpg.common.data.RpgWorldModels.EliteAffixData;
import com.realmbridge.rpg.common.data.RpgWorldModels.LootTableData;
import com.realmbridge.rpg.common.data.RpgWorldModels.MobData;
import com.realmbridge.rpg.common.data.RpgWorldModels.NpcProfileData;
import com.realmbridge.rpg.common.data.RpgWorldModels.QuestData;
import com.realmbridge.rpg.common.data.RpgWorldModels.RegionData;
import java.io.Reader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;

/**
 * Server-side hot-reloadable JSON datapack loader for all 15 directories under
 * {@code data/realmbridge/rpg/**} (registered via {@link AddServerReloadListenersEvent}).
 */
public final class RpgDataManager extends SimplePreparableReloadListener<RpgDataRegistry> {
    public static final Identifier LISTENER_ID = Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "rpg_data");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private static volatile RpgDataRegistry currentRegistry = RpgDataRegistry.EMPTY;
    private static final List<Consumer<RpgDataRegistry>> RELOAD_CALLBACKS = new CopyOnWriteArrayList<>();

    public static RpgDataRegistry getCurrent() {
        return currentRegistry;
    }

    public static void addReloadCallback(Consumer<RpgDataRegistry> callback) {
        RELOAD_CALLBACKS.add(callback);
    }

    public static void onAddServerReloadListeners(AddServerReloadListenersEvent event) {
        event.addListener(LISTENER_ID, new RpgDataManager());
    }

    @Override
    protected RpgDataRegistry prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        return new RpgDataRegistry(
            loadDirectory(resourceManager, "rpg/classes", RpgClassData::fromJson),
            loadDirectory(resourceManager, "rpg/skills", RpgSkillData::fromJson),
            loadDirectory(resourceManager, "rpg/items/templates", ItemTemplateData::fromJson),
            loadDirectory(resourceManager, "rpg/items/affixes", AffixData::fromJson),
            loadDirectory(resourceManager, "rpg/items/gems", GemDataDef::fromJson),
            loadDirectory(resourceManager, "rpg/items/sets", SetData::fromJson),
            loadDirectory(resourceManager, "rpg/mobs/entities", MobData::fromJson),
            loadDirectory(resourceManager, "rpg/mobs/affixes", EliteAffixData::fromJson),
            loadDirectory(resourceManager, "rpg/mobs/bosses", BossData::fromJson),
            loadDirectory(resourceManager, "rpg/mobs/loot_tables", LootTableData::fromJson),
            loadDirectory(resourceManager, "rpg/dungeons", DungeonData::fromJson),
            loadDirectory(resourceManager, "rpg/regions", RegionData::fromJson),
            loadDirectory(resourceManager, "rpg/npcs/profiles", NpcProfileData::fromJson),
            loadDirectory(resourceManager, "rpg/npcs/dialogues", DialogueData::fromJson),
            loadDirectory(resourceManager, "rpg/npcs/quests", QuestData::fromJson)
        );
    }

    @Override
    protected void apply(RpgDataRegistry prepared, ResourceManager resourceManager, ProfilerFiller profiler) {
        currentRegistry = prepared;
        RpgMod.LOGGER.info("Loaded RealmBridge RPG datapack: {}", prepared.summaryString());
        for (Consumer<RpgDataRegistry> callback : RELOAD_CALLBACKS) {
            try {
                callback.accept(prepared);
            } catch (Exception ex) {
                RpgMod.LOGGER.error("Error running RPG reload callback", ex);
            }
        }
    }

    private static <T> Map<String, T> loadDirectory(
        ResourceManager resourceManager,
        String directory,
        BiFunction<String, JsonObject, T> parser
    ) {
        FileToIdConverter converter = FileToIdConverter.json(directory);
        Map<Identifier, Resource> resources = converter.listMatchingResources(resourceManager);
        Map<String, T> loaded = new LinkedHashMap<>();

        for (Map.Entry<Identifier, Resource> entry : resources.entrySet()) {
            Identifier fileId = entry.getKey();
            Identifier logicalId = converter.fileToId(fileId);
            String shortId = logicalId.getPath();
            try (Reader reader = entry.getValue().openAsReader()) {
                JsonElement root = GSON.fromJson(reader, JsonElement.class);
                if (root == null || !root.isJsonObject()) {
                    RpgMod.LOGGER.warn("Skipping non-object JSON in {}: {}", directory, fileId);
                    continue;
                }
                JsonObject obj = root.getAsJsonObject();
                String key = RpgJsonUtil.str(obj, "id", shortId);
                T parsed = parser.apply(shortId, obj);
                loaded.put(key, parsed);
            } catch (Exception ex) {
                RpgMod.LOGGER.error("Failed to parse RPG JSON {} ({}): {}", fileId, directory, ex.getMessage());
            }
        }
        return RpgDataRegistry.immutableCopy(loaded);
    }
}
