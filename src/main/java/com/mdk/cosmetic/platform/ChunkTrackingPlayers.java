package com.mdk.cosmetic.platform;

import com.mdk.cosmetic.mixin.ChunkEntityTracking;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;

public final class ChunkTrackingPlayers {
    private ChunkTrackingPlayers() {}

    public static List<ServerPlayer> watchers(ChunkMap chunks, Entity entity) {
        var access = (ChunkEntityTracking) (Object) chunks;
        if (access.mdk$tracking().get(entity.getId()) instanceof ChunkEntityTracking.Tracked entry) {
            return entry.mdk$watchers().stream().map(ServerPlayerConnection::getPlayer).toList();
        }
        return List.of();
    }
}
