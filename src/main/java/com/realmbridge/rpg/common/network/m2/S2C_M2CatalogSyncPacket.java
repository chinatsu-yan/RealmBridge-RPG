package com.realmbridge.rpg.common.network.m2;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgSkillData;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C compact datapack catalog sync for classes, player skills, item templates, gems, and sets.
 * Ensures dedicated-server multiplayer clients render accurate Class Trees, Tooltips, Set Bonuses,
 * and Forge previews without relying on integrated-server static memory.
 */
public record S2C_M2CatalogSyncPacket(
    Map<String, String> classesJson,
    Map<String, String> playerSkillsJson,
    Map<String, String> itemTemplatesJson,
    Map<String, String> gemsJson,
    Map<String, String> setsJson
) implements CustomPacketPayload {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final int MAX_JSON_LEN = 32767;

    public static final Type<S2C_M2CatalogSyncPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "s2c_m2_catalog_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2C_M2CatalogSyncPacket> STREAM_CODEC =
        StreamCodec.of(S2C_M2CatalogSyncPacket::encode, S2C_M2CatalogSyncPacket::decode);

    public static S2C_M2CatalogSyncPacket fromRegistry(RpgDataRegistry registry) {
        Map<String, String> classes = new LinkedHashMap<>();
        for (var e : registry.classes().entrySet()) {
            if (e.getValue().rawJson() != null) {
                classes.put(e.getKey(), GSON.toJson(e.getValue().rawJson()));
            }
        }
        Map<String, String> skills = new LinkedHashMap<>();
        for (var e : registry.skills().entrySet()) {
            if (e.getValue().rawJson() != null
                && ("player".equalsIgnoreCase(e.getValue().ownerType())
                    || "universal".equalsIgnoreCase(e.getValue().ownerType()))) {
                skills.put(e.getKey(), GSON.toJson(e.getValue().rawJson()));
            }
        }
        Map<String, String> templates = new LinkedHashMap<>();
        for (var e : registry.itemTemplates().entrySet()) {
            if (e.getValue().rawJson() != null) {
                templates.put(e.getKey(), GSON.toJson(e.getValue().rawJson()));
            }
        }
        Map<String, String> gems = new LinkedHashMap<>();
        for (var e : registry.itemGems().entrySet()) {
            if (e.getValue().rawJson() != null) {
                gems.put(e.getKey(), GSON.toJson(e.getValue().rawJson()));
            }
        }
        Map<String, String> sets = new LinkedHashMap<>();
        for (var e : registry.itemSets().entrySet()) {
            if (e.getValue().rawJson() != null) {
                sets.put(e.getKey(), GSON.toJson(e.getValue().rawJson()));
            }
        }
        return new S2C_M2CatalogSyncPacket(
            Map.copyOf(classes), Map.copyOf(skills), Map.copyOf(templates), Map.copyOf(gems), Map.copyOf(sets)
        );
    }

    public RpgDataRegistry toClientRegistry() {
        Map<String, RpgClassData> classes = new LinkedHashMap<>();
        for (var e : this.classesJson.entrySet()) {
            JsonObject obj = GSON.fromJson(e.getValue(), JsonObject.class);
            if (obj != null) {
                classes.put(e.getKey(), RpgClassData.fromJson(e.getKey(), obj));
            }
        }
        Map<String, RpgSkillData> skills = new LinkedHashMap<>();
        for (var e : this.playerSkillsJson.entrySet()) {
            JsonObject obj = GSON.fromJson(e.getValue(), JsonObject.class);
            if (obj != null) {
                skills.put(e.getKey(), RpgSkillData.fromJson(e.getKey(), obj));
            }
        }
        Map<String, RpgEquipmentModels.ItemTemplateData> templates = new LinkedHashMap<>();
        for (var e : this.itemTemplatesJson.entrySet()) {
            JsonObject obj = GSON.fromJson(e.getValue(), JsonObject.class);
            if (obj != null) {
                templates.put(e.getKey(), RpgEquipmentModels.ItemTemplateData.fromJson(e.getKey(), obj));
            }
        }
        Map<String, RpgEquipmentModels.GemDataDef> gems = new LinkedHashMap<>();
        for (var e : this.gemsJson.entrySet()) {
            JsonObject obj = GSON.fromJson(e.getValue(), JsonObject.class);
            if (obj != null) {
                gems.put(e.getKey(), RpgEquipmentModels.GemDataDef.fromJson(e.getKey(), obj));
            }
        }
        Map<String, RpgEquipmentModels.SetData> sets = new LinkedHashMap<>();
        for (var e : this.setsJson.entrySet()) {
            JsonObject obj = GSON.fromJson(e.getValue(), JsonObject.class);
            if (obj != null) {
                sets.put(e.getKey(), RpgEquipmentModels.SetData.fromJson(e.getKey(), obj));
            }
        }
        return new RpgDataRegistry(
            RpgDataRegistry.immutableCopy(classes),
            RpgDataRegistry.immutableCopy(skills),
            RpgDataRegistry.immutableCopy(templates),
            Map.of(),
            RpgDataRegistry.immutableCopy(gems),
            RpgDataRegistry.immutableCopy(sets),
            Map.of(), Map.of(), Map.of(), Map.of(),
            Map.of(), Map.of(), Map.of(), Map.of(), Map.of()
        );
    }

    private static void encode(RegistryFriendlyByteBuf buf, S2C_M2CatalogSyncPacket pkt) {
        writeStringMap(buf, pkt.classesJson());
        writeStringMap(buf, pkt.playerSkillsJson());
        writeStringMap(buf, pkt.itemTemplatesJson());
        writeStringMap(buf, pkt.gemsJson());
        writeStringMap(buf, pkt.setsJson());
    }

    private static S2C_M2CatalogSyncPacket decode(RegistryFriendlyByteBuf buf) {
        return new S2C_M2CatalogSyncPacket(
            readStringMap(buf),
            readStringMap(buf),
            readStringMap(buf),
            readStringMap(buf),
            readStringMap(buf)
        );
    }

    private static void writeStringMap(RegistryFriendlyByteBuf buf, Map<String, String> map) {
        buf.writeVarInt(map.size());
        for (var e : map.entrySet()) {
            buf.writeUtf(e.getKey());
            buf.writeUtf(e.getValue(), MAX_JSON_LEN);
        }
    }

    private static Map<String, String> readStringMap(RegistryFriendlyByteBuf buf) {
        int size = Math.max(0, Math.min(2048, buf.readVarInt()));
        Map<String, String> map = new LinkedHashMap<>(size);
        for (int i = 0; i < size; i++) {
            String key = buf.readUtf();
            String val = buf.readUtf(MAX_JSON_LEN);
            map.put(key, val);
        }
        return Map.copyOf(map);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
