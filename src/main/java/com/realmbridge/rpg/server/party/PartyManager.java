package com.realmbridge.rpg.server.party;

import com.realmbridge.rpg.common.data.RpgClassData;
import com.realmbridge.rpg.common.data.RpgDataManager;
import com.realmbridge.rpg.common.data.RpgStatKey;
import com.realmbridge.rpg.common.network.RpgNetwork;
import com.realmbridge.rpg.common.network.m3.S2C_PartySyncPacket;
import com.realmbridge.rpg.server.combat.PlayerCombatState;
import com.realmbridge.rpg.server.combat.RpgCombatManager;
import com.realmbridge.rpg.server.dungeon.DungeonInstance;
import com.realmbridge.rpg.server.dungeon.DungeonPoolManager;
import com.realmbridge.rpg.server.stats.RpgStatContainer;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 1-4 player Party & Recruitment Board manager (docs/04 §1).
 * Handles create/invite/accept/decline/join/leave/kick/leader-transfer/recruitment board,
 * party friendly-fire immunity, shared same-zone XP & quest progress, and periodic HUD/UI sync.
 * All invite expiration timers strictly use World Ticks.
 */
public final class PartyManager {
    public static final int MAX_PARTY_SIZE = 4;
    public static final int INVITE_EXPIRY_TICKS = 1200; // 60 seconds
    public static final double SHARED_ZONE_RADIUS_BLOCKS = 48.0;
    private static final int PARTY_SYNC_INTERVAL_TICKS = 10;

    private static final PartyManager INSTANCE = new PartyManager();

    public record PendingInvite(
        UUID partyId,
        UUID inviterUuid,
        String inviterName,
        long expireTick
    ) {}

    public static final class Party {
        public final UUID partyId;
        public UUID leaderUuid;
        public final Map<UUID, String> memberNames = new LinkedHashMap<>();
        public boolean recruiting = false;
        public String targetDungeonId = "ashen_sanctum";
        public String targetDifficulty = "normal";
        public String note = "";

        public Party(UUID partyId, UUID leaderUuid, String leaderName) {
            this.partyId = partyId;
            this.leaderUuid = leaderUuid;
            this.memberNames.put(leaderUuid, leaderName);
        }

        public int size() {
            return this.memberNames.size();
        }

        public boolean isFull() {
            return this.memberNames.size() >= MAX_PARTY_SIZE;
        }

        public boolean hasMember(UUID playerUuid) {
            return this.memberNames.containsKey(playerUuid);
        }

        public List<UUID> memberIds() {
            return List.copyOf(this.memberNames.keySet());
        }
    }

    public record ActionResult(boolean success, String message) {
        public static ActionResult ok(String msg) {
            return new ActionResult(true, msg);
        }

        public static ActionResult fail(String msg) {
            return new ActionResult(false, msg);
        }
    }

    private final Map<UUID, Party> partiesById = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> partyIdByMember = new ConcurrentHashMap<>();
    private final Map<UUID, Map<UUID, PendingInvite>> pendingInvitesByTarget = new ConcurrentHashMap<>();
    private long lastSyncTick = 0L;

    public PartyManager() {}

    public static PartyManager getInstance() {
        return INSTANCE;
    }

    /**
     * Exact party collaboration XP bonus curve (docs/04 §1.1):
     * 1p -> 1.00x, 2p -> 1.05x, 3p -> 1.10x, 4p -> 1.15x.
     */
    public static double partyXpBonusMultiplier(int eligiblePartyCount) {
        int clamped = Math.max(1, Math.min(MAX_PARTY_SIZE, eligiblePartyCount));
        return 1.0 + (clamped - 1) * 0.05;
    }

    public Optional<Party> getPartyOf(UUID playerUuid) {
        if (playerUuid == null) {
            return Optional.empty();
        }
        UUID pid = this.partyIdByMember.get(playerUuid);
        return pid == null ? Optional.empty() : Optional.ofNullable(this.partiesById.get(pid));
    }

    public Optional<Party> getPartyById(UUID partyId) {
        return partyId == null ? Optional.empty() : Optional.ofNullable(this.partiesById.get(partyId));
    }

    public boolean areSameParty(UUID a, UUID b) {
        if (a == null || b == null || a.equals(b)) {
            return false;
        }
        UUID pa = this.partyIdByMember.get(a);
        return pa != null && pa.equals(this.partyIdByMember.get(b));
    }

