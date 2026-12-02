package com.mdk.cosmetic;



import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;

import net.minecraft.core.BlockPos;

import net.minecraft.core.Direction;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.world.level.Level;

import net.minecraft.world.level.block.entity.BlockEntity;

import net.minecraft.world.level.block.state.BlockState;



/** An operation on the live block entities reached by the cached pipe routes. */

public final class CollectorEssenceNetwork {

    static final int PIPE_LIMIT = 8192;

    private final ServerLevel level;

    private final BlockPos origin;

    private final CollectorEssenceTopology.Routes routes;

    private final Map<CollectorEssenceTank, CollectorEssenceTopology.Path> tanks;

    private record Transfer(CollectorEssenceQueue queue, long age, long time) {}



    CollectorEssenceNetwork(ServerLevel level, BlockPos core) {

        this(level, core, (Map<BlockPos, BlockPos>) null);

    }



    CollectorEssenceNetwork(ServerLevel level, BlockPos core, Iterable<BlockPos> externalContacts) {

        this(level, core, approximateContacts(core, externalContacts));

    }



    CollectorEssenceNetwork(ServerLevel level, BlockPos core, Map<BlockPos, BlockPos> externalContacts) {

        this.level = level;

        this.origin = core;

        routes = CollectorEssenceTopology.routes(level, core, externalContacts, () -> mixerContacts(level.getBlockEntity(core) instanceof CollectorExtractor mixer ? mixer.base() : core));

        tanks = routes.tanks();

    }



    public static void blockChanged(Level level, BlockPos pos, BlockState oldState, BlockState newState) {

        if (level instanceof ServerLevel server) CollectorEssenceTopology.blockChanged(server, pos, oldState, newState);

    }



    public static void blockEntityChanged(Level level, BlockEntity entity) {

        if (level instanceof ServerLevel server && (entity instanceof CollectorEssenceTank

                || entity instanceof CollectorEssencePipe || entity instanceof CollectorExtractor))

            CollectorEssenceTopology.blockEntityChanged(server, entity.getBlockPos());

    }



    static void cancel(ServerLevel level, BlockPos origin) { CollectorEssenceQueue.cancel(level, origin); }



    private Transfer tryTransfer() {

        var queue = CollectorEssenceQueue.of(level);

        long time = level.getGameTime();

        return new Transfer(queue, queue.age(origin, time), time);

    }



    private static Map<BlockPos, BlockPos> approximateContacts(BlockPos core, Iterable<BlockPos> externalContacts) {

        var contacts = new LinkedHashMap<BlockPos, BlockPos>();

        for (BlockPos at : externalContacts) {

            Direction towardCore = Direction.getApproximateNearest(core.getX() - at.getX(), core.getY() - at.getY(), core.getZ() - at.getZ());

            contacts.put(at, at.relative(towardCore));

        }

        return contacts;

    }



    private static Map<BlockPos, BlockPos> mixerContacts(BlockPos core) {

        var contacts = new LinkedHashMap<BlockPos, BlockPos>();

        // Connector blocks may be placed on any exposed face of the installation.

        for (int y = 0; y < 5; y++) for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++) {

            if (!CollectorExtractor.shell(x, y, z)) continue;

            BlockPos at = core.offset(x, y, z);

            for (Direction side : Direction.values()) {

                int nx = x + side.getStepX(), ny = y + side.getStepY(), nz = z + side.getStepZ();

                if (nx >= -2 && nx <= 2 && ny >= 0 && ny < 5 && nz >= -2 && nz <= 2) continue;

                contacts.putIfAbsent(at.relative(side), at);

            }

        }

