package com.realmbridge.rpg.server.storage;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * Persistence abstraction for player RPG profiles (docs/06 §5.1).
 * V1 uses NeoForge AttachmentType; V2 can swap in SQLite/MySQL without touching gameplay code.
 */
public interface PlayerProfileRepository {
    PlayerRpgProfile load(ServerPlayer player);

    Optional<PlayerRpgProfile> findCached(UUID playerUuid);

    void save(ServerPlayer player, PlayerRpgProfile profile);

    void flush();
}
