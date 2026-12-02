package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorFarm;
import com.mdk.cosmetic.CollectorFarmMenu;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_industry_validation")
@PrefixGameTestTemplate(false)
public final class IndustryAdminGameTests {
    @GameTest(template = "automation_empty", timeoutTicks = 250)
    public static void quickIndustryConnectsEveryMachineAndStocksFuel(GameTestHelper helper) throws ReflectiveOperationException {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(8, 150, 8));
        loadSite(level, origin);
        var away = Direction.WEST;
        var right = away.getClockWise();
        var actor = AutomationGameTests.player(helper, origin.relative(away.getOpposite(), 16));
        var build = Class.forName("com.mdk.cosmetic.CollectorAdminIndustry").getDeclaredMethod(
                "industry", ServerPlayer.class, BlockPos.class, Direction.class);
        build.setAccessible(true);
        var obstruction = origin.relative(right, 7);
        level.setBlockAndUpdate(obstruction, Blocks.CHEST.defaultBlockState());
        helper.assertTrue(obstruction.equals(build.invoke(null, actor, origin, away))
                        && level.getBlockState(origin).isAir() && level.getBlockState(obstruction).is(Blocks.CHEST),
                "Blocked press rejects the combined installation before any planned blocks are placed");
        level.removeBlock(obstruction, false);
        var conflict = build.invoke(null, actor, origin, away);
        helper.assertTrue(conflict == null, "All four machines must assemble on one network, conflict " + conflict);
        var full = Class.forName("com.mdk.cosmetic.CollectorEssenceNetwork");
        var constructor = full.getDeclaredConstructor(ServerLevel.class, BlockPos.class);
        var check = full.getDeclaredMethod("hasFullIndustry");
        var balances = full.getDeclaredMethod("balances");
        constructor.setAccessible(true);
        check.setAccessible(true);
        balances.setAccessible(true);
        var network = constructor.newInstance(level, origin.above(4));
        helper.assertTrue((boolean) check.invoke(network), "All processor types connect via pipes");
        helper.assertTrue(Arrays.stream((long[]) balances.invoke(network)).allMatch(amount -> amount == 10000),
                "All recipe liquids can be drawn from the complete installation");
        for (var pos : java.util.List.of(origin.above(4), origin.relative(right, 7), origin.relative(right, -7),
                origin.relative(right, 2).relative(away, -6).above(),
                origin.relative(right, 5).relative(away, -6).above())) {
            var machine = (net.minecraft.world.Container) level.getBlockEntity(pos);
            var fuel = machine.getItem(pos.equals(origin.above(4)) ? 3 : 1);
            helper.assertTrue(fuel.is(com.mdk.cosmetic.MDKCosmetic.POWER_ESSENCE.get()) && fuel.getCount() == 16,
                    "Each machine starts with working fuel at " + pos);
        }
        helper.succeed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 150)
    public static void adminBuildsOneConnectedFullTankPerLiquid(GameTestHelper helper) throws ReflectiveOperationException {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(8,100,8));
        loadSite(level,origin);
        var actor = AutomationGameTests.player(helper,origin.north(8));
        var action = Class.forName("com.mdk.cosmetic.CollectorAdminIndustry").getDeclaredMethod(
                "extractor",ServerPlayer.class,BlockPos.class,Direction.class);
        action.setAccessible(true);
        var obstruction = origin.south(5).east(3).above();
        level.setBlockAndUpdate(obstruction,Blocks.GOLD_BLOCK.defaultBlockState());
        helper.assertTrue(obstruction.equals(action.invoke(null,actor,origin,Direction.SOUTH))
                        && level.getBlockState(origin).isAir() && level.getBlockState(obstruction).is(Blocks.GOLD_BLOCK),
                "Blocked upper tank cell rejects the complete build without changing the site");
        level.removeBlock(obstruction,false);
        helper.assertTrue(action.invoke(null,actor,origin,Direction.SOUTH) == null
                && level.getBlockState(origin.above(4)).is(CollectorEssenceIndustry.EXTRACTOR.get())
                        && level.getBlockState(origin).is(CollectorEssenceIndustry.CASING.get()),
                "Extractor controls and casing build at the requested center");

        var networkClass = Class.forName("com.mdk.cosmetic.CollectorEssenceNetwork");
        var ctor = networkClass.getDeclaredConstructor(ServerLevel.class,BlockPos.class);
        var count = networkClass.getDeclaredMethod("tankCount");
        var balances = networkClass.getDeclaredMethod("balances");
        ctor.setAccessible(true);
        count.setAccessible(true);
        balances.setAccessible(true);
        var network = ctor.newInstance(level,origin.above(4));
        long[] volumes = (long[]) balances.invoke(network);
        helper.assertTrue((int) count.invoke(network) == CollectorExtractCatalog.LIQUIDS.size()
                        && volumes.length == CollectorExtractCatalog.LIQUIDS.size()
                        && Arrays.stream(volumes).allMatch(volume -> volume == 10_000),
                "Every current catalog fluid has its own 10,000 mB tank connected to the single branched network");
        helper.succeed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 150)
    public static void adminFarmZonesUseTheirRealMaximaAndTwoFenceLayers(GameTestHelper helper) throws ReflectiveOperationException {
        var level = helper.getLevel();
        var action = Class.forName("com.mdk.cosmetic.CollectorAdminIndustry").getDeclaredMethod(
                "farm",ServerPlayer.class,BlockPos.class,Direction.class,boolean.class);
        action.setAccessible(true);
        for (boolean trees : new boolean[]{false,true}) {
            var base = helper.absolutePos(new BlockPos(8,trees ? 130 : 120,8));
            loadSite(level,base);
            Direction front = trees ? Direction.EAST : Direction.NORTH;
            int size = trees ? 20 : 10;
            var actor = AutomationGameTests.player(helper,base.relative(front,2).above());
            // The operator is outside the fenced footprint while the layout is being created.
            actor.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(base.relative(front,15)));
            helper.assertTrue(action.invoke(null,actor,base,front,trees) == null,"The clear site receives a complete farm");
            var controller = base.above(2).relative(front);
            var state = level.getBlockState(controller);
            helper.assertTrue(state.is(trees ? CollectorFarm.TREE.get() : CollectorFarm.CROP.get())
                            && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == front,
                    "Controller faces its operator");
            actor.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(controller.relative(front,2)));
            var menu = (CollectorFarmMenu) ((MenuProvider) level.getBlockEntity(controller))
                    .createMenu(1,actor.getInventory(),actor);
            helper.assertTrue(menu.size() == size && menu.maxSize() == size && menu.stillValid(actor)
                            && menu.getSlot(0).getItem().is(trees ? Items.OAK_SAPLING : Items.WHEAT_SEEDS)
                            && menu.getSlot(9).getItem().is(trees ? Items.OAK_SAPLING : Items.WHEAT_SEEDS)
                            && menu.getSlot(9).getItem().getCount() == (trees ? 16 : 64),
                    "The owner can use a preconfigured maximum zone with a planting filter and stock");

            int low = -size / 2, high = low + size - 1;
            for (int x : new int[]{low,high}) for (int z : new int[]{low,high}) {
                helper.assertTrue(level.getBlockState(base.offset(x,0,z)).is(Blocks.YELLOW_CONCRETE),
                        "The four marks match the scanner's actual limits");
                var outerCorner = base.offset(x == low ? x - 1 : x + 1,0,z == low ? z - 1 : z + 1);
                helper.assertTrue(level.getBlockState(outerCorner.above()).is(Blocks.SPRUCE_FENCE)
                                && level.getBlockState(outerCorner.above(2)).is(Blocks.SPRUCE_FENCE)
                                && level.getBlockState(outerCorner.above(3)).isAir(),
                        "The fence sits one block outside the actual plot and is exactly two blocks high");
            }
        }
        helper.succeed();
    }

    private static void loadSite(ServerLevel level, BlockPos origin) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
            level.getChunk((origin.getX() >> 4) + x,(origin.getZ() >> 4) + z);
    }
}
