package com.realmbridge.rpg.server.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels.GemDataDef;
import com.realmbridge.rpg.common.data.RpgEquipmentModels.ItemTemplateData;
import com.realmbridge.rpg.common.data.RpgWorldModels.DialogueData;
import com.realmbridge.rpg.common.data.RpgWorldModels.NpcProfileData;
import com.realmbridge.rpg.common.data.RpgWorldModels.QuestData;
import com.realmbridge.rpg.common.entity.npc.RpgNpcEntity;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.DialogueOptionView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.QuestPreviewView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.ShopOfferView;
import com.realmbridge.rpg.common.network.m4.S2C_M4ClientActionPacket;
import com.realmbridge.rpg.common.network.m4.S2C_OpenNpcDialoguePacket;
import com.realmbridge.rpg.common.registry.RpgSoundEvents;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/**
 * Server-authoritative NPC dialogue tree resolver, condition evaluator, action dispatcher,
 * gold merchant shop, and Ashen Crest / Taixu Token pity-exchange handler.
 */
public final class NpcDialogueService {
    public static final String OPT_REST_REFRESH_BOUNTIES = "opt_rest_refresh_bounties";
    public static final String CURRENCY_GOLD = "gold";
    public static final String CURRENCY_ASHEN_CREST = "token_ashen_crest";
    public static final String CURRENCY_TAIXU_TOKEN = "token_taixu_token";
    private static final int FLASK_UPGRADE_GOLD_FALLBACK = 1200;

    private static final NpcDialogueService INSTANCE = new NpcDialogueService();

    public record ShopOfferSpec(
        String offerId,
        String itemId,
        int count,
        String currencyType,
        int price,
        int requiredLevel,
        int dailyLimit
    ) {}

    public record PurchaseResult(
        boolean success,
        String rejectReason,
        PlayerRpgProfile updatedProfile,
        ShopOfferSpec offer
    ) {}

    // Tracks daily purchase counts keyed by "<playerUuid>:<resetDay>:<offerId>"
    private final Map<String, Integer> dailyPurchaseCounts = new ConcurrentHashMap<>();

    public static NpcDialogueService getInstance() {
        return INSTANCE;
    }

    // -------------------------------------------------------------------------
    // Pure Testable Dialogue Condition Evaluator & Shop Deduction Logic
    // -------------------------------------------------------------------------

    /**
     * Evaluates an array of dialogue option conditions against the player's RPG profile and quests.
     * Supports: {@code quest_available}, {@code quest_ready}, {@code quest_active}, {@code quest_completed},
     * {@code min_level}/{@code level_min}, {@code max_level}/{@code level_max},
     * {@code has_archetype}/{@code archetype}, {@code has_branch}/{@code branch},
     * {@code has_spec}/{@code specialization}, {@code no_class}.
     */
    public boolean evaluateConditions(
        JsonArray conditions,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        QuestManager questManager
    ) {
        if (conditions == null || conditions.isEmpty()) {
            return true;
        }
        for (JsonElement el : conditions) {
            if (!el.isJsonObject()) {
                continue;
            }
            if (!evaluateSingleCondition(el.getAsJsonObject(), profile, registry, questManager)) {
                return false;
            }
        }
        return true;
    }

    public boolean evaluateSingleCondition(
        JsonObject cond,
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        QuestManager questManager
    ) {
        String type = strOr(cond, "type", "").toLowerCase(Locale.ROOT);
        if (type.isBlank()) {
            return true;
        }
        return switch (type) {
            case "quest_available" -> {
                String qId = strOr(cond, "quest_id", "");
                QuestData q = registry != null ? registry.npcQuests().get(qId) : null;
                yield q != null && questManager.isQuestAvailable(profile, q, registry);
            }
            case "quest_ready" -> {
                String qId = strOr(cond, "quest_id", "");
                QuestData q = registry != null ? registry.npcQuests().get(qId) : null;
                yield q != null && questManager.isQuestReadyToTurnIn(profile, q);
            }
            case "quest_active" -> {
                String qId = strOr(cond, "quest_id", "");
                yield questManager.isQuestActive(profile, qId);
            }
            case "quest_completed" -> {
                String qId = strOr(cond, "quest_id", "");
                yield questManager.isQuestCompleted(profile, qId);
            }
            case "min_level", "level_min" -> {
                int req = intOr(cond, "level", intOr(cond, "value", 1));
                yield profile.level() >= req;
            }
            case "max_level", "level_max" -> {
                int max = intOr(cond, "level", intOr(cond, "value", PlayerRpgProfile.MAX_LEVEL));
                yield profile.level() <= max;
            }
            case "has_archetype", "archetype" -> {
                String target = strOr(cond, "archetype_id", strOr(cond, "value", ""));
                yield target.isBlank()
                    ? !profile.classProgress().archetypeId().isBlank()
                    : target.equalsIgnoreCase(profile.classProgress().archetypeId());
            }
            case "has_branch", "branch" -> {
                String target = strOr(cond, "branch_id", strOr(cond, "value", ""));
                yield target.isBlank()
                    ? !profile.classProgress().branchId().isBlank()
                    : target.equalsIgnoreCase(profile.classProgress().branchId());
            }
            case "has_spec", "specialization" -> {
                String target = strOr(cond, "specialization_id", strOr(cond, "value", ""));
                yield target.isBlank()
                    ? !profile.classProgress().specializationId().isBlank()
                    : target.equalsIgnoreCase(profile.classProgress().specializationId());
            }
            case "no_class" -> profile.classProgress().archetypeId().isBlank();
            default -> true;
        };
    }

