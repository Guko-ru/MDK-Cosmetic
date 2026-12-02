package com.mdk.cosmetic;

import com.mdk.cosmetic.platform.ForgeTrackingAccess;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class EntityTracking {
    private EntityTracking() {}

    public static List<ServerPlayer> watching(Entity entity) {
        return entity.level() instanceof ServerLevel world
                ? ForgeTrackingAccess.watchers(world.getChunkSource().chunkMap, entity) : List.of();
    }
}
