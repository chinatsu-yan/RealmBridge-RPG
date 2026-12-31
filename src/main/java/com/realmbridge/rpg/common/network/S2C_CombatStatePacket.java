package com.realmbridge.rpg.common.network;

import com.realmbridge.rpg.RpgMod;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * S2C high-frequency incremental combat HUD state sync packet (docs/06 §4).
 * All expiration timestamps are server World Ticks for singleplayer Esc-pause parity.
 */
public record S2C_CombatStatePacket(
    long serverWorldTick,
    double hp,
    double maxHp,
    double shield,
    double stamina,
    double maxStamina,
    String resourceId,
    double resource,
    double maxResource,
    int comboStep,
    long comboExpireTick,
    boolean soloStanceActive,
    int flaskCharges,
    int maxFlaskCharges,
    long flaskCooldownEndTick,
    long dodgeCooldownEndTick,
    long iframeEndTick,
    long[] skillCooldownEndTicks,
    List<BuffEntry> activeBuffs
) implements CustomPacketPayload {
    public record BuffEntry(String buffId, long expireTick, int stacks, boolean debuff) {}

    public static final Type<S2C_CombatStatePacket> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(RpgMod.MOD_ID, "s2c_combat_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2C_CombatStatePacket> STREAM_CODEC =
        StreamCodec.of(S2C_CombatStatePacket::encode, S2C_CombatStatePacket::decode);

    private static void encode(RegistryFriendlyByteBuf buf, S2C_CombatStatePacket pkt) {
        buf.writeVarLong(pkt.serverWorldTick());
        buf.writeDouble(pkt.hp());
        buf.writeDouble(pkt.maxHp());
        buf.writeDouble(pkt.shield());
        buf.writeDouble(pkt.stamina());
        buf.writeDouble(pkt.maxStamina());
        buf.writeUtf(pkt.resourceId());
        buf.writeDouble(pkt.resource());
        buf.writeDouble(pkt.maxResource());
        buf.writeVarInt(pkt.comboStep());
        buf.writeVarLong(pkt.comboExpireTick());
        buf.writeBoolean(pkt.soloStanceActive());
        buf.writeVarInt(pkt.flaskCharges());
        buf.writeVarInt(pkt.maxFlaskCharges());
        buf.writeVarLong(pkt.flaskCooldownEndTick());
        buf.writeVarLong(pkt.dodgeCooldownEndTick());
        buf.writeVarLong(pkt.iframeEndTick());
        long[] cds = pkt.skillCooldownEndTicks();
        buf.writeVarInt(cds.length);
        for (long cd : cds) {
            buf.writeVarLong(cd);
        }
        buf.writeVarInt(pkt.activeBuffs().size());
        for (BuffEntry buff : pkt.activeBuffs()) {
            buf.writeUtf(buff.buffId());
            buf.writeVarLong(buff.expireTick());
            buf.writeVarInt(buff.stacks());
            buf.writeBoolean(buff.debuff());
        }
    }

    private static S2C_CombatStatePacket decode(RegistryFriendlyByteBuf buf) {
        long worldTick = buf.readVarLong();
        double hp = buf.readDouble();
        double maxHp = buf.readDouble();
        double shield = buf.readDouble();
        double stamina = buf.readDouble();
        double maxStamina = buf.readDouble();
        String resourceId = buf.readUtf();
        double resource = buf.readDouble();
        double maxResource = buf.readDouble();
        int comboStep = buf.readVarInt();
        long comboExpireTick = buf.readVarLong();
        boolean soloStance = buf.readBoolean();
        int flaskCharges = buf.readVarInt();
        int maxFlaskCharges = buf.readVarInt();
        long flaskCdEnd = buf.readVarLong();
        long dodgeCdEnd = buf.readVarLong();
        long iframeEnd = buf.readVarLong();
        int cdLen = buf.readVarInt();
        long[] cds = new long[cdLen];
        for (int i = 0; i < cdLen; i++) {
            cds[i] = buf.readVarLong();
        }
        int buffCount = buf.readVarInt();
        List<BuffEntry> buffs = new ArrayList<>(buffCount);
        for (int i = 0; i < buffCount; i++) {
            buffs.add(new BuffEntry(buf.readUtf(), buf.readVarLong(), buf.readVarInt(), buf.readBoolean()));
        }
        return new S2C_CombatStatePacket(
            worldTick, hp, maxHp, shield, stamina, maxStamina, resourceId, resource, maxResource,
            comboStep, comboExpireTick, soloStance, flaskCharges, maxFlaskCharges,
            flaskCdEnd, dodgeCdEnd, iframeEnd, cds, List.copyOf(buffs)
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
