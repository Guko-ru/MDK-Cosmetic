package com.mdk.cosmetic;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;




/** Cached routes only. Tank quantities, pulse queues, and memory readiness remain live. */

final class CollectorEssenceTopology {

    private static final int MAX_ORIGINS = 2048;

    private static final Map<ServerLevel, LevelCache> LEVELS = new IdentityHashMap<>();



    static {

        net.minecraftforge.event.level.ChunkEvent.Load.BUS.addListener((ChunkEvent.Load event) -> {

            if (event.getLevel() instanceof ServerLevel level) chunkChanged(level, event.getChunk().getPos());

        });

        net.minecraftforge.event.level.ChunkEvent.Unload.BUS.addListener((ChunkEvent.Unload event) -> {

            if (event.getLevel() instanceof ServerLevel level) chunkChanged(level, event.getChunk().getPos());

        });

        net.minecraftforge.event.level.LevelEvent.Unload.BUS.addListener((LevelEvent.Unload event) -> {

            if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);

        });

    }



    record Routes(Map<CollectorEssenceTank, Path> tanks, Set<CollectorExtractor> mixers,

            Set<BlockPos> pipedTerminals) {}

    record Statistics(long builds, long probes, long hits) {}

    private record Entry(Map<BlockPos, BlockPos> ports, Routes routes, Set<Long> chunks) {}

    record Path(BlockPos pos, Path next, int length) {

        private Path(BlockPos pos, Path next) { this(pos, next, next == null ? 1 : next.length() + 1); }

    }



    private CollectorEssenceTopology() {}



    static Routes routes(ServerLevel level, BlockPos origin, Map<BlockPos, BlockPos> ports,

            Supplier<Map<BlockPos, BlockPos>> defaultPorts) {

        var cache = LEVELS.computeIfAbsent(level, LevelCache::new);

        var existing = cache.byOrigin.get(origin);

        if (existing != null && java.util.Objects.equals(existing.ports(), ports)) {

            cache.hits++;

            return existing.routes();

        }

        if (existing != null) cache.remove(origin);



        var profiler = net.minecraft.util.profiling.Profiler.get();

        profiler.push("collector_essence_topology");

        try {

            long revision = cache.revision;

            var scan = new Scan(level, origin);

            Routes routes = scan.build(ports == null ? defaultPorts.get() : ports);

            cache.builds++;

            cache.probes += scan.probes;

            // A tank can assemble its glass during discovery and trigger another topology change.

            if (revision == cache.revision) cache.put(origin.immutable(),

                    new Entry(ports, routes, scan.chunks));

            return routes;

        } finally {

            profiler.pop();

        }

    }



    static Statistics statistics(ServerLevel level) {

        var cache = LEVELS.get(level);

        return cache == null ? new Statistics(0, 0, 0) : new Statistics(cache.builds, cache.probes, cache.hits);

    }



    static void blockChanged(ServerLevel level, BlockPos pos, BlockState oldState, BlockState newState) {

        var cache = LEVELS.get(level);

        if (cache == null || oldState == newState) return;

        // Animated press and geology lamps change state without changing a single connection.

        if (oldState.getBlock() == newState.getBlock()) {

            boolean changedOrigin = newState.is(CollectorEssenceIndustry.EXTRACTOR.get())

                    && oldState.getValue(CollectorEssenceIndustry.ROOF_CORE) != newState.getValue(CollectorEssenceIndustry.ROOF_CORE);

            if (!changedOrigin && !newState.is(CollectorEssenceIndustry.CASING.get())

                    && !newState.is(CollectorEssenceIndustry.TANK.get())) return;

        } else if (!CollectorEssenceIndustry.connects(oldState) && !CollectorEssenceIndustry.connects(newState)) return;

        cache.invalidate(chunk(pos));

    }



    static void chunkChanged(ServerLevel level, ChunkPos pos) {

        if (!level.getServer().isSameThread()) {

            level.getServer().execute(() -> chunkChanged(level, pos));

            return;

        }

        var cache = LEVELS.get(level);

        if (cache != null) cache.invalidate(pos.pack());

    }



    static void blockEntityChanged(ServerLevel level, BlockPos pos) {

        chunkChanged(level, net.minecraft.world.level.ChunkPos.containing(pos));

    }



    private static long chunk(BlockPos pos) {

        return ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4);

    }



    private static final class LevelCache {

        private final ServerLevel level;

        private final Map<BlockPos, Entry> byOrigin = new LinkedHashMap<>(16, .75F, true);

        private final Map<Long, Set<BlockPos>> byChunk = new HashMap<>();

        private long revision, builds, probes, hits;



        private LevelCache(ServerLevel level) { this.level = level; }



        private void put(BlockPos origin, Entry entry) {

            if (byOrigin.size() >= MAX_ORIGINS) remove(byOrigin.keySet().iterator().next());

            byOrigin.put(origin, entry);

            for (long chunk : entry.chunks()) byChunk.computeIfAbsent(chunk, unused -> new HashSet<>()).add(origin);

        }



        private void remove(BlockPos origin) {

            var entry = byOrigin.remove(origin);

            if (entry == null) return;

            CollectorEssenceQueue.cancel(level, origin);

            for (long chunk : entry.chunks()) {

                var origins = byChunk.get(chunk);

                origins.remove(origin);

                if (origins.isEmpty()) byChunk.remove(chunk);

            }

        }



        private void invalidate(long chunk) {

            revision++;

            var origins = byChunk.get(chunk);

            if (origins != null) for (var origin : List.copyOf(origins)) remove(origin);

        }

    }



    private static final class Scan {

        private final ServerLevel level;

        private final BlockPos origin;

        private final Set<Long> chunks = new HashSet<>();

        private final Set<BlockPos> visited = new HashSet<>();

        private final Set<BlockPos> terminals = new HashSet<>();

        private final Set<BlockPos> pipedTerminals = new LinkedHashSet<>();

        private final Map<BlockPos, Path> paths = new HashMap<>();

        private final ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        private final Map<CollectorEssenceTank, Path> tanks = new LinkedHashMap<>();

        private final Set<CollectorExtractor> mixers = new LinkedHashSet<>();

        private long probes;



        private Scan(ServerLevel level, BlockPos origin) {

            this.level = level;

            this.origin = origin;

            chunks.add(chunk(origin));

        }



        private Routes build(Map<BlockPos, BlockPos> ports) {

            ports.forEach((at, predecessor) -> visit(at, predecessor, false));

            while (!queue.isEmpty()) {

                BlockPos at = queue.removeFirst();

                for (Direction side : Direction.values()) visit(at.relative(side), at, true);

            }

            return new Routes(tanks, mixers, pipedTerminals);

        }



        private void visit(BlockPos at, BlockPos predecessor, boolean piped) {

            if (visited.contains(at)) {

                if (piped && terminals.contains(at)) pipedTerminals.add(at);

                return;

            }

            chunks.add(chunk(at));

            if (!level.hasChunkAt(at)) return;

            probes++;

            var state = level.getBlockState(at);

            if (state.isAir()) {

                visited.add(at);

                return;

            }

            boolean mixerPart = state.is(CollectorEssenceIndustry.EXTRACTOR.get()) || state.is(CollectorEssenceIndustry.CASING.get());

            if (mixerPart && !piped) return;

            visited.add(at);

            if (state.is(CollectorEssenceIndustry.PIPE.get()) && paths.size() < CollectorEssenceNetwork.PIPE_LIMIT) {

                paths.put(at, path(at, predecessor, piped));

                queue.addLast(at);

            } else if (CollectorEssenceIndustry.isTankPart(state)) {

                terminal(at, piped);

                // A 3x2 vessel contacted at its edge can have its anchor in a neighboring chunk.

                for (int x : new int[]{-2, 2}) for (int z : new int[]{-2, 2}) chunks.add(chunk(at.offset(x, 0, z)));

                var tank = CollectorEssenceTank.at(level, at);

                if (tank != null && !tanks.containsKey(tank)) tanks.put(tank, path(at, predecessor, piped));

            } else if (mixerPart) {

                BlockPos owner = state.is(CollectorEssenceIndustry.CASING.get()) ? CollectorEssenceIndustry.casingOwner(state, at) : at;

                if (owner == null || owner.equals(origin)) return;

                chunks.add(chunk(owner));

                var mixer = state.is(CollectorEssenceIndustry.CASING.get()) ? CollectorExtractor.atBase(level, owner)

                        : level.getBlockEntity(owner) instanceof CollectorExtractor e ? e : null;

                if (mixer != null && !mixer.getBlockPos().equals(origin)) mixers.add(mixer);

            } else if (!state.is(CollectorEssenceIndustry.PIPE.get()) && CollectorEssenceIndustry.connects(state)) {

                terminal(at, piped);

            }

        }



        private void terminal(BlockPos at, boolean piped) {

            terminals.add(at);

            if (piped) pipedTerminals.add(at);

        }



        private Path path(BlockPos at, BlockPos predecessor, boolean piped) {

            return new Path(at, piped ? paths.get(predecessor) : new Path(predecessor, null));

        }

    }

}

