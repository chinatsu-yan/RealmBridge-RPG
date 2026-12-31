package com.realmbridge.rpg.client.input;

import com.realmbridge.rpg.client.hud.RpgHudRenderer;
import com.realmbridge.rpg.client.render.telegraph.TelegraphRenderer;
import com.realmbridge.rpg.client.render.vfx.DodgeAfterimageRenderer;
import com.realmbridge.rpg.client.render.vfx.FloatingCombatTextRenderer;
import com.realmbridge.rpg.client.render.vfx.VfxEngine;
import com.realmbridge.rpg.client.state.ClientRpgState;
import com.realmbridge.rpg.common.network.C2S_BasicAttackPacket;
import com.realmbridge.rpg.common.network.C2S_CastSkillPacket;
import com.realmbridge.rpg.common.network.C2S_DodgePacket;
import com.realmbridge.rpg.common.network.C2S_UseFlaskPacket;
import com.realmbridge.rpg.common.network.S2C_CombatStatePacket;
import com.realmbridge.rpg.common.registry.RpgDataComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Client-side input dispatcher for zero-conflict ARPG combat keys, left-click 3-step basic combo hook,
 * World-Tick input buffer queue, and decoupled GUI screen triggers.
 */
public final class RpgInputHandler {
    private static final int BASIC_ATTACK_MIN_INTERVAL_TICKS = 3;
    private static final CombatInputBuffer INPUT_BUFFER = new CombatInputBuffer();

    private static long lastBasicAttackSentTick = Long.MIN_VALUE;

    private RpgInputHandler() {}

    public static void onClientTickPost(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.isPaused()) {
            return;
        }
        if (mc.screen != null) {
            // Drain stray clicks while a GUI screen is open
            drainAllClicks();
            return;
        }

        long worldTick = mc.level.getGameTime();

        // 1. UI Screen Shortcuts (I / K / J / O)
        if (RpgKeyMappings.CHARACTER_SHEET.consumeClick()) {
            RpgScreenOpener.open(RpgScreenOpener.KEY_CHARACTER);
            return;
        }
        if (RpgKeyMappings.CLASS_TREE.consumeClick()) {
            RpgScreenOpener.open(RpgScreenOpener.KEY_CLASS_SKILL);
            return;
        }
        if (RpgKeyMappings.QUEST_LOG.consumeClick()) {
            RpgScreenOpener.open(RpgScreenOpener.KEY_QUEST_LOG);
            return;
        }
        if (RpgKeyMappings.PARTY_DUNGEON.consumeClick()) {
            RpgScreenOpener.open(RpgScreenOpener.KEY_PARTY_DUNGEON);
            return;
        }

        if (player.isSpectator() || !player.isAlive() || mc.getConnection() == null) {
            drainCombatClicks();
            INPUT_BUFFER.clear();
            return;
        }

        // 2. Capture Combat Actions into Input Buffer Queue
        int targetEntityId = resolveCrosshairEntityId(mc);
        float aimYaw = player.getYRot();
        float aimPitch = player.getXRot();

        if (RpgKeyMappings.DODGE.consumeClick()) {
            Vec2 moveVec = player.input.getMoveVector();
            float[] dodgeXZ = CombatInputBuffer.computeWorldDodgeXZ(moveVec.x, moveVec.y, aimYaw);
            INPUT_BUFFER.enqueueDodge(dodgeXZ[0], dodgeXZ[1], aimYaw, worldTick);
        }

        for (int slot = 0; slot < RpgKeyMappings.SKILL_KEYS.length; slot++) {
            if (RpgKeyMappings.SKILL_KEYS[slot].consumeClick()) {
                INPUT_BUFFER.enqueueSkill(slot, aimYaw, aimPitch, targetEntityId, worldTick);
            }
        }

        if (RpgKeyMappings.FLASK.consumeClick()) {
            INPUT_BUFFER.enqueueFlask(worldTick);
        }

