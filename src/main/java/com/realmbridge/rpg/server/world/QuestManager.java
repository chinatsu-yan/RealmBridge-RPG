package com.realmbridge.rpg.server.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgDataRegistry;
import com.realmbridge.rpg.common.data.RpgEquipmentModels.GemDataDef;
import com.realmbridge.rpg.common.data.RpgEquipmentModels.ItemTemplateData;
import com.realmbridge.rpg.common.data.RpgWorldModels.NpcProfileData;
import com.realmbridge.rpg.common.data.RpgWorldModels.QuestData;
import com.realmbridge.rpg.common.data.RpgWorldModels.RegionData;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.QuestObjectiveView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.QuestPreviewView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.QuestView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.RewardItemView;
import com.realmbridge.rpg.common.network.m4.M4PacketViews.WaystoneView;
import com.realmbridge.rpg.common.network.m4.NpcQuestMarker;
import com.realmbridge.rpg.common.network.m4.S2C_SyncQuestDataPacket;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import com.realmbridge.rpg.common.registry.RpgEquipmentData;
import com.realmbridge.rpg.common.registry.RpgItems;
import com.realmbridge.rpg.common.registry.RpgParticleTypes;
import com.realmbridge.rpg.common.registry.RpgSoundEvents;
import com.realmbridge.rpg.server.combat.PlayerCombatState;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Full M4 6-objective Quest Engine supporting:
 * 1) {@code KILL_ENTITY} / {@code kill_mob}
 * 2) {@code COLLECT_ITEM} / {@code collect_item}
 * 3) {@code TALK_NPC} / {@code talk_npc}
 * 4) {@code REACH_ZONE} / {@code reach_region}
 * 5) {@code COMPLETE_DUNGEON} / {@code clear_dungeon}
 * 6) {@code ACTION_TUTORIAL} / {@code enhance_item}
 *
 * Drives 16-chapter Main Story auto-progression, 9 Side Quests, 12 Daily Bounties (with singleplayer refresh),
 * max 3 pinned quests, decoupled reward spawning, overhead NPC markers, and World-Tick guided particle trails.
 */
public final class QuestManager {
    public static final int MAX_PINNED_QUESTS = 3;
    public static final int MAX_ACTIVE_DAILY_BOUNTIES = 3;
    public static final int DAILY_BOUNTY_ROLL_COUNT = 4;
    public static final int MAX_FLASK_CHARGES = 6;
    private static final int GUIDANCE_PARTICLE_INTERVAL_TICKS = 20;

    private static final QuestManager INSTANCE = new QuestManager();

    @FunctionalInterface
    public interface RewardItemSpawner {
        ItemStack createItem(ServerPlayer player, String itemTemplateId, int count, RpgDataRegistry registry);
    }

    @FunctionalInterface
    public interface XpGrantHandler {
        PlayerRpgProfile grantXp(ServerPlayer player, PlayerRpgProfile profile, long xpAmount);
    }

    public record ObjectiveSpec(
        String objectiveId,
        String normalizedType,
        String targetId,
        int requiredCount,
        String descKey,
        String difficulty,
        boolean hasWaypoint,
        int waypointX,
        int waypointY,
        int waypointZ
    ) {}

    public record RewardItemSpec(String itemId, int count) {}

    public record QuestRewardsSpec(
        int xp,
        int gold,
        boolean unlockFlaskCharge,
        List<RewardItemSpec> items
    ) {}

    public record QuestCompletionResult(
        boolean completed,
        String rejectReason,
        PlayerRpgProfile updatedProfile,
        QuestRewardsSpec grantedRewards,
        Optional<String> nextMainQuestId
    ) {}

    private volatile RewardItemSpawner rewardItemSpawner = QuestManager::defaultCreateRewardItem;
    private volatile XpGrantHandler xpGrantHandler = null;

    public static QuestManager getInstance() {
        return INSTANCE;
    }

    public void setRewardItemSpawner(RewardItemSpawner spawner) {
        this.rewardItemSpawner = spawner != null ? spawner : QuestManager::defaultCreateRewardItem;
    }

    public void setXpGrantHandler(XpGrantHandler handler) {
        this.xpGrantHandler = handler;
    }

    // -------------------------------------------------------------------------
    // Objective Type Normalization (supports both datapack uppercase & prompt snake_case)
    // -------------------------------------------------------------------------

    public static String normalizeObjectiveType(String rawType) {
        if (rawType == null) {
            return "";
        }
        return switch (rawType.trim().toUpperCase(Locale.ROOT)) {
            case "KILL_ENTITY", "KILL_MOB" -> "KILL_ENTITY";
            case "COLLECT_ITEM" -> "COLLECT_ITEM";
            case "TALK_NPC" -> "TALK_NPC";
            case "REACH_ZONE", "REACH_REGION" -> "REACH_ZONE";
            case "COMPLETE_DUNGEON", "CLEAR_DUNGEON" -> "COMPLETE_DUNGEON";
            case "ACTION_TUTORIAL", "ENHANCE_ITEM" -> "ACTION_TUTORIAL";
            default -> rawType.trim().toUpperCase(Locale.ROOT);
        };
    }

