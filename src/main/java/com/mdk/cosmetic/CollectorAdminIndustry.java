package com.mdk.cosmetic;



import java.util.ArrayList;

import java.util.LinkedHashMap;

import java.util.LinkedHashSet;

import java.util.List;

import java.util.Set;

import net.minecraft.core.BlockPos;

import net.minecraft.core.Direction;

import net.minecraft.server.level.ServerPlayer;

import net.minecraft.world.entity.LivingEntity;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Items;

import net.minecraft.world.level.block.Blocks;

import net.minecraft.world.level.block.CropBlock;

import net.minecraft.world.level.block.FarmlandBlock;

import net.minecraft.world.level.block.FenceGateBlock;

import net.minecraft.world.level.block.state.BlockState;

import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import net.minecraft.world.phys.AABB;



/** Construct the operator's installations on a clear site and set up their normal block entities. */

final class CollectorAdminIndustry {

    static final int TANK_VOLUME = 10_000;

    private static final int TANKS_PER_ROW = 8;



    private CollectorAdminIndustry() {}



    static BlockPos build(ServerPlayer actor, CollectorAdmin.Build choice, BlockPos base, Direction front) {

        var plan = new Site(actor);

        var right = front.getClockWise();

        switch (choice) {

            case PLANT_PRESS, WOOD_PRESS -> press(plan, base, front, choice == CollectorAdmin.Build.WOOD_PRESS);

            case GENERATOR -> geology(plan, base, front, CollectorGeology.GENERATOR.get());

            case COMPRESSOR -> geology(plan, base, front, CollectorGeology.COMPRESSOR.get());

            case CRUSHER -> geology(plan, base, front, CollectorGeology.CRUSHER.get());

            case TANK -> {

                var tank = CollectorEssenceIndustry.TANK.get().defaultBlockState();

                for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) {

                    var pos = base.offset(x, 0, z);

                    plan.block(pos, tank);

                    plan.air(pos.above());

                }

            }

            case MONITOR -> {

                var wall = CollectorMonitorRegistry.BLOCK.get().defaultBlockState().setValue(CollectorMonitorBlock.FACING, front);

                for (int x = -1; x <= 1; x++) for (int y = 0; y < 4; y++) plan.block(base.relative(right, x).above(y), wall);

            }

            case SACRIFICIAL -> {

                var frame = CollectorSacrificialFrame.BLOCK.get().defaultBlockState();

                for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {

                    var pos = base.offset(x, 0, z);

                    if (pos.equals(base)) plan.air(pos);

                    else plan.block(pos, frame);

                }

            }

            case SHIP_DECK -> {

                var deck = net.minecraft.core.registries.BuiltInRegistries.BLOCK

                        .getValue(CollectorHelpers.id("white_mystery_block")).defaultBlockState();

                for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {

                    var pos = base.offset(x, 0, z);

                    plan.block(pos, deck);

                    plan.air(pos.above());

                    plan.air(pos.above(2));

                }

                var control = CollectorShip.CONTROL_ITEM.get().getBlock().defaultBlockState()

                        .setValue(BlockStateProperties.HORIZONTAL_FACING, front);

                var helm = CollectorShip.HELM_ITEM.get().getBlock().defaultBlockState()

                        .setValue(BlockStateProperties.HORIZONTAL_FACING, front);

                plan.block(base.relative(right.getOpposite()).above(), control);

                plan.block(base.relative(right).above(), helm);

            }

            default -> throw new IllegalArgumentException(choice.id());

        }

        var conflict = plan.place();

        if (conflict != null) return conflict;

        var level = actor.level();

        if (level.getBlockEntity(base.above()) instanceof CollectorGeologyBlockEntity geology) geology.claim(actor);

        if (choice == CollectorAdmin.Build.SHIP_DECK) {

            for (var side : List.of(right, right.getOpposite()))

                if (level.getBlockEntity(base.relative(side).above()) instanceof CollectorShipStationBlockEntity station)

                    station.claim(actor.getUUID());

        }

