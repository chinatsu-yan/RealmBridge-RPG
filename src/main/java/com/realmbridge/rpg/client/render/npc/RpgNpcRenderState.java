package com.realmbridge.rpg.client.render.npc;

import com.realmbridge.rpg.common.network.m4.NpcQuestMarker;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * MC 26.1.2 render state for {@code RpgNpcEntity}, carrying faction metadata,
 * slim-arm flag, overhead title line, and dynamic quest marker (! / ?).
 */
public class RpgNpcRenderState extends HumanoidRenderState {
    public String npcId = "";
    public String system = "hybrid";
    public String role = "guide";
    public String skinTexture = "";
    public boolean slimArms = false;
    public @Nullable Component titleComponent = null;
    public NpcQuestMarker questMarker = NpcQuestMarker.NONE;
    public float bobPhase = 0.0F;
}
