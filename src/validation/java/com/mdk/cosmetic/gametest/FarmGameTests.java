package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorFarm;
import com.mdk.cosmetic.CollectorFarmMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

@GameTestHolder("mdkcosmetic_industry_validation")
@PrefixGameTestTemplate(false)
public final class FarmGameTests {
    private static final BlockPos CENTER = new BlockPos(5, 4, 5);

    @GameTest(template = "automation_empty", timeoutTicks = 110)
    public static void matureCropProducesHarvestReplantsAndRequiresItsShell(GameTestHelper helper) {
        var world = helper.getLevel();
        var center = helper.absolutePos(CENTER);
        var installed = assemble(helper, false);
        var menu = installed.menu();
        var planting = center.offset(-2, -1, -2);
        var wheat = (CropBlock) Blocks.WHEAT;
        world.setBlockAndUpdate(planting.below(), Blocks.FARMLAND.defaultBlockState());
        world.setBlockAndUpdate(planting, wheat.getStateForAge(wheat.getMaxAge()));
        var casing = center.east();
        world.setBlockAndUpdate(casing, Blocks.AIR.defaultBlockState());
        var actor = installed.owner();
        check(menu.clickMenuButton(actor, 0), "The owner can enable the farm");
        helper.runAfterDelay(15, () -> {
            check(wheat.isMaxAge(world.getBlockState(planting)), "An incomplete shell cannot harvest");
            world.setBlockAndUpdate(casing, CollectorFarm.CASING.get().defaultBlockState());
            helper.runAfterDelay(32, () -> {
                check(world.getBlockState(planting).is(wheat) && !wheat.isMaxAge(world.getBlockState(planting)),
                        "The farm consumes seed stock and replants after collecting");
                check(menu.slots.subList(18, 27).stream().anyMatch(slot -> slot.getItem().is(Items.WHEAT)),
                        "Collected wheat reaches the harvest buffer");
                helper.succeed();
            });
        });
    }

    @GameTest(template = "automation_empty", timeoutTicks = 110)
    public static void treeFarmCollectsSelectedTrunkAndLeavesPlayerPlacedFoliage(GameTestHelper helper) {
        var world = helper.getLevel();
        var center = helper.absolutePos(CENTER);
        var installed = assemble(helper, true);
        var menu = installed.menu();
        var root = center.offset(-2, -1, -2);
        world.setBlockAndUpdate(root.below(), Blocks.DIRT.defaultBlockState());
        world.setBlockAndUpdate(root, Blocks.OAK_LOG.defaultBlockState());
        world.setBlockAndUpdate(root.above(), Blocks.OAK_LOG.defaultBlockState());
        var leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
        world.setBlockAndUpdate(root.above(2), leaves);
        var decor = root.above(2).north();
        world.setBlockAndUpdate(decor, leaves.setValue(LeavesBlock.PERSISTENT, true));
        var actor = installed.owner();
        check(menu.clickMenuButton(actor, 0), "The forest farm starts");
        helper.runAfterDelay(35, () -> {
            check(world.getBlockState(root).is(Blocks.OAK_SAPLING) && world.getBlockState(root.above()).isAir(),
                    "The trunk is harvested and replanted");
            check(world.getBlockState(decor).is(Blocks.OAK_LEAVES), "Decorative foliage survives");
            int logs = menu.slots.subList(18, 27).stream()
                    .filter(slot -> slot.getItem().is(Items.OAK_LOG)).mapToInt(slot -> slot.getItem().getCount()).sum();
            check(logs == 2, "Each harvested log enters the buffer exactly once");
            helper.succeed();
        });
    }

    @GameTest(template = "automation_empty", timeoutTicks = 160)
    public static void farmCollisionAndPanelFollowAllHorizontalFacings(GameTestHelper helper) {
        verifyOrientation(helper, 0);
    }