        // 3. Dispatch ready buffered combat action (World-Tick gated so Esc pause never drifts)
        flushInputBuffer(worldTick);
    }

    public static void onInteractionKeyTriggered(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.screen != null || mc.isPaused() || mc.getConnection() == null) {
            return;
        }
        if (player.isSpectator() || !player.isAlive()) {
            return;
        }

        // Preserve vanilla block breaking when aiming at a block without holding an RPG weapon
        boolean holdingRpgGear = player.getMainHandItem().has(RpgDataComponents.EQUIPMENT_DATA.get());
        boolean hasRpgClass = !ClientRpgState.getProfile().classProgress().branchId().isBlank();
        HitResult hitResult = mc.hitResult;
        boolean hittingBlock = hitResult != null && hitResult.getType() == HitResult.Type.BLOCK;

        if (hittingBlock && !holdingRpgGear) {
            return;
        }
        if (!holdingRpgGear && !hasRpgClass) {
            return;
        }

        long worldTick = mc.level.getGameTime();
        if (worldTick - lastBasicAttackSentTick >= BASIC_ATTACK_MIN_INTERVAL_TICKS) {
            lastBasicAttackSentTick = worldTick;
            ClientPacketDistributor.sendToServer(new C2S_BasicAttackPacket(player.getYRot(), player.getXRot()));
        } else {
            INPUT_BUFFER.enqueueBasicAttack(player.getYRot(), player.getXRot(), worldTick);
        }
    }

    public static void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        INPUT_BUFFER.clear();
        lastBasicAttackSentTick = Long.MIN_VALUE;
        ClientRpgState.clear();
        TelegraphRenderer.clear();
        FloatingCombatTextRenderer.clear();
        DodgeAfterimageRenderer.clear();
        VfxEngine.clear();
        RpgHudRenderer.clearTransientState();
    }

    private static void flushInputBuffer(long worldTick) {
        CombatInputBuffer.BufferedAction next = INPUT_BUFFER.peekValid(worldTick);
        if (next == null) {
            return;
        }
        if (!canDispatchNow(next, worldTick)) {
            return;
        }
        CombatInputBuffer.BufferedAction action = INPUT_BUFFER.pollValid(worldTick);
        if (action == null) {
            return;
        }
        switch (action.type()) {
            case DODGE -> ClientPacketDistributor.sendToServer(
                new C2S_DodgePacket(action.moveX(), action.moveZ(), action.aimYaw())
            );
            case CAST_SKILL -> ClientPacketDistributor.sendToServer(
                new C2S_CastSkillPacket(action.slotIndex(), action.aimYaw(), action.aimPitch(), action.targetEntityId())
            );
            case USE_FLASK -> ClientPacketDistributor.sendToServer(C2S_UseFlaskPacket.INSTANCE);
            case BASIC_ATTACK -> {
                lastBasicAttackSentTick = worldTick;
                ClientPacketDistributor.sendToServer(
                    new C2S_BasicAttackPacket(action.aimYaw(), action.aimPitch())
                );
            }
        }
    }

    private static boolean canDispatchNow(CombatInputBuffer.BufferedAction action, long worldTick) {
        S2C_CombatStatePacket state = ClientRpgState.getCombatState();
        if (state == null) {
            // Allow packet through even before first combat sync packet arrives
            return true;
        }
        return switch (action.type()) {
            case DODGE -> worldTick >= state.dodgeCooldownEndTick();
            case USE_FLASK -> state.flaskCharges() > 0 && worldTick >= state.flaskCooldownEndTick();
            case CAST_SKILL -> {
                long[] cds = state.skillCooldownEndTicks();
                int idx = action.slotIndex();
                yield idx >= 0 && (idx >= cds.length || worldTick >= cds[idx]);
            }
            case BASIC_ATTACK -> worldTick - lastBasicAttackSentTick >= BASIC_ATTACK_MIN_INTERVAL_TICKS;
        };
    }

    private static int resolveCrosshairEntityId(Minecraft mc) {
        if (mc.hitResult instanceof EntityHitResult entityHit) {
            return entityHit.getEntity().getId();
        }
        return -1;
    }

    private static void drainCombatClicks() {
        for (var key : RpgKeyMappings.SKILL_KEYS) {
            while (key.consumeClick()) {}
        }
        while (RpgKeyMappings.FLASK.consumeClick()) {}
        while (RpgKeyMappings.DODGE.consumeClick()) {}
    }

    private static void drainAllClicks() {
        drainCombatClicks();
        while (RpgKeyMappings.CHARACTER_SHEET.consumeClick()) {}
        while (RpgKeyMappings.CLASS_TREE.consumeClick()) {}
        while (RpgKeyMappings.QUEST_LOG.consumeClick()) {}
        while (RpgKeyMappings.PARTY_DUNGEON.consumeClick()) {}
    }
}
