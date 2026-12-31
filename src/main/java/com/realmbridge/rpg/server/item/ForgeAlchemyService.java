package com.realmbridge.rpg.server.item;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.math.RpgDamageFormula;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.m2.S2C_ForgeResultPacket;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.storage.PlayerProfileRepository;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Server-authoritative 4-tab Blacksmith / Alchemy Pavilion progression service (docs/02 §4):
 * <ol>
 *   <li><b>Enhance (+0..+15) &amp; Lossless Inherit</b>: guaranteed +0..+6, never-break never-downgrade
 *       +7..+15 with blessing pity accumulation (100 = guaranteed), milestones at +5/+10/+15,
 *       and lossless {@code -1} level transfer to same-slot gear of equal or higher iLvl.</li>
 *   <li><b>Reforge with Affix Lock</b>: lock up to 1 affix using {@code mat_affix_lock_seal},
 *       caches preview per-player on server, player explicitly chooses keep-old or replace-new.</li>
 *   <li><b>Gem / Spirit Stone</b>: socket, lossless unsocket, and 3-to-1 synthesis ({@code T1 -> T4}).</li>
 *   <li><b>Batch Salvage</b>: disassembles unbound unenhanced (+0) inventory equipment at or below
 *       a chosen rarity threshold into enhance stones, reforge stones, and gold.</li>
 * </ol>
 */
public final class ForgeAlchemyService {
    public static final int MAX_ENHANCE_LEVEL = RpgDamageFormula.MAX_ENHANCE_LEVEL; // 15
    public static final int GUARANTEED_SAFE_ENHANCE = 6; // +0..+6 => 100% success
    public static final int BLESS_PITY_CAP = 100;

    public static final String MAT_ENHANCE_T1 = "mat_enhance_stone_t1";
    public static final String MAT_ENHANCE_T2 = "mat_enhance_stone_t2";
    public static final String MAT_ENHANCE_T3 = "mat_enhance_stone_t3";
    public static final String MAT_REFORGE_STONE = "mat_reforge_stone";
    public static final String MAT_AFFIX_LOCK_SEAL = "mat_affix_lock_seal";
    public static final String MAT_INHERIT_SCROLL = "mat_inherit_scroll";

    private static final ForgeAlchemyService INSTANCE = new ForgeAlchemyService();

    private final Map<UUID, PendingReforgeSession> pendingReforges = new ConcurrentHashMap<>();

    private ForgeAlchemyService() {}

    public static ForgeAlchemyService getInstance() {
        return INSTANCE;
    }

    public record EnhanceCost(
        String stoneTemplateId,
        int stoneCount,
        long goldCost,
        double baseSuccessChance,
        int blessGainOnFail
    ) {}

    public record EnhanceOutcome(
        boolean attempted,
        boolean succeeded,
        boolean triggeredPity,
        boolean milestoneReached,
        String messageKey,
        RpgEquipmentData updatedData
    ) {}

    public record InheritOutcome(
        boolean success,
        String messageKey,
        RpgEquipmentData updatedSource,
        RpgEquipmentData updatedTarget,
        int transferredLevel
    ) {}

    public record ReforgePreviewOutcome(
        boolean success,
        String messageKey,
        RpgEquipmentData previewData,
        int lockedAffixIndex
    ) {}

    public record PendingReforgeSession(
        int inventorySlot,
        RpgEquipmentData originalData,
        RpgEquipmentData previewData,
        int lockedAffixIndex,
        long createdGameTick
    ) {}

    public record GemOpOutcome(
        boolean success,
        String messageKey,
        RpgEquipmentData updatedGear,
        String returnedGemId
    ) {}

    public record GemSynthesisOutcome(
        boolean success,
        String messageKey,
        String resultGemId,
        int consumedCount,
        long goldCost
    ) {}

    public record SalvageSummary(
        int itemsSalvaged,
        long goldGained,
        Map<String, Integer> materialsGained
    ) {}

    // -------------------------------------------------------------------------
    // Pure Rules & Calculations (Unit-Testable without Minecraft Runtime)
    // -------------------------------------------------------------------------

    /**
     * Computes stone tier, stone count, gold cost, base success chance, and blessing pity gain
     * for attempting to enhance from {@code currentLevel} to {@code currentLevel + 1}.
     */
    public static EnhanceCost computeEnhanceCost(int currentLevel) {
        int lv = Math.max(0, Math.min(MAX_ENHANCE_LEVEL - 1, currentLevel));
        int nextLevel = lv + 1;

        String stoneId;
        if (lv < 5) {
            stoneId = MAT_ENHANCE_T1;
        } else if (lv < 10) {
            stoneId = MAT_ENHANCE_T2;
        } else {
            stoneId = MAT_ENHANCE_T3;
        }
        int stoneCount = 1 + (lv / 3);
        long goldCost = 50L * nextLevel * (1 + lv / 5);

        double chance;
        int blessGain;
        if (nextLevel <= GUARANTEED_SAFE_ENHANCE) {
            chance = 1.0;
            blessGain = 0;
        } else {
            chance = switch (nextLevel) {
                case 7 -> 0.85;
                case 8 -> 0.75;
                case 9 -> 0.65;
                case 10 -> 0.55;
                case 11 -> 0.45;
                case 12 -> 0.35;
                case 13 -> 0.28;
                case 14 -> 0.22;
                default -> 0.15; // +15
            };
            blessGain = nextLevel <= 10 ? 25 : (nextLevel <= 13 ? 20 : 15);
        }
        return new EnhanceCost(stoneId, stoneCount, goldCost, chance, blessGain);
    }