    public ActionResult createParty(UUID leaderUuid, String leaderName) {
        if (leaderUuid == null) {
            return ActionResult.fail("invalid_player");
        }
        if (this.partyIdByMember.containsKey(leaderUuid)) {
            return ActionResult.fail("already_in_party");
        }
        UUID pid = UUID.randomUUID();
        Party party = new Party(pid, leaderUuid, leaderName == null ? "Player" : leaderName);
        this.partiesById.put(pid, party);
        this.partyIdByMember.put(leaderUuid, pid);
        return ActionResult.ok("party_created");
    }

    public ActionResult invitePlayer(UUID leaderUuid, String leaderName, UUID targetUuid, long nowTick) {
        if (leaderUuid == null || targetUuid == null || leaderUuid.equals(targetUuid)) {
            return ActionResult.fail("invalid_target");
        }
        Party party = getPartyOf(leaderUuid).orElse(null);
        if (party == null) {
            // Auto-create party on first invite for frictionless UX
            ActionResult created = createParty(leaderUuid, leaderName);
            if (!created.success()) {
                return created;
            }
            party = getPartyOf(leaderUuid).orElseThrow();
        }
        if (!party.leaderUuid.equals(leaderUuid)) {
            return ActionResult.fail("not_leader");
        }
        if (party.isFull()) {
            return ActionResult.fail("party_full");
        }
        if (this.partyIdByMember.containsKey(targetUuid)) {
            return ActionResult.fail("target_already_in_party");
        }
        Map<UUID, PendingInvite> invites = this.pendingInvitesByTarget
            .computeIfAbsent(targetUuid, k -> new ConcurrentHashMap<>());
        invites.put(party.partyId, new PendingInvite(party.partyId, leaderUuid, leaderName, nowTick + INVITE_EXPIRY_TICKS));
        return ActionResult.ok("invite_sent");
    }

    public ActionResult acceptInvite(UUID targetUuid, String targetName, UUID partyId, long nowTick) {
        if (targetUuid == null || partyId == null) {
            return ActionResult.fail("invalid_invite");
        }
        if (this.partyIdByMember.containsKey(targetUuid)) {
            return ActionResult.fail("already_in_party");
        }
        Map<UUID, PendingInvite> invites = this.pendingInvitesByTarget.get(targetUuid);
        if (invites == null) {
            return ActionResult.fail("invite_not_found");
        }
        PendingInvite invite = invites.remove(partyId);
        if (invite == null) {
            return ActionResult.fail("invite_not_found");
        }
        if (nowTick > invite.expireTick()) {
            return ActionResult.fail("invite_expired");
        }
        Party party = this.partiesById.get(partyId);
        if (party == null) {
            return ActionResult.fail("party_disbanded");
        }
        if (party.isFull()) {
            return ActionResult.fail("party_full");
        }
        party.memberNames.put(targetUuid, targetName == null ? "Player" : targetName);
        this.partyIdByMember.put(targetUuid, partyId);
        if (party.isFull()) {
            party.recruiting = false;
        }
        return ActionResult.ok("joined_party");
    }

    public ActionResult declineInvite(UUID targetUuid, UUID partyId) {
        Map<UUID, PendingInvite> invites = this.pendingInvitesByTarget.get(targetUuid);
        if (invites != null && invites.remove(partyId) != null) {
            return ActionResult.ok("invite_declined");
        }
        return ActionResult.fail("invite_not_found");
    }

    public ActionResult joinRecruitingParty(UUID playerUuid, String playerName, UUID partyId) {
        if (playerUuid == null || partyId == null) {
            return ActionResult.fail("invalid_request");
        }
        if (this.partyIdByMember.containsKey(playerUuid)) {
            return ActionResult.fail("already_in_party");
        }
        Party party = this.partiesById.get(partyId);
        if (party == null || !party.recruiting) {
            return ActionResult.fail("not_recruiting");
        }
        if (party.isFull()) {
            return ActionResult.fail("party_full");
        }
        party.memberNames.put(playerUuid, playerName == null ? "Player" : playerName);
        this.partyIdByMember.put(playerUuid, partyId);
        if (party.isFull()) {
            party.recruiting = false;
        }
        return ActionResult.ok("joined_party");
    }

