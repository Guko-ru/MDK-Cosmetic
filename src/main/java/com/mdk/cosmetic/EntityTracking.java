package com.mdk.cosmetic;

import com.mdk.cosmetic.mixin.ChunkTrackersAccess;
import com.mdk.cosmetic.mixin.EntityWatchersAccess;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;

public final class EntityTracking {
    private EntityTracking() {}

    public static List<ServerPlayer> watching(Entity entity) {
        if (!(entity.level() instanceof ServerLevel world)) return List.of();
        var trackers = ((ChunkTrackersAccess) world.getChunkSource().chunkMap).mdk$trackers();
        if (!(trackers.get(entity.getId()) instanceof EntityWatchersAccess tracked)) return List.of();
        return tracked.mdk$watchers().stream().map(ServerPlayerConnection::getPlayer).toList();
    }
}