    /**
     * Pure enhancement attempt: +0..+6 guaranteed, +7..+15 never breaks / never downgrades,
     * failure accumulates {@code blessProgress} up to 100, and {@code blessProgress >= 100}
     * guarantees the next attempt and resets blessing to 0.
     * Milestones at +5, +10, +15 boost one existing random affix by +8%.
     */
    public static EnhanceOutcome attemptEnhance(RpgEquipmentData current, Random rng) {
        if (current == null || current.templateId().isBlank()) {
            return new EnhanceOutcome(false, false, false, false, "realmbridge.m2.forge.invalid_item", current);
        }
        if (current.enhanceLevel() >= MAX_ENHANCE_LEVEL) {
            return new EnhanceOutcome(false, false, false, false, "realmbridge.m2.forge.already_max", current);
        }
        Random random = rng != null ? rng : new Random();
        EnhanceCost cost = computeEnhanceCost(current.enhanceLevel());
        boolean pityGuaranteed = current.blessProgress() >= BLESS_PITY_CAP;
        boolean succeeded = pityGuaranteed || cost.baseSuccessChance() >= 1.0 || random.nextDouble() < cost.baseSuccessChance();

        if (succeeded) {
            int nextLv = current.enhanceLevel() + 1;
            boolean milestone = (nextLv == 5 || nextLv == 10 || nextLv == 15);
            List<RpgEquipmentData.AffixInstance> affixes = current.affixes();
            if (milestone && !affixes.isEmpty()) {
                affixes = boostRandomAffixForMilestone(affixes, random);
            }
            RpgEquipmentData next = new RpgEquipmentData(
                current.templateId(),
                current.itemLevel(),
                current.rarity(),
                nextLv,
                0, // reset blessing pity on success
                affixes,
                current.gemSockets(),
                current.setId(),
                current.bound()
            );
            String key = pityGuaranteed
                ? "realmbridge.m2.forge.enhance_pity_success"
                : (milestone ? "realmbridge.m2.forge.enhance_milestone" : "realmbridge.m2.forge.enhance_success");
            return new EnhanceOutcome(true, true, pityGuaranteed, milestone, key, next);
        }

        // Never breaks, never downgrades; accumulate blessing pity up to 100
        int nextBless = Math.min(BLESS_PITY_CAP, current.blessProgress() + cost.blessGainOnFail());
        RpgEquipmentData next = new RpgEquipmentData(
            current.templateId(),
            current.itemLevel(),
            current.rarity(),
            current.enhanceLevel(),
            nextBless,
            current.affixes(),
            current.gemSockets(),
            current.setId(),
            current.bound()
        );
        return new EnhanceOutcome(true, false, false, false, "realmbridge.m2.forge.enhance_fail_blessed", next);
    }

    /**
     * Pure lossless enhancement inheritance ({@code sourceEnhance - 1}, never breaks either item).
     * Requires identical normalized slot, {@code target.itemLevel >= source.itemLevel},
     * and {@code source.enhanceLevel - 1 > target.enhanceLevel}.
     */
    public static InheritOutcome computeLosslessInherit(
        RpgEquipmentData source,
        RpgEquipmentModels.ItemTemplateData sourceTpl,
        RpgEquipmentData target,
        RpgEquipmentModels.ItemTemplateData targetTpl
    ) {
        if (source == null || target == null || sourceTpl == null || targetTpl == null) {
            return new InheritOutcome(false, "realmbridge.m2.forge.invalid_item", source, target, 0);
        }
        if (!normalizeSlot(sourceTpl.slot()).equals(normalizeSlot(targetTpl.slot()))) {
            return new InheritOutcome(false, "realmbridge.m2.forge.inherit_slot_mismatch", source, target, 0);
        }
        if (target.itemLevel() < source.itemLevel()) {
            return new InheritOutcome(false, "realmbridge.m2.forge.inherit_ilvl_too_low", source, target, 0);
        }
        int transferred = source.enhanceLevel() - 1;
        if (transferred <= 0 || transferred <= target.enhanceLevel()) {
            return new InheritOutcome(false, "realmbridge.m2.forge.inherit_level_too_low", source, target, 0);
        }

        RpgEquipmentData nextSource = new RpgEquipmentData(
            source.templateId(), source.itemLevel(), source.rarity(),
            0, 0, source.affixes(), source.gemSockets(), source.setId(), source.bound()
        );
        RpgEquipmentData nextTarget = new RpgEquipmentData(
            target.templateId(), target.itemLevel(), target.rarity(),
            transferred, 0, target.affixes(), target.gemSockets(), target.setId(), target.bound()
        );
        return new InheritOutcome(true, "realmbridge.m2.forge.inherit_success", nextSource, nextTarget, transferred);
    }

    public static long computeInheritGoldCost(int sourceEnhanceLevel) {
        return Math.max(150L, 150L * sourceEnhanceLevel);
    }