    public static List<ObjectiveSpec> parseObjectives(QuestData quest) {
        if (quest == null || quest.rawJson() == null || !quest.rawJson().has("objectives")) {
            return List.of();
        }
        JsonElement arrEl = quest.rawJson().get("objectives");
        if (!arrEl.isJsonArray()) {
            return List.of();
        }
        List<ObjectiveSpec> result = new ArrayList<>();
        int idx = 1;
        for (JsonElement el : arrEl.getAsJsonArray()) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject o = el.getAsJsonObject();
            String rawType = strOr(o, "type", "");
            String normType = normalizeObjectiveType(rawType);
            String objId = strOr(o, "objective_id", quest.id() + "_obj_" + idx);
            String targetId = strOr(o, "target_id", "ENHANCE_ITEM".equalsIgnoreCase(rawType) ? "enhance_item" : "");
            int req = Math.max(1, intOr(o, "required_count", 1));
            String descKey = strOr(o, "desc_key", "realmbridge.quest." + quest.id() + ".obj_" + idx);
            String diff = strOr(o, "difficulty", "any");
            boolean hasWp = false;
            int wx = 0, wy = 0, wz = 0;
            if (o.has("waypoint") && o.get("waypoint").isJsonArray()) {
                JsonArray wp = o.getAsJsonArray("waypoint");
                if (wp.size() >= 3) {
                    hasWp = true;
                    wx = wp.get(0).getAsInt();
                    wy = wp.get(1).getAsInt();
                    wz = wp.get(2).getAsInt();
                }
            }
            result.add(new ObjectiveSpec(objId, normType, targetId, req, descKey, diff, hasWp, wx, wy, wz));
            idx++;
        }
        return List.copyOf(result);
    }

    public static QuestRewardsSpec parseRewards(QuestData quest) {
        if (quest == null || quest.rawJson() == null || !quest.rawJson().has("rewards")) {
            return new QuestRewardsSpec(0, 0, false, List.of());
        }
        JsonElement el = quest.rawJson().get("rewards");
        if (!el.isJsonObject()) {
            return new QuestRewardsSpec(0, 0, false, List.of());
        }
        JsonObject r = el.getAsJsonObject();
        int xp = intOr(r, "xp", 0);
        int gold = intOr(r, "gold", 0);
        boolean flask = boolOr(r, "unlock_flask_charge", false);
        List<RewardItemSpec> items = new ArrayList<>();
        if (r.has("items") && r.get("items").isJsonArray()) {
            for (JsonElement iEl : r.getAsJsonArray("items")) {
                if (iEl.isJsonObject()) {
                    JsonObject io = iEl.getAsJsonObject();
                    String itemId = strOr(io, "item_id", "");
                    int count = Math.max(1, intOr(io, "count", 1));
                    if (!itemId.isBlank()) {
                        items.add(new RewardItemSpec(itemId, count));
                    }
                }
            }
        }
        return new QuestRewardsSpec(xp, gold, flask, List.copyOf(items));
    }

    // -------------------------------------------------------------------------
    // Pure-Profile Quest State Logic (100% JUnit 5 testable without MC server)
    // -------------------------------------------------------------------------

    public boolean isQuestActive(PlayerRpgProfile profile, String questId) {
        return profile != null && questId != null && profile.questState().activeObjectives().containsKey(questId);
    }

    public boolean isQuestCompleted(PlayerRpgProfile profile, String questId) {
        return profile != null && questId != null && profile.questState().completedQuests().contains(questId);
    }

    public boolean isQuestAvailable(PlayerRpgProfile profile, QuestData quest, RpgDataRegistry registry) {
        if (profile == null || quest == null) {
            return false;
        }
        if (isQuestActive(profile, quest.id())) {
            return false;
        }
        boolean isDaily = "daily_bounty".equalsIgnoreCase(quest.questType());
        if (!isDaily && !quest.repeatable() && isQuestCompleted(profile, quest.id())) {
            return false;
        }
        if (profile.level() < quest.requiredLevel()) {
            return false;
        }
        for (String prereq : quest.prereqQuestIds()) {
            if (!isQuestCompleted(profile, prereq)) {
                return false;
            }
        }
        if (isDaily) {
            List<String> todayPool = profile.questState().dailyBounties();
            if (!todayPool.isEmpty() && !todayPool.contains(quest.id())) {
                return false;
            }
            int activeBounties = countActiveDailyBounties(profile, registry);
            if (activeBounties >= MAX_ACTIVE_DAILY_BOUNTIES) {
                return false;
            }
        }
        return true;
    }

    public int countActiveDailyBounties(PlayerRpgProfile profile, RpgDataRegistry registry) {
        if (profile == null || registry == null) {
            return 0;
        }
        int count = 0;
        for (String activeId : profile.questState().activeObjectives().keySet()) {
            QuestData q = registry.npcQuests().get(activeId);
            if (q != null && "daily_bounty".equalsIgnoreCase(q.questType())) {
                count++;
            }
        }
        return count;
    }

    public boolean isQuestReadyToTurnIn(PlayerRpgProfile profile, QuestData quest) {
        if (profile == null || quest == null) {
            return false;
        }
        Map<String, Integer> progress = profile.questState().activeObjectives().get(quest.id());
        if (progress == null) {
            return false;
        }
        List<ObjectiveSpec> objs = parseObjectives(quest);
        for (ObjectiveSpec obj : objs) {
            int cur = progress.getOrDefault(obj.objectiveId(), 0);
            if (cur < obj.requiredCount()) {
                return false;
            }
        }
        return true;
    }

    public PlayerRpgProfile acceptQuestInProfile(
        PlayerRpgProfile profile,
        QuestData quest,
        RpgDataRegistry registry,
        String currentRegionId
    ) {
        if (!isQuestAvailable(profile, quest, registry)) {
            return profile;
        }
        Map<String, Map<String, Integer>> nextActive = deepCopyActive(profile.questState().activeObjectives());
        Map<String, Integer> objProgress = new LinkedHashMap<>();
        for (ObjectiveSpec obj : parseObjectives(quest)) {
            int initial = 0;
            if ("REACH_ZONE".equals(obj.normalizedType()) && obj.targetId().equals(currentRegionId)) {
                initial = obj.requiredCount();
            } else if ("ACTION_TUTORIAL".equals(obj.normalizedType())) {
                if ("select_archetype".equals(obj.targetId()) && !profile.classProgress().archetypeId().isBlank()) {
                    initial = obj.requiredCount();
                } else if ("advance_branch".equals(obj.targetId()) && !profile.classProgress().branchId().isBlank()) {
                    initial = obj.requiredCount();
                } else if ("unlock_specialization".equals(obj.targetId()) && !profile.classProgress().specializationId().isBlank()) {
                    initial = obj.requiredCount();
                }
            }
            objProgress.put(obj.objectiveId(), initial);
        }
        nextActive.put(quest.id(), objProgress);

        List<String> nextPinned = new ArrayList<>(profile.questState().pinnedQuests());
        if (nextPinned.size() < MAX_PINNED_QUESTS && !nextPinned.contains(quest.id())) {
            nextPinned.add(quest.id());
        }

        PlayerRpgProfile.QuestState nextQs = new PlayerRpgProfile.QuestState(
            nextActive,
            profile.questState().completedQuests(),
            List.copyOf(nextPinned),
            profile.questState().dailyBounties(),
            profile.questState().unlockedWaystones()
        );
        return new PlayerRpgProfile(
            profile.basics(), profile.classProgress(), profile.flaskProgress(), profile.equipmentExtras(), nextQs
        );
    }

    /**
     * Pure testable progression method advancing all matching active objectives of a given type & target.
     */
    public PlayerRpgProfile advanceObjectivesInProfile(
        PlayerRpgProfile profile,
        RpgDataRegistry registry,
        String objectiveType,
        String targetId,
        int delta,
        String dungeonDifficulty
    ) {
        if (profile == null || registry == null || targetId == null || targetId.isBlank() || delta <= 0) {
            return profile;
        }
        String normType = normalizeObjectiveType(objectiveType);
        Map<String, Map<String, Integer>> active = profile.questState().activeObjectives();
        if (active.isEmpty()) {
            return profile;
        }

        Map<String, Map<String, Integer>> nextActive = null;
        for (Map.Entry<String, Map<String, Integer>> entry : active.entrySet()) {
            String questId = entry.getKey();
            QuestData quest = registry.npcQuests().get(questId);
            if (quest == null) {
                continue;
            }
            for (ObjectiveSpec obj : parseObjectives(quest)) {
                if (!normType.equals(obj.normalizedType())) {
                    continue;
                }
                if (!targetId.equalsIgnoreCase(obj.targetId())) {
                    continue;
                }
                if ("COMPLETE_DUNGEON".equals(normType) && !matchesDungeonDifficulty(obj.difficulty(), dungeonDifficulty)) {
                    continue;
                }
                int cur = entry.getValue().getOrDefault(obj.objectiveId(), 0);
                if (cur >= obj.requiredCount()) {
                    continue;
                }
                if (nextActive == null) {
                    nextActive = deepCopyActive(active);
                }
                int updated = Math.min(obj.requiredCount(), cur + delta);
                nextActive.get(questId).put(obj.objectiveId(), updated);
            }
        }

        if (nextActive == null) {
            return profile;
        }

        PlayerRpgProfile.QuestState nextQs = new PlayerRpgProfile.QuestState(
            nextActive,
            profile.questState().completedQuests(),
            profile.questState().pinnedQuests(),
            profile.questState().dailyBounties(),
            profile.questState().unlockedWaystones()
        );
        return new PlayerRpgProfile(
            profile.basics(), profile.classProgress(), profile.flaskProgress(), profile.equipmentExtras(), nextQs
        );
    }

    public static boolean matchesDungeonDifficulty(String requiredDiff, String clearedDiff) {
        String req = requiredDiff == null || requiredDiff.isBlank() ? "any" : requiredDiff.toLowerCase(Locale.ROOT);
        String clr = clearedDiff == null || clearedDiff.isBlank() ? "normal" : clearedDiff.toLowerCase(Locale.ROOT);
        if ("any".equals(req)) {
            return true;
        }
        if ("normal".equals(req)) {
            return "normal".equals(clr) || "hard".equals(clr);
        }
        return req.equals(clr);
    }

    /**
     * Pure testable completion: validates objectives, updates quest lists, applies XP/Gold/Token/Flask rewards,
     * and resolves the next main-story chapter if applicable.
     */
    public QuestCompletionResult completeQuestInProfile(
        PlayerRpgProfile profile,
        QuestData quest,
        RpgDataRegistry registry
    ) {
        if (profile == null || quest == null) {
            return new QuestCompletionResult(false, "invalid_quest", profile, new QuestRewardsSpec(0, 0, false, List.of()), Optional.empty());
        }
        if (!isQuestReadyToTurnIn(profile, quest)) {
            return new QuestCompletionResult(false, "objectives_incomplete", profile, parseRewards(quest), Optional.empty());
        }

        QuestRewardsSpec rewards = parseRewards(quest);
        Map<String, Map<String, Integer>> nextActive = deepCopyActive(profile.questState().activeObjectives());
        nextActive.remove(quest.id());

        List<String> nextCompleted = new ArrayList<>(profile.questState().completedQuests());
        boolean isDaily = "daily_bounty".equalsIgnoreCase(quest.questType());
        if (!isDaily && !quest.repeatable() && !nextCompleted.contains(quest.id())) {
            nextCompleted.add(quest.id());
        }

        List<String> nextPinned = new ArrayList<>(profile.questState().pinnedQuests());
        nextPinned.remove(quest.id());

        List<String> nextDailyPool = new ArrayList<>(profile.questState().dailyBounties());
        if (isDaily) {
            nextDailyPool.remove(quest.id());
        }

        // Apply currency & token rewards
        int bonusAshen = 0;
        int bonusTaixu = 0;
        for (RewardItemSpec item : rewards.items()) {
            if ("token_ashen_crest".equals(item.itemId())) {
                bonusAshen += item.count();
            } else if ("token_taixu_token".equals(item.itemId())) {
                bonusTaixu += item.count();
            }
        }

        PlayerRpgProfile.Basics baseBasics = profile.basics();
        PlayerRpgProfile.Basics afterCurrency = new PlayerRpgProfile.Basics(
            baseBasics.level(),
            baseBasics.xp(),
            baseBasics.gold() + Math.max(0, rewards.gold()),
            baseBasics.ashenCrests() + bonusAshen,
            baseBasics.taixuTokens() + bonusTaixu,
            baseBasics.dailyDoubleUsed(),
            baseBasics.lastDailyResetEpochDay()
        );

        PlayerRpgProfile.FlaskProgress flask = profile.flaskProgress();
        if (rewards.unlockFlaskCharge() && flask.maxCharges() < MAX_FLASK_CHARGES) {
            int nextMax = Math.min(MAX_FLASK_CHARGES, flask.maxCharges() + 1);
            flask = new PlayerRpgProfile.FlaskProgress(nextMax, nextMax, flask.healRatio(), flask.style());
        }

        PlayerRpgProfile.QuestState nextQs = new PlayerRpgProfile.QuestState(
            nextActive,
            List.copyOf(nextCompleted),
            List.copyOf(nextPinned),
            List.copyOf(nextDailyPool),
            profile.questState().unlockedWaystones()
        );

        PlayerRpgProfile intermediate = new PlayerRpgProfile(
            afterCurrency, profile.classProgress(), flask, profile.equipmentExtras(), nextQs
        );
        PlayerRpgProfile leveled = applyDefaultXpCurve(intermediate, rewards.xp());

        Optional<String> nextMain = findNextMainQuestId(leveled, quest, registry);
        return new QuestCompletionResult(true, "", leveled, rewards, nextMain);
    }

    public Optional<String> findNextMainQuestId(PlayerRpgProfile profile, QuestData completedQuest, RpgDataRegistry registry) {
        if (completedQuest == null || !"main".equalsIgnoreCase(completedQuest.questType()) || registry == null) {
            return Optional.empty();
        }
        return registry.npcQuests().values().stream()
            .filter(q -> "main".equalsIgnoreCase(q.questType()))
            .filter(q -> q.prereqQuestIds().contains(completedQuest.id()))
            .sorted(Comparator.comparingInt(QuestData::chapter).thenComparing(QuestData::id))
            .map(QuestData::id)
            .findFirst();
    }

    public PlayerRpgProfile togglePinInProfile(PlayerRpgProfile profile, String questId) {
        if (profile == null || questId == null || !isQuestActive(profile, questId)) {
            return profile;
        }
        List<String> pinned = new ArrayList<>(profile.questState().pinnedQuests());
        if (pinned.contains(questId)) {
            pinned.remove(questId);
        } else {
            if (pinned.size() >= MAX_PINNED_QUESTS) {
                pinned.remove(0);
            }
            pinned.add(questId);
        }
        PlayerRpgProfile.QuestState nextQs = new PlayerRpgProfile.QuestState(
            deepCopyActive(profile.questState().activeObjectives()),
            profile.questState().completedQuests(),
            List.copyOf(pinned),
            profile.questState().dailyBounties(),
            profile.questState().unlockedWaystones()
        );
        return new PlayerRpgProfile(
            profile.basics(), profile.classProgress(), profile.flaskProgress(), profile.equipmentExtras(), nextQs
        );
    }

    public PlayerRpgProfile abandonQuestInProfile(PlayerRpgProfile profile, String questId, RpgDataRegistry registry) {
        if (profile == null || questId == null || !isQuestActive(profile, questId)) {
            return profile;
        }
        QuestData quest = registry != null ? registry.npcQuests().get(questId) : null;
        if (quest != null && "main".equalsIgnoreCase(quest.questType())) {
            return profile; // Protect main story chain from accidental deletion
        }
        Map<String, Map<String, Integer>> nextActive = deepCopyActive(profile.questState().activeObjectives());
        nextActive.remove(questId);
        List<String> nextPinned = new ArrayList<>(profile.questState().pinnedQuests());
        nextPinned.remove(questId);
        PlayerRpgProfile.QuestState nextQs = new PlayerRpgProfile.QuestState(
            nextActive,
            profile.questState().completedQuests(),
            List.copyOf(nextPinned),
            profile.questState().dailyBounties(),
            profile.questState().unlockedWaystones()
        );
        return new PlayerRpgProfile(
            profile.basics(), profile.classProgress(), profile.flaskProgress(), profile.equipmentExtras(), nextQs
        );
    }

    /**
     * Deterministic / testable Lv.1-30 XP curve used when no external M2 XP handler is injected.
     * Lv.1 requires 100 XP so completing Main Chapter 1 (120 XP) immediately levels the player to Lv.2.
     */
    public static long xpRequiredForNextLevel(int currentLevel) {
        int lv = Math.max(1, Math.min(PlayerRpgProfile.MAX_LEVEL, currentLevel));
        return 80L + (long) lv * lv * 20L;
    }

    public static PlayerRpgProfile applyDefaultXpCurve(PlayerRpgProfile profile, long xpGain) {
        if (profile == null || xpGain <= 0L) {
            return profile;
        }
        int level = profile.level();
        long xp = profile.basics().xp() + xpGain;
        int talentPoints = profile.classProgress().availableTalentPoints();

        while (level < PlayerRpgProfile.MAX_LEVEL) {
            long needed = xpRequiredForNextLevel(level);
            if (xp >= needed) {
                xp -= needed;
                level++;
                talentPoints++;
            } else {
                break;
            }
        }
        if (level >= PlayerRpgProfile.MAX_LEVEL) {
            xp = 0L;
        }

        PlayerRpgProfile.Basics nextBasics = new PlayerRpgProfile.Basics(
            level, xp, profile.basics().gold(),
            profile.basics().ashenCrests(), profile.basics().taixuTokens(),
            profile.basics().dailyDoubleUsed(), profile.basics().lastDailyResetEpochDay()
        );
        PlayerRpgProfile.ClassProgress nextClass = new PlayerRpgProfile.ClassProgress(
            profile.classProgress().archetypeId(),
            profile.classProgress().branchId(),
            profile.classProgress().specializationId(),
            talentPoints,
            profile.classProgress().unlockedTalents()
        );
        return new PlayerRpgProfile(
            nextBasics, nextClass, profile.flaskProgress(), profile.equipmentExtras(), profile.questState()
        );
    }

    /**
     * Draws up to 4 level-appropriate Daily Bounties from the 12 daily bounty quests.
     */
    public static List<String> rollDailyBounties(
        PlayerRpgProfile profile,
        Collection<QuestData> allQuests,
        Random rng
    ) {
        if (allQuests == null || allQuests.isEmpty()) {
            return List.of();
        }
        int playerLv = profile == null ? 1 : profile.level();
        List<QuestData> eligible = new ArrayList<>();
        List<QuestData> fallback = new ArrayList<>();

        for (QuestData q : allQuests) {
            if (!"daily_bounty".equalsIgnoreCase(q.questType())) {
                continue;
            }
            if (q.requiredLevel() <= playerLv) {
                if (q.maxLevel() <= 0 || playerLv <= q.maxLevel() + 5) {
                    eligible.add(q);
                } else {
                    fallback.add(q);
                }
            }
        }
        if (eligible.size() < DAILY_BOUNTY_ROLL_COUNT) {
            eligible.addAll(fallback);
        }
        if (eligible.isEmpty()) {
            for (QuestData q : allQuests) {
                if ("daily_bounty".equalsIgnoreCase(q.questType())) {
                    eligible.add(q);
                }
            }
        }
        Collections.shuffle(eligible, rng == null ? new Random() : rng);
        List<String> chosen = new ArrayList<>();
        for (QuestData q : eligible) {
            if (chosen.size() >= DAILY_BOUNTY_ROLL_COUNT) {
                break;
            }
            chosen.add(q.id());
        }
        return List.copyOf(chosen);
    }

    /**
     * Computes overhead {@link NpcQuestMarker} priority for every NPC in the registry.
     */
    public Map<String, NpcQuestMarker> computeAllNpcMarkers(PlayerRpgProfile profile, RpgDataRegistry registry) {
        Map<String, NpcQuestMarker> markers = new LinkedHashMap<>();
        if (profile == null || registry == null) {
            return markers;
        }
        for (String npcId : registry.npcProfiles().keySet()) {
            markers.put(npcId, NpcQuestMarker.NONE);
        }
        for (QuestData quest : registry.npcQuests().values()) {
            if (isQuestActive(profile, quest.id())) {
                if (isQuestReadyToTurnIn(profile, quest)) {
                    bumpMarker(markers, quest.turnInNpcId(), NpcQuestMarker.TURN_IN_READY);
                } else {
                    bumpMarker(markers, quest.turnInNpcId(), NpcQuestMarker.IN_PROGRESS);
                    for (ObjectiveSpec obj : parseObjectives(quest)) {
                        if ("TALK_NPC".equals(obj.normalizedType())) {
                            Map<String, Integer> prog = profile.questState().activeObjectives().get(quest.id());
                            int cur = prog != null ? prog.getOrDefault(obj.objectiveId(), 0) : 0;
                            if (cur < obj.requiredCount()) {
                                bumpMarker(markers, obj.targetId(), NpcQuestMarker.IN_PROGRESS);
                            }
                        }
                    }
                }
            } else if (isQuestAvailable(profile, quest, registry)) {
                NpcQuestMarker marker = "main".equalsIgnoreCase(quest.questType())
                    ? NpcQuestMarker.AVAILABLE_MAIN
                    : NpcQuestMarker.AVAILABLE_SIDE;
                bumpMarker(markers, quest.giverNpcId(), marker);
            }
        }
        return Map.copyOf(markers);
    }

    private static void bumpMarker(Map<String, NpcQuestMarker> map, String npcId, NpcQuestMarker candidate) {
        if (npcId == null || npcId.isBlank()) {
            return;
        }
        map.merge(npcId, candidate, NpcQuestMarker::maxPriority);
    }

    // -------------------------------------------------------------------------
    // ServerPlayer Authoritative Operations & External Hooks
    // -------------------------------------------------------------------------

    public boolean acceptQuest(ServerPlayer player, String questId) {
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        QuestData quest = registry.npcQuests().get(questId);
        if (quest == null) {
            return false;
        }
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerRpgProfile before = ensureDailyBountiesInitialized(player, combatMgr.getProfileRepository().load(player), registry);
        if (!isQuestAvailable(before, quest, registry)) {
            return false;
        }
        String regionId = RpgRegionManager.getInstance().getPlayerCurrentRegionId(player.getUUID());
        PlayerRpgProfile after = acceptQuestInProfile(before, quest, registry, regionId);
        after = syncInventoryCollectObjectives(player, after, registry);

        combatMgr.getProfileRepository().save(player, after);
        combatMgr.rebuildAndSyncProfile(player);
        syncQuestDataToPlayer(player);

        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                RpgSoundEvents.SKILL_HOLY_SLASH.get(), SoundSource.PLAYERS, 0.7F, 1.25F);
        }
        player.sendSystemMessage(Component.literal("✦ 已接取任务：")
            .append(Component.translatableWithFallback(quest.nameKey(), quest.id()))
            .withStyle(ChatFormatting.GOLD));
        return true;
    }

    public boolean completeQuest(ServerPlayer player, String questId) {
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        QuestData quest = registry.npcQuests().get(questId);
        if (quest == null) {
            return false;
        }
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerRpgProfile before = combatMgr.getProfileRepository().load(player);
        before = syncInventoryCollectObjectives(player, before, registry);

        int prevLevel = before.level();
        QuestCompletionResult result = completeQuestInProfile(before, quest, registry);
        if (!result.completed()) {
            return false;
        }

        PlayerRpgProfile after = result.updatedProfile();
        if (this.xpGrantHandler != null && result.grantedRewards().xp() > 0) {
            // Re-run external XP handler cleanly on top of pre-XP basics if injected by M2
            PlayerRpgProfile preXp = new PlayerRpgProfile(
                new PlayerRpgProfile.Basics(
                    before.basics().level(), before.basics().xp(), after.basics().gold(),
                    after.basics().ashenCrests(), after.basics().taixuTokens(),
                    after.basics().dailyDoubleUsed(), after.basics().lastDailyResetEpochDay()
                ),
                before.classProgress(), after.flaskProgress(), after.equipmentExtras(), after.questState()
            );
            after = this.xpGrantHandler.grantXp(player, preXp, result.grantedRewards().xp());
        }

        // Consume collected quest_items from inventory if present
        for (ObjectiveSpec obj : parseObjectives(quest)) {
            if ("COLLECT_ITEM".equals(obj.normalizedType())) {
                consumeTemplateItem(player, obj.targetId(), obj.requiredCount());
            }
        }

        // Spawn physical item rewards (excluding currency tokens already deposited into basics)
        List<ItemStack> overflowAdditions = new ArrayList<>();
        for (RewardItemSpec itemSpec : result.grantedRewards().items()) {
            if ("token_ashen_crest".equals(itemSpec.itemId()) || "token_taixu_token".equals(itemSpec.itemId())) {
                continue;
            }
            ItemStack stack = spawnRewardItem(player, itemSpec.itemId(), itemSpec.count(), registry);
            if (!stack.isEmpty() && !player.getInventory().add(stack)) {
                overflowAdditions.add(stack);
            }
        }
        if (!overflowAdditions.isEmpty()) {
            List<ItemStack> nextOverflow = new ArrayList<>(after.equipmentExtras().lootOverflow());
            nextOverflow.addAll(overflowAdditions);
            after = new PlayerRpgProfile(
                after.basics(), after.classProgress(), after.flaskProgress(),
                PlayerRpgProfile.EquipmentExtras.normalized(after.equipmentExtras().accessorySlots(), nextOverflow),
                after.questState()
            );
            player.sendSystemMessage(Component.literal("✦ 背包已满，部分任务奖励已存入战利品暂存栏（I键领取）。")
                .withStyle(ChatFormatting.YELLOW));
        }

        // Refill HP & flasks if player leveled up
        if (after.level() > prevLevel) {
            after = after.withRefilledFlasks();
            RpgStatContainer stats = combatMgr.getOrCreateStats(player);
            PlayerCombatState combat = combatMgr.getOrCreateCombatState(player);
            combat.refillAll(stats);
            player.sendSystemMessage(Component.literal("★ 等级提升！当前等级：Lv." + after.level())
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }

        // Auto-accept next main chapter if same NPC gives it and level requirement is satisfied
        if (result.nextMainQuestId().isPresent()) {
            QuestData nextMain = registry.npcQuests().get(result.nextMainQuestId().get());
            if (nextMain != null && nextMain.giverNpcId().equals(quest.turnInNpcId())
                && isQuestAvailable(after, nextMain, registry)) {
                String regionId = RpgRegionManager.getInstance().getPlayerCurrentRegionId(player.getUUID());
                after = acceptQuestInProfile(after, nextMain, registry, regionId);
                player.sendSystemMessage(Component.literal("✦ 主线推进：已自动接取下一章《")
                    .append(Component.translatableWithFallback(nextMain.nameKey(), nextMain.id()))
                    .append(Component.literal("》"))
                    .withStyle(ChatFormatting.GOLD));
            } else if (nextMain != null) {
                player.sendSystemMessage(Component.literal("✦ 下一章主线已解锁：《")
                    .append(Component.translatableWithFallback(nextMain.nameKey(), nextMain.id()))
                    .append(Component.literal("》（Lv." + nextMain.requiredLevel() + "）"))
                    .withStyle(ChatFormatting.AQUA));
            }
        }

        combatMgr.getProfileRepository().save(player, after);
        combatMgr.rebuildAndSyncProfile(player);
        syncQuestDataToPlayer(player);

        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                RpgSoundEvents.COMBAT_PERFECT_DODGE.get(), SoundSource.PLAYERS, 1.0F, 1.15F);
            level.sendParticles(RpgParticleTypes.HOLY_STARBURST.get(),
                player.getX(), player.getY() + 1.2, player.getZ(), 24, 0.7, 0.8, 0.7, 0.05);
        }
        player.sendSystemMessage(Component.literal("✦ 任务完成：")
            .append(Component.translatableWithFallback(quest.nameKey(), quest.id()))
            .append(Component.literal(String.format("（+%d XP, +%d 金币）",
                result.grantedRewards().xp(), result.grantedRewards().gold())))
            .withStyle(ChatFormatting.GREEN));
        return true;
    }

    public boolean togglePinQuest(ServerPlayer player, String questId) {
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerRpgProfile before = combatMgr.getProfileRepository().load(player);
        PlayerRpgProfile after = togglePinInProfile(before, questId);
        if (after.equals(before)) {
            return false;
        }
        combatMgr.getProfileRepository().save(player, after);
        combatMgr.rebuildAndSyncProfile(player);
        syncQuestDataToPlayer(player);
        return true;
    }

    public boolean abandonQuest(ServerPlayer player, String questId) {
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerRpgProfile before = combatMgr.getProfileRepository().load(player);
        PlayerRpgProfile after = abandonQuestInProfile(before, questId, RpgDataManager.getCurrent());
        if (after.equals(before)) {
            return false;
        }
        combatMgr.getProfileRepository().save(player, after);
        combatMgr.rebuildAndSyncProfile(player);
        syncQuestDataToPlayer(player);
        player.sendOverlayMessage(Component.literal("✦ 已放弃任务。").withStyle(ChatFormatting.GRAY));
        return true;
    }

    public void onMobKilled(ServerPlayer player, String mobId) {
        applyObjectiveUpdate(player, "KILL_ENTITY", mobId, 1, "any");
    }

    public void onItemCollected(ServerPlayer player, String itemTemplateId, int amount) {
        applyObjectiveUpdate(player, "COLLECT_ITEM", itemTemplateId, Math.max(1, amount), "any");
    }

    public void onTalkNpc(ServerPlayer player, String npcId) {
        applyObjectiveUpdate(player, "TALK_NPC", npcId, 1, "any");
    }

    public void onPlayerReachRegion(ServerPlayer player, String regionId) {
        applyObjectiveUpdate(player, "REACH_ZONE", regionId, 1, "any");
    }

    public void onDungeonCleared(ServerPlayer player, String dungeonId, String difficulty) {
        applyObjectiveUpdate(player, "COMPLETE_DUNGEON", dungeonId, 1, difficulty);
    }

    public void onItemEnhanced(ServerPlayer player) {
        applyObjectiveUpdate(player, "ACTION_TUTORIAL", "enhance_item", 1, "any");
    }

    public void onActionCompleted(ServerPlayer player, String actionId) {
        applyObjectiveUpdate(player, "ACTION_TUTORIAL", actionId, 1, "any");
    }

    private void applyObjectiveUpdate(
        ServerPlayer player,
        String objectiveType,
        String targetId,
        int delta,
        String difficulty
    ) {
        if (player == null || targetId == null || targetId.isBlank()) {
            return;
        }
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerRpgProfile before = combatMgr.getProfileRepository().load(player);
        PlayerRpgProfile after = advanceObjectivesInProfile(before, registry, objectiveType, targetId, delta, difficulty);
        if (after.equals(before)) {
            return;
        }
        combatMgr.getProfileRepository().save(player, after);
        combatMgr.rebuildAndSyncProfile(player);
        syncQuestDataToPlayer(player);

        // Notify player if any quest just became ready to turn in
        for (String activeId : after.questState().activeObjectives().keySet()) {
            QuestData q = registry.npcQuests().get(activeId);
            if (q != null && !isQuestReadyToTurnIn(before, q) && isQuestReadyToTurnIn(after, q)) {
                player.sendOverlayMessage(Component.literal("✦ 任务目标达成，可前往交付：")
                    .append(Component.translatableWithFallback(q.nameKey(), q.id()))
                    .withStyle(ChatFormatting.GOLD));
            }
        }
    }

    public ItemStack spawnRewardItem(ServerPlayer player, String itemTemplateId, int count, RpgDataRegistry registry) {
        return this.rewardItemSpawner.createItem(player, itemTemplateId, Math.max(1, count), registry);
    }

    /**
     * Default standalone data-driven RPG item creator when M2's {@code RpgEquipmentGenerator} is not yet injected.
     */
    public static ItemStack defaultCreateRewardItem(
        ServerPlayer player,
        String itemTemplateId,
        int count,
        RpgDataRegistry registry
    ) {
        if (itemTemplateId == null || itemTemplateId.isBlank()) {
            return ItemStack.EMPTY;
        }
        Optional<GemDataDef> gemOpt = registry != null ? registry.findGem(itemTemplateId) : Optional.empty();
        if (gemOpt.isPresent()) {
            GemDataDef gem = gemOpt.get();
            ItemStack stack = new ItemStack(RpgItems.RPG_GEM.get(), Math.max(1, count));
            stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, gem.itemModel()));
            stack.set(DataComponents.CUSTOM_NAME, Component.translatableWithFallback(gem.nameKey(), gem.id()));
            stack.set(RpgDataComponents.GEM_DATA.get(),
                new RpgEquipmentData.GemData(gem.id(), gem.system(), gem.element().id(), gem.tier()));
            return stack;
        }

        Optional<ItemTemplateData> tplOpt = registry != null ? registry.findItemTemplate(itemTemplateId) : Optional.empty();
        if (tplOpt.isPresent()) {
            ItemTemplateData tpl = tplOpt.get();
            Item baseItem = resolveBaseItemForCategory(tpl.category());
            int safeCount = Math.max(1, Math.min(Math.max(1, tpl.stackSize()), count));
            ItemStack stack = new ItemStack(baseItem, safeCount);
            stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, tpl.itemModel()));
            stack.set(DataComponents.CUSTOM_NAME, Component.translatableWithFallback(tpl.nameKey(), tpl.id()));
            stack.set(RpgDataComponents.EQUIPMENT_DATA.get(), new RpgEquipmentData(
                tpl.id(),
                tpl.itemLevel(),
                tpl.baseRarity().id(),
                0,
                0,
                List.of(),
                List.of(),
                tpl.setId(),
                "bind_on_pickup".equalsIgnoreCase(tpl.bindType())
            ));
            return stack;
        }

        ItemStack fallback = new ItemStack(RpgItems.RPG_MATERIAL.get(), Math.max(1, count));
        fallback.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, itemTemplateId));
        fallback.set(DataComponents.CUSTOM_NAME, Component.literal(itemTemplateId));
        fallback.set(RpgDataComponents.EQUIPMENT_DATA.get(), new RpgEquipmentData(
            itemTemplateId, 1, "common", 0, 0, List.of(), List.of(), "", false
        ));
        return fallback;
    }

    private static Item resolveBaseItemForCategory(String category) {
        if (category == null) {
            return RpgItems.RPG_MATERIAL.get();
        }
        return switch (category.toLowerCase(Locale.ROOT)) {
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

    // -------------------------------------------------------------------------
    // Client Sync & View Builders
    // -------------------------------------------------------------------------

    public QuestPreviewView buildQuestPreview(QuestData quest, RpgDataRegistry registry) {
        if (quest == null) {
            return QuestPreviewView.EMPTY;
        }
        List<String> objKeys = new ArrayList<>();
        for (ObjectiveSpec obj : parseObjectives(quest)) {
            objKeys.add(obj.descKey());
        }
        QuestRewardsSpec rewards = parseRewards(quest);
        List<RewardItemView> rewardViews = buildRewardItemViews(rewards, registry);
        return new QuestPreviewView(
            quest.id(),
            quest.nameKey(),
            quest.summaryKey(),
            quest.questType(),
            rewards.xp(),
            rewards.gold(),
            rewards.unlockFlaskCharge(),
            List.copyOf(objKeys),
            rewardViews
        );
    }

    private List<RewardItemView> buildRewardItemViews(QuestRewardsSpec rewards, RpgDataRegistry registry) {
        List<RewardItemView> list = new ArrayList<>();
        for (RewardItemSpec item : rewards.items()) {
            String nameKey = "realmbridge.item." + item.itemId() + ".name";
            String rarity = "common";
            if (registry != null) {
                Optional<ItemTemplateData> tpl = registry.findItemTemplate(item.itemId());
                if (tpl.isPresent()) {
                    nameKey = tpl.get().nameKey();
                    rarity = tpl.get().baseRarity().id();
                } else {
                    Optional<GemDataDef> gem = registry.findGem(item.itemId());
                    if (gem.isPresent()) {
                        nameKey = gem.get().nameKey();
                        rarity = gem.get().rarity().id();
                    }
                }
            }
            list.add(new RewardItemView(item.itemId(), nameKey, rarity, item.count()));
        }
        return List.copyOf(list);
    }

    public void syncQuestDataToPlayer(ServerPlayer player) {
        if (player == null) {
            return;
        }
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        RpgCombatManager combatMgr = RpgCombatManager.getInstance();
        PlayerRpgProfile profile = ensureDailyBountiesInitialized(
            player, WaystoneService.getInstance().ensureDefaultWaystones(combatMgr.getProfileRepository().load(player)), registry
        );
        combatMgr.getProfileRepository().save(player, profile);

        Map<String, NpcQuestMarker> markers = computeAllNpcMarkers(profile, registry);
        List<QuestView> questViews = buildQuestViews(profile, registry);
        List<WaystoneView> waystones = WaystoneService.getInstance().buildWaystoneViews(profile);

        String regionId = RpgRegionManager.getInstance().getPlayerCurrentRegionId(player.getUUID());
        String regionNameKey = RpgRegionManager.getInstance().findRegionById(regionId)
            .map(RpgRegionManager.RegionSpec::nameKey)
            .orElse("");
        boolean singleplayer = player.level() instanceof ServerLevel sl && sl.getServer().isSingleplayer();

        RpgNetwork.sendToPlayer(player, new S2C_SyncQuestDataPacket(
            regionId, regionNameKey, singleplayer, markers, questViews, waystones
        ));
    }

    public List<QuestView> buildQuestViews(PlayerRpgProfile profile, RpgDataRegistry registry) {
        List<QuestView> views = new ArrayList<>();
        List<QuestData> all = new ArrayList<>(registry.npcQuests().values());
        all.sort(Comparator
            .comparing((QuestData q) -> questTypeOrder(q.questType()))
            .thenComparingInt(QuestData::chapter)
            .thenComparingInt(QuestData::requiredLevel)
            .thenComparing(QuestData::id));

        for (QuestData q : all) {
            boolean active = isQuestActive(profile, q.id());
            boolean completed = isQuestCompleted(profile, q.id());
            boolean ready = active && isQuestReadyToTurnIn(profile, q);
            boolean available = !active && isQuestAvailable(profile, q, registry);
            String status = ready ? "ready"
                : (active ? "active"
                : (available ? "available"
                : (completed ? "completed" : "locked")));

            Map<String, Integer> progMap = profile.questState().activeObjectives().getOrDefault(q.id(), Map.of());
            List<QuestObjectiveView> objViews = new ArrayList<>();
            for (ObjectiveSpec obj : parseObjectives(q)) {
                int cur = completed && !active ? obj.requiredCount() : progMap.getOrDefault(obj.objectiveId(), 0);
                objViews.add(new QuestObjectiveView(
                    obj.objectiveId(), obj.normalizedType(), obj.targetId(), obj.descKey(),
                    cur, obj.requiredCount(), obj.hasWaypoint(), obj.waypointX(), obj.waypointY(), obj.waypointZ()
                ));
            }

            QuestRewardsSpec rewards = parseRewards(q);
            RegionData region = registry.regions().get(q.regionId());
            NpcProfileData giver = registry.npcProfiles().get(q.giverNpcId());
            NpcProfileData turnIn = registry.npcProfiles().get(q.turnInNpcId());

            views.add(new QuestView(
                q.id(),
                q.questType(),
                q.chapter(),
                q.nameKey(),
                q.summaryKey(),
                q.descKey(),
                q.regionId(),
                region != null ? region.nameKey() : "",
                q.giverNpcId(),
                giver != null ? giver.nameKey() : "",
                q.turnInNpcId(),
                turnIn != null ? turnIn.nameKey() : "",
                q.requiredLevel(),
                status,
                profile.questState().pinnedQuests().contains(q.id()),
                active && !"main".equalsIgnoreCase(q.questType()),
                rewards.xp(),
                rewards.gold(),
                rewards.unlockFlaskCharge(),
                List.copyOf(objViews),
                buildRewardItemViews(rewards, registry)
            ));
        }
        return List.copyOf(views);
    }

    private static int questTypeOrder(String questType) {
        if ("main".equalsIgnoreCase(questType)) {
            return 0;
        }
        if ("side".equalsIgnoreCase(questType)) {
            return 1;
        }
        return 2;
    }

    // -------------------------------------------------------------------------
    // Login Rollover & World-Tick Guidance Particle Trail
    // -------------------------------------------------------------------------

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncQuestDataToPlayer(player);
        }
    }

    @SubscribeEvent
    public void onPlayerTickPost(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        long nowTick = level.getGameTime();
        if (nowTick % GUIDANCE_PARTICLE_INTERVAL_TICKS != 0) {
            return;
        }
        tickGuidanceParticles(level, player);
    }

    private void tickGuidanceParticles(ServerLevel level, ServerPlayer player) {
        RpgDataRegistry registry = RpgDataManager.getCurrent();
        PlayerRpgProfile profile = RpgCombatManager.getInstance().getProfileRepository().load(player);

        // Also gently reconcile inventory collect items every 20 ticks
        PlayerRpgProfile synced = syncInventoryCollectObjectives(player, profile, registry);
        if (!synced.equals(profile)) {
            RpgCombatManager.getInstance().getProfileRepository().save(player, synced);
            syncQuestDataToPlayer(player);
            profile = synced;
        }

        List<String> pinned = profile.questState().pinnedQuests();
        if (pinned.isEmpty()) {
            return;
        }

        for (String questId : pinned) {
            QuestData quest = registry.npcQuests().get(questId);
            if (quest == null || !isQuestActive(profile, questId)) {
                continue;
            }
            Map<String, Integer> prog = profile.questState().activeObjectives().getOrDefault(questId, Map.of());
            for (ObjectiveSpec obj : parseObjectives(quest)) {
                int cur = prog.getOrDefault(obj.objectiveId(), 0);
                if (cur < obj.requiredCount() && obj.hasWaypoint()) {
                    emitTrailToward(level, player, obj.waypointX() + 0.5, obj.waypointY() + 1.0, obj.waypointZ() + 0.5);
                    return;
                }
            }
        }
    }

    private static void emitTrailToward(ServerLevel level, ServerPlayer player, double tx, double ty, double tz) {
        double dx = tx - player.getX();
        double dz = tz - player.getZ();
        double dist = Math.hypot(dx, dz);
        if (dist < 4.0) {
            return;
        }
        double dirX = dx / dist;
        double dirZ = dz / dist;
        for (int step = 1; step <= 5; step++) {
            double distStep = step * 1.4;
            double px = player.getX() + dirX * distStep;
            double py = player.getY() + 0.8 + step * 0.08;
            double pz = player.getZ() + dirZ * distStep;
            level.sendParticles(
                player,
                RpgParticleTypes.HOLY_STARBURST.get(),
                false,
                false,
                px, py, pz,
                1, 0.06, 0.06, 0.06, 0.01
            );
        }
    }

    public PlayerRpgProfile ensureDailyBountiesInitialized(
        ServerPlayer player,
        PlayerRpgProfile profile,
        RpgDataRegistry registry
    ) {
        long today = LocalDate.now().toEpochDay();
        boolean needsRoll = profile.questState().dailyBounties().isEmpty()
            || today > profile.basics().lastDailyResetEpochDay();
        if (!needsRoll || registry.npcQuests().isEmpty()) {
            return profile;
        }
        long seed = today * 31L + (player != null ? player.getUUID().getLeastSignificantBits() : 0L);
        List<String> rolled = rollDailyBounties(profile, registry.npcQuests().values(), new Random(seed));
        PlayerRpgProfile.Basics nextBasics = new PlayerRpgProfile.Basics(
            profile.basics().level(),
            profile.basics().xp(),
            profile.basics().gold(),
            profile.basics().ashenCrests(),
            profile.basics().taixuTokens(),
            today > profile.basics().lastDailyResetEpochDay() ? 0 : profile.basics().dailyDoubleUsed(),
            Math.max(today, profile.basics().lastDailyResetEpochDay())
        );
        PlayerRpgProfile.QuestState nextQs = new PlayerRpgProfile.QuestState(
            deepCopyActive(profile.questState().activeObjectives()),
            profile.questState().completedQuests(),
            profile.questState().pinnedQuests(),
            rolled,
            profile.questState().unlockedWaystones()
        );
        return new PlayerRpgProfile(
            nextBasics, profile.classProgress(), profile.flaskProgress(), profile.equipmentExtras(), nextQs
        );
    }

    private PlayerRpgProfile syncInventoryCollectObjectives(
        ServerPlayer player,
        PlayerRpgProfile profile,
        RpgDataRegistry registry
    ) {
        if (player == null || profile.questState().activeObjectives().isEmpty()) {
            return profile;
        }
        Map<String, Map<String, Integer>> nextActive = null;
        for (Map.Entry<String, Map<String, Integer>> entry : profile.questState().activeObjectives().entrySet()) {
            QuestData q = registry.npcQuests().get(entry.getKey());
            if (q == null) {
                continue;
            }
            for (ObjectiveSpec obj : parseObjectives(q)) {
                if (!"COLLECT_ITEM".equals(obj.normalizedType())) {
                    continue;
                }
                int owned = countTemplateItemInInventory(player, obj.targetId());
                int cur = entry.getValue().getOrDefault(obj.objectiveId(), 0);
                int clamped = Math.min(obj.requiredCount(), Math.max(cur, owned));
                if (clamped != cur) {
                    if (nextActive == null) {
                        nextActive = deepCopyActive(profile.questState().activeObjectives());
                    }
                    nextActive.get(entry.getKey()).put(obj.objectiveId(), clamped);
                }
            }
        }
        if (nextActive == null) {
            return profile;
        }
        PlayerRpgProfile.QuestState nextQs = new PlayerRpgProfile.QuestState(
            nextActive,
            profile.questState().completedQuests(),
            profile.questState().pinnedQuests(),
            profile.questState().dailyBounties(),
            profile.questState().unlockedWaystones()
        );
        return new PlayerRpgProfile(
            profile.basics(), profile.classProgress(), profile.flaskProgress(), profile.equipmentExtras(), nextQs
        );
    }

    public static int countTemplateItemInInventory(ServerPlayer player, String templateId) {
        if (player == null || templateId == null || templateId.isBlank()) {
            return 0;
        }
        int total = 0;
        int size = player.getInventory().getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (matchesTemplateId(stack, templateId)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    public static int consumeTemplateItem(ServerPlayer player, String templateId, int amount) {
        if (player == null || templateId == null || templateId.isBlank() || amount <= 0) {
            return 0;
        }
        int remaining = amount;
        int size = player.getInventory().getContainerSize();
        for (int i = 0; i < size && remaining > 0; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (matchesTemplateId(stack, templateId)) {
                int take = Math.min(remaining, stack.getCount());
                stack.shrink(take);
                remaining -= take;
            }
        }
        return amount - remaining;
    }

    public static boolean matchesTemplateId(ItemStack stack, String templateId) {
        if (stack == null || stack.isEmpty() || templateId == null || templateId.isBlank()) {
            return false;
        }
        RpgEquipmentData eq = stack.get(RpgDataComponents.EQUIPMENT_DATA.get());
        if (eq != null && templateId.equals(eq.templateId())) {
            return true;
        }
        RpgEquipmentData.GemData gem = stack.get(RpgDataComponents.GEM_DATA.get());
        if (gem != null && templateId.equals(gem.gemId())) {
            return true;
        }
        Identifier model = stack.get(DataComponents.ITEM_MODEL);
        return model != null && templateId.equals(model.getPath());
    }

    private static Map<String, Map<String, Integer>> deepCopyActive(Map<String, Map<String, Integer>> source) {
        Map<String, Map<String, Integer>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, Integer>> e : source.entrySet()) {
            copy.put(e.getKey(), new LinkedHashMap<>(e.getValue()));
        }
        return copy;
    }

    private static String strOr(JsonObject obj, String key, String def) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : def;
    }

    private static int intOr(JsonObject obj, String key, int def) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isNumber()
            ? obj.get(key).getAsInt() : def;
    }

    private static boolean boolOr(JsonObject obj, String key, boolean def) {
        return obj != null && obj.has(key) && obj.get(key).isJsonPrimitive() && obj.get(key).getAsJsonPrimitive().isBoolean()
            ? obj.get(key).getAsBoolean() : def;
    }
}
