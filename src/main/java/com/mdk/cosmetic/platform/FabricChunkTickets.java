package com.mdk.cosmetic.platform;

import com.mdk.cosmetic.CollectorSpawnerRegistry;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;

/** Ticking spawner tickets keep their own owner identities and do not affect /forceload state. */
public final class FabricChunkTickets extends SavedData {
    private static final String DATA_ID = "mdkcosmetic_spawner_chunk_tickets";
    private static final int ENTITY_TICKING_RADIUS = 2;
    private static final TicketType<BlockPos> SOURCE =
            TicketType.create("mdkcosmetic:collector_spawner", Comparator.comparingLong(BlockPos::asLong));
    private static final Factory<FabricChunkTickets> FACTORY =
            new Factory<>(FabricChunkTickets::new, FabricChunkTickets::load, null);
    private final Map<ChunkPos, Set<BlockPos>> active = new HashMap<>();

    private static FabricChunkTickets load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new FabricChunkTickets();
        for (var packed : tag.getLongArray("Positions")) {
            var pos = BlockPos.of(packed);
            data.active.computeIfAbsent(new ChunkPos(pos), key -> new HashSet<>()).add(pos);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLongArray("Positions", active.values().stream().flatMap(Set::stream)
                .mapToLong(BlockPos::asLong).sorted().toArray());
        return tag;
    }

    private static FabricChunkTickets get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, DATA_ID);
    }

    public static void set(ServerLevel level, BlockPos pos, boolean force) {
        var data = get(level);
        var chunk = new ChunkPos(pos);
        if (force) {
            var owner = pos.immutable();
            if (data.active.computeIfAbsent(chunk, key -> new HashSet<>()).add(owner)) {
                level.getChunkSource().addRegionTicket(SOURCE, chunk, ENTITY_TICKING_RADIUS, owner);
                data.setDirty();
            }
        } else {
            var owners = data.active.get(chunk);
            if (owners != null && owners.remove(pos)) {
                level.getChunkSource().removeRegionTicket(SOURCE, chunk, ENTITY_TICKING_RADIUS, pos);
                if (owners.isEmpty()) data.active.remove(chunk);
                data.setDirty();
            }
        }
    }

    public static void restore(ServerLevel level) {
        get(level).active.forEach((chunk, owners) -> {
            for (var pos : owners) level.getChunkSource().addRegionTicket(SOURCE, chunk, ENTITY_TICKING_RADIUS, pos);
        });
    }

    public static void verifyLoaded(ServerLevel level, LevelChunk chunk) {
        var owners = get(level).active.get(chunk.getPos());
        if (owners == null) return;
        for (var pos : Set.copyOf(owners)) {
            if (!chunk.getBlockState(pos).is(CollectorSpawnerRegistry.BLOCK.get())) set(level, pos, false);
        }
    }
}
