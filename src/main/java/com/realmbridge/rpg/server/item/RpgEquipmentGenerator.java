package com.realmbridge.rpg.server.item;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.math.RpgDamageFormula;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.common.registry.RpgItems;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

/**
 * Data-driven RPG equipment, gem, and material generator (docs/02 §2-§3 & docs/08 §4.1).
 *
 * <p>Populates {@link DataComponents#ITEM_MODEL} ({@code realmbridge:<item_model>}),
 * rarity-colored {@link DataComponents#CUSTOM_NAME}, armor {@link DataComponents#EQUIPPABLE},
 * and structured {@link RpgDataComponents#EQUIPMENT_DATA} / {@link RpgDataComponents#GEM_DATA}.
 */
public final class RpgEquipmentGenerator {
    private RpgEquipmentGenerator() {}

    public static boolean isGearCategory(String category) {
        if (category == null) {
            return false;
        }
        return switch (category.toLowerCase(Locale.ROOT)) {
            case "weapon", "offhand", "armor", "accessory", "relic" -> true;
            default -> false;
        };
    }

    /**
     * Pure deterministic RPG equipment data generation (zero Minecraft registry dependency; unit-testable).
     * Rolls T1-T5 random affixes respecting slot weights, iLvl tier gates, rarity affix counts,
     * unique-affix constraint, default gem socket count, and set membership.
     */
    public static RpgEquipmentData generateEquipmentData(
        RpgEquipmentModels.ItemTemplateData template,
        RpgRarity rarityOverride,
        int itemLevelOverride,
        RpgDataRegistry registry,
        Random rng
    ) {
        RpgRarity rarity = rarityOverride != null ? rarityOverride : template.baseRarity();
        int itemLevel = itemLevelOverride > 0 ? Math.min(30, itemLevelOverride) : Math.max(1, template.itemLevel());
        Random random = rng != null ? rng : new Random();

        if (!isGearCategory(template.category())) {
            return new RpgEquipmentData(
                template.id(),
                itemLevel,
                rarity.id(),
                0,
                0,
                List.of(),
                List.of(),
                "",
                "bind_on_pickup".equalsIgnoreCase(template.bindType())
            );
        }

        int affixCount = rollRangeInclusive(random, rarity.minAffixes(), rarity.maxAffixes());
        List<RpgEquipmentData.AffixInstance> rolledAffixes = rollAffixes(
            template.slot(), itemLevel, affixCount, Set.of(), registry, random
        );

        int socketCount = rollSocketCount(rarity, random);
        List<String> sockets = new ArrayList<>(socketCount);
        for (int i = 0; i < socketCount; i++) {
            sockets.add("");
        }

        boolean boundOnPickup = "bind_on_pickup".equalsIgnoreCase(template.bindType());
        return new RpgEquipmentData(
            template.id(),
            itemLevel,
            rarity.id(),
            0,
            0,
            List.copyOf(rolledAffixes),
            List.copyOf(sockets),
            template.setId() == null ? "" : template.setId(),
            boundOnPickup
        );
    }

    /**
     * Rolls up to {@code count} unique random affixes eligible for {@code slot} and {@code itemLevel},
     * skipping any affix ID present in {@code excludedAffixIds}.
     */
    public static List<RpgEquipmentData.AffixInstance> rollAffixes(
        String slot,
        int itemLevel,
        int count,
        Set<String> excludedAffixIds,
        RpgDataRegistry registry,
        Random rng
    ) {
        if (count <= 0 || registry == null || registry.itemAffixes().isEmpty()) {
            return List.of();
        }
        String normalizedSlot = normalizeAffixSlot(slot);
        List<RpgEquipmentModels.AffixData> candidates = new ArrayList<>();
        for (RpgEquipmentModels.AffixData affix : registry.itemAffixes().values()) {
            if (excludedAffixIds != null && excludedAffixIds.contains(affix.id())) {
                continue;
            }
            if (affix.allowedSlots().isEmpty() || affix.allowedSlots().contains(normalizedSlot)) {
                candidates.add(affix);
            }
        }
        if (candidates.isEmpty()) {
            return List.of();
        }

        List<RpgEquipmentData.AffixInstance> result = new ArrayList<>(count);
        Set<String> pickedIds = new HashSet<>();
        if (excludedAffixIds != null) {
            pickedIds.addAll(excludedAffixIds);
        }

        for (int i = 0; i < count && !candidates.isEmpty(); i++) {
            RpgEquipmentModels.AffixData chosen = pickWeightedAffix(candidates, normalizedSlot, rng);
            if (chosen == null) {
                break;
            }
            candidates.remove(chosen);
            if (!pickedIds.add(chosen.id())) {
                continue;
            }
            RpgEquipmentData.AffixInstance instance = rollSingleAffixInstance(chosen, itemLevel, rng);
            if (instance != null) {
                result.add(instance);
            }
        }
        return List.copyOf(result);
    }