    public static long computeReforgeGoldCost(int itemLevel, boolean lockAffix) {
        return 120L + Math.max(1, itemLevel) * 15L + (lockAffix ? 100L : 0L);
    }

    /**
     * Pure reforge preview generator: optionally locks 1 existing affix at {@code lockedAffixIndex}
     * (preserving it identically) and rolls replacement affixes for all remaining slots without duplicating IDs.
     */
    public static ReforgePreviewOutcome generateReforgePreview(
        RpgEquipmentData current,
        RpgEquipmentModels.ItemTemplateData template,
        int lockedAffixIndex,
        RpgDataRegistry registry,
        Random rng
    ) {
        if (current == null || template == null || !RpgEquipmentGenerator.isGearCategory(template.category())) {
            return new ReforgePreviewOutcome(false, "realmbridge.m2.forge.invalid_item", current, -1);
        }
        RpgRarity rarity = RpgRarity.fromId(current.rarity());
        int targetCount = Math.max(current.affixes().size(), rarity.minAffixes());
        if (targetCount <= 0) {
            return new ReforgePreviewOutcome(false, "realmbridge.m2.forge.no_affixes_to_reforge", current, -1);
        }
        if (lockedAffixIndex >= current.affixes().size()) {
            return new ReforgePreviewOutcome(false, "realmbridge.m2.forge.invalid_lock_index", current, -1);
        }

        Random random = rng != null ? rng : new Random();
        List<RpgEquipmentData.AffixInstance> nextAffixes = new ArrayList<>(targetCount);
        Set<String> excluded = new HashSet<>();

        RpgEquipmentData.AffixInstance locked = null;
        if (lockedAffixIndex >= 0) {
            locked = current.affixes().get(lockedAffixIndex);
            excluded.add(locked.affixId());
        }

        int rollCount = locked != null ? Math.max(0, targetCount - 1) : targetCount;
        List<RpgEquipmentData.AffixInstance> rolled = RpgEquipmentGenerator.rollAffixes(
            template.slot(), current.itemLevel(), rollCount, excluded, registry, random
        );

        if (locked != null) {
            int insertPos = Math.min(lockedAffixIndex, rolled.size());
            nextAffixes.addAll(rolled);
            nextAffixes.add(insertPos, locked);
        } else {
            nextAffixes.addAll(rolled);
        }

        RpgEquipmentData preview = new RpgEquipmentData(
            current.templateId(),
            current.itemLevel(),
            current.rarity(),
            current.enhanceLevel(),
            current.blessProgress(),
            List.copyOf(nextAffixes),
            current.gemSockets(),
            current.setId(),
            current.bound()
        );
        return new ReforgePreviewOutcome(true, "realmbridge.m2.forge.reforge_preview_ready", preview, lockedAffixIndex);
    }

    /**
     * Pure gem socket operation placing {@code gemId} into empty {@code socketIndex}.
     */
    public static GemOpOutcome socketGemPure(
        RpgEquipmentData gear,
        int socketIndex,
        String gemId,
        RpgDataRegistry registry
    ) {
        if (gear == null || gear.gemSockets().isEmpty()) {
            return new GemOpOutcome(false, "realmbridge.m2.forge.no_sockets", gear, "");
        }
        if (socketIndex < 0 || socketIndex >= gear.gemSockets().size()) {
            return new GemOpOutcome(false, "realmbridge.m2.forge.invalid_socket", gear, "");
        }
        if (!gear.gemSockets().get(socketIndex).isBlank()) {
            return new GemOpOutcome(false, "realmbridge.m2.forge.socket_occupied", gear, "");
        }
        if (registry.findGem(gemId).isEmpty()) {
            return new GemOpOutcome(false, "realmbridge.m2.forge.invalid_gem", gear, "");
        }
        List<String> nextSockets = new ArrayList<>(gear.gemSockets());
        nextSockets.set(socketIndex, gemId);
        RpgEquipmentData next = new RpgEquipmentData(
            gear.templateId(), gear.itemLevel(), gear.rarity(), gear.enhanceLevel(), gear.blessProgress(),
            gear.affixes(), List.copyOf(nextSockets), gear.setId(), gear.bound()
        );
        return new GemOpOutcome(true, "realmbridge.m2.forge.gem_socketed", next, "");
    }

    /**
     * Pure lossless gem unsocket returning the removed {@code gemId}.
     */
    public static GemOpOutcome unsocketGemPure(RpgEquipmentData gear, int socketIndex) {
        if (gear == null || socketIndex < 0 || socketIndex >= gear.gemSockets().size()) {
            return new GemOpOutcome(false, "realmbridge.m2.forge.invalid_socket", gear, "");
        }
        String existing = gear.gemSockets().get(socketIndex);
        if (existing == null || existing.isBlank()) {
            return new GemOpOutcome(false, "realmbridge.m2.forge.socket_empty", gear, "");
        }
        List<String> nextSockets = new ArrayList<>(gear.gemSockets());
        nextSockets.set(socketIndex, "");
        RpgEquipmentData next = new RpgEquipmentData(
            gear.templateId(), gear.itemLevel(), gear.rarity(), gear.enhanceLevel(), gear.blessProgress(),
            gear.affixes(), List.copyOf(nextSockets), gear.setId(), gear.bound()
        );
        return new GemOpOutcome(true, "realmbridge.m2.forge.gem_unsocketed", next, existing);
    }

