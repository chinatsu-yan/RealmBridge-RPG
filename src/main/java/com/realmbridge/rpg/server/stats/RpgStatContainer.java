package com.realmbridge.rpg.server.stats;

import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgElement;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.math.RpgDamageFormula;
import com.realmbridge.rpg.common.math.StatModifier;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/**
 * Server-authoritative dirty-flagged RPG stat aggregation container (docs/02 §1 & docs/06 §2).
 * Computes all 36 stats using the 4-stage formula:
 * {@code FinalStat = (Base + FlatBonus) * (1 + PercentAdd) * prod(SpecialMult)}
 * followed by dynamic post-pass stat conversions (e.g. Solo Stance tank DEF/HP -> ATK conversion).
 */
public final class RpgStatContainer {
    private static final String SOURCE_CLASS_BASE = "class_base";
    private static final String SOURCE_CLASS_BRANCH = "class_branch";
    private static final String SOURCE_CLASS_SPEC = "class_spec";
    private static final String SOURCE_EQUIPMENT = "equipment";
    private static final String SOURCE_GEMS = "gems";
    private static final String SOURCE_SETS = "sets";
    private static final String SOURCE_SOLO_STANCE = "solo_stance";

    private final Map<String, List<StatModifier>> modifiersBySource = new LinkedHashMap<>();
    private final List<RpgClassData.StatConversion> statConversions = new ArrayList<>();
    private final EnumMap<RpgStatKey, Double> cachedStats = new EnumMap<>(RpgStatKey.class);
    private boolean dirty = true;

    public RpgStatContainer() {
        recalculateIfDirty();
    }

    public void setSourceModifiers(String sourceId, List<StatModifier> modifiers) {
        if (modifiers == null || modifiers.isEmpty()) {
            if (this.modifiersBySource.remove(sourceId) != null) {
                this.dirty = true;
            }
            return;
        }
        this.modifiersBySource.put(sourceId, List.copyOf(modifiers));
        this.dirty = true;
    }

    public void clearSource(String sourceId) {
        if (this.modifiersBySource.remove(sourceId) != null) {
            this.dirty = true;
        }
    }

    public void setStatConversions(List<RpgClassData.StatConversion> conversions) {
        this.statConversions.clear();
        if (conversions != null) {
            this.statConversions.addAll(conversions);
        }
        this.dirty = true;
    }

    public void clearAll() {
        this.modifiersBySource.clear();
        this.statConversions.clear();
        this.dirty = true;
    }

    public void markDirty() {
        this.dirty = true;
    }

    public double getStat(RpgStatKey key) {
        recalculateIfDirty();
        return this.cachedStats.getOrDefault(key, key.defaultBase());
    }

    public double getElementalDamageBonus(RpgElement element) {
        return getStat(element.damageStatKey()) + getStat(RpgStatKey.ALL_ELEM_DMG);
    }

    public double getElementalResistance(RpgElement element) {
        return Math.max(-0.50, Math.min(0.75, getStat(element.resistanceStatKey()) + getStat(RpgStatKey.ALL_ELEM_RES)));
    }

    public Map<String, Double> toSnapshotMap() {
        recalculateIfDirty();
        Map<String, Double> snapshot = new LinkedHashMap<>();
        for (RpgStatKey key : RpgStatKey.values()) {
            snapshot.put(key.key(), this.cachedStats.get(key));
        }
        return Collections.unmodifiableMap(snapshot);
    }