    public static List<ShopOfferSpec> parseShopOffers(NpcProfileData profileData) {
        if (profileData == null || profileData.rawJson() == null || !profileData.rawJson().has("shop_items")) {
            return List.of();
        }
        JsonElement el = profileData.rawJson().get("shop_items");
        if (!el.isJsonArray()) {
            return List.of();
        }
        List<ShopOfferSpec> offers = new ArrayList<>();
        for (JsonElement itemEl : el.getAsJsonArray()) {
            if (!itemEl.isJsonObject()) {
                continue;
            }
            JsonObject o = itemEl.getAsJsonObject();
            String offerId = strOr(o, "offer_id", "");
            String itemId = strOr(o, "item_id", "");
            if (offerId.isBlank() || itemId.isBlank()) {
                continue;
            }
            offers.add(new ShopOfferSpec(
                offerId,
                itemId,
                Math.max(1, intOr(o, "count", 1)),
                strOr(o, "currency_type", CURRENCY_GOLD),
                Math.max(0, intOr(o, "price", 0)),
                Math.max(1, intOr(o, "required_level", 1)),
                Math.max(0, intOr(o, "daily_limit", 0))
            ));
        }
        return List.copyOf(offers);
    }

    /**
     * Pure testable currency validation and deduction for both Gold Shop and Pity Token Exchange
     * ({@code token_ashen_crest} & {@code token_taixu_token}).
     */
    public PurchaseResult evaluateAndDeductPurchase(
        PlayerRpgProfile profile,
        ShopOfferSpec offer,
        int boughtToday
    ) {
        if (profile == null || offer == null) {
            return new PurchaseResult(false, "invalid_offer", profile, offer);
        }
        if (profile.level() < offer.requiredLevel()) {
            return new PurchaseResult(false, "level_too_low", profile, offer);
        }
        if (offer.dailyLimit() > 0 && boughtToday >= offer.dailyLimit()) {
            return new PurchaseResult(false, "daily_limit_reached", profile, offer);
        }

        PlayerRpgProfile.Basics b = profile.basics();
        long nextGold = b.gold();
        int nextAshen = b.ashenCrests();
        int nextTaixu = b.taixuTokens();

        switch (offer.currencyType().toLowerCase(Locale.ROOT)) {
            case CURRENCY_GOLD -> {
                if (b.gold() < offer.price()) {
                    return new PurchaseResult(false, "insufficient_gold", profile, offer);
                }
                nextGold = b.gold() - offer.price();
            }
            case CURRENCY_ASHEN_CREST -> {
                if (b.ashenCrests() < offer.price()) {
                    return new PurchaseResult(false, "insufficient_ashen_crest", profile, offer);
                }
                nextAshen = b.ashenCrests() - offer.price();
            }
            case CURRENCY_TAIXU_TOKEN -> {
                if (b.taixuTokens() < offer.price()) {
                    return new PurchaseResult(false, "insufficient_taixu_token", profile, offer);
                }
                nextTaixu = b.taixuTokens() - offer.price();
            }
            default -> {
                return new PurchaseResult(false, "unsupported_currency", profile, offer);
            }
        }

        PlayerRpgProfile.Basics updatedBasics = new PlayerRpgProfile.Basics(
            b.level(), b.xp(), nextGold, nextAshen, nextTaixu, b.dailyDoubleUsed(), b.lastDailyResetEpochDay()
        );
        PlayerRpgProfile updatedProfile = new PlayerRpgProfile(
            updatedBasics, profile.classProgress(), profile.flaskProgress(), profile.equipmentExtras(), profile.questState()
        );
        return new PurchaseResult(true, "", updatedProfile, offer);
    }

