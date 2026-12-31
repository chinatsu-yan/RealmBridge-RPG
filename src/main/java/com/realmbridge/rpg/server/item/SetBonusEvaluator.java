package com.realmbridge.rpg.server.item;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.ItemStack;

/**
 * Pure, standalone evaluator for 2-piece and 4-piece equipment set activation across all 6 V1 sets
 * ({@code set_radiant_vow}, {@code set_ashen_feather}, {@code set_taixu_sword},
 * {@code set_yuxiao_cloud}, {@code set_celestial_jade}, {@code set_rift_harmony}),
 * fully supporting 3+1 Rift mix-and-match and simultaneous armor + accessory sets (docs/02 §4.4).
 */
public final class SetBonusEvaluator {
    private SetBonusEvaluator() {}

    public record ActiveProc(
        String setId,
        String procId,
        String trigger,
        int cooldownTicks,
        Map<String, Double> params
    ) {}

    public record SetBonusStatus(
        int requiredPieces,
        boolean active,
        String descKey,
        Map<RpgStatKey, Double> stats,
        ActiveProc procEffect
    ) {}

    public record ActiveSetSummary(
        String setId,
        String nameKey,
        String system,
        int equippedPieces,
        int maxPieces,
        List<SetBonusStatus> bonusStatuses
    ) {
        public boolean hasAnyActiveBonus() {
            for (SetBonusStatus s : this.bonusStatuses) {
                if (s.active()) {
                    return true;
                }
            }
            return false;
        }
    }