    public static RpgEquipmentData.AffixInstance rollSingleAffixInstance(
        RpgEquipmentModels.AffixData affix,
        int itemLevel,
        Random rng
    ) {
        if (affix == null || affix.tiers().isEmpty()) {
            return null;
        }
        RpgEquipmentModels.AffixTier chosenTier = pickEligibleTier(affix.tiers(), itemLevel, rng);
        double minVal = Math.min(chosenTier.minValue(), chosenTier.maxValue());
        double maxVal = Math.max(chosenTier.minValue(), chosenTier.maxValue());
        double raw = minVal + (maxVal - minVal) * rng.nextDouble();
        boolean isRatio = affix.statKey().isPercentage() || "percent_add".equalsIgnoreCase(affix.operation());
        double rounded = isRatio
            ? Math.round(raw * 10000.0) / 10000.0
            : Math.round(raw * 10.0) / 10.0;
        return new RpgEquipmentData.AffixInstance(
            affix.id(),
            affix.statKey().key(),
            affix.operation(),
            chosenTier.tier(),
            rounded
        );
    }

    /**
     * Rolls default gem socket counts matching docs/02 §3.1:
     * Common=0, Uncommon=0..1, Rare=1, Epic=1..2, Legendary=2..3.
     */
    public static int rollSocketCount(RpgRarity rarity, Random rng) {
        return switch (rarity) {
            case COMMON -> 0;
            case UNCOMMON -> rng.nextDouble() < 0.45 ? 1 : 0;
            case RARE -> 1;
            case EPIC -> rng.nextDouble() < 0.55 ? 2 : 1;
            case LEGENDARY -> rng.nextDouble() < 0.45 ? 3 : 2;
        };
    }

    /**
     * Creates a fully configured RPG {@link ItemStack} with {@link DataComponents#ITEM_MODEL},
     * rarity-colored {@link DataComponents#CUSTOM_NAME}, armor {@link DataComponents#EQUIPPABLE} (if armor),
     * and {@link RpgDataComponents#EQUIPMENT_DATA}.
     */
    public static ItemStack createEquipmentStack(
        String templateId,
        RpgRarity rarityOverride,
        int itemLevelOverride,
        RpgDataRegistry registry,
        Random rng
    ) {
        var tplOpt = registry.findItemTemplate(templateId);
        if (tplOpt.isEmpty()) {
            return ItemStack.EMPTY;
        }
        RpgEquipmentModels.ItemTemplateData tpl = tplOpt.get();
        RpgEquipmentData data = generateEquipmentData(tpl, rarityOverride, itemLevelOverride, registry, rng);
        return buildStackFromData(tpl, data, 1);
    }

    /**
     * Builds an {@link ItemStack} from an existing {@link RpgEquipmentModels.ItemTemplateData} and
     * pre-built {@link RpgEquipmentData} (also usable for starter gear, crafting, or material drops).
     */
    public static ItemStack buildStackFromData(
        RpgEquipmentModels.ItemTemplateData template,
        RpgEquipmentData data,
        int count
    ) {
        Item baseItem = resolveBaseItem(template.category());
        int clampedCount = Math.max(1, Math.min(Math.max(1, template.stackSize()), count));
        ItemStack stack = new ItemStack(baseItem, clampedCount);

        Identifier modelId = Identifier.fromNamespaceAndPath(
            RpgMod.MOD_ID,
            template.itemModel().isBlank() ? template.id() : template.itemModel()
        );
        stack.set(DataComponents.ITEM_MODEL, modelId);

        RpgRarity rarity = RpgRarity.fromId(data.rarity());
        Component displayName = Component.translatable(template.nameKey())
            .withStyle(style -> style.withColor(rarity.colorRgb()).withItalic(false));
        stack.set(DataComponents.CUSTOM_NAME, displayName);
        stack.set(RpgDataComponents.EQUIPMENT_DATA.get(), data);

        // Make RPG armor natively equippable in Minecraft's 4 armor slots
        EquipmentSlot armorSlot = toVanillaArmorSlot(template.slot());
        if (armorSlot != null) {
            stack.set(DataComponents.EQUIPPABLE, Equippable.builder(armorSlot).build());
        }
        return stack;
    }