    public ActionResult leaveParty(UUID playerUuid) {
        UUID pid = this.partyIdByMember.remove(playerUuid);
        if (pid == null) {
            return ActionResult.fail("not_in_party");
        }
        Party party = this.partiesById.get(pid);
        if (party == null) {
            return ActionResult.ok("left_party");
        }
        party.memberNames.remove(playerUuid);
        if (party.memberNames.isEmpty()) {
            this.partiesById.remove(pid);
            return ActionResult.ok("party_disbanded");
        }
        if (party.leaderUuid.equals(playerUuid)) {
            party.leaderUuid = party.memberNames.keySet().iterator().next();
        }
        return ActionResult.ok("left_party");
    }

    public ActionResult kickMember(UUID leaderUuid, UUID targetUuid) {
        if (leaderUuid == null || targetUuid == null || leaderUuid.equals(targetUuid)) {
            return ActionResult.fail("invalid_target");
        }
        Party party = getPartyOf(leaderUuid).orElse(null);
        if (party == null || !party.leaderUuid.equals(leaderUuid)) {
            return ActionResult.fail("not_leader");
        }
        if (!party.hasMember(targetUuid)) {
            return ActionResult.fail("target_not_in_party");
        }
        party.memberNames.remove(targetUuid);
        this.partyIdByMember.remove(targetUuid);
        return ActionResult.ok("member_kicked");
    }

    public ActionResult transferLeader(UUID leaderUuid, UUID newLeaderUuid) {
        if (leaderUuid == null || newLeaderUuid == null || leaderUuid.equals(newLeaderUuid)) {
            return ActionResult.fail("invalid_target");
        }
        Party party = getPartyOf(leaderUuid).orElse(null);
        if (party == null || !party.leaderUuid.equals(leaderUuid)) {
            return ActionResult.fail("not_leader");
        }
        if (!party.hasMember(newLeaderUuid)) {
            return ActionResult.fail("target_not_in_party");
        }
        party.leaderUuid = newLeaderUuid;
        return ActionResult.ok("leader_transferred");
    }

    public ActionResult publishRecruitment(
        UUID leaderUuid,
        String leaderName,
        String dungeonId,
        String difficulty,
        String note
    ) {
        Party party = getPartyOf(leaderUuid).orElse(null);
        if (party == null) {
            ActionResult created = createParty(leaderUuid, leaderName);
            if (!created.success()) {
                return created;
            }
            party = getPartyOf(leaderUuid).orElseThrow();
        }
        if (!party.leaderUuid.equals(leaderUuid)) {
            return ActionResult.fail("not_leader");
        }
        if (party.isFull()) {
            return ActionResult.fail("party_full");
        }
        party.recruiting = true;
        party.targetDungeonId = (dungeonId == null || dungeonId.isBlank()) ? "ashen_sanctum" : dungeonId;
        party.targetDifficulty = "hard".equalsIgnoreCase(difficulty) ? "hard" : "normal";
        party.note = note == null ? "" : (note.length() > 48 ? note.substring(0, 48) : note);
        return ActionResult.ok("recruitment_published");
    }

    public ActionResult cancelRecruitment(UUID leaderUuid) {
        Party party = getPartyOf(leaderUuid).orElse(null);
        if (party == null || !party.leaderUuid.equals(leaderUuid)) {
            return ActionResult.fail("not_leader");
        }
        party.recruiting = false;
        return ActionResult.ok("recruitment_cancelled");
    }

    public List<PartyModels.RecruitmentEntry> getRecruitmentBoard(MinecraftServer serverOrNull) {
        List<PartyModels.RecruitmentEntry> board = new ArrayList<>();
        for (Party party : this.partiesById.values()) {
            if (!party.recruiting || party.isFull()) {
                continue;
            }
            String leaderName = party.memberNames.getOrDefault(party.leaderUuid, "Leader");
            List<String> roles = new ArrayList<>();
            for (UUID uid : party.memberIds()) {
                roles.add(resolvePlayerRoleShort(serverOrNull, uid));
            }
            board.add(new PartyModels.RecruitmentEntry(
                party.partyId,
                leaderName,
                party.targetDungeonId,
                party.targetDifficulty,
                party.size(),
                MAX_PARTY_SIZE,
                List.copyOf(roles),
                party.note
            ));
        }
        return List.copyOf(board);
    }

