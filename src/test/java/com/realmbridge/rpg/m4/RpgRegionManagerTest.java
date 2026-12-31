package com.realmbridge.rpg.m4;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.server.world.RpgRegionManager;
import com.realmbridge.rpg.server.world.RpgRegionManager.RegionSpec;
import java.io.IOException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for M4 region boundary lookup, safe zones, non-creative block break/place protection,
 * and explosion block destruction shielding.
 */
class RpgRegionManagerTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private static RpgRegionManager regionManager;

    @BeforeAll
    static void setup() throws IOException {
        RpgDataRegistry registry = M4TestFixtures.loadRealM4Registry();
        regionManager = new RpgRegionManager(registry.regions());
    }

    @Test
    void loadsAllFiveRegionsAndWaystonesFromDatapack() {
        assertEquals(5, regionManager.getAllRegions().size(), "Expected 5 V1 regions");
        assertTrue(regionManager.getAllWaystones().size() >= 8, "Expected 8+ waystones across V1 regions");
    }

    @Test
    void resolvesExactRegionByCoordinates() {
        Optional<RegionSpec> city = regionManager.findRegionAt(OVERWORLD, 0, 64, 0);
        assertTrue(city.isPresent());
        assertEquals("city_xinglan", city.get().id());
        assertTrue(city.get().isSafeCity());

        Optional<RegionSpec> twilight = regionManager.findRegionAt(OVERWORLD, -210, 66, 12);
        assertTrue(twilight.isPresent());
        assertEquals("region_twilight_wilds", twilight.get().id());

        Optional<RegionSpec> qinglan = regionManager.findRegionAt(OVERWORLD, 215, 68, -10);
        assertTrue(qinglan.isPresent());
        assertEquals("region_qinglan_bamboo", qinglan.get().id());

        Optional<RegionSpec> rift = regionManager.findRegionAt(OVERWORLD, 0, 66, -480);
        assertTrue(rift.isPresent());
        assertEquals("region_rift_wasteland", rift.get().id());

        Optional<RegionSpec> sandbox = regionManager.findRegionAt(OVERWORLD, 1160, 64, 1160);
        assertTrue(sandbox.isPresent());
        assertEquals("region_dev_sandbox", sandbox.get().id());

        // Outside all configured bounds
        assertTrue(regionManager.findRegionAt(OVERWORLD, 5000, 64, 5000).isEmpty());
        // Wrong dimension
        assertTrue(regionManager.findRegionAt("minecraft:the_nether", 0, 64, 0).isEmpty());
    }

    @Test
    void blocksNonCreativeBreakAndPlaceWhileAllowingCreativeAndOutsideBounds() {
        // Inside Starwave Nexus safe city
        assertTrue(regionManager.shouldCancelBlockBreak(OVERWORLD, 10, 64, 10, false));
        assertTrue(regionManager.shouldCancelBlockPlace(OVERWORLD, 10, 64, 10, false));
        assertFalse(regionManager.shouldCancelBlockBreak(OVERWORLD, 10, 64, 10, true));
        assertFalse(regionManager.shouldCancelBlockPlace(OVERWORLD, 10, 64, 10, true));

        // Inside Twilight Wilds adventure zone
        assertTrue(regionManager.shouldCancelBlockBreak(OVERWORLD, -300, 66, 20, false));
        assertTrue(regionManager.shouldCancelBlockPlace(OVERWORLD, -300, 66, 20, false));

        // Explosions cannot destroy terrain in any protected RPG region
        assertTrue(regionManager.shouldProtectExplosionBlock(OVERWORLD, 0, 64, 0));
        assertTrue(regionManager.shouldProtectExplosionBlock(OVERWORLD, 300, 68, 0));
        assertFalse(regionManager.shouldProtectExplosionBlock(OVERWORLD, 5000, 64, 5000));

        // Unprotected far wilderness permits breaking/placing
        assertFalse(regionManager.shouldCancelBlockBreak(OVERWORLD, 5000, 64, 5000, false));
        assertFalse(regionManager.shouldCancelBlockPlace(OVERWORLD, 5000, 64, 5000, false));
    }

    @Test
    void safeZoneCoversSafeCityAndWildWaystoneRadiiOnly() {
        // Safe city is always safe
        assertTrue(regionManager.isInSafeZone(OVERWORLD, 45, 64, -30));
        // Near Twilight Camp waystone [-210, 66, 12] (safe_radius = 16)
        assertTrue(regionManager.isInSafeZone(OVERWORLD, -214, 66, 14));
        // Deep in Twilight Wilds far from waystones -> NOT safe zone
        assertFalse(regionManager.isInSafeZone(OVERWORLD, -370, 66, -40));
        // Near Rift Outpost waystone [0, 65, -236] (safe_radius = 18)
        assertTrue(regionManager.isInSafeZone(OVERWORLD, 5, 65, -240));
        // World Boss Mingyan altar [0, 66, -480] -> combat zone, NOT safe
        assertFalse(regionManager.isInSafeZone(OVERWORLD, 0, 66, -480));
    }
}
