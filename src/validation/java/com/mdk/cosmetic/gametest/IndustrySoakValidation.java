package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorLiquidProcessor;
import com.mdk.cosmetic.MDKCosmetic;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Properties;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.LoggerFactory;

/** Runs on the regular dedicated server loop, without advancing ticks artificially. */
final class IndustrySoakValidation {
    private static final int GROUPS = 4, STATIONS = 8, TYPES = 4, TICKS_PER_SECOND = 20;
    private static final int Y = 104, ORIGIN_X = 256, ORIGIN_Z = 256;
    private static final int PER_DOSE = CollectorExtractCatalog.YIELD;
    private static final int START_STOCK = 64, WARM_TICKS = 240;
    private static final int FAIRNESS_TICKS = 60 * TICKS_PER_SECOND;
    private static final Path CHECKPOINT = Path.of("industry-soak-checkpoint.properties");
    private static final Path STOP_REQUEST = Path.of("industry-soak-stop.request");
    private static final String[] LIQUIDS = {"edelweiss", "silver_fir", "mineral_malachite", "mineral_sphalerite"};
    private static final Method TANK_AT = method("at", ServerLevel.class, BlockPos.class);
    private static final Method TANK_ADD = method("add", String.class, long.class);
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("mdkcosmetic-test");

    private final int minutes = intOption("mdkcosmetic.industrySoakMinutes", 1, 120);
    private final int checkpointSeconds = intOption("mdkcosmetic.industrySoakCheckpointSeconds", 10, 600);
    private final boolean resume = Boolean.getBoolean("mdkcosmetic.industrySoakResume");
    private final boolean requireEveryStation = Boolean.getBoolean("mdkcosmetic.industrySoakRequireEveryStation");
    private final Station[][] stations = new Station[GROUPS][STATIONS];
    private final long[][] startingDoses = new long[GROUPS][TYPES];
    private final long[][] startingByStation = new long[GROUPS][STATIONS];
    private final Sample baseline = new Sample(), active = new Sample();
    private final long[] segmentHeap = new long[2];
    private MinecraftServer server;
    private int phaseStarted, nextCheckpoint, skipSamplesThrough;
    private long activeStartedNanos;
    private boolean running, fairnessVerified;

    static void register() {
        var stage = new IndustrySoakValidation();
        NeoForge.EVENT_BUS.addListener(stage::start);
        NeoForge.EVENT_BUS.addListener(stage::tick);
    }