    /**
     * Pure 3-to-1 gem synthesis validation ({@code T1 -> T2 -> T3 -> T4}).
     */
    public static GemSynthesisOutcome validateGemSynthesis(
        String gemId,
        int ownedCount,
        long playerGold,
        RpgDataRegistry registry
    ) {
        var gemOpt = registry.findGem(gemId);
        if (gemOpt.isEmpty()) {
            return new GemSynthesisOutcome(false, "realmbridge.m2.forge.invalid_gem", "", 0, 0L);
        }
        RpgEquipmentModels.GemDataDef gem = gemOpt.get();
        if (gem.tier() >= 4 || gem.upgradeResultId().isBlank() || gem.upgradeCostCount() <= 0) {
            return new GemSynthesisOutcome(false, "realmbridge.m2.forge.gem_max_tier", "", 0, 0L);
        }
        int required = gem.upgradeCostCount();
        long goldCost = Math.max(0L, gem.upgradeCostGold());
        if (ownedCount < required) {
            return new GemSynthesisOutcome(false, "realmbridge.m2.forge.insufficient_gems", "", required, goldCost);
        }
        if (playerGold < goldCost) {
            return new GemSynthesisOutcome(false, "realmbridge.m2.forge.insufficient_gold", "", required, goldCost);
        }
        if (registry.findGem(gem.upgradeResultId()).isEmpty()) {
            return new GemSynthesisOutcome(false, "realmbridge.m2.forge.invalid_gem", "", required, goldCost);
        }
        return new GemSynthesisOutcome(true, "realmbridge.m2.forge.gem_synthesized", gem.upgradeResultId(), required, goldCost);
    }

    /**
     * Pure eligibility check for batch salvage: must be gear, unbound, unenhanced (+0),
     * and rarity ordinal {@code <= maxRarity.ordinal()}.
     */
    public static boolean isEligibleForBatchSalvage(
        RpgEquipmentData eq,
        RpgEquipmentModels.ItemTemplateData template,
        RpgRarity maxRarity
    ) {
        if (eq == null || template == null || maxRarity == null) {
            return false;
        }
        if (!RpgEquipmentGenerator.isGearCategory(template.category())) {
            return false;
        }
        if (eq.bound() || eq.enhanceLevel() > 0) {
            return false;
        }
        RpgRarity itemRarity = RpgRarity.fromId(eq.rarity());
        return itemRarity.ordinal() <= maxRarity.ordinal();
    }

    /**
     * Pure salvage yield calculator reading {@code salvage_outputs} from template JSON with
     * deterministic fallback yields by iLvl/rarity.
     */
    public static SalvageSummary calculateBatchSalvageYield(
        List<RpgEquipmentData> salvageList,
        RpgDataRegistry registry,
        Random rng
    ) {
        if (salvageList == null || salvageList.isEmpty()) {
            return new SalvageSummary(0, 0L, Map.of());
        }
        Random random = rng != null ? rng : new Random();
        Map<String, Integer> mats = new LinkedHashMap<>();
        long totalGold = 0L;
        int count = 0;

        for (RpgEquipmentData eq : salvageList) {
            var tplOpt = registry.findItemTemplate(eq.templateId());
            if (tplOpt.isEmpty()) {
                continue;
            }
            RpgEquipmentModels.ItemTemplateData tpl = tplOpt.get();
            count++;
            totalGold += Math.max(12L, tpl.sellPriceGold() / 2L);

            boolean parsedOutputs = false;
            if (tpl.rawJson() != null && tpl.rawJson().has("salvage_outputs") && tpl.rawJson().get("salvage_outputs").isJsonArray()) {
                for (JsonElement el : tpl.rawJson().getAsJsonArray("salvage_outputs")) {
                    if (!el.isJsonObject()) {
                        continue;
                    }
                    JsonObject o = el.getAsJsonObject();
                    String itemId = o.has("item_id") && o.get("item_id").isJsonPrimitive() ? o.get("item_id").getAsString() : "";
                    int min = o.has("min") && o.get("min").isJsonPrimitive() ? o.get("min").getAsInt() : 0;
                    int max = o.has("max") && o.get("max").isJsonPrimitive() ? o.get("max").getAsInt() : min;
                    if (!itemId.isBlank()) {
                        parsedOutputs = true;
                        int qty = max <= min ? min : (min + random.nextInt(max - min + 1));
                        if (qty > 0) {
                            mats.merge(itemId, qty, Integer::sum);
                        }
                    }
                }
            }
            if (!parsedOutputs) {
                String stoneId = eq.itemLevel() >= 20 ? MAT_ENHANCE_T3 : (eq.itemLevel() >= 10 ? MAT_ENHANCE_T2 : MAT_ENHANCE_T1);
                mats.merge(stoneId, 1, Integer::sum);
                RpgRarity rarity = RpgRarity.fromId(eq.rarity());
                if (rarity.ordinal() >= RpgRarity.RARE.ordinal()) {
                    mats.merge(MAT_REFORGE_STONE, 1, Integer::sum);
                }
            }
        }
        return new SalvageSummary(count, totalGold, Collections.unmodifiableMap(mats));
    }

    // -------------------------------------------------------------------------
    // ServerPlayer Execution Entrypoints (called from C2S_ForgeActionPacket)
    // -------------------------------------------------------------------------

