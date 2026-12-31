package com.realmbridge.rpg.server.mob;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels;
import com.realmbridge.rpg.common.data.RpgRarity;
import com.realmbridge.rpg.common.data.RpgWorldModels;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.S2C_CombatFeedbackPacket;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.common.registry.RpgItems;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.storage.PlayerProfileRepository;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * Per-player independent Personal Loot & Pity Protection engine (docs/03 §4).
 * Zero loot-ninjaing: every participating player (damage dealt, healing provided, or nearby party ally)
 * independently rolls {@link RpgWorldModels.LootTableData} with 70% Smart Loot weapon/offhand class bias,
 * guaranteed Boss pity tokens (Ashen Crest / Taixu Token), daily double bonus (3/day on World-Tick day rollover),
 * and automatic overflow into {@link PlayerRpgProfile.EquipmentExtras#lootOverflow()} when inventory is full.
 */
public final class PersonalLootManager {
    public static final int MAX_DAILY_DOUBLE_RUNS = 3;
    public static final double DEFAULT_SMART_LOOT_BIAS = 0.70;
    public static final long TICKS_PER_GAME_DAY = 24_000L;
    private static final int MAX_OVERFLOW_SLOTS = 64;

    private static final PersonalLootManager INSTANCE = new PersonalLootManager();

    /**
     * Decoupled item factory hook so {@code @m0-engine} can wire M2's {@code RpgEquipmentGenerator}
     * without hard compile coupling between M3 and M2.
     */
    @FunctionalInterface
    public interface ItemFactory {
        ItemStack createItem(String templateId, String rarityId, int itemLevel, int count, RandomSource random);
    }

    public record Contribution(double damageDealt, double healingProvided, long lastTick) {}

    public record RolledItem(String itemId, String rarityId, int count, boolean smartMatched) {}

    public record LootRollResult(
        long gold,
        List<RolledItem> items,
        String pityTokenId,
        int pityTokenCount,
        boolean dailyDoubleApplied
    ) {}

    public record PlayerLootSummary(
        UUID playerUuid,
        long goldAwarded,
        int itemsAddedToInventory,
        int itemsSentToOverflow,
        String pityTokenId,
        int pityTokensAwarded,
        boolean dailyDoubleApplied,
        int dailyDoubleRemaining
    ) {}

    private final Map<UUID, Map<UUID, Contribution>> participationByTarget = new ConcurrentHashMap<>();
    private volatile ItemFactory itemFactory = PersonalLootManager::defaultCreateItem;

    private PersonalLootManager() {}

    public static PersonalLootManager getInstance() {
        return INSTANCE;
    }

    public void setItemFactory(ItemFactory factory) {
        this.itemFactory = factory != null ? factory : PersonalLootManager::defaultCreateItem;
    }

    public ItemFactory getItemFactory() {
        return this.itemFactory;
    }

    public void recordDamageParticipation(UUID targetEntityUuid, UUID playerUuid, double amount, long nowTick) {
        if (targetEntityUuid == null || playerUuid == null || amount <= 0.0) {
            return;
        }
        this.participationByTarget
            .computeIfAbsent(targetEntityUuid, k -> new ConcurrentHashMap<>())
            .merge(playerUuid, new Contribution(amount, 0.0, nowTick),
                (oldC, newC) -> new Contribution(oldC.damageDealt() + newC.damageDealt(), oldC.healingProvided(), nowTick));
    }

    public void recordHealParticipation(UUID targetEntityUuid, UUID healerUuid, double healAmount, long nowTick) {
        if (targetEntityUuid == null || healerUuid == null || healAmount <= 0.0) {
            return;
        }
        this.participationByTarget
            .computeIfAbsent(targetEntityUuid, k -> new ConcurrentHashMap<>())
            .merge(healerUuid, new Contribution(0.0, healAmount, nowTick),
                (oldC, newC) -> new Contribution(oldC.damageDealt(), oldC.healingProvided() + newC.healingProvided(), nowTick));
    }

    public Set<UUID> getParticipants(UUID targetEntityUuid) {
        Map<UUID, Contribution> map = this.participationByTarget.get(targetEntityUuid);
        if (map == null || map.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(map.keySet());
    }

    public void clearParticipation(UUID targetEntityUuid) {
        if (targetEntityUuid != null) {
            this.participationByTarget.remove(targetEntityUuid);
        }
    }

    /**
     * Resolves and distributes independent personal loot to all eligible players for a slain mob or boss.
     */
    public Map<UUID, PlayerLootSummary> distributePersonalLoot(
        ServerLevel level,
        UUID slainEntityUuid,
        double dropX,
        double dropY,
        double dropZ,
        String lootTableId,
        int sourceLevel,
        Collection<ServerPlayer> extraEligiblePlayers,
        boolean consumeDailyDoubleIfAvailable,
        double goldMultiplier
    ) {
        Map<UUID, PlayerLootSummary> summaries = new HashMap<>();
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgWorldModels.LootTableData table = lootTableId == null ? null : registry.mobLootTables().get(lootTableId);
        if (table == null) {
            clearParticipation(slainEntityUuid);
            return summaries;
        }

        Set<ServerPlayer> recipients = new LinkedHashSet<>();
        Map<UUID, Contribution> contribs = this.participationByTarget.remove(slainEntityUuid);
        if (contribs != null) {
            for (UUID playerId : contribs.keySet()) {
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(playerId);
                if (p != null) {
                    recipients.add(p);
                }
            }
        }
        if (extraEligiblePlayers != null) {
            recipients.addAll(extraEligiblePlayers);
        }

        long currentDayIndex = computeGameDayIndex(level);
        PlayerProfileRepository repo = RpgCombatManager.getInstance().getProfileRepository();
        RandomSource randomSource = level.getRandom();
        Random javaRandom = new Random(randomSource.nextLong());

        for (ServerPlayer player : recipients) {
            PlayerRpgProfile profile = normalizeDailyReset(repo.load(player), currentDayIndex);
            boolean dailyDouble = consumeDailyDoubleIfAvailable
                && profile.basics().dailyDoubleUsed() < MAX_DAILY_DOUBLE_RUNS;

            String branchId = profile.classProgress().branchId();
            Set<String> activeQuests = profile.questState().activeObjectives().keySet();

            LootRollResult rolled = rollLootPure(
                table, registry, branchId, activeQuests, dailyDouble, Math.max(0.5, goldMultiplier), javaRandom
            );

            int addedInv = 0;
            int addedOverflow = 0;
            List<ItemStack> overflowList = new ArrayList<>(profile.equipmentExtras().lootOverflow());

            for (RolledItem item : rolled.items()) {
                ItemStack stack = this.itemFactory.createItem(
                    item.itemId(), item.rarityId(), Math.max(1, sourceLevel), item.count(), randomSource
                );
                if (stack.isEmpty()) {
                    continue;
                }
                if (player.getInventory().add(stack.copy())) {
                    addedInv++;
                } else {
                    if (overflowList.size() < MAX_OVERFLOW_SLOTS) {
                        overflowList.add(stack.copy());
                    }
                    addedOverflow++;
                }
            }

            // Update currency, pity token balances, daily double counter, and overflow cache
            int nextAshen = profile.basics().ashenCrests();
            int nextTaixu = profile.basics().taixuTokens();
            if ("token_ashen_crest".equals(rolled.pityTokenId())) {
                nextAshen += rolled.pityTokenCount();
            } else if ("token_taixu_token".equals(rolled.pityTokenId())) {
                nextTaixu += rolled.pityTokenCount();
            }
            int nextDailyUsed = dailyDouble
                ? profile.basics().dailyDoubleUsed() + 1
                : profile.basics().dailyDoubleUsed();

            PlayerRpgProfile.Basics updatedBasics = new PlayerRpgProfile.Basics(
                profile.basics().level(),
                profile.basics().xp(),
                profile.basics().gold() + rolled.gold(),
                nextAshen,
                nextTaixu,
                nextDailyUsed,
                currentDayIndex
            );
            PlayerRpgProfile.EquipmentExtras updatedExtras = PlayerRpgProfile.EquipmentExtras.normalized(
                profile.equipmentExtras().accessorySlots(),
                overflowList
            );
            PlayerRpgProfile updatedProfile = new PlayerRpgProfile(
                updatedBasics,
                profile.classProgress(),
                profile.flaskProgress(),
                updatedExtras,
                profile.questState()
            );
            repo.save(player, updatedProfile);
            RpgCombatManager.getInstance().rebuildAndSyncProfile(player);

            if (addedOverflow > 0) {
                player.sendSystemMessage(Component.literal(
                    "[RealmBridge] Inventory full: " + addedOverflow + " item(s) stored in Loot Overflow (open Character UI 'I' to claim)."
                ));
            }
            if (rolled.pityTokenCount() > 0) {
                RpgNetwork.sendToPlayer(player, new S2C_CombatFeedbackPacket(
                    S2C_CombatFeedbackPacket.FeedbackType.VFX_TRIGGER,
                    dropX, dropY + 1.0, dropZ,
                    rolled.pityTokenCount(), "light", "vfx_stagger_break", player.getId()
                ));
            }

            int remainingDaily = Math.max(0, MAX_DAILY_DOUBLE_RUNS - nextDailyUsed);
            summaries.put(player.getUUID(), new PlayerLootSummary(
                player.getUUID(),
                rolled.gold(),
                addedInv,
                addedOverflow,
                rolled.pityTokenId(),
                rolled.pityTokenCount(),
                dailyDouble,
                remainingDaily
            ));
        }

        return summaries;
    }

    /**
     * Pure deterministic loot roller (zero Minecraft server dependencies; directly verified by JUnit 5 tests).
     */
    public static LootRollResult rollLootPure(
        RpgWorldModels.LootTableData table,
        RpgDataRegistry registry,
        String playerBranchId,
        Set<String> activeQuestIds,
        boolean dailyDoubleActive,
        double goldMultiplier,
        Random random
    ) {
        if (table == null || table.rawJson() == null) {
            return new LootRollResult(0L, List.of(), "", 0, false);
        }
        JsonObject raw = table.rawJson();
        double smartBias = Math.max(0.0, Math.min(1.0,
            table.smartWeaponClassBias() > 0.0 ? table.smartWeaponClassBias() : DEFAULT_SMART_LOOT_BIAS));

        // 1. Gold roll
        long gold = 0L;
        if (raw.has("gold") && raw.get("gold").isJsonObject()) {
            JsonObject g = raw.getAsJsonObject("gold");
            int minG = g.has("min") ? g.get("min").getAsInt() : 0;
            int maxG = g.has("max") ? g.get("max").getAsInt() : minG;
            int rolledG = maxG > minG ? (minG + random.nextInt(maxG - minG + 1)) : minG;
            gold = Math.round(rolledG * goldMultiplier * (dailyDoubleActive ? 2.0 : 1.0));
        }

        List<RolledItem> items = new ArrayList<>();

        // 2. Guaranteed drops (including conditional quest drops)
        if (raw.has("guaranteed_drops") && raw.get("guaranteed_drops").isJsonArray()) {
            for (JsonElement el : raw.getAsJsonArray("guaranteed_drops")) {
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject gd = el.getAsJsonObject();
                String itemId = gd.has("item_id") ? gd.get("item_id").getAsString() : "";
                if (itemId.isBlank()) {
                    continue;
                }
                String questId = gd.has("quest_id") && !gd.get("quest_id").isJsonNull()
                    ? gd.get("quest_id").getAsString() : "";
                if (!questId.isBlank() && (activeQuestIds == null || !activeQuestIds.contains(questId))) {
                    continue;
                }
                double chance = gd.has("chance") ? gd.get("chance").getAsDouble() : 1.0;
                if (random.nextDouble() <= chance) {
                    int minC = gd.has("min_count") ? gd.get("min_count").getAsInt() : 1;
                    int maxC = gd.has("max_count") ? gd.get("max_count").getAsInt() : minC;
                    int count = maxC > minC ? (minC + random.nextInt(maxC - minC + 1)) : minC;
                    if (dailyDoubleActive && questId.isBlank()) {
                        count *= 2;
                    }
                    String rarity = resolveTemplateRarity(registry, itemId);
                    items.add(new RolledItem(itemId, rarity, Math.max(1, count), false));
                }
            }
        }

        // 3. Weighted pools with 70% Smart Loot class weapon/offhand bias
        if (raw.has("rolls") && raw.get("rolls").isJsonArray()) {
            for (JsonElement poolEl : raw.getAsJsonArray("rolls")) {
                if (!poolEl.isJsonObject()) {
                    continue;
                }
                JsonObject pool = poolEl.getAsJsonObject();
                int rollCount = pool.has("rolls") ? Math.max(1, pool.get("rolls").getAsInt()) : 1;
                if (dailyDoubleActive) {
                    rollCount *= 2;
                }
                double poolChance = pool.has("chance") ? pool.get("chance").getAsDouble() : 1.0;
                JsonArray entries = pool.has("entries") && pool.get("entries").isJsonArray()
                    ? pool.getAsJsonArray("entries") : null;
                if (entries == null || entries.isEmpty()) {
                    continue;
                }

                for (int r = 0; r < rollCount; r++) {
                    if (random.nextDouble() > poolChance) {
                        continue;
                    }
                    RolledItem picked = pickWeightedEntryWithSmartLoot(
                        entries, registry, playerBranchId, smartBias, random
                    );
                    if (picked != null) {
                        items.add(picked);
                    }
                }
            }
        }

        // 4. Pity token (boss guaranteed currency, doubled on daily bonus)
        String pityTokenId = "";
        int pityTokenCount = 0;
        if (raw.has("pity_token") && raw.get("pity_token").isJsonObject()) {
            JsonObject pt = raw.getAsJsonObject("pity_token");
            pityTokenId = pt.has("item_id") ? pt.get("item_id").getAsString() : "";
            int baseCount = pt.has("count") ? pt.get("count").getAsInt() : 0;
            int bonusCount = pt.has("daily_bonus_count") ? pt.get("daily_bonus_count").getAsInt() : 0;
            pityTokenCount = baseCount + (dailyDoubleActive ? bonusCount : 0);
            if (!pityTokenId.isBlank() && pityTokenCount > 0) {
                items.add(new RolledItem(pityTokenId, "epic", pityTokenCount, false));
            }
        }

        return new LootRollResult(gold, List.copyOf(items), pityTokenId, pityTokenCount, dailyDoubleActive);
    }

    private static RolledItem pickWeightedEntryWithSmartLoot(
        JsonArray entries,
        RpgDataRegistry registry,
        String playerBranchId,
        double smartBias,
        Random random
    ) {
        List<JsonObject> all = new ArrayList<>();
        List<JsonObject> classMatched = new ArrayList<>();
        List<JsonObject> otherWeapons = new ArrayList<>();

        boolean hasBranch = playerBranchId != null && !playerBranchId.isBlank();
        boolean poolHasClassLockedGear = false;

        for (JsonElement el : entries) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject entry = el.getAsJsonObject();
            all.add(entry);
            String itemId = entry.has("item_id") ? entry.get("item_id").getAsString() : "";
            if (isWeaponOrOffhandTemplate(registry, itemId)) {
                poolHasClassLockedGear = true;
                if (hasBranch && matchesPlayerBranch(registry, itemId, playerBranchId)) {
                    classMatched.add(entry);
                } else {
                    otherWeapons.add(entry);
                }
            }
        }
        if (all.isEmpty()) {
            return null;
        }

        // Apply exact 70% Smart Loot split when the pool contains class weapons/offhands and player has a branch
        List<JsonObject> chosenPool = all;
        boolean smartMatched = false;
        if (hasBranch && poolHasClassLockedGear && !classMatched.isEmpty()) {
            if (random.nextDouble() < smartBias) {
                chosenPool = classMatched;
                smartMatched = true;
            } else if (!otherWeapons.isEmpty()) {
                chosenPool = otherWeapons;
            }
        }

        JsonObject selected = pickWeightedObject(chosenPool, random);
        if (selected == null) {
            return null;
        }
        String itemId = selected.has("item_id") ? selected.get("item_id").getAsString() : "";
        int minC = selected.has("min_count") ? selected.get("min_count").getAsInt() : 1;
        int maxC = selected.has("max_count") ? selected.get("max_count").getAsInt() : minC;
        int count = maxC > minC ? (minC + random.nextInt(maxC - minC + 1)) : minC;
        String rarity = rollRarity(selected, registry, itemId, random);
        return new RolledItem(itemId, rarity, Math.max(1, count), smartMatched);
    }

    private static boolean isWeaponOrOffhandTemplate(RpgDataRegistry registry, String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return false;
        }
        var tplOpt = registry.findItemTemplate(itemId);
        if (tplOpt.isPresent()) {
            String cat = tplOpt.get().category();
            return "weapon".equalsIgnoreCase(cat) || "offhand".equalsIgnoreCase(cat);
        }
        return itemId.startsWith("weapon_") || itemId.startsWith("offhand_");
    }

    private static boolean matchesPlayerBranch(RpgDataRegistry registry, String itemId, String playerBranchId) {
        String normalizedBranch = playerBranchId.toLowerCase(Locale.ROOT);
        var tplOpt = registry.findItemTemplate(itemId);
        if (tplOpt.isPresent()) {
            RpgEquipmentModels.ItemTemplateData tpl = tplOpt.get();
            if (!tpl.requiredBranch().isBlank()) {
                return tpl.requiredBranch().equalsIgnoreCase(normalizedBranch);
            }
            RpgClassData branch = registry.findClass(normalizedBranch).orElse(null);
            if (branch != null) {
                if (!tpl.weaponType().isBlank() && branch.allowedWeaponTypes().contains(tpl.weaponType())) {
                    return true;
                }
                if (!tpl.offhandType().isBlank() && branch.allowedOffhandTypes().contains(tpl.offhandType())) {
                    return true;
                }
            }
        }
        // Fallback token prefix match (e.g. weapon_blade_* -> blade_duelist, weapon_paladin_* -> paladin)
        String shortPrefix = normalizedBranch.contains("_")
            ? normalizedBranch.substring(0, normalizedBranch.indexOf('_'))
            : normalizedBranch;
        return itemId.contains("_" + normalizedBranch + "_") || itemId.contains("_" + shortPrefix + "_");
    }

    private static JsonObject pickWeightedObject(List<JsonObject> candidates, Random random) {
        int totalWeight = 0;
        for (JsonObject c : candidates) {
            totalWeight += Math.max(1, c.has("weight") ? c.get("weight").getAsInt() : 1);
        }
        if (totalWeight <= 0) {
            return candidates.get(0);
        }
        int roll = random.nextInt(totalWeight);
        int cursor = 0;
        for (JsonObject c : candidates) {
            cursor += Math.max(1, c.has("weight") ? c.get("weight").getAsInt() : 1);
            if (roll < cursor) {
                return c;
            }
        }
        return candidates.get(candidates.size() - 1);
    }

    private static String rollRarity(JsonObject entry, RpgDataRegistry registry, String itemId, Random random) {
        if (entry.has("rarity_weights") && entry.get("rarity_weights").isJsonObject()) {
            JsonObject rw = entry.getAsJsonObject("rarity_weights");
            int total = 0;
            for (String key : rw.keySet()) {
                total += Math.max(0, rw.get(key).getAsInt());
            }
            if (total > 0) {
                int roll = random.nextInt(total);
                int acc = 0;
                for (String key : rw.keySet()) {
                    acc += Math.max(0, rw.get(key).getAsInt());
                    if (roll < acc) {
                        return RpgRarity.fromId(key).id();
                    }
                }
            }
        }
        return resolveTemplateRarity(registry, itemId);
    }

    private static String resolveTemplateRarity(RpgDataRegistry registry, String itemId) {
        return registry.findItemTemplate(itemId)
            .map(t -> t.baseRarity().id())
            .orElseGet(() -> registry.findGem(itemId).map(g -> g.rarity().id()).orElse("common"));
    }

    /**
     * World-Tick based day index (immune to singleplayer Esc pause wall-clock drift).
     */
    public static long computeGameDayIndex(ServerLevel level) {
        return Math.max(0L, level.getGameTime() / TICKS_PER_GAME_DAY);
    }

    /**
     * Resets {@code dailyDoubleUsed} cleanly when a new game day starts.
     */
    public static PlayerRpgProfile normalizeDailyReset(PlayerRpgProfile profile, long currentDayIndex) {
        if (profile.basics().lastDailyResetEpochDay() == currentDayIndex) {
            return profile;
        }
        PlayerRpgProfile.Basics resetBasics = new PlayerRpgProfile.Basics(
            profile.basics().level(),
            profile.basics().xp(),
            profile.basics().gold(),
            profile.basics().ashenCrests(),
            profile.basics().taixuTokens(),
            0,
            currentDayIndex
        );
        return new PlayerRpgProfile(
            resetBasics,
            profile.classProgress(),
            profile.flaskProgress(),
            profile.equipmentExtras(),
            profile.questState()
        );
    }

    /**
     * Explicit singleplayer/inn-rest daily double reset helper.
     */
    public static PlayerRpgProfile forceResetDailyDouble(PlayerRpgProfile profile, long currentDayIndex) {
        PlayerRpgProfile.Basics resetBasics = new PlayerRpgProfile.Basics(
            profile.basics().level(),
            profile.basics().xp(),
            profile.basics().gold(),
            profile.basics().ashenCrests(),
            profile.basics().taixuTokens(),
            0,
            currentDayIndex
        );
        return new PlayerRpgProfile(
            resetBasics,
            profile.classProgress(),
            profile.flaskProgress(),
            profile.equipmentExtras(),
            profile.questState()
        );
    }

    /**
     * Safe built-in fallback ItemFactory creating data-driven RPG ItemStacks with model & metadata
     * before M2's {@code RpgEquipmentGenerator} is wired via {@link #setItemFactory(ItemFactory)}.
     */
    public static ItemStack defaultCreateItem(
        String templateId,
        String rarityId,
        int itemLevel,
        int count,
        RandomSource random
    ) {
        if (templateId == null || templateId.isBlank()) {
            return ItemStack.EMPTY;
        }
        RpgDataRegistry registry = RpgDataManager.getCurrent();

        // Check gems first
        var gemOpt = registry.findGem(templateId);
        if (gemOpt.isPresent()) {
            RpgEquipmentModels.GemDataDef gem = gemOpt.get();
            ItemStack stack = new ItemStack(RpgItems.RPG_GEM.get(), Math.max(1, Math.min(16, count)));
            stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, gem.itemModel()));
            stack.set(DataComponents.CUSTOM_NAME, Component.translatable(gem.nameKey()));
            stack.set(RpgDataComponents.GEM_DATA.get(),
                new RpgEquipmentData.GemData(gem.id(), gem.system(), gem.element().id(), gem.tier()));
            return stack;
        }

        // Check item templates
        var tplOpt = registry.findItemTemplate(templateId);
        if (tplOpt.isPresent()) {
            RpgEquipmentModels.ItemTemplateData tpl = tplOpt.get();
            ItemStack stack = switch (tpl.category().toLowerCase(Locale.ROOT)) {
                case "weapon" -> new ItemStack(RpgItems.RPG_WEAPON.get(), 1);
                case "offhand" -> new ItemStack(RpgItems.RPG_OFFHAND.get(), 1);
                case "armor" -> new ItemStack(RpgItems.RPG_ARMOR.get(), 1);
                case "accessory" -> new ItemStack(RpgItems.RPG_ACCESSORY.get(), 1);
                case "relic" -> new ItemStack(RpgItems.RPG_RELIC.get(), 1);
                case "consumable" -> new ItemStack(RpgItems.RPG_CONSUMABLE.get(), Math.max(1, Math.min(16, count)));
                case "quest_item" -> new ItemStack(RpgItems.RPG_QUEST_ITEM.get(), Math.max(1, Math.min(64, count)));
                default -> new ItemStack(RpgItems.RPG_MATERIAL.get(), Math.max(1, Math.min(64, count)));
            };
            stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, tpl.itemModel()));
            stack.set(DataComponents.CUSTOM_NAME, Component.translatable(tpl.nameKey()));

            boolean isGear = switch (tpl.category().toLowerCase(Locale.ROOT)) {
                case "weapon", "offhand", "armor", "accessory", "relic" -> true;
                default -> false;
            };
            if (isGear) {
                RpgRarity effectiveRarity = RpgRarity.fromId(rarityId);
                stack.set(RpgDataComponents.EQUIPMENT_DATA.get(), new RpgEquipmentData(
                    tpl.id(),
                    Math.max(1, tpl.itemLevel() > 0 ? tpl.itemLevel() : itemLevel),
                    effectiveRarity.id(),
                    0,
                    0,
                    List.of(),
                    List.of(),
                    tpl.setId(),
                    "bind_on_pickup".equalsIgnoreCase(tpl.bindType())
                ));
            }
            return stack;
        }

        // Generic material fallback
        ItemStack fallback = new ItemStack(RpgItems.RPG_MATERIAL.get(), Math.max(1, Math.min(64, count)));
        fallback.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, templateId));
        fallback.set(DataComponents.CUSTOM_NAME, Component.translatable("realmbridge.item." + templateId + ".name"));
        return fallback;
    }
}
