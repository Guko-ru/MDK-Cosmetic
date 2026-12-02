package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceNetwork;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorExtractor;
import com.mdk.cosmetic.CollectorLiquidProcessor;
import com.mdk.cosmetic.MDKCosmetic;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_industry_validation")
@PrefixGameTestTemplate(false)
public final class CollectorEssenceTopologyGameTests {
    private static final Class<?> TOPOLOGY = type("CollectorEssenceTopology");
    private static final Class<?> NETWORK = CollectorEssenceNetwork.class;
    private static final Method STATISTICS = method(TOPOLOGY, "statistics", ServerLevel.class);
    private static final Method CHUNK_CHANGED = method(TOPOLOGY, "chunkChanged", ServerLevel.class, ChunkPos.class);
    private static final Method TANK_AT = method(CollectorEssenceTank.class, "at", ServerLevel.class, BlockPos.class);
    private static final Method TANK_ADD = method(CollectorEssenceTank.class, "add", String.class, long.class);
    private static final Method TANK_COUNT = method(NETWORK, "tankCount");
    private static final Method BALANCES = method(NETWORK, "balances");
    private static final Method PUT = method(NETWORK, "put", String.class, int.class);
    private static final Method TAKE = method(NETWORK, "take", String.class, int.class);
    private static final Method TAKE_PAIR = method(NETWORK, "takePair", String.class, String.class, int.class, BooleanSupplier.class);
    private static final Constructor<?> CREATE_NETWORK = constructor();