    public void evictPlayerSession(UUID playerUuid) {
        this.pendingReforges.remove(playerUuid);
    }

    public PendingReforgeSession getPendingReforge(UUID playerUuid) {
        return this.pendingReforges.get(playerUuid);
    }

    public S2C_ForgeResultPacket handleEnhance(ServerPlayer player, int invSlot) {
        ItemStack stack = getInventoryStack(player, invSlot);
        RpgEquipmentData eq = getGearData(stack);
        if (eq == null) {
            return sendResult(player, failPacket("ENHANCE", "realmbridge.m2.forge.invalid_item", "", invSlot));
        }
        if (eq.enhanceLevel() >= MAX_ENHANCE_LEVEL) {
            return sendResult(player, failPacket("ENHANCE", "realmbridge.m2.forge.already_max", "+15", invSlot));
        }

        EnhanceCost cost = computeEnhanceCost(eq.enhanceLevel());
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        PlayerRpgProfile profile = repo.load(player);

        if (profile.basics().gold() < cost.goldCost()) {
            return sendResult(player, failPacket("ENHANCE", "realmbridge.m2.forge.insufficient_gold", String.valueOf(cost.goldCost()), invSlot));
        }
        if (countMaterial(player, cost.stoneTemplateId()) < cost.stoneCount()) {
            return sendResult(player, failPacket("ENHANCE", "realmbridge.m2.forge.insufficient_materials", cost.stoneTemplateId(), invSlot));
        }

        consumeMaterial(player, cost.stoneTemplateId(), cost.stoneCount());
        repo.save(player, withGoldDelta(profile, -cost.goldCost()));

        EnhanceOutcome outcome = attemptEnhance(eq, new Random(player.getRandom().nextLong()));
        stack.set(RpgDataComponents.EQUIPMENT_DATA.get(), outcome.updatedData());
        combatMgr.rebuildAndSyncProfile(player);

        player.level().playSound(
            null, player.getX(), player.getY(), player.getZ(),
            outcome.succeeded() ? SoundEvents.SMITHING_TABLE_USE : SoundEvents.ANVIL_LAND,
            SoundSource.PLAYERS, 0.9F, outcome.succeeded() ? 1.15F : 0.75F
        );

        S2C_ForgeResultPacket pkt = new S2C_ForgeResultPacket(
            "ENHANCE",
            outcome.succeeded(),
            outcome.messageKey(),
            "+" + outcome.updatedData().enhanceLevel(),
            outcome.updatedData().enhanceLevel(),
            outcome.updatedData().blessProgress(),
            invSlot,
            List.of(),
            -cost.goldCost(),
            1
        );
        return sendResult(player, pkt);
    }

    public S2C_ForgeResultPacket handleInherit(ServerPlayer player, int sourceSlot, int targetSlot) {
        if (sourceSlot == targetSlot) {
            return sendResult(player, failPacket("INHERIT", "realmbridge.m2.forge.same_slot", "", targetSlot));
        }
        ItemStack sourceStack = getInventoryStack(player, sourceSlot);
        ItemStack targetStack = getInventoryStack(player, targetSlot);
        RpgEquipmentData sourceData = getGearData(sourceStack);
        RpgEquipmentData targetData = getGearData(targetStack);
        if (sourceData == null || targetData == null) {
            return sendResult(player, failPacket("INHERIT", "realmbridge.m2.forge.invalid_item", "", targetSlot));
        }

        RpgDataRegistry registry = RpgDataManager.getCurrent();
        var srcTpl = registry.findItemTemplate(sourceData.templateId()).orElse(null);
        var tgtTpl = registry.findItemTemplate(targetData.templateId()).orElse(null);
        InheritOutcome outcome = computeLosslessInherit(sourceData, srcTpl, targetData, tgtTpl);
        if (!outcome.success()) {
            return sendResult(player, failPacket("INHERIT", outcome.messageKey(), "", targetSlot));
        }

        long goldCost = computeInheritGoldCost(sourceData.enhanceLevel());
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        PlayerRpgProfile profile = repo.load(player);

        if (profile.basics().gold() < goldCost) {
            return sendResult(player, failPacket("INHERIT", "realmbridge.m2.forge.insufficient_gold", String.valueOf(goldCost), targetSlot));
        }
        if (countMaterial(player, MAT_INHERIT_SCROLL) < 1) {
            return sendResult(player, failPacket("INHERIT", "realmbridge.m2.forge.insufficient_materials", MAT_INHERIT_SCROLL, targetSlot));
        }

        consumeMaterial(player, MAT_INHERIT_SCROLL, 1);
        repo.save(player, withGoldDelta(profile, -goldCost));
        sourceStack.set(RpgDataComponents.EQUIPMENT_DATA.get(), outcome.updatedSource());
        targetStack.set(RpgDataComponents.EQUIPMENT_DATA.get(), outcome.updatedTarget());
        combatMgr.rebuildAndSyncProfile(player);

        player.level().playSound(
            null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.95F, 1.1F
        );

        S2C_ForgeResultPacket pkt = new S2C_ForgeResultPacket(
            "INHERIT",
            true,
            outcome.messageKey(),
            "+" + outcome.transferredLevel(),
            outcome.transferredLevel(),
            0,
            targetSlot,
            List.of(),
            -goldCost,
            1
        );
        return sendResult(player, pkt);
    }

