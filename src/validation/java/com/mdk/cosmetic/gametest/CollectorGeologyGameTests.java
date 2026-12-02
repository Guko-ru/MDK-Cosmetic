package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorGeologyBlockEntity;
import com.mdk.cosmetic.CollectorGeologyMenu;
import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_industry_validation")
@PrefixGameTestTemplate(false)
public final class CollectorGeologyGameTests {
    @GameTest(template = "automation_empty", timeoutTicks = 240)
    public static void generatorChargesOneShardAndChangesCobbleIntoDiorite(GameTestHelper game) {
        var world = game.getLevel();
        var at = game.absolutePos(new BlockPos(6, 3, 6));
        var generator = machine(game, at, false);
        var owner = AutomationGameTests.player(game, at);
        var menu = (CollectorGeologyMenu) generator.createMenu(1, owner.getInventory(), owner);
        generator.setItem(1, new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 2));
        require(menu.clickMenuButton(owner, 0), "The owner starts the generator");
        game.startSequence()
                .thenWaitUntil(() -> require(generator.getItem(2).is(Items.COBBLESTONE), "Generate one cobblestone"))
                .thenExecute(() -> {
                    require(generator.getItem(1).getCount() == 1 && menu.fuelSeconds() > 580, "One shard buys ten working minutes");
                    require(!menu.clickMenuButton(owner, 18), "Diorite is locked at tier one");
                    owner.getInventory().setItem(8, new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 8));
                    require(menu.clickMenuButton(owner, 1) && menu.tier() == 2, "Eight shards unlock tier two");
                    require(owner.getInventory().getItem(8).isEmpty(), "Upgrade pays once out of the player's inventory");
                    generator.setItem(0, generator.removeItem(2, 1));
                    require(menu.clickMenuButton(owner, 18), "Diorite becomes configurable");
                })
                .thenWaitUntil(() -> require(generator.getItem(2).is(Items.DIORITE), "Diorite is produced"))
                .thenExecute(() -> {
                    require(generator.getItem(0).isEmpty() && generator.getItem(1).getCount() == 1, "Diorite consumes one cobble, reusing the same fuel");
                    require(generator.saveWithoutMetadata(world.registryAccess()).getInt("Tier") == 2, "Upgrade persists");
                })
                .thenSucceed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 260)
    public static void compressionWaitsForCompatibleTankAndConservesInput(GameTestHelper game) {
        var world = game.getLevel();
        var at = game.absolutePos(new BlockPos(6, 3, 6));
        var compressor = machine(game, at, true);
        var owner = AutomationGameTests.player(game, at);
        var menu = (CollectorGeologyMenu) compressor.createMenu(1, owner.getInventory(), owner);
        var ore = CollectorGeology.Ore.MALACHITE;
        compressor.setItem(0, new ItemStack(ore.raw()));
        compressor.setItem(1, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
        require(menu.clickMenuButton(owner, 0), "The owner starts the compressor");
        var pipe = at.east(2);
        var tank = pipe.east();
        game.startSequence()
                .thenWaitUntil(() -> require(menu.status() == 4, "Compressor waits for a compatible tank"))
                .thenExecute(() -> {
                    require(compressor.getItem(0).is(ore.raw()) && !compressor.getItem(1).isEmpty(), "Waiting keeps the ore and shard");
                    world.setBlockAndUpdate(pipe, CollectorEssenceIndustry.PIPE.get().defaultBlockState());
                    for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) {
                        var pos = tank.offset(x, 0, z);
                        world.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
                        world.setBlockAndUpdate(pos, CollectorEssenceIndustry.TANK.get().defaultBlockState());
                    }
                })
                .thenWaitUntil(() -> require(world.getBlockEntity(tank) instanceof CollectorEssenceTank be
                        && be.liquid().equals(ore.liquid()) && be.amount() == 250, "The tank receives one complete dose"))
                .thenExecute(() -> require(compressor.getItem(0).isEmpty() && compressor.getItem(1).isEmpty(),
                        "Exactly one ore and one shard started the first dose"))
                .thenSucceed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 150)
    public static void linkedGeologyHidesFuelWhilePausedAndRecoversAfterDisconnect(GameTestHelper game) {
        AutomationGameTests.machine(game, core -> {
            var world = game.getLevel();
            var owner = AutomationGameTests.player(game, core.getBlockPos());
            core.access().placedBy(owner);
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));
            IndustryIntegrationGameTests.click(owner, core.getBlockPos());
            var center = core.getBlockPos().east(10);
            IndustryIntegrationGameTests.mixer(world, center);
            IndustryIntegrationGameTests.click(owner, center);

            var generator = machine(game, center.east(7).north(), false);
            var compressor = machine(game, center.south(7), true);
            var pipeline = CollectorEssenceIndustry.PIPE.get().defaultBlockState();
            for (int distance = 3; distance < 6; distance++) world.setBlockAndUpdate(center.east(distance), pipeline);
            for (int distance = 3; distance < 7; distance++) world.setBlockAndUpdate(center.south(distance), pipeline);
            var generatorMenu = (CollectorGeologyMenu) generator.createMenu(5, owner.getInventory(), owner);
            var compressorMenu = (CollectorGeologyMenu) compressor.createMenu(6, owner.getInventory(), owner);
            int fuel = CollectorGeologyMenu.FUEL;
            var shard = new ItemStack(MDKCosmetic.POWER_ESSENCE.get());

            game.startSequence()
                    .thenWaitUntil(() -> {
                        require(generatorMenu.powered() && compressorMenu.powered(), "Both paused machines resolve the linked power source");
                        require(!generatorMenu.enabled() && !compressorMenu.enabled() && compressor.getItem(0).isEmpty(),
                                "Power is visible while paused and without ore");
                        require(!generatorMenu.getSlot(fuel).isActive() && !compressorMenu.getSlot(fuel).isActive()
                                && !generator.canPlaceItemThroughFace(fuel, shard, Direction.UP),
                                "Linked machines hide the shard slot and refuse hopper fuel");
                    })
                    .thenExecute(() -> world.setBlockAndUpdate(center.east(4), Blocks.AIR.defaultBlockState()))
                    .thenWaitUntil(() -> require(!generatorMenu.powered() && compressorMenu.powered()
                            && generatorMenu.getSlot(fuel).isActive() && generator.canPlaceItemThroughFace(fuel, shard, Direction.UP),
                            "Cutting one route restores only its standalone fuel slot"))
                    .thenExecute(() -> {
                        generatorMenu.removed(owner);
                        compressorMenu.removed(owner);
                    })
                    .thenSucceed();
        });
    }

    static CollectorGeologyBlockEntity machine(GameTestHelper game, BlockPos controller, boolean compressor) {
        var world = game.getLevel();
        var center = controller.south();
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            var pos = center.offset(x, y, z);
            var block = pos.equals(center) ? Blocks.AIR : pos.equals(controller) ? (compressor
                    ? CollectorGeology.COMPRESSOR.get() : CollectorGeology.GENERATOR.get()) : CollectorGeology.CASING.get();
            world.setBlockAndUpdate(pos, block.defaultBlockState());
        }
        return (CollectorGeologyBlockEntity) world.getBlockEntity(controller);
    }

    private static void require(boolean condition, String description) {
        if (!condition) throw new GameTestAssertException(description);
    }
}