    private void start(ServerStartedEvent event) {
        server = event.getServer();
        var level = server.overworld();
        require(server.isDedicatedServer(), "Use runIndustrySoak on the normal dedicated server");
        require(Files.exists(CHECKPOINT) == resume, resume ? "Resume requires a saved checkpoint"
                : "This run already contains data; choose a new -PindustrySoakId or resume it explicitly");
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, server);
        for (int cz = (ORIGIN_Z - 8) >> 4; cz <= (ORIGIN_Z + 80) >> 4; cz++) {
            for (int cx = ORIGIN_X >> 4; cx <= (ORIGIN_X + 54) >> 4; cx++) {
                level.setChunkForced(cx, cz, true);
                level.getChunk(cx, cz);
            }
        }
        for (int group = 0; group < GROUPS; group++) {
            for (int row = 0; row < STATIONS; row++) stations[group][row] = new Station(controller(group, row), row % TYPES);
            if (!resume) buildGroup(level, group);
        }
        if (resume) {
            var saved = readCheckpoint();
            require(Boolean.parseBoolean(saved.getProperty("clean")), "Resume requires a finished run and its clean checkpoint");
            for (int group = 0; group < GROUPS; group++) {
                for (int row = 0; row < STATIONS; row++) {
                    var station = stations[group][row];
                    String key = "station." + group + "." + row;
                    station.issued = get(saved, key + ".issued");
                    require(stock(level, station).getItem(0).getCount() == get(saved, key + ".stock"), "Saved source inventory changed " + key);
                    boolean enabled = entity(level, station).saveWithoutMetadata(level.registryAccess())
                            .getBoolean(station.mineral() ? "Enabled" : "Running");
                    require(enabled, "Source stopped during restart " + key);
                }
                for (int type = 0; type < TYPES; type++) {
                    String key = "tank." + group + "." + type;
                    require(tank(level, group, type).amount() == get(saved, key), "Saved fluid volume changed " + key);
                }
            }
            var total = verify(level, false, false);
            LOG.info("MDK_INDUSTRY_SOAK_RESTART_OK: exact tank volumes, source stock and enabled states restored, {} mB", total * PER_DOSE);
            begin(server.getTickCount());
        } else {
            phaseStarted = server.getTickCount();
            LOG.info("MDK_INDUSTRY_SOAK_READY: {} devices, {} shared manifolds, {} pipes, seed 113024, warm-up {} ticks",
                    GROUPS * STATIONS, GROUPS, GROUPS * (53 + 3 * STATIONS + 3 * TYPES), WARM_TICKS);
        }
    }

    private void tick(ServerTickEvent.Post event) {
        if (event.getServer() != server) return;
        int now = server.getTickCount();
        int spent = now - phaseStarted;
        var ring = server.getTickTimesNanos();
        long previous = ring[Math.floorMod(now - 1, ring.length)];
        if (!running) {
            if (spent > 40) baseline.add(previous);
            if (spent < WARM_TICKS) return;
            segmentHeap[0] = postGcMiB();
            LOG.info("MDK_INDUSTRY_SOAK_BASELINE {} heap-after-GC={} MiB", baseline, segmentHeap[0]);
            begin(now);
            return;
        }
        if (now > skipSamplesThrough) active.add(previous);
        if (requireEveryStation && !fairnessVerified && spent >= FAIRNESS_TICKS) {
            verify(server.overworld(), false, true);
            fairnessVerified = true;
            LOG.info("MDK_INDUSTRY_SOAK_FIRST_MINUTE_OK: all {} stations produced while every source started with {} items",
                    GROUPS * STATIONS, START_STOCK);
        }
        boolean completed = spent >= minutes * 60 * TICKS_PER_SECOND;
        if (!completed && now < nextCheckpoint) return;
        boolean requestedStop = Files.isRegularFile(STOP_REQUEST);
        boolean finished = completed || requestedStop;

        var world = server.overworld();
        long total = verify(world, !finished, completed || spent >= 300 * TICKS_PER_SECOND);
        long startedSave = System.nanoTime();
        require(server.saveEverything(true, true, true), "Vanilla saveEverything did not report a saved world");
        writeCheckpoint(world, finished);
        long saveMs = (System.nanoTime() - startedSave) / 1_000_000;
        long heap = postGcMiB();
        if (segmentHeap[1] == 0) segmentHeap[1] = heap;
        skipSamplesThrough = now + 2;
        double wallSeconds = (System.nanoTime() - activeStartedNanos) / 1e9;
        LOG.info("MDK_INDUSTRY_SOAK_{} ticks={} wall-sec={} doses={} mB={} steady={}, heap-after-GC={} MiB, save={} ms",
                completed ? "OK" : requestedStop ? "STOPPED_AT_CHECKPOINT" : "CHECKPOINT", spent,
                String.format(Locale.ROOT, "%.1f", wallSeconds), total,
                total * PER_DOSE, active, heap, saveMs);
        if (finished) {
            if (requestedStop) acknowledgeStop();
            LOG.info("MDK_INDUSTRY_SOAK_HEAP MiB: idle={}, first active={}, final active={}",
                    resume ? "not sampled on restart" : Long.toString(segmentHeap[0]), segmentHeap[1], heap);
            server.halt(false);
        } else nextCheckpoint = now + checkpointSeconds * TICKS_PER_SECOND;
    }

    private void begin(int now) {
        var world = server.overworld();
        for (int group = 0; group < GROUPS; group++) {
            for (int row = 0; row < STATIONS; row++) {
                var station = stations[group][row];
                fill(world, station, !resume);
                startingByStation[group][row] = station.issued - stock(world, station).getItem(0).getCount();
            }
            for (int type = 0; type < TYPES; type++) startingDoses[group][type] = (tank(world, group, type).amount() - 1) / PER_DOSE;
        }
        phaseStarted = now;
        activeStartedNanos = System.nanoTime();
        skipSamplesThrough = now + 2;
        nextCheckpoint = now + checkpointSeconds * TICKS_PER_SECOND;
        running = true;
    }

    private long verify(ServerLevel world, boolean refill, boolean requireProgress) {
        long total = 0;
        int contributingStations = 0;
        for (int group = 0; group < GROUPS; group++) {
            var issued = new long[TYPES];
            for (int row = 0; row < STATIONS; row++) {
                var station = stations[group][row];
                var source = stock(world, station).getItem(0);
                int available = source.getCount();
                require(source.isEmpty() || source.is(CollectorExtractCatalog.sourceItem(LIQUIDS[station.type])), "Source material changed");
                require(station.issued >= available, "Source duplicated at " + station.position);
                long doses = station.issued - available;
                issued[station.type] += doses;
                if (doses > startingByStation[group][row]) contributingStations++;
                if (requireProgress && requireEveryStation) require(doses > startingByStation[group][row],
                        "Station suffered sustained starvation at " + station.position);
                if (refill && available < 16) fill(world, station, false);
            }
            for (int type = 0; type < TYPES; type++) {
                var reservoir = tank(world, group, type);
                long expected = 1 + issued[type] * PER_DOSE;
                require(reservoir.liquid().equals(LIQUIDS[type]) && reservoir.amount() == expected,
                        "Loss/duplication in group " + group + " " + LIQUIDS[type]
                                + ": expected " + expected + " mB, actual " + reservoir.amount());
                if (requireProgress) require(issued[type] > startingDoses[group][type],
                        "No continuing throughput in group " + group + " " + LIQUIDS[type]);
                total += issued[type];
            }
        }
        LOG.info("MDK_INDUSTRY_SOAK_LEDGER devices-with-output={}/{}", contributingStations, GROUPS * STATIONS);
        return total;
    }

    private void fill(ServerLevel world, Station station, boolean enable) {
        var stock = stock(world, station);
        int existing = stock.getItem(0).getCount();
        if (existing < START_STOCK) {
            stock.setItem(0, new ItemStack(CollectorExtractCatalog.sourceItem(LIQUIDS[station.type]), START_STOCK));
            station.issued += START_STOCK - existing;
        }
        if (stock.getItem(1).getCount() < 2) stock.setItem(1, new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 4));
        if (enable) {
            var producer = entity(world, station);
            var tag = producer.saveWithoutMetadata(world.registryAccess());
            tag.putBoolean(station.mineral() ? "Enabled" : "Running", true);
            producer.loadWithComponents(tag, world.registryAccess());
            producer.setChanged();
        }
    }

    private static BlockEntity entity(ServerLevel world, Station station) {
        var entity = world.getBlockEntity(station.position);
        require(entity instanceof Container, "Station missing at " + station.position);
        return entity;
    }
    private static Container stock(ServerLevel world, Station station) { return (Container) entity(world, station); }

    private static void buildGroup(ServerLevel world, int group) {
        BlockPos root = origin(group);
        var pipe = CollectorEssenceIndustry.PIPE.get();
        for (int x = 0; x < 53; x++) set(world, root.east(x), pipe);
        for (int row = 0; row < STATIONS; row++) {
            BlockPos control = controller(group, row);
            int type = row % TYPES;
            if (type < 2) buildPress(world, control, type == 1);
            else buildCompressor(world, control);
            for (int z = 1; z <= 3; z++) set(world, control.north(z), pipe);
        }
        for (int type = 0; type < TYPES; type++) {
            BlockPos anchor = tankPos(group, type);
            for (int z = 0; z < 2; z++) for (int x = 0; x < 3; x++)
                set(world, anchor.offset(x, 0, z), CollectorEssenceIndustry.TANK.get());
            var vessel = tank(world, group, type);
            require((boolean) call(TANK_ADD, vessel, LIQUIDS[type], 1L), "Seed vessel with exactly one millibucket");
            for (int z = 2; z <= 4; z++) set(world, anchor.south(z), pipe);
        }
    }

    private static void buildPress(ServerLevel world, BlockPos position, boolean wood) {
        var casing = (wood ? CollectorEssenceIndustry.WOOD_PRESS_CASING : CollectorEssenceIndustry.PLANT_PRESS_CASING).get();
        for (int y = 0; y <= 2; y++) for (int z = 0; z <= (wood ? 3 : 2); z++) for (int x = -1; x <= 1; x++) {
            if (CollectorLiquidProcessor.shell(x, y, z, wood)) set(world, position.offset(x, y, z), casing);
        }
        set(world, position, (wood ? CollectorEssenceIndustry.WOOD_PRESS : CollectorEssenceIndustry.PLANT_PRESS).get());
    }

    private static void buildCompressor(ServerLevel world, BlockPos position) {
        var center = position.south();
        for (var pos : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            if (!pos.equals(center)) set(world, pos, CollectorGeology.CASING.get());
        }
        set(world, position, CollectorGeology.COMPRESSOR.get());
    }

    private static CollectorEssenceTank tank(ServerLevel world, int group, int type) {
        var tank = (CollectorEssenceTank) call(TANK_AT, null, world, tankPos(group, type));
        require(tank != null && tank.formed(), "Vessel missing at " + tankPos(group, type));
        return tank;
    }
    private static BlockPos origin(int group) { return new BlockPos(ORIGIN_X, Y, ORIGIN_Z + 24 * group); }
    private static BlockPos controller(int group, int row) { return origin(group).offset(5 + 6 * row, 0, 4); }
    private static BlockPos tankPos(int group, int type) { return origin(group).offset(2 + 16 * type, 0, -5); }
    private static void set(ServerLevel world, BlockPos pos, Block block) { world.setBlockAndUpdate(pos, block.defaultBlockState()); }

    private Properties readCheckpoint() {
        try (var input = Files.newInputStream(CHECKPOINT)) {
            var values = new Properties();
            values.load(input);
            require("1".equals(values.getProperty("version")), "Unknown industry soak checkpoint format");
            return values;
        } catch (IOException error) { throw new IllegalStateException("Cannot read the soak checkpoint", error); }
    }

    private void writeCheckpoint(ServerLevel world, boolean finished) {
        var values = new Properties();
        values.setProperty("version", "1");
        values.setProperty("clean", Boolean.toString(finished));
        for (int group = 0; group < GROUPS; group++) {
            for (int row = 0; row < STATIONS; row++) {
                var station = stations[group][row];
                String key = "station." + group + "." + row;
                values.setProperty(key + ".issued", Long.toString(station.issued));
                values.setProperty(key + ".stock", Integer.toString(stock(world, station).getItem(0).getCount()));
            }
            for (int type = 0; type < TYPES; type++)
                values.setProperty("tank." + group + "." + type, Long.toString(tank(world, group, type).amount()));
        }
        Path tmp = CHECKPOINT.resolveSibling(CHECKPOINT.getFileName() + ".tmp");
        try {
            try (var output = Files.newOutputStream(tmp)) { values.store(output, "Industry soak checkpoint"); }
            try { Files.move(tmp, CHECKPOINT, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException error) { Files.move(tmp, CHECKPOINT, StandardCopyOption.REPLACE_EXISTING); }
        } catch (IOException error) { throw new IllegalStateException("Cannot write the soak checkpoint", error); }
    }

    private static long get(Properties properties, String key) { return Long.parseLong(properties.getProperty(key)); }
    private static void acknowledgeStop() {
        try { Files.move(STOP_REQUEST, STOP_REQUEST.resolveSibling("industry-soak-stop.ack"), StandardCopyOption.REPLACE_EXISTING); }
        catch (IOException error) { throw new IllegalStateException("Cannot acknowledge the test stop request", error); }
    }
    private static long postGcMiB() {
        var bean = ManagementFactory.getMemoryMXBean();
        bean.gc();
        return bean.getHeapMemoryUsage().getUsed() / (1024 * 1024);
    }
    private static Method method(String name, Class<?>... parameterTypes) {
        try {
            var method = CollectorEssenceTank.class.getDeclaredMethod(name, parameterTypes);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
    private static Object call(Method method, Object target, Object... args) {
        try { return method.invoke(target, args); }
        catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
    private static int intOption(String key, int min, int max) {
        int value = Integer.parseInt(System.getProperty(key));
        require(value >= min && value <= max, key + " must be between " + min + " and " + max);
        return value;
    }
    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }

    private static final class Station {
        final BlockPos position;
        final int type;
        long issued;
        Station(BlockPos position, int type) { this.position = position; this.type = type; }
        boolean mineral() { return type >= 2; }
    }

    private static final class Sample {
        private final long[] buckets = new long[6001];
        private long count, total;
        private void add(long nanos) {
            if (nanos <= 0) return;
            count++;
            total += nanos;
            buckets[(int) Math.min(buckets.length - 1, nanos / 100_000)]++;
        }
        private double percentile(int percent) {
            long target = Math.ceilDiv(count * percent, 100);
            long accumulated = 0;
            for (int i = 0; i < buckets.length; i++) {
                accumulated += buckets[i];
                if (accumulated >= target) return i / 10D;
            }
            return 600;
        }
        @Override public String toString() {
            return String.format(Locale.ROOT, "n=%d mean=%.2fms P50=%.1fms P95=%.1fms", count,
                    count == 0 ? 0 : total / (count * 1e6), percentile(50), percentile(95));
        }
    }
}