    public S2C_ForgeResultPacket handleReforgePreview(ServerPlayer player, int invSlot, int lockedAffixIndex) {
        ItemStack stack = getInventoryStack(player, invSlot);
        RpgEquipmentData eq = getGearData(stack);
        if (eq == null) {
            return sendResult(player, failPacket("REFORGE_PREVIEW", "realmbridge.m2.forge.invalid_item", "", invSlot));
        }
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        var tpl = registry.findItemTemplate(eq.templateId()).orElse(null);
        if (tpl == null) {
            return sendResult(player, failPacket("REFORGE_PREVIEW", "realmbridge.m2.forge.invalid_item", "", invSlot));
        }

        boolean lock = lockedAffixIndex >= 0;
        long goldCost = computeReforgeGoldCost(eq.itemLevel(), lock);

        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        PlayerRpgProfile profile = repo.load(player);

        if (profile.basics().gold() < goldCost) {
            return sendResult(player, failPacket("REFORGE_PREVIEW", "realmbridge.m2.forge.insufficient_gold", String.valueOf(goldCost), invSlot));
        }
        if (countMaterial(player, MAT_REFORGE_STONE) < 1) {
            return sendResult(player, failPacket("REFORGE_PREVIEW", "realmbridge.m2.forge.insufficient_materials", MAT_REFORGE_STONE, invSlot));
        }
        if (lock && countMaterial(player, MAT_AFFIX_LOCK_SEAL) < 1) {
            return sendResult(player, failPacket("REFORGE_PREVIEW", "realmbridge.m2.forge.insufficient_materials", MAT_AFFIX_LOCK_SEAL, invSlot));
        }

        ReforgePreviewOutcome preview = generateReforgePreview(eq, tpl, lockedAffixIndex, registry, new Random(player.getRandom().nextLong()));
        if (!preview.success()) {
            return sendResult(player, failPacket("REFORGE_PREVIEW", preview.messageKey(), "", invSlot));
        }

        consumeMaterial(player, MAT_REFORGE_STONE, 1);
        if (lock) {
            consumeMaterial(player, MAT_AFFIX_LOCK_SEAL, 1);
        }
        repo.save(player, withGoldDelta(profile, -goldCost));

        this.pendingReforges.put(player.getUUID(), new PendingReforgeSession(
            invSlot, eq, preview.previewData(), lockedAffixIndex, player.level().getGameTime()
        ));
        combatMgr.rebuildAndSyncProfile(player);

        player.level().playSound(
            null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.85F, 1.25F
        );

        S2C_ForgeResultPacket pkt = new S2C_ForgeResultPacket(
            "REFORGE_PREVIEW",
            true,
            preview.messageKey(),
            lock ? "locked:" + lockedAffixIndex : "unlocked",
            eq.enhanceLevel(),
            eq.blessProgress(),
            invSlot,
            preview.previewData().affixes(),
            -goldCost,
            1
        );
        return sendResult(player, pkt);
    }

    public S2C_ForgeResultPacket handleReforgeConfirm(ServerPlayer player, boolean replaceWithNew) {
        PendingReforgeSession session = this.pendingReforges.remove(player.getUUID());
        if (session == null) {
            return sendResult(player, failPacket("REFORGE_CONFIRM", "realmbridge.m2.forge.no_pending_reforge", "", -1));
        }
        if (!replaceWithNew) {
            return sendResult(player, new S2C_ForgeResultPacket(
                "REFORGE_KEEP", true, "realmbridge.m2.forge.reforge_kept_old", "",
                session.originalData().enhanceLevel(), session.originalData().blessProgress(),
                session.inventorySlot(), List.of(), 0L, 0
            ));
        }

        ItemStack stack = getInventoryStack(player, session.inventorySlot());
        RpgEquipmentData current = getGearData(stack);
        if (current == null || !current.equals(session.originalData())) {
            return sendResult(player, failPacket("REFORGE_CONFIRM", "realmbridge.m2.forge.item_changed", "", session.inventorySlot()));
        }

        stack.set(RpgDataComponents.EQUIPMENT_DATA.get(), session.previewData());
        RpgCombatManager.getInstance().rebuildAndSyncProfile(player);
        player.level().playSound(
            null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.85F, 1.2F
        );
        return sendResult(player, new S2C_ForgeResultPacket(
            "REFORGE_REPLACE", true, "realmbridge.m2.forge.reforge_replaced", "",
            session.previewData().enhanceLevel(), session.previewData().blessProgress(),
            session.inventorySlot(), List.of(), 0L, 1
        ));
    }