        return contacts;

    }



    CollectorMemoryCoreBlockEntity storage(java.util.UUID owner) {

        for (var mixer : routes.mixers()) if (live(mixer)) {

            var memory = mixer.storage(owner);

            if (memory != null) return memory;

        }

        return null;

    }



    int flowTicks(int amount) {

        var source = level.getBlockEntity(origin);

        int tier = source instanceof CollectorExtractor e ? e.speedLevel()

                : source instanceof CollectorLiquidProcessor p ? p.speedLevel()

                : source instanceof CollectorGeologyBlockEntity g ? g.speedLevel() : 1;

        return CollectorMachineSpeed.ticks(CollectorExtractor.transferTicks(amount), tier);

    }



    boolean hasPoweredLink() {

        return routes.mixers().stream().anyMatch(mixer -> live(mixer) && mixer.hasPoweredMemory());

    }



    /** Checked when an operator opens a linked mixer. Loose casing blocks do not count as terminals. */

    boolean hasFullIndustry() { return hasFullIndustry(false); }



    boolean hasFullIndustry(boolean requireCrusher) {

        if (tanks.isEmpty() || routes.pipedTerminals().isEmpty()) return false;

        boolean pipedTank = tanks.values().stream().anyMatch(route -> route.length() > 2);

        boolean plants = false, wood = false, compressor = false, generator = false, crusher = false;

        for (var terminal : routes.pipedTerminals()) {

            var state = level.getBlockState(terminal);

            if (CollectorEssenceIndustry.isTankPart(state)) {

                if (!pipedTank) pipedTank = CollectorEssenceTank.at(level, terminal) != null;

            } else if ((!plants || !wood) && (state.is(CollectorEssenceIndustry.PLANT_PRESS.get())

                    || state.is(CollectorEssenceIndustry.WOOD_PRESS.get())

                    || state.is(CollectorEssenceIndustry.PLANT_PRESS_CASING.get())

                    || state.is(CollectorEssenceIndustry.WOOD_PRESS_CASING.get()))) {

                var press = CollectorLiquidProcessor.at(level, terminal);

                if (press != null) {

                    if (press.wood()) wood = true;

                    else plants = true;

                }

            } else if ((!compressor || !generator || requireCrusher && !crusher) && (state.is(CollectorGeology.GENERATOR.get())

                    || state.is(CollectorGeology.COMPRESSOR.get()) || state.is(CollectorGeology.CRUSHER.get()) || state.is(CollectorGeology.CASING.get()))) {

                var machine = CollectorGeology.at(level, terminal);

                if (machine != null && machine.formed(level)) {

                    if (machine.compressor()) compressor = true;

                    else if (machine.crusher()) crusher = true;

                    else generator = true;

                }

            }

            if (pipedTank && plants && wood && compressor && generator && (!requireCrusher || crusher)) return true;

        }

        return false;

    }



    /** Reserve both complete doses before committing the item destination or disturbing the tanks. */

    boolean takePair(String first, String second, int perInput, java.util.function.BooleanSupplier commitOutput) {

        if (perInput <= 0) return false;

        var transfer = tryTransfer();

        var doses = drawPlan(first, second, perInput, transfer);

        if (doses == null) {

            var waiting = drawPlan(first, second, perInput, null);

            if (waiting == null) transfer.queue().cancel(origin);

            else transfer.queue().await(origin, waiting.keySet().stream().map(this::path).toList(), transfer.time());

            return false;

        }

        if (!commitOutput.getAsBoolean()) {

            transfer.queue().cancel(origin);

            return false;

        }

        for (var dose : doses.entrySet()) {

            var tank = dose.getKey();

            String liquid = tank.liquid();

            int volume = (int) tank.drain(dose.getValue());

            animate(path(tank), liquid, volume, true);

        }

        transfer.queue().cancel(origin);

        return true;

    }



    private Map<CollectorEssenceTank, Integer> drawPlan(String first, String second, int perInput, Transfer transfer) {

        var doses = new LinkedHashMap<CollectorEssenceTank, Integer>();

        int requiredFirst = first.equals(second) ? Math.addExact(perInput, perInput) : perInput;

        if (!planDraw(first, requiredFirst, doses, transfer)

                || !first.equals(second) && !planDraw(second, perInput, doses, transfer)) return null;

        return doses;

    }



    private boolean planDraw(String liquid, int amount, Map<CollectorEssenceTank, Integer> doses, Transfer transfer) {

        for (var tank : tanks.keySet()) {

            if (!live(tank) || !tank.matches(liquid) || transfer != null && !open(path(tank), transfer)) continue;

            int portion = (int) Math.min(amount, tank.amount());

            doses.put(tank, portion);

            amount -= portion;

            if (amount == 0) return true;

        }

        return false;

    }



    private CollectorEssenceTank destination(String id, long volume, Transfer transfer) {

        CollectorEssenceTank empty = null;

        for (var tank : tanks.keySet()) {

            if (!live(tank) || !tank.accepts(id, volume) || transfer != null && !open(path(tank), transfer)) continue;

            if (tank.matches(id)) return tank;

            if (empty == null) empty = tank;

        }

        return empty;

    }

    boolean canOutput(String id, int volume) { return destination(id, volume, null) != null; }



    long[] balances() {

        long[] amounts = new long[CollectorExtractCatalog.LIQUIDS.size()];

        for (var tank : tanks.keySet()) {

            if (!live(tank)) continue;

            int index = CollectorExtractCatalog.index(tank.liquid());

            if (index >= 0) amounts[index] += Math.min(Long.MAX_VALUE - amounts[index], tank.amount());

        }

        return amounts;

    }

    int tankCount() { return (int) tanks.keySet().stream().filter(this::live).count(); }

    private boolean live(BlockEntity entity) {

        return !entity.isRemoved() && level.hasChunkAt(entity.getBlockPos());

    }

    boolean has(String id, long minimum) {

        for (var tank : tanks.keySet()) {

            if (live(tank) && tank.matches(id)) minimum -= Math.min(minimum, tank.amount());

            if (minimum <= 0) return true;

        }

        return false;

    }

    /** Transfer one pulse from one source so a shared pipe carries one color and direction. */

    int take(String id, int volume) {

        if (volume <= 0) return 0;

        var transfer = tryTransfer();

        var tank = source(id, transfer);

        if (tank == null) {

            waitFor(source(id, null), transfer);

            return 0;

        }

        int moved = (int) tank.drain(volume);

        animate(path(tank), id, moved, true);

        transfer.queue().cancel(origin);

        return moved;

    }

    private CollectorEssenceTank source(String id, Transfer transfer) {

        for (var tank : tanks.keySet()) {

            if (live(tank) && tank.matches(id) && (transfer == null || open(path(tank), transfer))) return tank;

        }

        return null;

    }

    int put(String id, int volume) {

        var transfer = tryTransfer();

        var target = destination(id, volume, transfer);

        if (target == null) {

            waitFor(destination(id, volume, null), transfer);

            return 0;

        }

        if (!target.add(id, volume)) {

            transfer.queue().cancel(origin);

            return 0;

        }

        animate(path(target), id, volume, false);

        transfer.queue().cancel(origin);

        return volume;

    }

    private void waitFor(CollectorEssenceTank tank, Transfer transfer) {

        if (tank == null) transfer.queue().cancel(origin);

        else transfer.queue().await(origin, List.of(path(tank)), transfer.time());

    }



    private CollectorEssenceTopology.Path path(CollectorEssenceTank tank) {

        return tanks.get(tank); // Tank face, pipes, extractor face.

    }

    private boolean open(CollectorEssenceTopology.Path route, Transfer transfer) {

        for (var hop = route.next(); hop.next() != null; hop = hop.next()) {

            if (!level.hasChunkAt(hop.pos()) || !(level.getBlockEntity(hop.pos()) instanceof CollectorEssencePipe pipe)

                    || pipe.busyUntil(transfer.time()) > transfer.time()

                    || !transfer.queue().allows(hop.pos(), transfer.age(), transfer.time())) return false;

        }

        return true;

    }

    private void animate(CollectorEssenceTopology.Path route, String id, int amount, boolean intake) {

        if (amount <= 0) return;

        long time = level.getGameTime();

        for (var hop = route.next(); hop.next() != null; hop = hop.next()) {

            if (level.getBlockEntity(hop.pos()) instanceof CollectorEssencePipe pipe) time = pipe.busyUntil(time);

        }

        int ticks = flowTicks(amount);

        int color = CollectorExtractCatalog.get(id).color();

        var previous = route;

        for (var hop = route.next(); hop.next() != null; hop = hop.next()) {

            var next = hop.next();

            var fromTank = toward(hop.pos(), previous.pos());

            var toMachine = toward(hop.pos(), next.pos());

            int order = intake ? route.length() - hop.length() - 1 : hop.length() - 2;

            if (level.getBlockEntity(hop.pos()) instanceof CollectorEssencePipe pipe)

                pipe.flow(color, intake ? fromTank : toMachine, intake ? toMachine : fromTank, time, ticks, order);

            previous = hop;

        }

    }

    private static Direction toward(BlockPos from, BlockPos to) {

        return Direction.getApproximateNearest(to.getX() - from.getX(), to.getY() - from.getY(), to.getZ() - from.getZ());

    }

}

