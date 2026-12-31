package com.realmbridge.rpg.client.render.vfx;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.realmbridge.rpg.RpgMod;
import java.io.Reader;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;

/**
 * Client hot-reloadable resource manager reading all 69 data-driven VFX JSON recipes from
 * {@code assets/realmbridge/vfx/*.json} via {@link AddClientReloadListenersEvent}.
 */
public final class VfxDefinitionManager extends SimplePreparableReloadListener<Map<String, VfxDefinition>> {
    public static final Identifier LISTENER_ID = Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "vfx_definitions");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final VfxDefinitionManager INSTANCE = new VfxDefinitionManager();

    private static volatile Map<String, VfxDefinition> definitions = Map.of();

    private VfxDefinitionManager() {}

    public static VfxDefinitionManager getInstance() {
        return INSTANCE;
    }

    public static void onAddClientReloadListeners(AddClientReloadListenersEvent event) {
        event.addListener(LISTENER_ID, INSTANCE);
    }

    public static Optional<VfxDefinition> getDefinition(String vfxId) {
        if (vfxId == null || vfxId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(definitions.get(vfxId));
    }

    public static Map<String, VfxDefinition> getAllDefinitions() {
        return definitions;
    }

    public static int size() {
        return definitions.size();
    }

    @Override
    protected Map<String, VfxDefinition> prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        FileToIdConverter converter = FileToIdConverter.json("vfx");
        Map<Identifier, Resource> resources = converter.listMatchingResources(resourceManager);
        Map<String, VfxDefinition> loaded = new LinkedHashMap<>();

        for (Map.Entry<Identifier, Resource> entry : resources.entrySet()) {
            Identifier fileId = entry.getKey();
            Identifier logicalId = converter.fileToId(fileId);
            String shortId = logicalId.getPath();
            try (Reader reader = entry.getValue().openAsReader()) {
                JsonElement root = GSON.fromJson(reader, JsonElement.class);
                if (root == null || !root.isJsonObject()) {
                    RpgMod.LOGGER.warn("Skipping non-object VFX JSON: {}", fileId);
                    continue;
                }
                VfxDefinition def = VfxDefinition.fromJson(shortId, root.getAsJsonObject());
                loaded.put(def.id(), def);
            } catch (Exception ex) {
                RpgMod.LOGGER.error("Failed to parse VFX JSON {}: {}", fileId, ex.getMessage());
            }
        }
        return Collections.unmodifiableMap(loaded);
    }

    @Override
    protected void apply(Map<String, VfxDefinition> prepared, ResourceManager resourceManager, ProfilerFiller profiler) {
        definitions = prepared;
        RpgMod.LOGGER.info("Loaded {} RealmBridge client VFX definitions.", prepared.size());
    }
}