    public record EvaluationResult(
        List<ActiveSetSummary> sets,
        Map<RpgStatKey, Double> totalBonusStats,
        List<ActiveProc> activeProcs
    ) {
        public static final EvaluationResult EMPTY = new EvaluationResult(List.of(), Map.of(), List.of());

        public int equippedPiecesOf(String setId) {
            for (ActiveSetSummary s : this.sets) {
                if (s.setId().equals(setId)) {
                    return s.equippedPieces();
                }
            }
            return 0;
        }

        public boolean isBonusActive(String setId, int requiredPieces) {
            for (ActiveSetSummary s : this.sets) {
                if (s.setId().equals(setId)) {
                    for (SetBonusStatus b : s.bonusStatuses()) {
                        if (b.requiredPieces() == requiredPieces && b.active()) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        public List<ActiveProc> procsForTrigger(String trigger) {
            if (trigger == null || trigger.isBlank() || this.activeProcs.isEmpty()) {
                return List.of();
            }
            List<ActiveProc> matched = new ArrayList<>();
            for (ActiveProc proc : this.activeProcs) {
                if (trigger.equalsIgnoreCase(proc.trigger())) {
                    matched.add(proc);
                }
            }
            return List.copyOf(matched);
        }
    }

    /**
     * Evaluates active sets from Minecraft {@link ItemStack}s (e.g. 10-slot equipment list).
     */
    public static EvaluationResult evaluateStacks(List<ItemStack> equippedStacks, RpgDataRegistry registry) {
        if (equippedStacks == null || equippedStacks.isEmpty() || registry == null) {
            return EvaluationResult.EMPTY;
        }
        List<RpgEquipmentData> dataList = new ArrayList<>(equippedStacks.size());
        for (ItemStack stack : equippedStacks) {
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            RpgEquipmentData eq = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
            if (eq != null && !eq.templateId().isBlank()) {
                dataList.add(eq);
            }
        }
        return evaluate(dataList, registry);
    }

    /**
     * Pure data-level evaluation (zero Minecraft registry/bootstrap dependency; ideal for tests & server logic).
     * Counts distinct equipped template pieces per set so duplicate copies of the same ring cannot double-count
     * toward a multi-piece set, while allowing 3+1 Rift mix-and-match and simultaneous armor + accessory sets.
     */
    public static EvaluationResult evaluate(List<RpgEquipmentData> equippedData, RpgDataRegistry registry) {
        if (equippedData == null || equippedData.isEmpty() || registry == null || registry.itemSets().isEmpty()) {
            return EvaluationResult.EMPTY;
        }

        // Build reverse lookup: piece templateId -> setId
        Map<String, String> templateToSet = new HashMap<>();
        for (RpgEquipmentModels.SetData setData : registry.itemSets().values()) {
            for (String pieceId : setData.pieceTemplateIds()) {
                templateToSet.put(pieceId, setData.id());
            }
        }

        Map<String, Set<String>> distinctTemplatesBySet = new LinkedHashMap<>();
        Map<String, Integer> fallbackCountBySet = new LinkedHashMap<>();

        for (RpgEquipmentData eq : equippedData) {
            if (eq == null || eq.templateId().isBlank()) {
                continue;
            }
            String setId = resolveSetId(eq, registry, templateToSet);
            if (setId.isBlank()) {
                continue;
            }
            distinctTemplatesBySet.computeIfAbsent(setId, k -> new HashSet<>()).add(eq.templateId());
            fallbackCountBySet.merge(setId, 1, Integer::sum);
        }

        if (distinctTemplatesBySet.isEmpty()) {
            return EvaluationResult.EMPTY;
        }

        List<ActiveSetSummary> summaries = new ArrayList<>();
        EnumMap<RpgStatKey, Double> totalStats = new EnumMap<>(RpgStatKey.class);
        List<ActiveProc> activeProcs = new ArrayList<>();

        for (var entry : distinctTemplatesBySet.entrySet()) {
            String setId = entry.getKey();
            RpgEquipmentModels.SetData setData = registry.findSet(setId).orElse(null);
            if (setData == null) {
                continue;
            }
            // Use distinct piece templates when piece list is known; supports standard 4pc/2pc sets accurately
            int pieceCount = setData.pieceTemplateIds().isEmpty()
                ? fallbackCountBySet.getOrDefault(setId, 0)
                : entry.getValue().size();
            int maxPieces = setData.pieceTemplateIds().isEmpty()
                ? setData.bonuses().stream().mapToInt(RpgEquipmentModels.SetBonus::requiredPieces).max().orElse(4)
                : setData.pieceTemplateIds().size();

            List<SetBonusStatus> statuses = new ArrayList<>(setData.bonuses().size());
            for (RpgEquipmentModels.SetBonus bonus : setData.bonuses()) {
                boolean active = pieceCount >= bonus.requiredPieces();
                ActiveProc proc = parseProc(setId, bonus.procEffect());
                statuses.add(new SetBonusStatus(
                    bonus.requiredPieces(),
                    active,
                    bonus.descKey(),
                    bonus.stats(),
                    proc
                ));
                if (active) {
                    for (var statEntry : bonus.stats().entrySet()) {
                        totalStats.merge(statEntry.getKey(), statEntry.getValue(), Double::sum);
                    }
                    if (proc != null) {
                        activeProcs.add(proc);
                    }
                }
            }

            summaries.add(new ActiveSetSummary(
                setData.id(),
                setData.nameKey(),
                setData.system(),
                pieceCount,
                maxPieces,
                List.copyOf(statuses)
            ));
        }

        return new EvaluationResult(
            List.copyOf(summaries),
            Collections.unmodifiableMap(totalStats),
            List.copyOf(activeProcs)
        );
    }

    private static String resolveSetId(
        RpgEquipmentData eq,
        RpgDataRegistry registry,
        Map<String, String> templateToSet
    ) {
        if (!eq.setId().isBlank()) {
            return eq.setId();
        }
        var tplOpt = registry.findItemTemplate(eq.templateId());
        if (tplOpt.isPresent() && !tplOpt.get().setId().isBlank()) {
            return tplOpt.get().setId();
        }
        return templateToSet.getOrDefault(eq.templateId(), "");
    }

    private static ActiveProc parseProc(String setId, JsonObject procJson) {
        if (procJson == null) {
            return null;
        }
        String procId = procJson.has("id") && procJson.get("id").isJsonPrimitive()
            ? procJson.get("id").getAsString() : setId + "_proc";
        String trigger = procJson.has("trigger") && procJson.get("trigger").isJsonPrimitive()
            ? procJson.get("trigger").getAsString() : "";
        int cd = procJson.has("cooldown_ticks") && procJson.get("cooldown_ticks").isJsonPrimitive()
            ? procJson.get("cooldown_ticks").getAsInt() : 0;

        Map<String, Double> params = new LinkedHashMap<>();
        if (procJson.has("params") && procJson.get("params").isJsonObject()) {
            JsonObject pObj = procJson.getAsJsonObject("params");
            for (String key : pObj.keySet()) {
                JsonElement el = pObj.get(key);
                if (el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
                    params.put(key, el.getAsDouble());
                }
            }
        }
        return new ActiveProc(setId, procId, trigger, cd, Collections.unmodifiableMap(params));
    }
}
