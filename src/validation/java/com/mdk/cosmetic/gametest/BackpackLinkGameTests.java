package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorBackpackData;
import com.mdk.cosmetic.CollectorMemoryAccess;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorMemoryStructure;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_industry_validation")
@PrefixGameTestTemplate(false)
public final class BackpackLinkGameTests {
    @GameTest(template = "empty", timeoutTicks = 70)
    public static void actualBackpackInteractionBindsTheCompletedMachine(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(2, 5, 2));
        var corePos = CollectorMemoryStructure.memoryCorePos(center);
        MachineGameTests.build(level, center, true);

        var owner = CombatPlayerFactory.create(level, UUID.randomUUID(), "MemoryOwner");
        var outsider = CombatPlayerFactory.create(level, UUID.randomUUID(), "Visitor");
        owner.setGameMode(GameType.SURVIVAL);
        outsider.setGameMode(GameType.SURVIVAL);
        MachineGameTests.gear(owner, 3);
        owner.setPos(Vec3.atBottomCenterOf(corePos.north(2).below()));
        outsider.setPos(Vec3.atBottomCenterOf(corePos.south(2).below()));

        helper.runAfterDelay(20, () -> {
            var ownerPack = prepareBackpack(owner, new ItemStack(Items.DIAMOND, 11));
            var scriptCore = (CollectorMemoryCoreBlockEntity) level.getBlockEntity(corePos);
            helper.assertTrue(CollectorMemoryStructure.ready(level, center), "Fixture forms a complete memory machine");
            helper.assertTrue(scriptCore.resonance().owner() == null, "Direct block placement skips item ownership");
            helper.assertTrue(interact(owner, corePos, Direction.DOWN) == InteractionResult.FAIL
                            && !CollectorBackpackData.linked(ownerPack) && owner.getOffhandItem().getCount() == 1,
                    "A structure assembled with setBlock but never owned denies the backpack without spending the key");

            level.setBlockAndUpdate(corePos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(corePos.below(), Blocks.STONE.defaultBlockState());
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MDKCosmetic.COLLECTOR_MEMORY_CORE_ITEM.get()));
            helper.assertTrue(interact(owner, corePos.below(), Direction.UP).consumesAction(),
                    "Owner places the core item through the actual block interaction");
            var core = (CollectorMemoryCoreBlockEntity) level.getBlockEntity(corePos);
            helper.assertTrue(core != null && core.access().isOwner(owner), "Core placement assigns ownership to the placer");
            helper.assertTrue(core.resonance().dominant() == 0xFFAA00, "T3 equipment supplies gold resonance");

            helper.runAfterDelay(20, () -> {
                helper.assertTrue(CollectorMemoryStructure.ready(level, center), "Replaced core completes the memory again");
                var visitorPack = prepareBackpack(outsider, new ItemStack(Items.EMERALD, 7));
                helper.assertTrue(!core.access().permits(outsider, CollectorMemoryAccess.STORAGE)
                                && interact(outsider, corePos, Direction.DOWN) == InteractionResult.FAIL,
                        "Another player cannot link to a private core");
                helper.assertTrue(!CollectorBackpackData.linked(visitorPack) && outsider.getOffhandItem().getCount() == 1
                                && core.types() == 0,
                        "Denied link preserves the outsider's key and cannot deposit their storage");

                owner.setItemInHand(InteractionHand.MAIN_HAND, ownerPack);
                helper.assertTrue(interact(owner, corePos, Direction.DOWN).consumesAction(), "Owner links backpack with the off-hand key");
                helper.assertTrue(CollectorBackpackData.linked(ownerPack)
                                && owner.getOffhandItem().is(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()),
                        "Survival linking updates the held backpack and preserves the reusable Heart");
                helper.assertTrue(CollectorBackpackData.accessibleCore(ownerPack, owner) == core
                                && core.types() == 1 && core.view(0).is(Items.DIAMOND) && core.countAt(0) == 11
                                && CollectorBackpackData.items(ownerPack, level.registryAccess()).stream().allMatch(ItemStack::isEmpty),
                        "Link references the actual core and moves every stored item exactly once");
                helper.succeed();
            });
        });
    }

    private static ItemStack prepareBackpack(ServerPlayer player, ItemStack cargo) {
        ItemStack backpack = new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get());
        CollectorBackpackData.saveItems(backpack, List.of(cargo), player.registryAccess());
        player.setItemInHand(InteractionHand.MAIN_HAND, backpack);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));
        return backpack;
    }

    private static InteractionResult interact(ServerPlayer player, BlockPos block, Direction face) {
        Vec3 hitPoint = Vec3.atCenterOf(block).relative(face, .5);
        var hit = new BlockHitResult(hitPoint, face, block, false);
        return player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }
}
