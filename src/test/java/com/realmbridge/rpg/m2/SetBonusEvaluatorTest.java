package com.realmbridge.rpg.m2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.server.item.SetBonusEvaluator;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Unit tests covering all 6 V1 equipment sets (2pc & 4pc bonuses + proc effects)
 * and 3+1 Rift scatter-piece mix-and-match compatibility.
 */
class SetBonusEvaluatorTest {
    private final RpgDataRegistry registry = M2TestDatapackLoader.loadRealDatapack();

    private static RpgEquipmentData piece(String templateId, String setId) {
        return new RpgEquipmentData(templateId, 20, "epic", 0, 0, List.of(), List.of(), setId, false);
    }

    @Test
    void allSixV1SetsActivateExpected2pcAnd4pcBonusesAndProcs() {
        assertEquals(6, registry.itemSets().size(), "Expected all 6 V1 sets in datapack");

        // 1. Radiant Vow (4pc armor)
        var radiant4 = SetBonusEvaluator.evaluate(List.of(
            piece("armor_radiant_helmet", "set_radiant_vow"),
            piece("armor_radiant_chestplate", "set_radiant_vow"),
            piece("armor_radiant_leggings", "set_radiant_vow"),
            piece("armor_radiant_boots", "set_radiant_vow")
        ), registry);
        assertTrue(radiant4.isBonusActive("set_radiant_vow", 2));
        assertTrue(radiant4.isBonusActive("set_radiant_vow", 4));
        assertEquals(360.0, radiant4.totalBonusStats().get(RpgStatKey.MAX_HP), 0.01);
        assertEquals(1, radiant4.procsForTrigger("on_ultimate").size());

        // 2. Ashen Feather (4pc armor)
        var ashen4 = SetBonusEvaluator.evaluate(List.of(
            piece("armor_ashen_helmet", ""),
            piece("armor_ashen_chestplate", ""),
            piece("armor_ashen_leggings", ""),
            piece("armor_ashen_boots", "")
        ), registry);
        assertTrue(ashen4.isBonusActive("set_ashen_feather", 2));
        assertTrue(ashen4.isBonusActive("set_ashen_feather", 4));
        assertEquals(1, ashen4.procsForTrigger("on_combo_3").size());

        // 3. Taixu Sword (4pc armor)
        var taixu4 = SetBonusEvaluator.evaluate(List.of(
            piece("armor_taixu_helmet", "set_taixu_sword"),
            piece("armor_taixu_chestplate", "set_taixu_sword"),
            piece("armor_taixu_leggings", "set_taixu_sword"),
            piece("armor_taixu_boots", "set_taixu_sword")
        ), registry);
        assertTrue(taixu4.isBonusActive("set_taixu_sword", 4));
        assertEquals(1, taixu4.procsForTrigger("on_perfect_dodge").size());

        // 4. Yuxiao Cloud (4pc armor)
        var yuxiao4 = SetBonusEvaluator.evaluate(List.of(
            piece("armor_yuxiao_helmet", "set_yuxiao_cloud"),
            piece("armor_yuxiao_chestplate", "set_yuxiao_cloud"),
            piece("armor_yuxiao_leggings", "set_yuxiao_cloud"),
            piece("armor_yuxiao_boots", "set_yuxiao_cloud")
        ), registry);
        assertTrue(yuxiao4.isBonusActive("set_yuxiao_cloud", 2));
        assertTrue(yuxiao4.isBonusActive("set_yuxiao_cloud", 4));
        assertEquals(1, yuxiao4.procsForTrigger("on_skill_cast").size());

        // 5. Celestial Jade (2pc accessory)
        var jade2 = SetBonusEvaluator.evaluate(List.of(
            piece("acc_taixu_jade_necklace", "set_celestial_jade"),
            piece("acc_taixu_sword_ring", "set_celestial_jade")
        ), registry);
        assertTrue(jade2.isBonusActive("set_celestial_jade", 2));
        assertEquals(0.08, jade2.totalBonusStats().get(RpgStatKey.CRIT_RATE), 0.0001);

        // 6. Rift Harmony (2pc hybrid accessory)
        var rift2 = SetBonusEvaluator.evaluate(List.of(
            piece("acc_rift_yinyang_necklace", "set_rift_harmony"),
            piece("acc_rift_spirit_ring", "set_rift_harmony")
        ), registry);
        assertTrue(rift2.isBonusActive("set_rift_harmony", 2));
        assertEquals(0.08, rift2.totalBonusStats().get(RpgStatKey.HASTE), 0.0001);
    }

    @Test
    void threePlusOneRiftMixActivatesArmor2pcAndAccessory2pcSimultaneously() {
        // 3 pieces of Taixu Sword + 1 Rift Heavy chestplate (scatter piece) + 2 pieces of Rift Harmony accessories
        var eval = SetBonusEvaluator.evaluate(List.of(
            piece("armor_taixu_helmet", "set_taixu_sword"),
            piece("armor_rift_heavy_chestplate", ""),
            piece("armor_taixu_leggings", "set_taixu_sword"),
            piece("armor_taixu_boots", "set_taixu_sword"),
            piece("acc_rift_yinyang_necklace", "set_rift_harmony"),
            piece("acc_rift_spirit_ring", "set_rift_harmony")
        ), registry);

        assertEquals(3, eval.equippedPiecesOf("set_taixu_sword"));
        assertTrue(eval.isBonusActive("set_taixu_sword", 2));
        assertFalse(eval.isBonusActive("set_taixu_sword", 4));

        assertEquals(2, eval.equippedPiecesOf("set_rift_harmony"));
        assertTrue(eval.isBonusActive("set_rift_harmony", 2));

        // Combined stat totals reflect both active 2pc sets
        assertEquals(0.15, eval.totalBonusStats().get(RpgStatKey.STAGGER_POWER), 0.0001);
        assertEquals(0.08, eval.totalBonusStats().get(RpgStatKey.ALL_ELEM_DMG), 0.0001);
    }
}
