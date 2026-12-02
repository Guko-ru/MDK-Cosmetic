package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorGeologyBlockEntity;
import com.mdk.cosmetic.CollectorGeologyMenu;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.OreCrushing;
import com.mdk.cosmetic.platform.FarmAutomationActor;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;

@GameTestHolder("mdkcosmetic_validation")
public final class ForgeRelease42Tests {
    @GameTest(template = "mdkcosmetic_validation:empty")
    public static void nativeOreDrops(GameTestHelper game) {
        var level = game.getLevel();
        var pos = game.absolutePos(BlockPos.ZERO);
        require(!OreCrushing.accepts(new ItemStack(Items.CHEST)), "Reject ordinary blocks");
        require(OreCrushing.accepts(new ItemStack(Items.DIAMOND_ORE)), "Recognize Forge diamond ore tags");
        for (var ore : CollectorGeology.Ore.values()) {
            var products = OreCrushing.crush(level, pos, new ItemStack(ore.block()));
            require(products.stream().anyMatch(stack -> stack.is(ore.raw())), "Drops for " + ore.id);
        }
        game.succeed();
    }

    @GameTest(template = "mdkcosmetic_validation:empty", timeoutTicks = 220)
    public static void crusherUsesShardAndExposesNativeAutomation(GameTestHelper game) {
        var level = game.getLevel();
        var pos = game.absolutePos(new BlockPos(6, 3, 6));
        var center = pos.south();
        for (var at : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            var block = at.equals(center) ? Blocks.AIR : at.equals(pos)
                    ? CollectorGeology.CRUSHER.get() : CollectorGeology.CASING.get();
            level.setBlockAndUpdate(at, block.defaultBlockState());
        }
        require(level.getBlockEntity(pos) instanceof CollectorGeologyBlockEntity, "Registered Forge block entity");
        var crusher = (CollectorGeologyBlockEntity) level.getBlockEntity(pos);
        var owner = FarmAutomationActor.get(level, new GameProfile(UUID.randomUUID(), "ForgeIndustries"));
        owner.setPos(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        var menu = (CollectorGeologyMenu) crusher.createMenu(1, owner.getInventory(), owner);
        require(menu != null && menu.clickMenuButton(owner, 0), "Owner starts the machine from its menu");
        require(crusher.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).isPresent(), "Expose Forge inventory capability");
        crusher.setItem(0, new ItemStack(Items.DIAMOND_ORE));
        game.startSequence()
                .thenExecuteAfter(22, () -> {
                    require(crusher.getItem(0).is(Items.DIAMOND_ORE) && crusher.getItem(2).isEmpty(),
                            "The isolated machine waits without consuming ore");
                    crusher.setItem(1, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
                })
                .thenWaitUntil(() -> require(crusher.getItem(2).is(Items.DIAMOND), "Fortune product reaches output"))
                .thenExecute(() -> require(crusher.getItem(0).isEmpty() && crusher.getItem(1).isEmpty()
                        && menu.fuelSeconds() > 580, "One shard funds a ten-minute cycle"))
                .thenSucceed();
    }

    private static void require(boolean condition, String description) {
        if (!condition) throw new GameTestAssertException(description);
    }
}