    private static void verifyOrientation(GameTestHelper helper, int index) {
        var world = helper.getLevel();
        var center = helper.absolutePos(CENTER);
        var facings = new net.minecraft.core.Direction[]{net.minecraft.core.Direction.NORTH,
                net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.WEST};
        var front = facings[index];
        var core = center.relative(front);
        var controller = index % 2 == 0 ? CollectorFarm.CROP.get() : CollectorFarm.TREE.get();
        for (int dy=-1; dy<=1; dy++) for (int dx=-1; dx<=1; dx++) for (int dz=-1; dz<=1; dz++) {
            var pos = center.offset(dx,dy,dz);
            if (pos.equals(core) || pos.equals(center)) continue;
            world.setBlockAndUpdate(pos,CollectorFarm.CASING.get().defaultBlockState());
        }
        world.setBlockAndUpdate(core,controller.defaultBlockState().setValue(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,front));
        helper.runAfterDelay(22, () -> {
            var shape = world.getBlockState(core).getCollisionShape(world,core);
            var middle = net.minecraft.world.phys.Vec3.atCenterOf(core);
            var from = middle.relative(front,1.2);
            var to = middle.relative(front.getOpposite(),1.2);
            check(shape.clip(from,to,core)==null,"The open farm window has no invisible full block: "+front);
            check(shape.clip(from.add(0,-.30,0),to.add(0,-.30,0),core)!=null,"Visible control panel accepts clicks: "+front);
            check(world.getBlockState(center).isAir(),"The central maintenance cell stays empty");
            var corner = core.relative(front.getClockWise());
            check(world.getBlockState(corner).getCollisionShape(world,corner)!=net.minecraft.world.phys.shapes.Shapes.block(),
                    "The corner has its own formed geometry: "+front);
            world.removeBlock(core,false);
            check(world.getBlockState(corner).getCollisionShape(world,corner)==net.minecraft.world.phys.shapes.Shapes.block(),
                    "Dismantling the controller immediately restores the ordinary casing: "+front);
            if (index==3) helper.succeed();
            else verifyOrientation(helper,index+1);
        });
    }

    private record Installed(CollectorFarmMenu menu, net.minecraft.server.level.ServerPlayer owner) {}

    private static Installed assemble(GameTestHelper helper, boolean tree) {
        var world = helper.getLevel();
        var center = helper.absolutePos(CENTER);
        var controller = tree ? CollectorFarm.TREE.get() : CollectorFarm.CROP.get();
        var controllerItem = tree ? CollectorFarm.TREE_ITEM.get() : CollectorFarm.CROP_ITEM.get();
        var core = center.north();
        for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            var cell = center.offset(x, y, z);
            if (CollectorFarm.casingCell(x, y, z)) world.setBlock(cell, CollectorFarm.CASING.get().defaultBlockState(), Block.UPDATE_ALL);
            else if (!CollectorFarm.coreCell(x, y, z)) world.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        world.setBlockAndUpdate(core, controller.defaultBlockState());
        var owner = AutomationGameTests.player(helper, core);
        controller.setPlacedBy(world, core, controller.defaultBlockState(), owner, new ItemStack(controllerItem));
        var menu = (CollectorFarmMenu) ((MenuProvider) world.getBlockEntity(core)).createMenu(1, owner.getInventory(), owner);
        ItemStack seeds = new ItemStack(tree ? Items.OAK_SAPLING : Items.WHEAT_SEEDS, 8);
        menu.setCarried(seeds);
        menu.clicked(0, 0, ClickType.PICKUP, owner);
        check(menu.getCarried().getCount() == 8 && menu.getSlot(0).getItem().getCount() == 1,
                "Filter copies the plant and leaves the actual seeds on the cursor");
        menu.clicked(9, 0, ClickType.PICKUP, owner);
        check(menu.getSlot(9).getItem().getCount() == 8, "Planting stock is stored in its physical slot");
        return new Installed(menu, owner);
    }
}