        return null;

    }



    private static void press(Site plan, BlockPos base, Direction front, boolean wood) {

        var right = front.getClockWise();

        var controller = (wood ? CollectorEssenceIndustry.WOOD_PRESS.get() : CollectorEssenceIndustry.PLANT_PRESS.get())

                .defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front);

        var casing = (wood ? CollectorEssenceIndustry.WOOD_PRESS_CASING.get() : CollectorEssenceIndustry.PLANT_PRESS_CASING.get())

                .defaultBlockState();

        for (int y = 0; y <= 2; y++) for (int z = 0; z <= (wood ? 3 : 2); z++) for (int x = -1; x <= 1; x++) {

            var pos = base.relative(right, x).relative(front.getOpposite(), z).above(y);

            if (pos.equals(base)) plan.block(pos, controller);

            else if (CollectorLiquidProcessor.shell(x, y, z, wood)) plan.block(pos, casing);

            else plan.air(pos);

        }

    }



    private static void geology(Site plan, BlockPos base, Direction front, net.minecraft.world.level.block.Block block) {

        var controller = block

                .defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front);

        var casing = CollectorGeology.CASING.get().defaultBlockState();

        var center = base.above().relative(front.getOpposite());

        for (var cell : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {

            var pos = cell.immutable();

            if (pos.equals(center)) plan.air(pos);

            else plan.block(pos, pos.equals(base.above()) ? controller : casing);

        }

    }



    static BlockPos extractor(ServerPlayer actor, BlockPos origin, Direction away) {

        return extractor(actor, origin, away, false);

    }



    static BlockPos industry(ServerPlayer actor, BlockPos origin, Direction away) {

        return extractor(actor, origin, away, true);

    }



    private static BlockPos extractor(ServerPlayer actor, BlockPos origin, Direction away, boolean industry) {

        var level = actor.level();

        var plan = new Site(actor);

        var casing = CollectorEssenceIndustry.CASING.get().defaultBlockState();

        for (int y = 0; y < 5; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {

            var pos = origin.offset(x,y,z);

            if (pos.equals(origin.above(4))) plan.block(pos,CollectorEssenceIndustry.EXTRACTOR.get().defaultBlockState());

            else if (CollectorExtractor.shell(x,y,z)) plan.block(pos,casing);

            else plan.air(pos);

        }



        var liquids = CollectorExtractCatalog.LIQUIDS;

        if (liquids.isEmpty()) return origin;

        Direction right = away.getClockWise();

        var pipe = CollectorEssenceIndustry.PIPE.get().defaultBlockState();

        var tankFloor = CollectorEssenceIndustry.TANK.get().defaultBlockState();

        var anchors = new ArrayList<BlockPos>(liquids.size());

        int lastRow = (liquids.size() - 1) / TANKS_PER_ROW;

        for (int z = 3; z <= 4 + lastRow * 4; z++) plan.block(offset(origin,right,away,0,z),pipe);

        for (int index = 0; index < liquids.size(); index++) {

            int rowZ = 4 + index / TANKS_PER_ROW * 4;

            int column = index % TANKS_PER_ROW;

            int edge = 4 + column / 2 * 4;

            boolean left = column % 2 == 0;

            int minX = left ? -edge : edge - 2;

            for (int x = 1; x <= edge; x++)

                plan.block(offset(origin,right,away,left ? -x : x,rowZ),pipe);



            int absoluteX = Integer.MAX_VALUE, absoluteZ = Integer.MAX_VALUE;

            for (int x = minX; x < minX + 3; x++) for (int z = rowZ + 1; z <= rowZ + 2; z++) {

                var pos = offset(origin,right,away,x,z);

                plan.block(pos,tankFloor);

                plan.air(pos.above());

                absoluteX = Math.min(absoluteX,pos.getX());

                absoluteZ = Math.min(absoluteZ,pos.getZ());

            }

            anchors.add(new BlockPos(absoluteX,origin.getY(),absoluteZ));

        }

        var generator = offset(origin, right, away, 2, -6);

        var compressor = offset(origin, right, away, 5, -6);

        var crusher = offset(origin, right, away, -3, -6);

        if (industry) {

            Direction front = away.getOpposite();

            press(plan, origin.relative(right, 7), front, false);

            press(plan, origin.relative(right, -7), front, true);

            geology(plan, generator, front, CollectorGeology.GENERATOR.get());

            geology(plan, compressor, front, CollectorGeology.COMPRESSOR.get());

            geology(plan, crusher, front, CollectorGeology.CRUSHER.get());

            for (int x = 3; x <= 5; x++) {

                plan.block(origin.relative(right, x), pipe);

                plan.block(origin.relative(right, -x), pipe);

            }

            for (int z = 1; z <= 4; z++) {

                plan.block(offset(origin, right, away, 3, z), pipe);

                plan.block(offset(origin, right, away, -3, z), pipe);

            }

            for (int z = -2; z <= -1; z++) plan.block(offset(origin, right, away, 3, z), pipe);

            for (int x = -3; x <= 5; x++) plan.block(offset(origin, right, away, x, -3), pipe);

        }

        var networkConflict = plan.adjacentNetwork();

        if (networkConflict != null) return networkConflict;

        var failed = plan.place();

        if (failed != null) return failed;



        var vessels = new ArrayList<CollectorEssenceTank>(anchors.size());

        for (var anchor : anchors) {

            var tank = CollectorEssenceTank.at(level,anchor);

            if (tank == null || tank.amount() != 0 || vessels.contains(tank)) {

                plan.rollback();

                return anchor;

            }

            vessels.add(tank);

        }

        if (industry) {

            if (!new CollectorEssenceNetwork(level, origin.above(4)).hasFullIndustry(true)) {

                plan.rollback();

                return origin;

            }

            ((CollectorGeologyBlockEntity) level.getBlockEntity(generator.above())).claim(actor);

            ((CollectorGeologyBlockEntity) level.getBlockEntity(compressor.above())).claim(actor);

            ((CollectorGeologyBlockEntity) level.getBlockEntity(crusher.above())).claim(actor);

            for (var pos : List.of(origin.above(4), origin.relative(right, 7), origin.relative(right, -7),

                    generator.above(), compressor.above(), crusher.above())) {

                var machine = (net.minecraft.world.Container) level.getBlockEntity(pos);

                int fuel = pos.equals(origin.above(4)) ? CollectorExtractor.FUEL : CollectorLiquidProcessor.FUEL;

                machine.setItem(fuel, new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 16));

            }

        }

        for (int i = 0; i < vessels.size(); i++) {

            if (vessels.get(i).add(liquids.get(i).id(),TANK_VOLUME)) continue;

            for (int j = 0; j < i; j++) vessels.get(j).drain(TANK_VOLUME);

            plan.rollback();

            return anchors.get(i);

        }

        return null;

    }



    static BlockPos farm(ServerPlayer actor, BlockPos base, Direction front, boolean trees) {

        int size = trees ? 20 : 10;

        int low = -size / 2, high = low + size - 1;

        var plan = new Site(actor);

        var dirt = Blocks.DIRT.defaultBlockState();

        var watered = Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE,7);

        var marker = Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.YELLOW).defaultBlockState();

        for (int x = low; x <= high; x++) for (int z = low; z <= high; z++) {

            var ground = base.offset(x,0,z);

            boolean corner = (x == low || x == high) && (z == low || z == high);

            boolean machine = Math.abs(x) <= 1 && Math.abs(z) <= 1;

            boolean water = !trees && (x == low + 2 || x == high - 2) && (z == low + 2 || z == high - 2);

            plan.block(ground,corner ? marker : water ? Blocks.WATER.defaultBlockState() : trees || machine ? dirt : watered);

            for (int y = 1; y <= 4; y++) plan.air(ground.above(y));

        }

        var center = base.above(2);

        var ctrl = center.relative(front);

        var casing = CollectorFarm.CASING.get().defaultBlockState();

        for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {

            var pos = center.offset(x,y,z);

            if (!pos.equals(center) && !pos.equals(ctrl)) plan.block(pos,casing);

        }

        var block = trees ? CollectorFarm.TREE.get() : CollectorFarm.CROP.get();

        plan.block(ctrl,block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,front));



        int outerLow = low - 1, outerHigh = high + 1;

        var fence = Blocks.SPRUCE_FENCE.defaultBlockState();

        var gateState = Blocks.SPRUCE_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING,front);

        var gate = base.relative(front,front.getStepX() < 0 || front.getStepZ() < 0 ? -outerLow : outerHigh);

        for (int x = outerLow; x <= outerHigh; x++) for (int z = outerLow; z <= outerHigh; z++) {

            if (x != outerLow && x != outerHigh && z != outerLow && z != outerHigh) continue;

            var edge = base.offset(x,0,z);

            plan.block(edge,Blocks.POLISHED_DEEPSLATE.defaultBlockState());

            var railing = edge.equals(gate) ? gateState : fence;

            plan.block(edge.above(),railing);

            plan.block(edge.above(2),railing);

        }

        if (trees) {

            var sapling = Blocks.OAK_SAPLING.defaultBlockState();

            for (int x : new int[]{low + 4,low + 12}) for (int z : new int[]{low + 4,low + 12})

                plan.block(base.offset(x,1,z),sapling);

        } else {

            var wheat = (CropBlock) Blocks.WHEAT;

            for (int x : new int[]{low + 1,high - 1}) for (int z : new int[]{low + 1,high - 1})

                plan.block(base.offset(x,1,z),wheat.getStateForAge(wheat.getMaxAge()));

        }



        var failed = plan.place();

        if (failed != null) return failed;

        if (!(actor.level().getBlockEntity(ctrl) instanceof CollectorFarmBlockEntity farm)) {

            plan.rollback();

            return ctrl;

        }

        farm.preparePlot(actor, size, new ItemStack(trees ? Items.OAK_SAPLING : Items.WHEAT_SEEDS, trees ? 16 : 64));

        return null;

    }



    private static BlockPos offset(BlockPos origin, Direction right, Direction away, int x, int z) {

        return origin.relative(right,x).relative(away,z);

    }



    private static final class Site {

        private final ServerPlayer actor;

        private final LinkedHashMap<BlockPos,BlockState> layout = new LinkedHashMap<>();

        private final Set<BlockPos> air = new LinkedHashSet<>();

        private final List<BlockPos> placed = new ArrayList<>();



        Site(ServerPlayer actor) { this.actor = actor; }

        void block(BlockPos pos, BlockState state) { layout.put(pos,state); air.remove(pos); }

        void air(BlockPos pos) { if (!layout.containsKey(pos)) air.add(pos); }



        BlockPos adjacentNetwork() {

            var level = actor.level();

            for (var entry : layout.entrySet()) {

                if (!entry.getValue().is(CollectorEssenceIndustry.PIPE.get())

                        && !entry.getValue().is(CollectorEssenceIndustry.TANK.get())) continue;

                for (Direction side : Direction.values()) {

                    var neighbor = entry.getKey().relative(side);

                    if (layout.containsKey(neighbor)) continue;

                    if (!level.hasChunkAt(neighbor) || CollectorEssenceIndustry.connects(level.getBlockState(neighbor)))

                        return neighbor;

                }

            }

            return null;

        }



        BlockPos place() {

            for (var pos : layout.keySet()) if (!clear(pos)) return pos;

            for (var pos : air) if (!clear(pos)) return pos;

            var level = actor.level();

            for (var entry : layout.entrySet()) {

                var pos = entry.getKey();

                if (!level.setBlockAndUpdate(pos,entry.getValue())) {

                    rollback();

                    return pos;

                }

                placed.add(pos);

            }

            return null;

        }



        private boolean clear(BlockPos pos) {

            var level = actor.level();

            return level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos) && level.getWorldBorder().isWithinBounds(pos)

                    && actor.mayInteract(level,pos) && level.getBlockState(pos).isAir()

                    && level.getEntitiesOfClass(LivingEntity.class,new AABB(pos),entity -> !entity.isSpectator()).isEmpty();

        }



        void rollback() {

            var level = actor.level();

            for (int i = placed.size() - 1; i >= 0; i--)

                level.setBlockAndUpdate(placed.get(i),Blocks.AIR.defaultBlockState());

            placed.clear();

        }

    }

}

