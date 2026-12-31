package com.realmbridge.rpg.m4;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgWorldModels.NpcProfileData;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import com.realmbridge.rpg.server.world.NpcDialogueService;
import com.realmbridge.rpg.server.world.NpcDialogueService.PurchaseResult;
import com.realmbridge.rpg.server.world.NpcDialogueService.ShopOfferSpec;
import com.realmbridge.rpg.server.world.QuestManager;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for dialogue branch conditions, Gold merchant purchases,
 * and Ashen Crest / Taixu Token pity-exchange currency validation & daily limits.
 */
class NpcDialogueShopTest {
    private static RpgDataRegistry registry;
    private static NpcDialogueService dialogueService;
    private static QuestManager questManager;

    @BeforeAll
    static void setup() throws IOException {
        registry = M4TestFixtures.loadRealM4Registry();
        dialogueService = new NpcDialogueService();
        questManager = new QuestManager();
    }

    @Test
    void evaluatesDialogueConditionsForLevelClassAndQuestStates() {
        PlayerRpgProfile lv1Novice = M4TestFixtures.profileWithCurrencies(1, 100L, 0, 0);
        PlayerRpgProfile lv15Paladin = M4TestFixtures.profileWithCurrencies(15, 500L, 0, 0)
            .withClassSelection("warrior", "paladin", "");

        // quest_available on quest_main_01
        JsonArray qAvail = new JsonArray();
        JsonObject c1 = new JsonObject();
        c1.addProperty("type", "quest_available");
        c1.addProperty("quest_id", "quest_main_01");
        qAvail.add(c1);
        assertTrue(dialogueService.evaluateConditions(qAvail, lv1Novice, registry, questManager));

        // min_level >= 10 AND has_branch == paladin
        JsonArray lvAndBranch = new JsonArray();
        JsonObject cLv = new JsonObject();
        cLv.addProperty("type", "min_level");
        cLv.addProperty("level", 10);
        lvAndBranch.add(cLv);
        JsonObject cBranch = new JsonObject();
        cBranch.addProperty("type", "has_branch");
        cBranch.addProperty("branch_id", "paladin");
        lvAndBranch.add(cBranch);

        assertFalse(dialogueService.evaluateConditions(lvAndBranch, lv1Novice, registry, questManager));
        assertTrue(dialogueService.evaluateConditions(lvAndBranch, lv15Paladin, registry, questManager));

        // no_class condition
        JsonArray noClass = new JsonArray();
        JsonObject cNoClass = new JsonObject();
        cNoClass.addProperty("type", "no_class");
        noClass.add(cNoClass);
        assertTrue(dialogueService.evaluateConditions(noClass, lv1Novice, registry, questManager));
        assertFalse(dialogueService.evaluateConditions(noClass, lv15Paladin, registry, questManager));
    }

    @Test
    void goldShopEnforcesPriceLevelAndDailyLimit() {
        NpcProfileData merchant = registry.npcProfiles().get("npc_supply_merchant");
        List<ShopOfferSpec> offers = NpcDialogueService.parseShopOffers(merchant);
        assertFalse(offers.isEmpty());

        ShopOfferSpec flaskEssence = offers.stream()
            .filter(o -> "sup_flask_ess".equals(o.offerId()))
            .findFirst().orElseThrow();
        assertEquals("gold", flaskEssence.currencyType());
        assertEquals(1200, flaskEssence.price());
        assertEquals(12, flaskEssence.requiredLevel());
        assertEquals(1, flaskEssence.dailyLimit());

        // Level too low (Lv.5 < Lv.12)
        PlayerRpgProfile lowLv = M4TestFixtures.profileWithCurrencies(5, 5000L, 0, 0);
        PurchaseResult rLow = dialogueService.evaluateAndDeductPurchase(lowLv, flaskEssence, 0);
        assertFalse(rLow.success());
        assertEquals("level_too_low", rLow.rejectReason());

        // Insufficient gold
        PlayerRpgProfile poor = M4TestFixtures.profileWithCurrencies(15, 300L, 0, 0);
        PurchaseResult rPoor = dialogueService.evaluateAndDeductPurchase(poor, flaskEssence, 0);
        assertFalse(rPoor.success());
        assertEquals("insufficient_gold", rPoor.rejectReason());

        // Valid purchase deducts exact 1200 gold
        PlayerRpgProfile rich = M4TestFixtures.profileWithCurrencies(15, 2000L, 0, 0);
        PurchaseResult rOk = dialogueService.evaluateAndDeductPurchase(rich, flaskEssence, 0);
        assertTrue(rOk.success());
        assertEquals(800L, rOk.updatedProfile().basics().gold());

        // Daily limit enforced (boughtToday == 1 >= dailyLimit 1)
        PurchaseResult rLimit = dialogueService.evaluateAndDeductPurchase(rOk.updatedProfile(), flaskEssence, 1);
        assertFalse(rLimit.success());
        assertEquals("daily_limit_reached", rLimit.rejectReason());
    }

    @Test
    void pityTokenExchangeDeductsAshenCrestsAndTaixuTokensCorrectly() {
        NpcProfileData quartermaster = registry.npcProfiles().get("npc_dungeon_quartermaster");
        List<ShopOfferSpec> offers = NpcDialogueService.parseShopOffers(quartermaster);
        assertTrue(offers.size() >= 6);

        ShopOfferSpec ashenOffer = offers.stream()
            .filter(o -> NpcDialogueService.CURRENCY_ASHEN_CREST.equals(o.currencyType()))
            .findFirst().orElseThrow();
        ShopOfferSpec taixuOffer = offers.stream()
            .filter(o -> NpcDialogueService.CURRENCY_TAIXU_TOKEN.equals(o.currencyType()))
            .findFirst().orElseThrow();

        // Insufficient Ashen Crests
        PlayerRpgProfile shortAshen = M4TestFixtures.profileWithCurrencies(25, 0L, ashenOffer.price() - 1, 20);
        PurchaseResult failAshen = dialogueService.evaluateAndDeductPurchase(shortAshen, ashenOffer, 0);
        assertFalse(failAshen.success());
        assertEquals("insufficient_ashen_crest", failAshen.rejectReason());

        // Exact Ashen Crest deduction leaves Gold & Taixu Tokens untouched
        PlayerRpgProfile ready = M4TestFixtures.profileWithCurrencies(30, 1000L, ashenOffer.price() + 5, taixuOffer.price() + 3);
        PurchaseResult okAshen = dialogueService.evaluateAndDeductPurchase(ready, ashenOffer, 0);
        assertTrue(okAshen.success());
        assertEquals(5, okAshen.updatedProfile().basics().ashenCrests());
        assertEquals(1000L, okAshen.updatedProfile().basics().gold());
        assertEquals(taixuOffer.price() + 3, okAshen.updatedProfile().basics().taixuTokens());

        // Exact Taixu Token pity exchange deduction
        PurchaseResult okTaixu = dialogueService.evaluateAndDeductPurchase(okAshen.updatedProfile(), taixuOffer, 0);
        assertTrue(okTaixu.success());
        assertEquals(3, okTaixu.updatedProfile().basics().taixuTokens());

        // Insufficient Taixu Tokens on second buy
        PurchaseResult failTaixu = dialogueService.evaluateAndDeductPurchase(okTaixu.updatedProfile(), taixuOffer, 0);
        assertFalse(failTaixu.success());
        assertEquals("insufficient_taixu_token", failTaixu.rejectReason());
    }
}