    @GameTest(template = "automation_empty")
    public static void repeatedWorkReusesRoutesWithoutCachingFluid(GameTestHelper game) {
        var world = game.getLevel();
        var origin = game.absolutePos(new BlockPos(1, 3, 1));
        var pipe = CollectorEssenceIndustry.PIPE.get().defaultBlockState();
        for (int x = 1; x <= 7; x++) world.setBlockAndUpdate(origin.east(x), pipe);
        var base = origin.east(8);
        var terminal = tank(world, base);

        var ports = Map.of(origin.east(), origin);
        var first = network(world, origin, ports);
        require(tankCount(first) == 1, "A connected network sees the vessel");
        var warm = statistics(world);
        String liquid = "mineral_malachite";
        int index = CollectorExtractCatalog.index(liquid);
        require(put(first, liquid) == 250, "The first operation transfers one dose");
        for (int i = 0; i < 100; i++) {
            var next = network(world, origin, ports);
            require(volume(next, index) == 250, "Every reader sees the committed volume");
            require(put(next, liquid) == 0, "A live pulse still excludes a second writer");
        }
        var repeated = statistics(world);
        require(repeated.builds() == warm.builds() && repeated.probes() == warm.probes()
                && repeated.hits() - warm.hits() == 100, "100 operations visit no topology blocks after the first scan");

        var middle = origin.east(4);
        world.setBlockAndUpdate(middle, Blocks.AIR.defaultBlockState());
        require(tankCount(network(world, origin, ports)) == 0,
                "Breaking the route invalidates its cached destination immediately");
        world.setBlockAndUpdate(middle, pipe);
        require(volume(network(world, origin, ports), index) == 250,
                "Restoring the route exposes the original volume");

        var beforeChunks = statistics(world);
        call(CHUNK_CHANGED, null, world, new ChunkPos(origin.east(1000)));
        network(world, origin, ports);
        require(statistics(world).builds() == beforeChunks.builds(),
                "Unrelated chunk changes do not invalidate a pipe network");
        call(CHUNK_CHANGED, null, world, new ChunkPos(base));
        require(volume(network(world, origin, ports), index) == 250
                && statistics(world).builds() == beforeChunks.builds() + 1,
                "An affected chunk invalidates the route and preserves its volume");

        var beforeReplacement = network(world, origin, ports);
        var state = world.getBlockState(terminal.getBlockPos());
        var save = terminal.saveWithFullMetadata(world.registryAccess());
        save.putLong("Amount", 31);
        var replacement = BlockEntity.loadStatic(terminal.getBlockPos(), state, save, world.registryAccess());
        require(replacement != null, "A saved vessel can be restored over the same state");
        world.setBlockEntity(replacement);
        require(volume(beforeReplacement, index) == 0 && volume(network(world, origin, ports), index) == 31,
                "A same-state replacement never reads or transfers from the former vessel");
        game.succeed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 600)
    public static void unloadedTailDoesNotReceiveOrForceLoad(GameTestHelper game) {
        var world = game.getLevel();
        var origin = game.absolutePos(new BlockPos(1, 4, 1)).east(4096);
        var base = origin.east(80);
        var start = new ChunkPos(origin);
        var tail = new ChunkPos(base);
        String liquid = "mineral_malachite";
        int index = CollectorExtractCatalog.index(liquid);
        var ports = Map.of(origin.east(), origin);
        loadRoute(world, start, tail);
        for (int x = 1; x < 80; x++) world.setBlockAndUpdate(origin.east(x), CollectorEssenceIndustry.PIPE.get().defaultBlockState());
        tank(world, base);
        require(put(network(world, origin, ports), liquid) == 250, "A live cross-chunk route receives one dose");
        world.setChunkForced(tail.x, tail.z, false);
        game.startSequence()
                .thenWaitUntil(() -> require(!world.hasChunkAt(base), "Only the tail is released and unloads"))
                .thenExecute(() -> {
                    require(world.hasChunkAt(origin), "The source stays loaded");
                    var disconnected = network(world, origin, ports);
                    require(volume(disconnected, index) == 0 && put(disconnected, liquid) == 0 && !world.hasChunkAt(base),
                            "Reading and writing cannot use or force-load an unloaded vessel");
                    loadRoute(world, start, tail);
                })
                .thenWaitUntil(() -> require(volume(network(world, origin, ports), index) == 250,
                        "The resumed route exposes the exact saved dose"))
                .thenExecute(() -> {
                    world.setChunkForced(start.x, start.z, false);
                    world.setChunkForced(tail.x, tail.z, false);
                })
                .thenSucceed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 500)
    public static void synchronizedPressesShareOnePipeWithoutStarvation(GameTestHelper game) {
        var world = game.getLevel();
        var base = game.absolutePos(new BlockPos(4, 3, 2));
        var pipe = CollectorEssenceIndustry.PIPE.get().defaultBlockState();
        for (int z = 2; z <= 4; z++) world.setBlockAndUpdate(base.south(z), pipe);
        for (int x = -2; x <= 3; x++) world.setBlockAndUpdate(base.offset(x, 0, 4), pipe);
        for (int x : new int[]{-2, 3}) for (int z = 5; z <= 7; z++)
            world.setBlockAndUpdate(base.offset(x, 0, z), pipe);
        var vessel = tank(world, base);
        String liquid = "edelweiss";
        var first = plantPress(world, base.offset(-2, 0, 8), liquid);
        var second = plantPress(world, base.offset(3, 0, 8), liquid);
        require(Math.floorMod(first.getBlockPos().asLong(), CollectorExtractor.STEP_TICKS)
                == Math.floorMod(second.getBlockPos().asLong(), CollectorExtractor.STEP_TICKS),
                "Both presses attempt at the same tick phase");

        game.startSequence().thenIdle(350).thenExecute(() -> {
            int left = 8 - first.getItem(0).getCount();
            int right = 8 - second.getItem(0).getCount();
            require(left >= 2 && right >= 2, "Both synchronized producers receive pipe time");
            require(vessel.liquid().equals(liquid) && vessel.amount() == (left + right) * CollectorExtractCatalog.YIELD,
                    "The shared tank receives exactly one dose per consumed ingredient");
        }).thenSucceed();
    }

    @GameTest(template = "automation_empty")
    public static void reservedPairWaitsForBothRoutesBeforeConsuming(GameTestHelper game) {
        var world = game.getLevel();
        var origin = game.absolutePos(new BlockPos(5, 3, 6));
        var pipe = CollectorEssenceIndustry.PIPE.get().defaultBlockState();
        for (int z = 1; z <= 3; z++) {
            world.setBlockAndUpdate(origin.north(z), pipe);
            world.setBlockAndUpdate(origin.south(z), pipe);
        }
        var first = tank(world, origin.north(5).west());
        var second = tank(world, origin.south(4).west());
        var northern = origin.north(2).east(2);
        var southern = origin.south(2).east(2);
        world.setBlockAndUpdate(northern.west(), pipe);
        world.setBlockAndUpdate(southern.west(), pipe);
        String firstLiquid = "edelweiss", secondLiquid = "silver_fir";
        require((Boolean) call(TANK_ADD, first, firstLiquid, 250L), "First tank starts with a full dose");
        require(put(network(world, southern, Map.of(southern.west(), southern)), secondLiquid) == 250,
                "Second branch is busy while holding its committed full dose");
        var ports = Map.of(origin.north(), origin, origin.south(), origin);
        var delivered = new AtomicInteger();
        BooleanSupplier deliver = () -> delivered.incrementAndGet() == 1;
        Runnable verifyWaiting = () -> {
            var incoming = network(world, origin, ports);
            require(!(Boolean) call(TAKE_PAIR, incoming, firstLiquid, secondLiquid, 250, deliver),
                    "A pair waits while one branch remains busy");
            require(first.amount() == 250 && second.amount() == 250 && delivered.get() == 0,
                    "Contended pair has no partial transfer");
        };
        verifyWaiting.run();
        require((int) call(TAKE, network(world, northern, Map.of(northern.west(), northern)), firstLiquid, 250) == 0,
                "A younger consumer cannot cut ahead on the ready branch of the pair");
        game.startSequence().thenIdle(20).thenExecute(verifyWaiting).thenIdle(20).thenExecute(verifyWaiting)
                .thenIdle(13).thenExecute(() -> {
                    var incoming = network(world, origin, ports);
                    require((Boolean) call(TAKE_PAIR, incoming, firstLiquid, secondLiquid, 250, deliver)
                            && delivered.get() == 1 && first.amount() == 0 && second.amount() == 0,
                            "Both inputs and one output commit together when the pair's routes are available");
                }).thenSucceed();
    }

