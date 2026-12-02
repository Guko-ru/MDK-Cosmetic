package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorLiquidProcessor;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.slf4j.LoggerFactory;

final class IndustryLoadProfile {
    private static final int SIDE = 4, SPACING = 12, TICKS = 230;
    private static final int MACHINES = SIDE * SIDE;
    private static final int DOSAGE = CollectorExtractCatalog.YIELD;
    private record Station(BlockPos controller, BlockPos tank, String liquid) {}

    static void run(LegacyClientContext client, LegacyClientContext.Server server) {
        List<Station> stations = new ArrayList<>(MACHINES);
        server.runOnServer(s -> {
            ServerLevel level = s.overworld();
            for (int row = 0; row < SIDE; row++) for (int column = 0; column < SIDE; column++) {
                boolean wood = ((column + row) & 1) != 0;
                stations.add(build(level, new BlockPos(-23 + column * SPACING, 112, -27 + row * SPACING), wood));
            }
        });

        waitServerTicks(client, server, TICKS);
        var normal = sample(server);
        server.runOnServer(s -> {
            var world = s.overworld();
            for (var station : stations) {
                var press = (CollectorLiquidProcessor) world.getBlockEntity(station.controller());
                press.setItem(CollectorLiquidProcessor.RAW, new ItemStack(CollectorExtractCatalog.sourceItem(station.liquid()), 12));
                press.setItem(CollectorLiquidProcessor.FUEL, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
                var state = press.saveWithoutMetadata(world.registryAccess());
                state.putBoolean("Running", true);
                press.loadWithComponents(state, world.registryAccess());
            }
        });
        waitServerTicks(client, server, TICKS);
        var active = sample(server);
        server.runOnServer(s -> {
            var world = s.overworld();
            int total = 0;
            for (var station : stations) {
                var press = (CollectorLiquidProcessor) world.getBlockEntity(station.controller());
                var tank = (CollectorEssenceTank) world.getBlockEntity(station.tank());
                int doses = 12 - press.getItem(CollectorLiquidProcessor.RAW).getCount();
                if (doses < 3 || !station.liquid().equals(tank.liquid()) || tank.amount() != doses * DOSAGE)
                    throw new AssertionError("Concurrent production lost or duplicated a dose at " + station.controller());
                total += doses;
            }
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_INDUSTRY_LOAD_OK {} simultaneous presses, {} pipes, {} doses / {} mB; idle: {}; active: {}",
                    MACHINES, MACHINES * 4, total, total * DOSAGE, normal, active);
        });
    }

    private static Station build(ServerLevel level, BlockPos core, boolean wood) {
        var casing = (wood ? CollectorEssenceIndustry.WOOD_PRESS_CASING : CollectorEssenceIndustry.PLANT_PRESS_CASING).get();
        var controller = (wood ? CollectorEssenceIndustry.WOOD_PRESS : CollectorEssenceIndustry.PLANT_PRESS).get();
        for (int y = 0; y <= 2; y++) for (int z = 0; z <= (wood ? 3 : 2); z++) for (int x = -1; x <= 1; x++) {
            if (CollectorLiquidProcessor.shell(x, y, z, wood)) set(level, core.offset(x, y, z), casing);
        }
        set(level, core, controller);
        for (int x = 2; x <= 5; x++) set(level, core.east(x), CollectorEssenceIndustry.PIPE.get());
        var tank = core.east(6);
        for (int z = 0; z < 2; z++) for (int x = 0; x < 3; x++) set(level, tank.offset(x, 0, z), CollectorEssenceIndustry.TANK.get());
        return new Station(core, tank, wood ? "silver_fir" : "edelweiss");
    }

    private static void set(ServerLevel world, BlockPos pos, Block block) { world.setBlockAndUpdate(pos, block.defaultBlockState()); }

    private static void waitServerTicks(LegacyClientContext client, LegacyClientContext.Server server, int amount) {
        int[] target = new int[1];
        server.runOnServer(s -> target[0] = s.getTickCount() + amount);
        client.waitFor(mc -> mc.getSingleplayerServer().getTickCount() >= target[0]);
    }

    private static String sample(LegacyClientContext.Server server) {
        List<Long> times = new ArrayList<>();
        server.runOnServer(s -> Arrays.stream(s.getTickTimesNanos()).filter(value -> value > 0).sorted().forEach(times::add));
        if (times.size() < 80) throw new AssertionError("Server tick sample was too short");
        return String.format(Locale.ROOT, "n=%d, mean %.2f ms, p50 %.2f ms, p95 %.2f ms", times.size(),
                times.stream().mapToLong(Long::longValue).average().orElseThrow() / 1e6,
                times.get(Math.ceilDiv(times.size(), 2) - 1) / 1e6,
                times.get(Math.ceilDiv(95 * times.size(), 100) - 1) / 1e6);
    }

    private IndustryLoadProfile() {}
}
