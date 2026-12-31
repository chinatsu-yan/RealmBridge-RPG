package com.realmbridge.rpg.server.mob;

import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.entity.mob.RpgM3Entities;
import com.realmbridge.rpg.server.dungeon.DungeonPoolManager;
import com.realmbridge.rpg.server.party.PartyManager;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;

/**
 * Single integration entrypoint for all M3 server/common systems:
 * - {@link RpgM3Entities} ({@code realmbridge:rpg_mob}, {@code realmbridge:prop_bagua_node})
 * - {@link RpgSpawnerZoneManager} (open-world 3 adventure zones + vanilla spawn suppression)
 * - {@link BossFightController} (3 V1 Boss phase machines + 4-tick BossBar sync)
 * - {@link PersonalLootManager} (personal independent loot + 70% Smart Loot + pity protection)
 * - {@link PartyManager} (1-4 player party, recruitment board, friendly-fire immunity, shared XP/quests)
 * - {@link DungeonPoolManager} (seamless 1024-grid {@code realmbridge:dungeon_pool} instances)
 *
 * Designed for 2-line integration by {@code @m0-engine} inside {@code RpgMod}.
 */
public final class M3ModuleRegistrar {
    @FunctionalInterface
    public interface MobKilledListener {
        void onMobKilled(ServerPlayer player, String mobId, String tier, int xpReward);
    }

    @FunctionalInterface
    public interface DungeonClearedListener {
        void onDungeonCleared(ServerPlayer player, String dungeonId, String difficulty, String grade);
    }

    private static final List<MobKilledListener> MOB_KILLED_LISTENERS = new CopyOnWriteArrayList<>();
    private static final List<DungeonClearedListener> DUNGEON_CLEARED_LISTENERS = new CopyOnWriteArrayList<>();
    private static final List<BiConsumer<ServerPlayer, Integer>> XP_GRANT_LISTENERS = new CopyOnWriteArrayList<>();

    private M3ModuleRegistrar() {}

    /**
     * Registers M3 EntityTypes and EntityAttributeCreationEvent on the Mod Event Bus.
     */
    public static void registerModBus(IEventBus modEventBus) {
        RpgM3Entities.ENTITY_TYPES.register(modEventBus);
        modEventBus.addListener(RpgM3Entities::onRegisterAttributes);
    }

    /**
     * Registers all M3 gameplay managers on the NeoForge Game Event Bus and binds reload/boss callbacks.
     */
    public static void registerGameBus(IEventBus gameEventBus) {
        gameEventBus.register(RpgSpawnerZoneManager.getInstance());
        gameEventBus.register(BossFightController.getInstance());
        gameEventBus.register(PartyManager.getInstance());
        gameEventBus.register(DungeonPoolManager.getInstance());

        DungeonPoolManager.getInstance().bindBossCallbacks();
        RpgDataManager.addReloadCallback(RpgSpawnerZoneManager.getInstance()::reloadFromRegistry);
    }

    /**
     * Binds M2's {@code RpgEquipmentGenerator} as the item creation backend for Personal Loot.
     */
    public static void setItemFactory(PersonalLootManager.ItemFactory factory) {
        PersonalLootManager.getInstance().setItemFactory(factory);
    }

    /**
     * Registers a concrete Boss entity spawner (e.g. for Boss 2 Mingyan / Boss 3 Xuanxiao).
     */
    public static void registerBossFactory(String bossId, BossFightController.BossSpawnFactory factory) {
        BossFightController.getInstance().registerBossFactory(bossId, factory);
    }

    /**
     * Subscribes to mob/boss kills (automatically fanned out to eligible same-zone party members!).
     */
    public static void addMobKilledListener(MobKilledListener listener) {
        if (listener != null) {
            MOB_KILLED_LISTENERS.add(listener);
        }
    }

    /**
     * Subscribes to dungeon completions (used by M4 {@code QuestManager} for {@code COMPLETE_DUNGEON}).
     */
    public static void addDungeonClearedListener(DungeonClearedListener listener) {
        if (listener != null) {
            DUNGEON_CLEARED_LISTENERS.add(listener);
        }
    }

    /**
     * Subscribes to XP grants (used by M2 {@code ClassProgressionService} to advance player level).
     */
    public static void addXpGrantListener(BiConsumer<ServerPlayer, Integer> listener) {
        if (listener != null) {
            XP_GRANT_LISTENERS.add(listener);
        }
    }

    public static void fireMobKilled(ServerPlayer killer, String mobId, String tier, int baseXp) {
        if (killer == null) {
            return;
        }
        PartyManager.getInstance().distributeSharedKill(
            killer,
            baseXp,
            member -> {
                for (MobKilledListener listener : MOB_KILLED_LISTENERS) {
                    listener.onMobKilled(member, mobId, tier, baseXp);
                }
            },
            M3ModuleRegistrar::fireGrantXp
        );
    }

    public static void fireDungeonCleared(ServerPlayer player, String dungeonId, String difficulty, String grade) {
        if (player == null) {
            return;
        }
        for (DungeonClearedListener listener : DUNGEON_CLEARED_LISTENERS) {
            listener.onDungeonCleared(player, dungeonId, difficulty, grade);
        }
    }

    public static void fireGrantXp(ServerPlayer player, int amount) {
        if (player == null || amount <= 0) {
            return;
        }
        for (BiConsumer<ServerPlayer, Integer> listener : XP_GRANT_LISTENERS) {
            listener.accept(player, amount);
        }
    }
}
