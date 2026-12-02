package com.mdk.cosmetic;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Prioritizes genuinely blocked transfers by age across every pipe in their route. */
final class CollectorEssenceQueue {
    private static final int RETRY_TICKS = CollectorExtractor.STEP_TICKS + 5;
    private static final int MAX_REQUESTS = 2048;
    private static final int MAX_PIPE_MEMBERSHIPS = 262_144;
    private static final Map<ServerLevel, CollectorEssenceQueue> LEVELS = new WeakHashMap<>();
    private static final Comparator<Request> OLDEST_FIRST = Comparator.comparingLong(request -> request.age);

    private final Map<BlockPos, Request> byOrigin = new HashMap<>();
    private final Map<BlockPos, TreeSet<Request>> byPipe = new HashMap<>();
    private long nextAge;
    private int memberships;

    private static final class Request {
        final BlockPos origin;
        final long age;
        final List<CollectorEssenceTopology.Path> routes;
        final Set<BlockPos> pipes;
        long expires;

        Request(BlockPos origin, long age, List<CollectorEssenceTopology.Path> routes, Set<BlockPos> pipes, long expires) {
            this.origin = origin.immutable();
            this.age = age;
            this.routes = List.copyOf(routes);
            this.pipes = pipes;
            this.expires = expires;
        }
    }

    static CollectorEssenceQueue of(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, unused -> new CollectorEssenceQueue());
    }

    static void cancel(ServerLevel level, BlockPos origin) {
        var queue = LEVELS.get(level);
        if (queue != null) queue.cancel(origin);
    }

    long age(BlockPos origin, long time) {
        var pending = byOrigin.get(origin);
        if (pending == null) return Long.MAX_VALUE;
        if (pending.expires <= time) {
            cancel(origin);
            return Long.MAX_VALUE;
        }
        return pending.age;
    }

    boolean allows(BlockPos pipe, long age, long time) {
        var pending = byPipe.get(pipe);
        if (pending == null) return true;
        while (!pending.isEmpty()) {
            var first = pending.first();
            if (first.expires > time) return first.age >= age;
            cancel(first.origin);
        }
        return true;
    }

    void await(BlockPos origin, List<CollectorEssenceTopology.Path> routes, long time) {
        var existing = byOrigin.get(origin);
        if (existing != null && sameRoutes(existing.routes, routes)) {
            existing.expires = time + RETRY_TICKS;
            return;
        }
        var pipes = new HashSet<BlockPos>();
        for (var path : routes) for (var hop = path.next(); hop.next() != null; hop = hop.next()) pipes.add(hop.pos());
        long age = age(origin, time);
        cancel(origin);
        if (pipes.isEmpty()) return;
        if (byOrigin.size() >= MAX_REQUESTS || memberships + pipes.size() > MAX_PIPE_MEMBERSHIPS) {
            for (var request : List.copyOf(byOrigin.values())) if (request.expires <= time) cancel(request.origin);
            if (byOrigin.size() >= MAX_REQUESTS || memberships + pipes.size() > MAX_PIPE_MEMBERSHIPS) return;
        }
        var request = new Request(origin, age == Long.MAX_VALUE ? nextAge++ : age, routes, pipes, time + RETRY_TICKS);
        byOrigin.put(request.origin, request);
        for (var pipe : pipes) byPipe.computeIfAbsent(pipe, unused -> new TreeSet<>(OLDEST_FIRST)).add(request);
        memberships += pipes.size();
    }

    private static boolean sameRoutes(List<CollectorEssenceTopology.Path> oldRoutes, List<CollectorEssenceTopology.Path> routes) {
        if (oldRoutes.size() != routes.size()) return false;
        for (int i = 0; i < routes.size(); i++) if (oldRoutes.get(i) != routes.get(i)) return false;
        return true;
    }

    void cancel(BlockPos origin) {
        var request = byOrigin.remove(origin);
        if (request == null) return;
        for (var pos : request.pipes) {
            var pending = byPipe.get(pos);
            pending.remove(request);
            if (pending.isEmpty()) byPipe.remove(pos);
        }
        memberships -= request.pipes.size();
    }
}