    /**
     * Creates a stackable RPG material / token / blueprint / consumable {@link ItemStack}.
     */
    public static ItemStack createMaterialStack(String templateId, int count, RpgDataRegistry registry) {
        var tplOpt = registry.findItemTemplate(templateId);
        if (tplOpt.isEmpty()) {
            return ItemStack.EMPTY;
        }
        RpgEquipmentModels.ItemTemplateData tpl = tplOpt.get();
        RpgEquipmentData marker = new RpgEquipmentData(
            tpl.id(), tpl.itemLevel(), tpl.baseRarity().id(), 0, 0, List.of(), List.of(), "", false
        );
        return buildStackFromData(tpl, marker, count);
    }

    /**
     * Creates a Western Magic Gem or Eastern Five-Element Spirit Stone {@link ItemStack}
     * with {@link DataComponents#ITEM_MODEL} and {@link RpgDataComponents#GEM_DATA}.
     */
    public static ItemStack createGemStack(String gemId, int count, RpgDataRegistry registry) {
        var gemOpt = registry.findGem(gemId);
        if (gemOpt.isEmpty()) {
            return ItemStack.EMPTY;
        }
        RpgEquipmentModels.GemDataDef gem = gemOpt.get();
        ItemStack stack = new ItemStack(RpgItems.RPG_GEM.get(), Math.max(1, Math.min(16, count)));

        Identifier modelId = Identifier.fromNamespaceAndPath(
            RpgMod.MOD_ID,
            gem.itemModel().isBlank() ? gem.id() : gem.itemModel()
        );
        stack.set(DataComponents.ITEM_MODEL, modelId);
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable(gem.nameKey())
            .withStyle(style -> style.withColor(gem.rarity().colorRgb()).withItalic(false)));
        stack.set(RpgDataComponents.GEM_DATA.get(), new RpgEquipmentData.GemData(
            gem.id(), gem.system(), gem.element().id(), gem.tier()
        ));
        return stack;
    }

    /**
     * Computes a deterministic RPG Gear Score (评分) for a single piece of equipment.
     */
    public static int computeGearScore(RpgEquipmentData eq, RpgDataRegistry registry) {
        if (eq == null || eq.templateId().isBlank()) {
            return 0;
        }
        RpgRarity rarity = RpgRarity.fromId(eq.rarity());
        double base = eq.itemLevel() * 12.0 * rarity.primaryStatMultiplier();
        double enhanceMult = RpgDamageFormula.enhancementMultiplier(eq.enhanceLevel());
        double affixScore = 0.0;
        for (RpgEquipmentData.AffixInstance affix : eq.affixes()) {
            affixScore += 18.0 + affix.tier() * 14.0;
        }
        double gemScore = 0.0;
        if (registry != null) {
            for (String gemId : eq.gemSockets()) {
                if (gemId != null && !gemId.isBlank()) {
                    int tier = registry.findGem(gemId).map(RpgEquipmentModels.GemDataDef::tier).orElse(1);
                    gemScore += tier * 35.0;
                }
            }
        }
        return (int) Math.round(base * enhanceMult + affixScore + gemScore);
    }

    private static Item resolveBaseItem(String category) {
        return switch (category == null ? "" : category.toLowerCase(Locale.ROOT)) {
            case "weapon" -> RpgItems.RPG_WEAPON.get();
            case "offhand" -> RpgItems.RPG_OFFHAND.get();
            case "armor" -> RpgItems.RPG_ARMOR.get();
            case "accessory" -> RpgItems.RPG_ACCESSORY.get();
            case "relic" -> RpgItems.RPG_RELIC.get();
            case "consumable" -> RpgItems.RPG_CONSUMABLE.get();
            case "quest_item" -> RpgItems.RPG_QUEST_ITEM.get();
            default -> RpgItems.RPG_MATERIAL.get();
        };
    }

    private static EquipmentSlot toVanillaArmorSlot(String slot) {
        if (slot == null) {
            return null;
        }
        return switch (slot.toLowerCase(Locale.ROOT)) {
            case "helmet" -> EquipmentSlot.HEAD;
            case "chestplate" -> EquipmentSlot.CHEST;
            case "leggings" -> EquipmentSlot.LEGS;
            case "boots" -> EquipmentSlot.FEET;
            default -> null;
        };
    }

    private static String normalizeAffixSlot(String slot) {
        if (slot == null) {
            return "none";
        }
        String lower = slot.toLowerCase(Locale.ROOT);
        if ("ring_left".equals(lower) || "ring_right".equals(lower)) {
            return "ring";
        }
        return lower;
    }

    private static RpgEquipmentModels.AffixData pickWeightedAffix(
        List<RpgEquipmentModels.AffixData> candidates,
        String slot,
        Random rng
    ) {
        int totalWeight = 0;
        for (RpgEquipmentModels.AffixData a : candidates) {
            totalWeight += Math.max(1, a.slotWeights().getOrDefault(slot, 50));
        }
        if (totalWeight <= 0) {
            return candidates.get(0);
        }
        int roll = rng.nextInt(totalWeight);
        int cursor = 0;
        for (RpgEquipmentModels.AffixData a : candidates) {
            cursor += Math.max(1, a.slotWeights().getOrDefault(slot, 50));
            if (roll < cursor) {
                return a;
            }
        }
        return candidates.get(candidates.size() - 1);
    }

    /**
     * Picks an affix tier appropriate for {@code itemLevel}: allows the current iLvl band and
     * one tier below (weighted toward higher-eligible tier so high iLvl gear rolls T3-T5 naturally).
     */
    private static RpgEquipmentModels.AffixTier pickEligibleTier(
        List<RpgEquipmentModels.AffixTier> tiers,
        int itemLevel,
        Random rng
    ) {
        List<RpgEquipmentModels.AffixTier> eligible = new ArrayList<>();
        RpgEquipmentModels.AffixTier exact = null;
        for (RpgEquipmentModels.AffixTier t : tiers) {
            if (itemLevel >= t.minIlvl() && itemLevel <= t.maxIlvl()) {
                exact = t;
                eligible.add(t);
            }
        }
        // Also allow 1 tier below the exact tier band for natural roll variance
        if (exact != null && exact.tier() > 1) {
            int lowerTierNum = exact.tier() - 1;
            for (RpgEquipmentModels.AffixTier t : tiers) {
                if (t.tier() == lowerTierNum && !eligible.contains(t)) {
                    eligible.add(t);
                }
            }
        }
        if (eligible.isEmpty()) {
            // Fallback: pick tier whose range is closest to itemLevel
            RpgEquipmentModels.AffixTier best = tiers.get(0);
            int bestDist = Integer.MAX_VALUE;
            for (RpgEquipmentModels.AffixTier t : tiers) {
                int dist = itemLevel < t.minIlvl() ? (t.minIlvl() - itemLevel)
                    : (itemLevel > t.maxIlvl() ? (itemLevel - t.maxIlvl()) : 0);
                if (dist < bestDist) {
                    bestDist = dist;
                    best = t;
                }
            }
            return best;
        }
        int totalWeight = 0;
        for (RpgEquipmentModels.AffixTier t : eligible) {
            int w = Math.max(1, t.weight());
            if (t == exact) {
                w = (int) Math.round(w * 2.2);
            }
            totalWeight += w;
        }
        int roll = rng.nextInt(Math.max(1, totalWeight));
        int cursor = 0;
        for (RpgEquipmentModels.AffixTier t : eligible) {
            int w = Math.max(1, t.weight());
            if (t == exact) {
                w = (int) Math.round(w * 2.2);
            }
            cursor += w;
            if (roll < cursor) {
                return t;
            }
        }
        return eligible.get(0);
    }

    private static int rollRangeInclusive(Random rng, int min, int max) {
        if (max <= min) {
            return Math.max(0, min);
        }
        return min + rng.nextInt(max - min + 1);
    }
}
