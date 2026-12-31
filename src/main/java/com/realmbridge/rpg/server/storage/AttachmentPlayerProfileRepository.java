package com.realmbridge.rpg.server.storage;

import com.realmbridge.rpg.common.registry.RpgAttachments;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;

/**
 * Default V1 {@link PlayerProfileRepository} backed by NeoForge {@code AttachmentType<PlayerRpgProfile>}
 * with {@code copyOnDeath} enabled for zero-setup singleplayer, LAN, and dedicated server persistence.
 */
public final class AttachmentPlayerProfileRepository implements PlayerProfileRepository {
    private static final AttachmentPlayerProfileRepository INSTANCE = new AttachmentPlayerProfileRepository();
    private final Map<UUID, PlayerRpgProfile> cache = new ConcurrentHashMap<>();

    public static AttachmentPlayerProfileRepository getInstance() {
        return INSTANCE;
    }

    @Override
    public PlayerRpgProfile load(ServerPlayer player) {
        PlayerRpgProfile profile = player.getData(RpgAttachments.PLAYER_PROFILE);
        this.cache.put(player.getUUID(), profile);
        return profile;
    }

    @Override
    public Optional<PlayerRpgProfile> findCached(UUID playerUuid) {
        return Optional.ofNullable(this.cache.get(playerUuid));
    }

    @Override
    public void save(ServerPlayer player, PlayerRpgProfile profile) {
        PlayerRpgProfile safeProfile = profile == null ? PlayerRpgProfile.DEFAULT : profile;
        player.setData(RpgAttachments.PLAYER_PROFILE, safeProfile);
        this.cache.put(player.getUUID(), safeProfile);
    }

    @Override
    public void flush() {
        // Attachment data is saved automatically with player NBT by NeoForge/Minecraft.
    }

    public void evict(UUID playerUuid) {
        this.cache.remove(playerUuid);
    }
}