    public S2C_ForgeResultPacket handleSocketGem(ServerPlayer player, int gearSlot, int gemInvSlot, int socketIndex) {
        ItemStack gearStack = getInventoryStack(player, gearSlot);
        ItemStack gemStack = getInventoryStack(player, gemInvSlot);
        RpgEquipmentData gear = getGearData(gearStack);
        RpgEquipmentData.GemData gemData = gemStack.isEmpty() ? null : gemStack.get(RpgDataComponents.GEM_DATA.get());

        if (gear == null || gemData == null || gemData.gemId().isBlank()) {
            return sendResult(player, failPacket("SOCKET_GEM", "realmbridge.m2.forge.invalid_gem", "", gearSlot));
        }
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        GemOpOutcome outcome = socketGemPure(gear, socketIndex, gemData.gemId(), registry);
        if (!outcome.success()) {
            return sendResult(player, failPacket("SOCKET_GEM", outcome.messageKey(), "", gearSlot));
        }

        gemStack.shrink(1);
        gearStack.set(RpgDataComponents.EQUIPMENT_DATA.get(), outcome.updatedGear());
        RpgCombatManager.getInstance().rebuildAndSyncProfile(player);
        player.level().playSound(
            null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.PLAYERS, 0.9F, 1.2F
        );
        return sendResult(player, new S2C_ForgeResultPacket(
            "SOCKET_GEM", true, outcome.messageKey(), gemData.gemId(),
            outcome.updatedGear().enhanceLevel(), outcome.updatedGear().blessProgress(),
            gearSlot, List.of(), 0L, 1
        ));
    }

    public S2C_ForgeResultPacket handleUnsocketGem(ServerPlayer player, int gearSlot, int socketIndex) {
        ItemStack gearStack = getInventoryStack(player, gearSlot);
        RpgEquipmentData gear = getGearData(gearStack);
        if (gear == null) {
            return sendResult(player, failPacket("UNSOCKET_GEM", "realmbridge.m2.forge.invalid_item", "", gearSlot));
        }
        GemOpOutcome outcome = unsocketGemPure(gear, socketIndex);
        if (!outcome.success()) {
            return sendResult(player, failPacket("UNSOCKET_GEM", outcome.messageKey(), "", gearSlot));
        }

        RpgDataRegistry registry = RpgDataManager.getCurrent();
        long goldCost = registry.findGem(outcome.returnedGemId())
            .map(g -> (long) Math.max(0, g.unsocketCostGold()))
            .orElse(0L);
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        PlayerRpgProfile profile = repo.load(player);
        if (profile.basics().gold() < goldCost) {
            return sendResult(player, failPacket("UNSOCKET_GEM", "realmbridge.m2.forge.insufficient_gold", String.valueOf(goldCost), gearSlot));
        }

        ItemStack returnedGem = RpgEquipmentGenerator.createGemStack(outcome.returnedGemId(), 1, registry);
        if (!returnedGem.isEmpty() && !player.getInventory().add(returnedGem)) {
            return sendResult(player, failPacket("UNSOCKET_GEM", "realmbridge.m2.accessory.inventory_full", "", gearSlot));
        }
        if (goldCost > 0L) {
            repo.save(player, withGoldDelta(profile, -goldCost));
        }
        gearStack.set(RpgDataComponents.EQUIPMENT_DATA.get(), outcome.updatedGear());
        combatMgr.rebuildAndSyncProfile(player);
        player.level().playSound(
            null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.85F, 1.15F
        );
        return sendResult(player, new S2C_ForgeResultPacket(
            "UNSOCKET_GEM", true, outcome.messageKey(), outcome.returnedGemId(),
            outcome.updatedGear().enhanceLevel(), outcome.updatedGear().blessProgress(),
            gearSlot, List.of(), -goldCost, 1
        ));
    }

    public S2C_ForgeResultPacket handleSynthesizeGem(ServerPlayer player, String gemId) {
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        int owned = countGem(player, gemId);
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        PlayerRpgProfile profile = repo.load(player);

        GemSynthesisOutcome check = validateGemSynthesis(gemId, owned, profile.basics().gold(), registry);
        if (!check.success()) {
            return sendResult(player, failPacket("SYNTHESIZE_GEM", check.messageKey(), gemId, -1));
        }

        consumeGem(player, gemId, check.consumedCount());
        if (check.goldCost() > 0L) {
            repo.save(player, withGoldDelta(profile, -check.goldCost()));
        }
        ItemStack upgraded = RpgEquipmentGenerator.createGemStack(check.resultGemId(), 1, registry);
        if (!upgraded.isEmpty() && !player.getInventory().add(upgraded)) {
            player.drop(upgraded, false);
        }
        combatMgr.rebuildAndSyncProfile(player);
        player.level().playSound(
            null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.25F
        );
        return sendResult(player, new S2C_ForgeResultPacket(
            "SYNTHESIZE_GEM", true, check.messageKey(), check.resultGemId(),
            0, 0, -1, List.of(), -check.goldCost(), 1
        ));
    }

    public S2C_ForgeResultPacket handleBatchSalvage(ServerPlayer player, String maxRarityId) {
        RpgRarity maxRarity = RpgRarity.fromId(maxRarityId);
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        Inventory inv = player.getInventory();

        List<Integer> matchedSlots = new ArrayList<>();
        List<RpgEquipmentData> matchedData = new ArrayList<>();

        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = inv.getItem(slot);
            RpgEquipmentData eq = getGearData(stack);
            if (eq == null) {
                continue;
            }
            var tpl = registry.findItemTemplate(eq.templateId()).orElse(null);
            if (isEligibleForBatchSalvage(eq, tpl, maxRarity)) {
                matchedSlots.add(slot);
                matchedData.add(eq);
            }
        }
        if (matchedSlots.isEmpty()) {
            return sendResult(player, failPacket("BATCH_SALVAGE", "realmbridge.m2.forge.salvage_none", maxRarity.id(), -1));
        }

