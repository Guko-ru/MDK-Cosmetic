package com.mdk.cosmetic;

import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class EntityTracking {
    private EntityTracking() {}

    public static List<ServerPlayer> watching(Entity entity) {
        return entity.level() instanceof ServerLevel ? List.copyOf(PlayerLookup.tracking(entity)) : List.of();
    }
}
