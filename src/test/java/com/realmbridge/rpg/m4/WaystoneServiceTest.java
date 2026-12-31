package com.realmbridge.rpg.m4;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import com.realmbridge.rpg.server.world.RpgRegionManager;
import com.realmbridge.rpg.server.world.WaystoneService;
import com.realmbridge.rpg.server.world.WaystoneService.RestRefreshResult;
import java.io.IOException;
import java.util.Random;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for Waystone unlocking and singleplayer Inn / Spirit Spring instant daily bounty refresh.
 */
class WaystoneServiceTest {
    private static RpgDataRegistry registry;
    private static WaystoneService waystoneService;

    @BeforeAll
    static void setup() throws IOException {
        registry = M4TestFixtures.loadRealM4Registry();
        RpgRegionManager regionMgr = new RpgRegionManager(registry.regions());
        waystoneService = new WaystoneService(regionMgr);
    }

    @Test
    void defaultCityWaystoneIsAlwaysUnlockedAndWildWaystonesUnlockCleanly() {
        PlayerRpgProfile fresh = PlayerRpgProfile.DEFAULT;

        assertTrue(waystoneService.isWaystoneUnlocked(fresh, WaystoneService.CITY_WAYSTONE_ID));
        assertFalse(waystoneService.isWaystoneUnlocked(fresh, "ws_twilight_camp"));

        PlayerRpgProfile initialized = waystoneService.ensureDefaultWaystones(fresh);
        assertTrue(initialized.questState().unlockedWaystones().contains(WaystoneService.CITY_WAYSTONE_ID));

        PlayerRpgProfile unlocked = waystoneService.unlockWaystoneInProfile(initialized, "ws_twilight_camp");
        assertTrue(waystoneService.isWaystoneUnlocked(unlocked, "ws_twilight_camp"));
        assertEquals(2, unlocked.questState().unlockedWaystones().size());

        // Duplicate unlock and unknown waystone ID must be no-ops
        PlayerRpgProfile dup = waystoneService.unlockWaystoneInProfile(unlocked, "ws_twilight_camp");
        assertEquals(2, dup.questState().unlockedWaystones().size());
        PlayerRpgProfile invalid = waystoneService.unlockWaystoneInProfile(unlocked, "ws_nonexistent");
        assertEquals(2, invalid.questState().unlockedWaystones().size());
    }

    @Test
    void singleplayerInnRestInstantlyRefreshesDailyBountiesAndResetsDailyDouble() {
        PlayerRpgProfile.Basics spentBasics = new PlayerRpgProfile.Basics(15, 0L, 500L, 0, 0, 3, 20000L);
        PlayerRpgProfile depleted = new PlayerRpgProfile(
            spentBasics,
            PlayerRpgProfile.ClassProgress.DEFAULT,
            new PlayerRpgProfile.FlaskProgress(1, 3, 0.35, "western"),
            PlayerRpgProfile.EquipmentExtras.DEFAULT,
            PlayerRpgProfile.QuestState.DEFAULT
        );

        // Same real-world epoch day (20000L), singleplayer = true -> must refresh immediately!
        RestRefreshResult spRes = waystoneService.refreshDailyBountiesOnRest(
            depleted, registry.npcQuests().values(), 20000L, true, new Random(42L)
        );
        assertTrue(spRes.refreshedBounties());
        assertEquals(4, spRes.newDailyBounties().size(), "Should roll 4 daily bounties");
        assertEquals(0, spRes.updatedProfile().basics().dailyDoubleUsed(), "Daily double counter should reset");
        assertEquals(3, spRes.updatedProfile().flaskProgress().charges(), "Flasks must refill on rest");
        assertTrue(spRes.updatedProfile().basics().lastDailyResetEpochDay() > 20000L);

        // Multiplayer on same epoch day -> refills flasks but does NOT bypass real-day bounty refresh
        RestRefreshResult mpSameDay = waystoneService.refreshDailyBountiesOnRest(
            depleted, registry.npcQuests().values(), 20000L, false, new Random(42L)
        );
        assertFalse(mpSameDay.refreshedBounties());
        assertEquals(3, mpSameDay.updatedProfile().flaskProgress().charges());

        // Multiplayer on NEXT real epoch day (20001L) -> refreshes daily bounties normally
        RestRefreshResult mpNextDay = waystoneService.refreshDailyBountiesOnRest(
            depleted, registry.npcQuests().values(), 20001L, false, new Random(42L)
        );
        assertTrue(mpNextDay.refreshedBounties());
        assertEquals(4, mpNextDay.newDailyBounties().size());
    }
}