        SalvageSummary summary = calculateBatchSalvageYield(matchedData, registry, new Random(player.getRandom().nextLong()));
        for (int slot : matchedSlots) {
            inv.setItem(slot, ItemStack.EMPTY);
        }

        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerProfileRepository repo = combatMgr.getProfileRepository();
        PlayerRpgProfile profile = withGoldDelta(repo.load(player), summary.goldGained());
        List<ItemStack> overflow = new ArrayList<>(profile.equipmentExtras().lootOverflow());

        for (var entry : summary.materialsGained().entrySet()) {
            ItemStack matStack = RpgEquipmentGenerator.createMaterialStack(entry.getKey(), entry.getValue(), registry);
            if (!matStack.isEmpty() && !inv.add(matStack)) {
                overflow.add(matStack);
            }
        }

        PlayerRpgProfile.EquipmentExtras updatedExtras = PlayerRpgProfile.EquipmentExtras.normalized(
            profile.equipmentExtras().accessorySlots(), overflow
        );
        repo.save(player, new PlayerRpgProfile(
            profile.basics(), profile.classProgress(), profile.flaskProgress(), updatedExtras, profile.questState()
        ));
        combatMgr.rebuildAndSyncProfile(player);

        player.level().playSound(
            null, player.getX(), player.getY(), player.getZ(),
            SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.95F, 1.0F
        );

        return sendResult(player, new S2C_ForgeResultPacket(
            "BATCH_SALVAGE",
            true,
            "realmbridge.m2.forge.salvage_success",
            summary.itemsSalvaged() + "x / +" + summary.goldGained() + "G",
            0, 0, -1, List.of(), summary.goldGained(), summary.itemsSalvaged()
        ));
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static List<RpgEquipmentData.AffixInstance> boostRandomAffixForMilestone(
        List<RpgEquipmentData.AffixInstance> affixes,
        Random rng
    ) {
        int idx = rng.nextInt(affixes.size());
        RpgEquipmentData.AffixInstance target = affixes.get(idx);
        double boosted = Math.round(target.value() * 1.08 * 10000.0) / 10000.0;
        List<RpgEquipmentData.AffixInstance> next = new ArrayList<>(affixes);
        next.set(idx, new RpgEquipmentData.AffixInstance(
            target.affixId(), target.statKey(), target.operation(), target.tier(), boosted
        ));
        return List.copyOf(next);
    }

    private static String normalizeSlot(String slot) {
        if (slot == null) {
            return "";
        }
        String lower = slot.toLowerCase();
        return ("ring_left".equals(lower) || "ring_right".equals(lower)) ? "ring" : lower;
    }

    private static ItemStack getInventoryStack(ServerPlayer player, int slot) {
        if (slot < 0 || slot >= Inventory.INVENTORY_SIZE) {
            return ItemStack.EMPTY;
        }
        return player.getInventory().getItem(slot);
    }

    private static RpgEquipmentData getGearData(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        RpgEquipmentData eq = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
        if (eq == null || eq.templateId().isBlank()) {
            return null;
        }
        return eq;
    }

    public static int countMaterial(ServerPlayer player, String templateId) {
        int total = 0;
        Inventory inv = player.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            RpgEquipmentData eq = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
            if (eq != null && templateId.equals(eq.templateId())) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static void consumeMaterial(ServerPlayer player, String templateId, int needed) {
        int remaining = needed;
        Inventory inv = player.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE && remaining > 0; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            RpgEquipmentData eq = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
            if (eq != null && templateId.equals(eq.templateId())) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
            }
        }
    }

    public static int countGem(ServerPlayer player, String gemId) {
        int total = 0;
        Inventory inv = player.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            RpgEquipmentData.GemData gd = stack.get(RpgDataComponents.GEM_DATA.get());
            if (gd != null && gemId.equals(gd.gemId())) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static void consumeGem(ServerPlayer player, String gemId, int needed) {
        int remaining = needed;
        Inventory inv = player.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE && remaining > 0; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            RpgEquipmentData.GemData gd = stack.get(RpgDataComponents.GEM_DATA.get());
            if (gd != null && gemId.equals(gd.gemId())) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
            }
        }
    }

    private static PlayerRpgProfile withGoldDelta(PlayerRpgProfile profile, long delta) {
        PlayerRpgProfile.Basics b = profile.basics();
        PlayerRpgProfile.Basics next = new PlayerRpgProfile.Basics(
            b.level(), b.xp(), Math.max(0L, b.gold() + delta),
            b.ashenCrests(), b.taixuTokens(), b.dailyDoubleUsed(), b.lastDailyResetEpochDay()
        );
        return new PlayerRpgProfile(next, profile.classProgress(), profile.flaskProgress(), profile.equipmentExtras(), profile.questState());
    }

    private static S2C_ForgeResultPacket failPacket(String action, String msgKey, String detail, int slot) {
        return new S2C_ForgeResultPacket(action, false, msgKey, detail, 0, 0, slot, List.of(), 0L, 0);
    }

    private static S2C_ForgeResultPacket sendResult(ServerPlayer player, S2C_ForgeResultPacket pkt) {
        RpgNetwork.sendToPlayer(player, pkt);
        return pkt;
    }
}