    public List<PartyModels.PendingInviteSnapshot> getPendingInvites(UUID playerUuid, long nowTick) {
        Map<UUID, PendingInvite> map = this.pendingInvitesByTarget.get(playerUuid);
        if (map == null || map.isEmpty()) {
            return List.of();
        }
        List<PartyModels.PendingInviteSnapshot> result = new ArrayList<>();
        Iterator<Map.Entry<UUID, PendingInvite>> it = map.entrySet().iterator();
        while (it.hasNext()) {
            PendingInvite inv = it.next().getValue();
            Party party = this.partiesById.get(inv.partyId());
            if (party == null || nowTick >= inv.expireTick()) {
                it.remove();
                continue;
            }
            result.add(new PartyModels.PendingInviteSnapshot(
                inv.partyId(),
                inv.inviterName(),
                party.targetDungeonId,
                (int) Math.max(0L, inv.expireTick() - nowTick)
            ));
        }
        return List.copyOf(result);
    }

    /**
     * Returns all online party members eligible for shared XP/quests/loot with {@code source}
     * (same dimension within 48 blocks, or everyone inside the same dungeon instance).
     */
    public List<ServerPlayer> getEligiblePartyMembers(ServerPlayer source, double radiusBlocks) {
        if (source == null) {
            return List.of();
        }
        Party party = getPartyOf(source.getUUID()).orElse(null);
        if (party == null) {
            return List.of(source);
        }
        MinecraftServer server = source.level().getServer();
        Optional<DungeonInstance> sourceDungeon = DungeonPoolManager.getInstance().getInstanceForPlayer(source.getUUID());
        double rSq = radiusBlocks * radiusBlocks;
        List<ServerPlayer> eligible = new ArrayList<>();

        for (UUID uid : party.memberIds()) {
            ServerPlayer member = server.getPlayerList().getPlayer(uid);
            if (member == null) {
                continue;
            }
            if (member.getUUID().equals(source.getUUID())) {
                eligible.add(member);
                continue;
            }
            if (sourceDungeon.isPresent() && sourceDungeon.get().hasMember(uid)) {
                eligible.add(member);
                continue;
            }
            if (member.level().dimension().equals(source.level().dimension())
                && member.distanceToSqr(source) <= rSq) {
                eligible.add(member);
            }
        }
        return eligible.isEmpty() ? List.of(source) : eligible;
    }

    /**
     * Distributes shared XP (with party collaboration bonus) and runs a quest-progress hook
     * for every eligible party member in the same zone or dungeon instance.
     */
    public void distributeSharedKill(
        ServerPlayer killer,
        int baseXp,
        Consumer<ServerPlayer> questProgressConsumer,
        java.util.function.BiConsumer<ServerPlayer, Integer> xpGrantConsumer
    ) {
        if (killer == null) {
            return;
        }
        List<ServerPlayer> members = getEligiblePartyMembers(killer, SHARED_ZONE_RADIUS_BLOCKS);
        double bonusMult = partyXpBonusMultiplier(members.size());
        int awardXp = Math.max(0, (int) Math.round(baseXp * bonusMult));

        for (ServerPlayer member : members) {
            if (questProgressConsumer != null) {
                questProgressConsumer.accept(member);
            }
            if (awardXp > 0 && xpGrantConsumer != null) {
                xpGrantConsumer.accept(member, awardXp);
            }
        }
    }

    public PartyModels.PartySnapshot buildPartySnapshot(MinecraftServer server, UUID playerUuid, long nowTick) {
        Party party = getPartyOf(playerUuid).orElse(null);
        if (party == null) {
            return PartyModels.PartySnapshot.EMPTY;
        }
        List<PartyModels.PartyMemberSnapshot> members = new ArrayList<>();
        for (Map.Entry<UUID, String> entry : party.memberNames.entrySet()) {
            UUID uid = entry.getKey();
            String name = entry.getValue();
            ServerPlayer sp = server != null ? server.getPlayerList().getPlayer(uid) : null;
            boolean online = sp != null;
            int level = 1;
            String branchId = "";
            String role = "DPS";
            double hp = 200.0;
            double maxHp = 200.0;
            double shield = 0.0;
            boolean downed = false;
            int downedRem = 0;

            if (sp != null) {
                name = sp.getGameProfile().name();
                PlayerRpgProfile profile = RpgCombatManager.getInstance().getProfileRepository().load(sp);
                level = profile.level();
                branchId = profile.classProgress().branchId();
                role = resolveRoleShortForBranch(branchId);
                RpgStatContainer stats = RpgCombatManager.getInstance().getOrCreateStats(sp);
                PlayerCombatState combat = RpgCombatManager.getInstance().getOrCreateCombatState(sp);
                hp = combat.getCurrentHp();
                maxHp = stats.getStat(RpgStatKey.MAX_HP);
                shield = combat.getCurrentShield();

                var dungeonOpt = DungeonPoolManager.getInstance().getInstanceForPlayer(uid);
                if (dungeonOpt.isPresent()) {
                    downed = dungeonOpt.get().isPlayerDowned(uid);
                    downedRem = dungeonOpt.get().getDownedRemainingTicks(uid, nowTick);
                }
            }
            members.add(new PartyModels.PartyMemberSnapshot(
                uid, name, level, branchId, role, hp, maxHp, shield,
                downed, downedRem, online, uid.equals(party.leaderUuid)
            ));
        }

        return new PartyModels.PartySnapshot(
            party.partyId,
            party.leaderUuid,
            List.copyOf(members),
            party.recruiting,
            party.targetDungeonId,
            party.targetDifficulty,
            party.note
        );
    }

