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
public final class FabricChunkTickets extends SavedData implements com.mdk.cosmetic.platform.LegacySavedData {
    private static final String DATA_ID = "mdkcosmetic_spawner_chunk_tickets";
    private static final int ENTITY_TICKING_RADIUS = 2;
    private static final TicketType SOURCE = new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION);

    static void register() {
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.TICKET_TYPE,
                net.minecraft.resources.Identifier.fromNamespaceAndPath("mdkcosmetic", "collector_spawner"), SOURCE);
    }
    private static final net.minecraft.world.level.saveddata.SavedDataType<FabricChunkTickets> FACTORY =
            com.mdk.cosmetic.platform.SavedDataTypes.create(DATA_ID, FabricChunkTickets::new, FabricChunkTickets::load);
    private final Map<ChunkPos, Set<BlockPos>> active = new HashMap<>();

    private static FabricChunkTickets load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new FabricChunkTickets();
        for (var packed : tag.getLongArray("Positions").orElse(new long[0])) {
            var pos = BlockPos.of(packed);
            data.active.computeIfAbsent(ChunkPos.containing(pos), key -> new HashSet<>()).add(pos);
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
        return level.getDataStorage().computeIfAbsent(FACTORY);
    }

    public static void set(ServerLevel level, BlockPos pos, boolean force) {
        var data = get(level);
        var chunk = ChunkPos.containing(pos);
        if (force) {
            var owner = pos.immutable();
            var owners = data.active.computeIfAbsent(chunk, key -> new HashSet<>());
            if (owners.add(owner)) {
                if (owners.size() == 1) level.getChunkSource().addTicketWithRadius(SOURCE, chunk, ENTITY_TICKING_RADIUS);
                data.setDirty();
            }
        } else {
            var owners = data.active.get(chunk);
            if (owners != null && owners.remove(pos)) {
                if (owners.isEmpty()) {
                    data.active.remove(chunk);
                    level.getChunkSource().removeTicketWithRadius(SOURCE, chunk, ENTITY_TICKING_RADIUS);
                }
                data.setDirty();
            }
        }
    }

    public static void restore(ServerLevel level) {
        get(level).active.forEach((chunk, owners) -> {
            if (!owners.isEmpty()) level.getChunkSource().addTicketWithRadius(SOURCE, chunk, ENTITY_TICKING_RADIUS);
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
