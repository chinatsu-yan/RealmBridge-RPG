package com.realmbridge.rpg.common.network.m3;

import com.realmbridge.rpg.RpgMod;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C dungeon clear/fail summary payload opening the S/A/B/C {@code DungeonClearScreen}.
 */
public record S2C_DungeonResultPacket(
    String dungeonId,
    String difficulty,
    boolean cleared,
    String grade,
    int clearTicks,
    int totalDeaths,
    int bossStaggers,
    double bonusGoldMult,
    long goldAwarded,
    int xpAwarded,
    int pityTokensAwarded,
    String pityTokenId,
    boolean firstClearBonus,
    boolean weeklyBonus,
    int dailyDoubleRemaining,
    List<MemberReport> memberReports
) implements CustomPacketPayload {
    public record MemberReport(
        String playerName,
        String branchId,
        double damageDealt,
        double damageTaken,
        double healingDone,
        int perfectDodges,
        int deaths
    ) {}

    public static final Type<S2C_DungeonResultPacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "s2c_m3_dungeon_result"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2C_DungeonResultPacket> STREAM_CODEC =
        StreamCodec.of(S2C_DungeonResultPacket::encode, S2C_DungeonResultPacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, S2C_DungeonResultPacket pkt) {
        buf.writeUtf(pkt.dungeonId() == null ? "" : pkt.dungeonId(), 64);
        buf.writeUtf(pkt.difficulty() == null ? "normal" : pkt.difficulty(), 16);
        buf.writeBoolean(pkt.cleared());
        buf.writeUtf(pkt.grade() == null ? "C" : pkt.grade(), 8);
        buf.writeVarInt(pkt.clearTicks());
        buf.writeVarInt(pkt.totalDeaths());
        buf.writeVarInt(pkt.bossStaggers());
        buf.writeDouble(pkt.bonusGoldMult());
        buf.writeVarLong(pkt.goldAwarded());
        buf.writeVarInt(pkt.xpAwarded());
        buf.writeVarInt(pkt.pityTokensAwarded());
        buf.writeUtf(pkt.pityTokenId() == null ? "" : pkt.pityTokenId(), 64);
        buf.writeBoolean(pkt.firstClearBonus());
        buf.writeBoolean(pkt.weeklyBonus());
        buf.writeVarInt(pkt.dailyDoubleRemaining());
        buf.writeVarInt(pkt.memberReports().size());
        for (MemberReport r : pkt.memberReports()) {
            buf.writeUtf(r.playerName(), 32);
            buf.writeUtf(r.branchId(), 48);
            buf.writeDouble(r.damageDealt());
            buf.writeDouble(r.damageTaken());
            buf.writeDouble(r.healingDone());
            buf.writeVarInt(r.perfectDodges());
            buf.writeVarInt(r.deaths());
        }
    }

    private static S2C_DungeonResultPacket decode(RegistryFriendlyByteBuf buf) {
        String dungeonId = buf.readUtf(64);
        String difficulty = buf.readUtf(16);
        boolean cleared = buf.readBoolean();
        String grade = buf.readUtf(8);
        int clearTicks = buf.readVarInt();
        int totalDeaths = buf.readVarInt();
        int bossStaggers = buf.readVarInt();
        double bonusGoldMult = buf.readDouble();
        long goldAwarded = buf.readVarLong();
        int xpAwarded = buf.readVarInt();
        int pityTokens = buf.readVarInt();
        String pityTokenId = buf.readUtf(64);
        boolean firstClear = buf.readBoolean();
        boolean weekly = buf.readBoolean();
        int dailyRem = buf.readVarInt();
        int count = buf.readVarInt();
        List<MemberReport> reports = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            reports.add(new MemberReport(
                buf.readUtf(32),
                buf.readUtf(48),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readVarInt(),
                buf.readVarInt()
            ));
        }
        return new S2C_DungeonResultPacket(
            dungeonId, difficulty, cleared, grade, clearTicks, totalDeaths, bossStaggers,
            bonusGoldMult, goldAwarded, xpAwarded, pityTokens, pityTokenId,
            firstClear, weekly, dailyRem, List.copyOf(reports)
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
