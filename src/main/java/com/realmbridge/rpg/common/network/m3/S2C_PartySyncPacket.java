package com.realmbridge.rpg.common.network.m3;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.server.party.PartyModels;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C payload synchronizing party roster (live HP/shield/branch/downed), pending invites,
 * recruitment board listings, and active dungeon instance status.
 */
public record S2C_PartySyncPacket(
    PartyModels.PartySnapshot party,
    List<PartyModels.PendingInviteSnapshot> pendingInvites,
    List<PartyModels.RecruitmentEntry> recruitmentBoard,
    boolean inDungeon,
    String activeDungeonId,
    String activeDifficulty,
    int remainingRevives,
    int currentRoomIndex,
    int dungeonElapsedTicks
) implements CustomPacketPayload {
    public static final Type<S2C_PartySyncPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "s2c_m3_party_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2C_PartySyncPacket> STREAM_CODEC =
        StreamCodec.of(S2C_PartySyncPacket::encode, S2C_PartySyncPacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, S2C_PartySyncPacket pkt) {
        PartyModels.PartySnapshot p = pkt.party() != null ? pkt.party() : PartyModels.PartySnapshot.EMPTY;
        buf.writeUUID(p.partyId());
        buf.writeUUID(p.leaderUuid());
        buf.writeBoolean(p.recruiting());
        buf.writeUtf(p.targetDungeonId(), 64);
        buf.writeUtf(p.targetDifficulty(), 16);
        buf.writeUtf(p.note(), 64);
        buf.writeVarInt(p.members().size());
        for (PartyModels.PartyMemberSnapshot m : p.members()) {
            buf.writeUUID(m.playerUuid());
            buf.writeUtf(m.playerName(), 32);
            buf.writeVarInt(m.level());
            buf.writeUtf(m.branchId(), 48);
            buf.writeUtf(m.role(), 16);
            buf.writeDouble(m.hp());
            buf.writeDouble(m.maxHp());
            buf.writeDouble(m.shield());
            buf.writeBoolean(m.downed());
            buf.writeVarInt(m.downedRemainingTicks());
            buf.writeBoolean(m.online());
            buf.writeBoolean(m.leader());
        }

        buf.writeVarInt(pkt.pendingInvites().size());
        for (PartyModels.PendingInviteSnapshot inv : pkt.pendingInvites()) {
            buf.writeUUID(inv.partyId());
            buf.writeUtf(inv.inviterName(), 32);
            buf.writeUtf(inv.targetDungeonId(), 64);
            buf.writeVarInt(inv.remainingTicks());
        }

        buf.writeVarInt(pkt.recruitmentBoard().size());
        for (PartyModels.RecruitmentEntry rec : pkt.recruitmentBoard()) {
            buf.writeUUID(rec.partyId());
            buf.writeUtf(rec.leaderName(), 32);
            buf.writeUtf(rec.targetDungeonId(), 64);
            buf.writeUtf(rec.targetDifficulty(), 16);
            buf.writeVarInt(rec.memberCount());
            buf.writeVarInt(rec.maxMembers());
            buf.writeVarInt(rec.rolesPresent().size());
            for (String role : rec.rolesPresent()) {
                buf.writeUtf(role, 16);
            }
            buf.writeUtf(rec.note(), 64);
        }

        buf.writeBoolean(pkt.inDungeon());
        buf.writeUtf(pkt.activeDungeonId() == null ? "" : pkt.activeDungeonId(), 64);
        buf.writeUtf(pkt.activeDifficulty() == null ? "normal" : pkt.activeDifficulty(), 16);
        buf.writeVarInt(pkt.remainingRevives());
        buf.writeVarInt(pkt.currentRoomIndex());
        buf.writeVarInt(pkt.dungeonElapsedTicks());
    }

    private static S2C_PartySyncPacket decode(RegistryFriendlyByteBuf buf) {
        UUID partyId = buf.readUUID();
        UUID leaderId = buf.readUUID();
        boolean recruiting = buf.readBoolean();
        String targetDungeon = buf.readUtf(64);
        String targetDiff = buf.readUtf(16);
        String note = buf.readUtf(64);
        int memberCount = buf.readVarInt();
        List<PartyModels.PartyMemberSnapshot> members = new ArrayList<>(memberCount);
        for (int i = 0; i < memberCount; i++) {
            members.add(new PartyModels.PartyMemberSnapshot(
                buf.readUUID(),
                buf.readUtf(32),
                buf.readVarInt(),
                buf.readUtf(48),
                buf.readUtf(16),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readBoolean(),
                buf.readVarInt(),
                buf.readBoolean(),
                buf.readBoolean()
            ));
        }
        PartyModels.PartySnapshot party = new PartyModels.PartySnapshot(
            partyId, leaderId, List.copyOf(members), recruiting, targetDungeon, targetDiff, note
        );

        int inviteCount = buf.readVarInt();
        List<PartyModels.PendingInviteSnapshot> invites = new ArrayList<>(inviteCount);
        for (int i = 0; i < inviteCount; i++) {
            invites.add(new PartyModels.PendingInviteSnapshot(
                buf.readUUID(), buf.readUtf(32), buf.readUtf(64), buf.readVarInt()
            ));
        }

        int boardCount = buf.readVarInt();
        List<PartyModels.RecruitmentEntry> board = new ArrayList<>(boardCount);
        for (int i = 0; i < boardCount; i++) {
            UUID recPartyId = buf.readUUID();
            String leaderName = buf.readUtf(32);
            String dId = buf.readUtf(64);
            String diff = buf.readUtf(16);
            int curMembers = buf.readVarInt();
            int maxMembers = buf.readVarInt();
            int roleCount = buf.readVarInt();
            List<String> roles = new ArrayList<>(roleCount);
            for (int r = 0; r < roleCount; r++) {
                roles.add(buf.readUtf(16));
            }
            String recNote = buf.readUtf(64);
            board.add(new PartyModels.RecruitmentEntry(
                recPartyId, leaderName, dId, diff, curMembers, maxMembers, List.copyOf(roles), recNote
            ));
        }

        return new S2C_PartySyncPacket(
            party,
            List.copyOf(invites),
            List.copyOf(board),
            buf.readBoolean(),
            buf.readUtf(64),
            buf.readUtf(16),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt()
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
