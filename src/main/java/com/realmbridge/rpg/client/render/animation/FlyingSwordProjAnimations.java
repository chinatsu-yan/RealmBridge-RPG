package com.realmbridge.rpg.client.render.animation;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;

/**
 * Native MC 26.1.2 / NeoForge 26.1.2 Keyframe AnimationDefinitions for proj_flying_sword.
 * Hot-reloadable JSON mirrors are also exported to neoforge/animations/entity/proj_flying_sword/*.json.
 */
public final class FlyingSwordProjAnimations {
    private FlyingSwordProjAnimations() {}

    public static final AnimationDefinition FLY_SPIN = AnimationDefinition.Builder.withLength(0.8F)
        .looping()
        .addAnimation("sword_body", new AnimationChannel(AnimationChannel.Targets.ROTATION,
            new Keyframe(0.0F, KeyframeAnimations.degreeVec(0.0F, 0.0F, 0.0F), AnimationChannel.Interpolations.LINEAR),
            new Keyframe(0.4F, KeyframeAnimations.degreeVec(0.0F, 0.0F, 180.0F), AnimationChannel.Interpolations.LINEAR),
            new Keyframe(0.8F, KeyframeAnimations.degreeVec(0.0F, 0.0F, 360.0F), AnimationChannel.Interpolations.LINEAR)
        ))
        .build();
}
