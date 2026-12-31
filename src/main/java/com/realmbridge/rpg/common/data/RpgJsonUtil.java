package com.realmbridge.rpg.common.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Safe Gson parsing helpers for RpgDataManager and client/server JSON loaders.
 */
public final class RpgJsonUtil {
    private RpgJsonUtil() {}

    public static String str(JsonObject obj, String key, String fallback) {
        if (obj != null && obj.has(key) && obj.get(key).isJsonPrimitive()) {
            return obj.get(key).getAsString();
        }
        return fallback;
    }

    public static int integer(JsonObject obj, String key, int fallback) {
        if (obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isNumber()) {
            return obj.get(key).getAsInt();
        }
        return fallback;
    }

    public static double dbl(JsonObject obj, String key, double fallback) {
        if (obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isNumber()) {
            return obj.get(key).getAsDouble();
        }
        return fallback;
    }

    public static boolean bool(JsonObject obj, String key, boolean fallback) {
        if (obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isBoolean()) {
            return obj.get(key).getAsBoolean();
        }
        return fallback;
    }

    public static List<String> strList(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || !obj.get(key).isJsonArray()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (JsonElement el : obj.getAsJsonArray(key)) {
            if (el.isJsonPrimitive()) {
                result.add(el.getAsString());
            }
        }
        return List.copyOf(result);
    }

    public static Map<RpgStatKey, Double> statMap(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || !obj.get(key).isJsonObject()) {
            return Map.of();
        }
        return parseStatObject(obj.getAsJsonObject(key));
    }

    public static Map<RpgStatKey, Double> parseStatObject(JsonObject statObj) {
        Map<RpgStatKey, Double> map = new LinkedHashMap<>();
        for (String key : statObj.keySet()) {
            JsonElement el = statObj.get(key);
            if (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
                RpgStatKey.fromKey(key).ifPresent(statKey -> map.put(statKey, el.getAsDouble()));
            }
        }
        return Collections.unmodifiableMap(map);
    }
}
