package com.mdk.cosmetic.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.Set;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.network.ServerPlayerConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChunkMap.class)
public interface ChunkEntityTracking {
    @Accessor("entityMap")
    Int2ObjectMap<?> mdk$tracking();

    @Invoker("getVisibleChunkIfPresent")
    ChunkHolder mdk$visibleChunk(long chunk);

    @Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
    interface Tracked {
        @Accessor("seenBy")
        Set<ServerPlayerConnection> mdk$watchers();
    }
}