    private static CollectorLiquidProcessor plantPress(ServerLevel world, BlockPos pos, String liquid) {
        var casing = CollectorEssenceIndustry.PLANT_PRESS_CASING.get().defaultBlockState();
        for (int y = 0; y <= 2; y++) for (int z = 0; z <= 2; z++) for (int x = -1; x <= 1; x++)
            if (CollectorLiquidProcessor.shell(x, y, z, false)) world.setBlockAndUpdate(pos.offset(x, y, z), casing);
        world.setBlockAndUpdate(pos, CollectorEssenceIndustry.PLANT_PRESS.get().defaultBlockState());
        var press = (CollectorLiquidProcessor) world.getBlockEntity(pos);
        require(press != null, "The press controller is present");
        press.setItem(0, new ItemStack(CollectorExtractCatalog.sourceItem(liquid), 8));
        press.setItem(1, new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 2));
        var tag = press.saveWithoutMetadata(world.registryAccess());
        tag.putBoolean("Running", true);
        press.loadWithComponents(tag, world.registryAccess());
        press.setChanged();
        return press;
    }

    private static void loadRoute(ServerLevel world, ChunkPos start, ChunkPos tail) {
        world.setChunkForced(start.x, start.z, true);
        world.setChunkForced(tail.x, tail.z, true);
        for (int x = start.x; x <= tail.x; x++)
            world.getChunkSource().getChunk(x, start.z, ChunkStatus.FULL, true);
    }

    private static CollectorEssenceTank tank(ServerLevel world, BlockPos pos) {
        var frame = CollectorEssenceIndustry.TANK.get().defaultBlockState();
        for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) world.setBlockAndUpdate(pos.offset(x, 0, z), frame);
        var tank = (CollectorEssenceTank) call(TANK_AT, null, world, pos);
        require(tank != null, "The receiving vessel is formed");
        return tank;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private record Statistics(long builds, long probes, long hits) {}

    private static Statistics statistics(ServerLevel level) {
        var stats = call(STATISTICS, null, level);
        return new Statistics((Long) call(method(stats.getClass(), "builds"), stats),
                (Long) call(method(stats.getClass(), "probes"), stats), (Long) call(method(stats.getClass(), "hits"), stats));
    }

    private static Class<?> type(String name) {
        try { return Class.forName("com.mdk.cosmetic." + name); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static Constructor<?> constructor() {
        try {
            var constructor = NETWORK.getDeclaredConstructor(ServerLevel.class, BlockPos.class, Map.class);
            constructor.setAccessible(true);
            return constructor;
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static Object network(ServerLevel level, BlockPos origin, Map<BlockPos, BlockPos> ports) {
        try { return CREATE_NETWORK.newInstance(level, origin, ports); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static int tankCount(Object network) { return (Integer) call(TANK_COUNT, network); }
    private static long volume(Object network, int index) { return ((long[]) call(BALANCES, network))[index]; }
    private static int put(Object network, String liquid) { return (Integer) call(PUT, network, liquid, 250); }

    private static Method method(Class<?> owner, String name, Class<?>... arguments) {
        try {
            var method = owner.getDeclaredMethod(name, arguments);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static Object call(Method method, Object owner, Object... arguments) {
        try { return method.invoke(owner, arguments); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