    /**
     * Rebuilds all deterministic non-buff stat layers from player profile, datapack definitions,
     * 10-slot equipment, socketed gems, active set bonuses, and Solo Stance compensation.
     */
    public void rebuildFromProfile(
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        List<ItemStack> equippedItems,
        boolean soloStanceActive
    ) {
        List<RpgEquipmentData> equipmentDataList = new ArrayList<>();
        if (equippedItems != null) {
            for (ItemStack stack : equippedItems) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                RpgEquipmentData eq = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
                if (eq != null && !eq.templateId().isBlank()) {
                    equipmentDataList.add(eq);
                }
            }
        }
        rebuildFromEquipmentData(profile, registry, equipmentDataList, soloStanceActive);
    }

    /**
     * Pure data-level stat rebuild (no Minecraft ItemStack/Bootstrap dependency; ideal for unit testing and server sims).
     */
    public void rebuildFromEquipmentData(
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        List<RpgEquipmentData> equippedData,
        boolean soloStanceActive
    ) {
        int level = profile.level();
        int growthSteps = Math.max(0, level - 1);

        // 1. Class archetype Lv.1 base + growth + milestones
        List<StatModifier> baseMods = new ArrayList<>();
        RpgClassData archetype = registry.findClass(profile.classProgress().archetypeId()).orElse(null);
        if (archetype != null) {
            for (var entry : archetype.baseStatsLv1().entrySet()) {
                double val = entry.getValue();
                double growth = archetype.growthPerLevel().getOrDefault(entry.getKey(), 0.0);
                baseMods.add(StatModifier.base(SOURCE_CLASS_BASE, entry.getKey(), val + growth * growthSteps));
            }
            for (var entry : archetype.growthPerLevel().entrySet()) {
                if (!archetype.baseStatsLv1().containsKey(entry.getKey())) {
                    baseMods.add(StatModifier.flat(SOURCE_CLASS_BASE, entry.getKey(), entry.getValue() * growthSteps));
                }
            }
            applyMilestones(baseMods, archetype, level);
        } else {
            // Sensible Lv.1-30 default curve before class selection
            baseMods.add(StatModifier.base(SOURCE_CLASS_BASE, RpgStatKey.MAX_HP, 200.0 + growthSteps * 65.0));
            baseMods.add(StatModifier.base(SOURCE_CLASS_BASE, RpgStatKey.PHYS_ATK, 22.0 + growthSteps * 6.5));
            baseMods.add(StatModifier.base(SOURCE_CLASS_BASE, RpgStatKey.MAGIC_ATK, 22.0 + growthSteps * 6.5));
            baseMods.add(StatModifier.base(SOURCE_CLASS_BASE, RpgStatKey.PHYS_DEF, 18.0 + growthSteps * 4.0));
            baseMods.add(StatModifier.base(SOURCE_CLASS_BASE, RpgStatKey.MAGIC_DEF, 18.0 + growthSteps * 4.0));
        }
        setSourceModifiers(SOURCE_CLASS_BASE, baseMods);

        // 2. Branch & Specialization bonuses
        RpgClassData branch = registry.findClass(profile.classProgress().branchId()).orElse(null);
        RpgClassData spec = registry.findClass(profile.classProgress().specializationId()).orElse(null);

        setSourceModifiers(SOURCE_CLASS_BRANCH, buildFlatBonuses(SOURCE_CLASS_BRANCH, branch));
        setSourceModifiers(SOURCE_CLASS_SPEC, buildFlatBonuses(SOURCE_CLASS_SPEC, spec));

        // 3. 10-slot equipment, affixes, gems, and set counts
        List<StatModifier> equipMods = new ArrayList<>();
        List<StatModifier> gemMods = new ArrayList<>();
        Map<String, Integer> setPieceCounts = new HashMap<>();

        if (equippedData != null) {
            for (RpgEquipmentData eq : equippedData) {
                if (eq == null || eq.templateId().isBlank()) {
                    continue;
                }
                var templateOpt = registry.findItemTemplate(eq.templateId());
                if (templateOpt.isPresent()) {
                    RpgEquipmentModels.ItemTemplateData tpl = templateOpt.get();
                    double rarityMult = RpgRarity.fromId(eq.rarity()).primaryStatMultiplier();
                    double enhanceMult = RpgDamageFormula.enhancementMultiplier(eq.enhanceLevel());
                    double totalPrimaryMult = rarityMult * enhanceMult;
                    for (var statEntry : tpl.baseStats().entrySet()) {
                        equipMods.add(StatModifier.flat(
                            SOURCE_EQUIPMENT, statEntry.getKey(), statEntry.getValue() * totalPrimaryMult
                        ));
                    }
                    String effectiveSetId = !eq.setId().isBlank() ? eq.setId() : tpl.setId();
                    if (!effectiveSetId.isBlank()) {
                        setPieceCounts.merge(effectiveSetId, 1, Integer::sum);
                    }
                } else if (!eq.setId().isBlank()) {
                    setPieceCounts.merge(eq.setId(), 1, Integer::sum);
                }

                for (RpgEquipmentData.AffixInstance affix : eq.affixes()) {
                    RpgStatKey.fromKey(affix.statKey()).ifPresent(key -> {
                        if ("percent_add".equalsIgnoreCase(affix.operation())) {
                            equipMods.add(StatModifier.percentAdd(SOURCE_EQUIPMENT, key, affix.value()));
                        } else {
                            equipMods.add(StatModifier.flat(SOURCE_EQUIPMENT, key, affix.value()));
                        }
                    });
                }

                for (String gemId : eq.gemSockets()) {
                    registry.findGem(gemId).ifPresent(gem -> {
                        for (var statEntry : gem.stats().entrySet()) {
                            gemMods.add(StatModifier.flat(SOURCE_GEMS, statEntry.getKey(), statEntry.getValue()));
                        }
                    });
                }
            }
        }
        setSourceModifiers(SOURCE_EQUIPMENT, equipMods);
        setSourceModifiers(SOURCE_GEMS, gemMods);

        // 4. Active 2pc / 4pc set bonuses
        List<StatModifier> setMods = new ArrayList<>();
        for (var entry : setPieceCounts.entrySet()) {
            int count = entry.getValue();
            registry.findSet(entry.getKey()).ifPresent(setData -> {
                for (RpgEquipmentModels.SetBonus bonus : setData.bonuses()) {
                    if (count >= bonus.requiredPieces()) {
                        for (var statEntry : bonus.stats().entrySet()) {
                            setMods.add(StatModifier.flat(SOURCE_SETS, statEntry.getKey(), statEntry.getValue()));
                        }
                    }
                }
            });
        }
        setSourceModifiers(SOURCE_SETS, setMods);

        // 5. Solo Stance dynamic compensation (spec overrides branch)
        RpgClassData.SoloStanceDef soloDef = null;
        if (spec != null && spec.soloStance() != null) {
            soloDef = spec.soloStance();
        } else if (branch != null && branch.soloStance() != null) {
            soloDef = branch.soloStance();
        }

        if (soloStanceActive && soloDef != null && soloDef.enabled()) {
            List<StatModifier> soloMods = new ArrayList<>();
            for (var entry : soloDef.flatBonuses().entrySet()) {
                soloMods.add(StatModifier.flat(SOURCE_SOLO_STANCE, entry.getKey(), entry.getValue()));
            }
            setSourceModifiers(SOURCE_SOLO_STANCE, soloMods);
            setStatConversions(soloDef.statConversions());
        } else {
            clearSource(SOURCE_SOLO_STANCE);
            setStatConversions(List.of());
        }

        recalculateIfDirty();
    }

    private static void applyMilestones(List<StatModifier> mods, RpgClassData archetype, int level) {
        if (level >= 10 && archetype.tierMilestoneBonuses().containsKey("lv10")) {
            for (var e : archetype.tierMilestoneBonuses().get("lv10").entrySet()) {
                mods.add(StatModifier.flat(SOURCE_CLASS_BASE, e.getKey(), e.getValue()));
            }
        }
        if (level >= 20 && archetype.tierMilestoneBonuses().containsKey("lv20")) {
            for (var e : archetype.tierMilestoneBonuses().get("lv20").entrySet()) {
                mods.add(StatModifier.flat(SOURCE_CLASS_BASE, e.getKey(), e.getValue()));
            }
        }
        if (level >= 30 && archetype.tierMilestoneBonuses().containsKey("lv30")) {
            for (var e : archetype.tierMilestoneBonuses().get("lv30").entrySet()) {
                mods.add(StatModifier.flat(SOURCE_CLASS_BASE, e.getKey(), e.getValue()));
            }
        }
    }

    private static List<StatModifier> buildFlatBonuses(String sourceId, RpgClassData classData) {
        if (classData == null || classData.statBonuses().isEmpty()) {
            return List.of();
        }
        List<StatModifier> mods = new ArrayList<>();
        for (var entry : classData.statBonuses().entrySet()) {
            mods.add(StatModifier.flat(sourceId, entry.getKey(), entry.getValue()));
        }
        return mods;
    }

    public void recalculateIfDirty() {
        if (!this.dirty) {
            return;
        }
        EnumMap<RpgStatKey, Double> baseMap = new EnumMap<>(RpgStatKey.class);
        EnumMap<RpgStatKey, Double> flatMap = new EnumMap<>(RpgStatKey.class);
        EnumMap<RpgStatKey, Double> pctAddMap = new EnumMap<>(RpgStatKey.class);
        EnumMap<RpgStatKey, Double> specialMultMap = new EnumMap<>(RpgStatKey.class);

        for (RpgStatKey key : RpgStatKey.values()) {
            baseMap.put(key, key.defaultBase());
            flatMap.put(key, 0.0);
            pctAddMap.put(key, 0.0);
            specialMultMap.put(key, 1.0);
        }

        // Track whether an explicit BASE modifier replaced the enum default base
        EnumMap<RpgStatKey, Boolean> hasExplicitBase = new EnumMap<>(RpgStatKey.class);

        for (List<StatModifier> modList : this.modifiersBySource.values()) {
            for (StatModifier mod : modList) {
                RpgStatKey key = mod.statKey();
                switch (mod.operation()) {
                    case BASE -> {
                        if (Boolean.TRUE.equals(hasExplicitBase.get(key))) {
                            baseMap.put(key, baseMap.get(key) + mod.value());
                        } else {
                            baseMap.put(key, mod.value());
                            hasExplicitBase.put(key, Boolean.TRUE);
                        }
                    }
                    case FLAT -> flatMap.put(key, flatMap.get(key) + mod.value());
                    case PERCENT_ADD -> pctAddMap.put(key, pctAddMap.get(key) + mod.value());
                    case SPECIAL_MULT -> specialMultMap.put(key, specialMultMap.get(key) * mod.value());
                }
            }
        }

        // Pass 1: 4-stage formula
        for (RpgStatKey key : RpgStatKey.values()) {
            double finalVal = RpgDamageFormula.aggregateStat(
                key,
                baseMap.get(key),
                flatMap.get(key),
                pctAddMap.get(key),
                specialMultMap.get(key)
            );
            this.cachedStats.put(key, finalVal);
        }

        // Pass 2: Dynamic Solo Stance stat conversions (read from Pass 1 snapshot to avoid cycles)
        if (!this.statConversions.isEmpty()) {
            EnumMap<RpgStatKey, Double> snapshot = new EnumMap<>(this.cachedStats);
            for (RpgClassData.StatConversion conv : this.statConversions) {
                double sourceVal = snapshot.getOrDefault(conv.fromStat(), 0.0);
                double added = sourceVal * conv.ratio();
                if (added != 0.0) {
                    double next = conv.toStat().clamp(this.cachedStats.get(conv.toStat()) + added);
                    this.cachedStats.put(conv.toStat(), next);
                }
            }
        }

        this.dirty = false;
    }
}