    // -------------------------------------------------------------------------
    // ServerPlayer Interaction & Network Handlers
    // -------------------------------------------------------------------------

    public void openNpcInteraction(ServerPlayer player, RpgNpcEntity npcEntity) {
        if (player == null || npcEntity == null) {
            return;
        }
        String npcId = npcEntity.getNpcId();
        if (npcId == null || npcId.isBlank()) {
            return;
        }
        // Talking to an NPC advances any TALK_NPC objective targeting this NPC
        QuestManager.getInstance().onTalkNpc(player, npcId);
        sendDialoguePacket(player, npcId, null, false);
    }

    public void sendDialoguePacket(ServerPlayer player, String npcId, String requestedNodeId, boolean openShopTab) {
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        NpcProfileData npc = registry.npcProfiles().get(npcId);
        if (npc == null) {
            return;
        }

        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        QuestManager questMgr = QuestManager.getInstance();
        PlayerRpgProfile profile = questMgr.ensureDailyBountiesInitialized(
            player, combatMgr.getProfileRepository().load(player), registry
        );
        combatMgr.getProfileRepository().save(player, profile);

        DialogueData dialogue = registry.npcDialogues().get(npc.dialogueId());
        String nodeId = (requestedNodeId != null && !requestedNodeId.isBlank())
            ? requestedNodeId
            : (dialogue != null ? dialogue.entryNodeId() : "greeting");

        String speakerKey = npc.nameKey();
        String textKey = "realmbridge.dialogue." + npc.dialogueId() + "." + nodeId;
        String fallbackText = "";
        List<DialogueOptionView> optionViews = new ArrayList<>();

        if (dialogue != null && dialogue.rawJson() != null && dialogue.rawJson().has("nodes")) {
            JsonObject nodes = dialogue.rawJson().getAsJsonObject("nodes");
            JsonObject nodeObj = nodes.has(nodeId) && nodes.get(nodeId).isJsonObject()
                ? nodes.getAsJsonObject(nodeId)
                : (nodes.has(dialogue.entryNodeId()) ? nodes.getAsJsonObject(dialogue.entryNodeId()) : null);
            if (nodeObj != null) {
                speakerKey = strOr(nodeObj, "speaker_key", npc.nameKey());
                textKey = strOr(nodeObj, "text_key", textKey);
                if (nodeObj.has("options") && nodeObj.get("options").isJsonArray()) {
                    for (JsonElement optEl : nodeObj.getAsJsonArray("options")) {
                        if (!optEl.isJsonObject()) {
                            continue;
                        }
                        JsonObject opt = optEl.getAsJsonObject();
                        JsonArray conds = opt.has("conditions") && opt.get("conditions").isJsonArray()
                            ? opt.getAsJsonArray("conditions") : null;
                        if (!evaluateConditions(conds, profile, registry, questMgr)) {
                            continue;
                        }
                        String optId = strOr(opt, "option_id", "");
                        String optTextKey = strOr(opt, "text_key", optId);
                        String optType = strOr(opt, "option_type", "dialogue");
                        JsonObject actionObj = opt.has("action") && opt.get("action").isJsonObject()
                            ? opt.getAsJsonObject("action") : null;
                        String actType = strOr(actionObj, "type", "close");
                        String actTarget = strOr(actionObj, "target", "");

                        QuestPreviewView preview = QuestPreviewView.EMPTY;
                        if (("accept_quest".equals(actType) || "complete_quest".equals(actType)) && !actTarget.isBlank()) {
                            QuestData q = registry.npcQuests().get(actTarget);
                            if (q != null) {
                                preview = questMgr.buildQuestPreview(q, registry);
                            }
                        }
                        optionViews.add(new DialogueOptionView(
                            optId, optTextKey, "", optType, actType, actTarget, preview
                        ));
                    }
                }
            }
        }

        // Inject Singleplayer Rest / Instant Daily Bounty Refresh option on Bounty Board & Supply Merchant
        boolean isSingleplayer = player.level() instanceof ServerLevel sl && sl.getServer().isSingleplayer();
        if ("greeting".equals(nodeId) && (isSingleplayer)
            && ("npc_bounty_board".equals(npcId) || "npc_supply_merchant".equals(npcId))) {
            int insertIdx = Math.max(0, optionViews.size() - 1);
            optionViews.add(insertIdx, new DialogueOptionView(
                OPT_REST_REFRESH_BOUNTIES,
                "realmbridge.dialogue.common.rest_refresh_bounties",
                "[旅馆/灵泉休整] 立即回满状态并刷新今日悬赏（单机专属）",
                "service",
                "rest_refresh_bounties",
                "",
                QuestPreviewView.EMPTY
            ));
        }

        List<ShopOfferView> shopViews = buildShopOfferViews(player, profile, npc, registry);

        RpgNetwork.sendToPlayer(player, new S2C_OpenNpcDialoguePacket(
            npc.id(),
            npc.nameKey(),
            npc.titleKey(),
            npc.system(),
            npc.role(),
            nodeId,
            speakerKey,
            textKey,
            fallbackText,
            openShopTab && !shopViews.isEmpty(),
            List.copyOf(optionViews),
            shopViews
        ));
    }