    public void syncToPlayer(ServerPlayer player) {
        if (player == null) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        long nowTick = server.overworld().getGameTime();
        PartyModels.PartySnapshot partySnap = buildPartySnapshot(server, player.getUUID(), nowTick);
        List<PartyModels.PendingInviteSnapshot> invites = getPendingInvites(player.getUUID(), nowTick);
        List<PartyModels.RecruitmentEntry> board = getRecruitmentBoard(server);

        var dungeonOpt = DungeonPoolManager.getInstance().getInstanceForPlayer(player.getUUID());
        boolean inDungeon = dungeonOpt.isPresent();
        String dId = inDungeon ? dungeonOpt.get().getDungeonId() : "";
        String dDiff = inDungeon ? dungeonOpt.get().getDifficulty() : "normal";
        int remRevives = inDungeon ? dungeonOpt.get().getRemainingRevives() : 0;
        int roomIdx = inDungeon ? dungeonOpt.get().getCurrentRoomIndex() : 0;
        int elapsed = inDungeon ? (int) Math.max(0L, nowTick - dungeonOpt.get().getStartTick()) : 0;

        RpgNetwork.sendToPlayer(player, new S2C_PartySyncPacket(
            partySnap, invites, board, inDungeon, dId, dDiff, remRevives, roomIdx, elapsed
        ));
    }

    public void syncPartyMembers(MinecraftServer server, Party party) {
        if (server == null || party == null) {
            return;
        }
        for (UUID uid : party.memberIds()) {
            ServerPlayer sp = server.getPlayerList().getPlayer(uid);
            if (sp != null) {
                syncToPlayer(sp);
            }
        }
    }

    @SubscribeEvent
    public void onFriendlyFireCheck(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) {
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            if (areSameParty(attacker.getUUID(), victim.getUUID())) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel overworld = server.overworld();
        long nowTick = overworld.getGameTime();
        if (nowTick - this.lastSyncTick < PARTY_SYNC_INTERVAL_TICKS) {
            return;
        }
        this.lastSyncTick = nowTick;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (this.partyIdByMember.containsKey(player.getUUID())
                || DungeonPoolManager.getInstance().isPlayerInDungeon(player.getUUID())) {
                syncToPlayer(player);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncToPlayer(player);
        }
    }

    public void notifyPlayer(ServerPlayer player, String text) {
        if (player != null) {
            player.sendSystemMessage(Component.literal("[RealmBridge Party] " + text));
        }
    }

    private static String resolvePlayerRoleShort(MinecraftServer server, UUID playerUuid) {
        if (server == null) {
            return "DPS";
        }
        ServerPlayer sp = server.getPlayerList().getPlayer(playerUuid);
        if (sp == null) {
            return "DPS";
        }
        PlayerRpgProfile profile = RpgCombatManager.getInstance().getProfileRepository().load(sp);
        return resolveRoleShortForBranch(profile.classProgress().branchId());
    }

    private static String resolveRoleShortForBranch(String branchId) {
        if (branchId == null || branchId.isBlank()) {
            return "DPS";
        }
        return RpgDataManager.getCurrent().findClass(branchId)
            .map(RpgClassData::role)
            .map(role -> switch (role.toLowerCase()) {
                case "tank" -> "T";
                case "healer", "support" -> "H";
                default -> "DPS";
            })
            .orElse("DPS");
    }

    public void clearAllForTests() {
        this.partiesById.clear();
        this.partyIdByMember.clear();
        this.pendingInvitesByTarget.clear();
    }
}
