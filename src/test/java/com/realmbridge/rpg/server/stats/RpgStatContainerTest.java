package com.realmbridge.rpg.server.stats;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgElement;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.math.StatModifier;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RpgStatContainerTest {

    @Test
    void aggregatesAllFourStagesAndRecalculatesOnSourceChange() {
        RpgStatContainer container = new RpgStatContainer();
        container.setSourceModifiers("base", List.of(
            StatModifier.base("base", RpgStatKey.MAX_HP, 500.0),
            StatModifier.base("base", RpgStatKey.PHYS_ATK, 100.0)
        ));
        container.setSourceModifiers("gear", List.of(
            StatModifier.flat("gear", RpgStatKey.MAX_HP, 250.0),
            StatModifier.percentAdd("gear", RpgStatKey.MAX_HP, 0.20),
            StatModifier.flat("gear", RpgStatKey.FIRE_DMG, 0.15),
            StatModifier.flat("gear", RpgStatKey.ALL_ELEM_DMG, 0.10)
        ));
        container.setSourceModifiers("buff", List.of(
            StatModifier.specialMult("buff", RpgStatKey.MAX_HP, 1.10)
        ));

        // (500 + 250) * 1.20 * 1.10 = 990.0
        assertEquals(990.0, container.getStat(RpgStatKey.MAX_HP), 1.0e-6);
        assertEquals(0.25, container.getElementalDamageBonus(RpgElement.FIRE), 1.0e-6);

        // Removing buff marks dirty and updates cached result immediately
        container.clearSource("buff");
        assertEquals(900.0, container.getStat(RpgStatKey.MAX_HP), 1.0e-6);
    }

    @Test
    void classGrowthMilestonesAndSoloStanceConversionWorkCorrectly() {
        RpgClassData warrior = new RpgClassData(
            "warrior", "archetype", "western", true, 1, "",
            "name", "desc", "class_warrior", "tank", RpgElement.PHYSICAL,
            List.of("greatsword"), List.of("shield"), List.of("heavy"),
            List.of("paladin"), List.of(),
            Map.of(RpgStatKey.MAX_HP, 260.0, RpgStatKey.PHYS_DEF, 40.0, RpgStatKey.PHYS_ATK, 30.0),
            Map.of(RpgStatKey.MAX_HP, 60.0, RpgStatKey.PHYS_DEF, 10.0, RpgStatKey.PHYS_ATK, 5.0),
            Map.of("lv10", Map.of(RpgStatKey.PHYS_DEF, 20.0)),
            Map.of(),
            null, RpgClassData.SkillLoadout.EMPTY, null, new JsonObject()
        );

        RpgClassData paladin = new RpgClassData(
            "paladin", "branch", "western", true, 10, "warrior",
            "name", "desc", "class_paladin", "tank", RpgElement.LIGHT,
            List.of("greatsword"), List.of("shield"), List.of("heavy"),
            List.of(), List.of("paladin_bulwark"),
            Map.of(), Map.of(), Map.of(),
            Map.of(RpgStatKey.PHYS_DEF, 50.0),
            RpgClassData.ResourceDef.DEFAULT,
            RpgClassData.SkillLoadout.EMPTY,
            new RpgClassData.SoloStanceDef(
                true, 48.0,
                List.of(new RpgClassData.StatConversion(RpgStatKey.PHYS_DEF, RpgStatKey.PHYS_ATK, 0.50)),
                Map.of(RpgStatKey.STAGGER_POWER, 0.20),
                1.6, 0.0, 10.0, 10.0
            ),
            new JsonObject()
        );

        RpgDataRegistry registry = new RpgDataRegistry(
            Map.of("warrior", warrior, "paladin", paladin),
            Map.of(), Map.of(), Map.of(), Map.of(),
            Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
            Map.of(), Map.of(), Map.of(), Map.of(), Map.of()
        );

        PlayerRpgProfile profile = PlayerRpgProfile.DEFAULT
            .withLevel(10)
            .withClassSelection("warrior", "paladin", "");

        RpgStatContainer container = new RpgStatContainer();
        // Group mode (soloStanceActive = false)
        container.rebuildFromEquipmentData(profile, registry, List.of(), false);
        // Lv.10: growthSteps=9
        // PHYS_DEF = (40 + 9*10) + 20(lv10 milestone) + 50(paladin) = 200
        // PHYS_ATK = 30 + 9*5 = 75
        assertEquals(200.0, container.getStat(RpgStatKey.PHYS_DEF), 1.0e-6);
        assertEquals(75.0, container.getStat(RpgStatKey.PHYS_ATK), 1.0e-6);
        assertEquals(1.00, container.getStat(RpgStatKey.STAGGER_POWER), 1.0e-6);

        // Solo Stance enabled: +50% of PHYS_DEF (100) added to PHYS_ATK -> 175, +0.20 stagger power -> 1.20
        container.rebuildFromEquipmentData(profile, registry, List.of(), true);
        assertEquals(175.0, container.getStat(RpgStatKey.PHYS_ATK), 1.0e-6);
        assertEquals(1.20, container.getStat(RpgStatKey.STAGGER_POWER), 1.0e-6);
    }
}