    public void handleDialogueChoice(ServerPlayer player, String npcId, String nodeId, String optionId) {
        if (player == null || npcId == null || optionId == null) {
            return;
        }
        if (OPT_REST_REFRESH_BOUNTIES.equals(optionId)) {
            WaystoneService.getInstance().restAtInnOrSpring(player);
            sendDialoguePacket(player, npcId, "greeting", false);
            return;
        }

        RpgDataRegistry registry = RpgDataManager.getCurrent();
        NpcProfileData npc = registry.npcProfiles().get(npcId);
        if (npc == null) {
            return;
        }
        DialogueData dialogue = registry.npcDialogues().get(npc.dialogueId());
        if (dialogue == null || dialogue.rawJson() == null || !dialogue.rawJson().has("nodes")) {
            return;
        }

        JsonObject nodes = dialogue.rawJson().getAsJsonObject("nodes");
        JsonObject nodeObj = nodes.has(nodeId) && nodes.get(nodeId).isJsonObject()
            ? nodes.getAsJsonObject(nodeId) : null;
        if (nodeObj == null || !nodeObj.has("options") || !nodeObj.get("options").isJsonArray()) {
            return;
        }

        JsonObject matchedOpt = null;
        for (JsonElement el : nodeObj.getAsJsonArray("options")) {
            if (el.isJsonObject() && optionId.equals(strOr(el.getAsJsonObject(), "option_id", ""))) {
                matchedOpt = el.getAsJsonObject();
                break;
            }
        }
        if (matchedOpt == null) {
            return;
        }

        PlayerRpgProfile profile = RpgCombatManager.getInstance().getProfileRepository().load(player);
        QuestManager questMgr = QuestManager.getInstance();
        JsonArray conds = matchedOpt.has("conditions") && matchedOpt.get("conditions").isJsonArray()
            ? matchedOpt.getAsJsonArray("conditions") : null;
        if (!evaluateConditions(conds, profile, registry, questMgr)) {
            return;
        }

        JsonObject actionObj = matchedOpt.has("action") && matchedOpt.get("action").isJsonObject()
            ? matchedOpt.getAsJsonObject("action") : null;
        String actType = strOr(actionObj, "type", "close");
        String actTarget = strOr(actionObj, "target", "");

        switch (actType) {
            case "goto" -> sendDialoguePacket(player, npcId, actTarget, false);
            case "accept_quest" -> {
                questMgr.acceptQuest(player, actTarget);
                sendDialoguePacket(player, npcId, nodeId, false);
            }
            case "complete_quest" -> {
                questMgr.completeQuest(player, actTarget);
                sendDialoguePacket(player, npcId, nodeId, false);
            }
            case "open_service" -> handleServiceAction(player, npcId, nodeId, actTarget);
            case "rest_refresh_bounties" -> {
                WaystoneService.getInstance().restAtInnOrSpring(player);
                sendDialoguePacket(player, npcId, "greeting", false);
            }
            case "close" -> RpgNetwork.sendToPlayer(player,
                new S2C_M4ClientActionPacket(S2C_M4ClientActionPacket.ACTION_CLOSE_SCREEN, ""));
            default -> sendDialoguePacket(player, npcId, nodeId, false);
        }
    }

