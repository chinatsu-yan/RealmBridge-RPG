package com.realmbridge.rpg.common.registry;

import com.realmbridge.rpg.RpgMod;
import com.realmbridge.rpg.server.storage.PlayerRpgProfile;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * NeoForge AttachmentType registry.
 */
public final class RpgAttachments {
    private RpgAttachments() {}

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
        DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, RpgMod.MOD_ID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<PlayerRpgProfile>> PLAYER_PROFILE =
        ATTACHMENTS.register("player_profile", () -> AttachmentType.builder(() -> PlayerRpgProfile.DEFAULT)
            .serialize(PlayerRpgProfile.MAP_CODEC)
            .copyOnDeath()
            .sync(PlayerRpgProfile.STREAM_CODEC)
            .build());
}