    private void handleServiceAction(ServerPlayer player, String npcId, String nodeId, String service) {
        switch (service) {
            case "shop" -> sendDialoguePacket(player, npcId, nodeId, true);
            case "bounty_board" -> {
                QuestManager.getInstance().syncQuestDataToPlayer(player);
                sendDialoguePacket(player, npcId, "greeting", false);
            }
            case "flask_upgrade" -> {
                handleFlaskUpgrade(player);
                sendDialoguePacket(player, npcId, nodeId, false);
            }
            case "enhance", "reforge", "gem_socket", "salvage" -> RpgNetwork.sendToPlayer(player,
                new S2C_M4ClientActionPacket(S2C_M4ClientActionPacket.ACTION_OPEN_SCREEN, "forge"));
            case "class_select", "branch_advance", "spec_select", "respec" -> RpgNetwork.sendToPlayer(player,
                new S2C_M4ClientActionPacket(S2C_M4ClientActionPacket.ACTION_OPEN_SCREEN, "class_skill"));
            case "dungeon_finder" -> RpgNetwork.sendToPlayer(player,
                new S2C_M4ClientActionPacket(S2C_M4ClientActionPacket.ACTION_OPEN_SCREEN, "party_dungeon"));
            default -> sendDialoguePacket(player, npcId, nodeId, false);
        }
    }

    private void handleFlaskUpgrade(ServerPlayer player) {
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerRpgProfile profile = combatMgr.getProfileRepository().load(player);
        PlayerRpgProfile.FlaskProgress fp = profile.flaskProgress();
        if (fp.maxCharges() >= QuestManager.MAX_FLASK_CHARGES) {
            player.sendSystemMessage(Component.literal("✦ 恢复药瓶/灵丹已达到最高充能上限（" + QuestManager.MAX_FLASK_CHARGES + " 层）。")
                .withStyle(ChatFormatting.YELLOW));
            return;
        }
        boolean consumedEssence = QuestManager.countTemplateItemInInventory(player, "mat_flask_upgrade_essence") > 0;
        long nextGold = profile.basics().gold();
        if (consumedEssence) {
            QuestManager.consumeTemplateItem(player, "mat_flask_upgrade_essence", 1);
        } else if (nextGold >= FLASK_UPGRADE_GOLD_FALLBACK) {
            nextGold -= FLASK_UPGRADE_GOLD_FALLBACK;
        } else {
            player.sendSystemMessage(Component.literal("✦ 需要 1 个【灵泉精华】或 " + FLASK_UPGRADE_GOLD_FALLBACK + " 金币才能升级药瓶容量。")
                .withStyle(ChatFormatting.RED));
            return;
        }

        int nextMax = fp.maxCharges() + 1;
        double nextRatio = Math.min(0.55, fp.healRatio() + 0.04);
        PlayerRpgProfile.Basics nextBasics = new PlayerRpgProfile.Basics(
            profile.basics().level(), profile.basics().xp(), nextGold,
            profile.basics().ashenCrests(), profile.basics().taixuTokens(),
            profile.basics().dailyDoubleUsed(), profile.basics().lastDailyResetEpochDay()
        );
        PlayerRpgProfile.FlaskProgress nextFp = new PlayerRpgProfile.FlaskProgress(nextMax, nextMax, nextRatio, fp.style());
        PlayerRpgProfile updated = new PlayerRpgProfile(
            nextBasics, profile.classProgress(), nextFp, profile.equipmentExtras(), profile.questState()
        );
        combatMgr.getProfileRepository().save(player, updated);
        combatMgr.rebuildAndSyncProfile(player);
        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                RpgSoundEvents.COMBAT_FLASK_USE.get(), SoundSource.PLAYERS, 1.0F, 1.3F);
        }
        player.sendSystemMessage(Component.literal(
            String.format("✦ 药瓶升级成功！最大充能提升至 %d 层，单次回复 %.0f%% 最大生命。", nextMax, nextRatio * 100.0)
        ).withStyle(ChatFormatting.GOLD));
    }

    public boolean handleShopPurchase(ServerPlayer player, String npcId, String offerId) {
        if (player == null || npcId == null || offerId == null) {
            return false;
        }
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        NpcProfileData npc = registry.npcProfiles().get(npcId);
        if (npc == null) {
            return false;
        }
        ShopOfferSpec targetOffer = null;
        for (ShopOfferSpec o : parseShopOffers(npc)) {
            if (offerId.equals(o.offerId())) {
                targetOffer = o;
                break;
            }
        }
        if (targetOffer == null) {
            return false;
        }

        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerRpgProfile profile = combatMgr.getProfileRepository().load(player);
        String limitKey = purchaseKey(player.getUUID(), profile.basics().lastDailyResetEpochDay(), offerId);
        int boughtToday = this.dailyPurchaseCounts.getOrDefault(limitKey, 0);

        PurchaseResult res = evaluateAndDeductPurchase(profile, targetOffer, boughtToday);
        if (!res.success()) {
            player.sendOverlayMessage(Component.literal(rejectMessageFor(res.rejectReason())).withStyle(ChatFormatting.RED));
            return false;
        }

        ItemStack item = QuestManager.getInstance().spawnRewardItem(player, targetOffer.itemId(), targetOffer.count(), registry);
        PlayerRpgProfile finalProfile = res.updatedProfile();
        if (!item.isEmpty() && !player.getInventory().add(item)) {
            List<ItemStack> overflow = new ArrayList<>(finalProfile.equipmentExtras().lootOverflow());
            overflow.add(item);
            finalProfile = new PlayerRpgProfile(
                finalProfile.basics(), finalProfile.classProgress(), finalProfile.flaskProgress(),
                PlayerRpgProfile.EquipmentExtras.normalized(finalProfile.equipmentExtras().accessorySlots(), overflow),
                finalProfile.questState()
            );
            player.sendSystemMessage(Component.literal("✦ 背包已满，已将购买物品存入暂存栏（I键领取）。")
                .withStyle(ChatFormatting.YELLOW));
        }

        if (targetOffer.dailyLimit() > 0) {
            this.dailyPurchaseCounts.put(limitKey, boughtToday + 1);
        }
        combatMgr.getProfileRepository().save(player, finalProfile);
        combatMgr.rebuildAndSyncProfile(player);

        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                RpgSoundEvents.SKILL_HOLY_SLASH.get(), SoundSource.PLAYERS, 0.7F, 1.4F);
        }
        player.sendOverlayMessage(Component.literal("✦ 兑换/购买成功！").withStyle(ChatFormatting.GREEN));
        // Refresh the open shop view with updated daily limits
        sendDialoguePacket(player, npcId, "greeting", true);
        return true;
    }

    private List<ShopOfferView> buildShopOfferViews(
        ServerPlayer player,
        PlayerRpgProfile profile,
        NpcProfileData npc,
        RpgDataRegistry registry
    ) {
        List<ShopOfferView> views = new ArrayList<>();
        for (ShopOfferSpec o : parseShopOffers(npc)) {
            String nameKey = "realmbridge.item." + o.itemId() + ".name";
            String descKey = "realmbridge.item." + o.itemId() + ".desc";
            String rarity = "common";
            Optional<ItemTemplateData> tpl = registry.findItemTemplate(o.itemId());
            if (tpl.isPresent()) {
                nameKey = tpl.get().nameKey();
                descKey = tpl.get().descKey();
                rarity = tpl.get().baseRarity().id();
            } else {
                Optional<GemDataDef> gem = registry.findGem(o.itemId());
                if (gem.isPresent()) {
                    nameKey = gem.get().nameKey();
                    descKey = gem.get().descKey();
                    rarity = gem.get().rarity().id();
                }
            }
            int bought = this.dailyPurchaseCounts.getOrDefault(
                purchaseKey(player.getUUID(), profile.basics().lastDailyResetEpochDay(), o.offerId()), 0
            );
            views.add(new ShopOfferView(
                o.offerId(), o.itemId(), nameKey, descKey, rarity,
                o.count(), o.currencyType(), o.price(), o.requiredLevel(), o.dailyLimit(), bought
            ));
        }
        return List.copyOf(views);
    }

    private static String purchaseKey(UUID playerUuid, long day, String offerId) {
        return playerUuid + ":" + day + ":" + offerId;
    }

    private static String rejectMessageFor(String reason) {
        return switch (reason) {
            case "level_too_low" -> "✦ 等级不足，无法购买或兑换该物品。";
            case "daily_limit_reached" -> "✦ 今日限购次数已用完。";
            case "insufficient_gold" -> "✦ 金币不足！";
            case "insufficient_ashen_crest" -> "✦ 灰烬徽记不足！通关《灰烬圣堂》或每日悬赏可获取。";
            case "insufficient_taixu_token" -> "✦ 太虚令不足！通关《太虚剑冢》或每日悬赏可获取。";
            default -> "✦ 无法完成购买。";
        };
    }

    private static String strOr(JsonObject obj, String key, String def) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : def;
    }

    private static int intOr(JsonObject obj, String key, int def) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isNumber()
            ? obj.get(key).getAsInt() : def;
    }
}
