package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAutocraftSpire;
import com.mdk.cosmetic.CollectorAutocraftSpireBlockEntity;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class AutocraftSpireTests {
    @GameTest(template = "automation_empty")
    public static void obstructionRejectsPlacementAndBreakingPartDropsExactlyOneBlock(GameTestHelper helper) {
        var level = helper.getLevel();
        var base = helper.absolutePos(new BlockPos(4, 3, 4));
        var player = AutomationGameTests.player(helper, base.west(2));
        player.setGameMode(GameType.SURVIVAL);
        level.setBlock(base.above(2), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        check(!place(player, base), "A blocked crown rejects placement and keeps the whole spire item");
        check(level.getBlockState(base).isAir() && level.getBlockState(base.above()).isAir()
                && level.getBlockState(base.above(2)).is(Blocks.STONE), "Rejected placement leaves all three positions intact");

        level.removeBlock(base.above(2), false);
        check(place(player, base), "One real BlockItem use sets all three parts and consumes one item");
        check(part(level, base, CollectorAutocraftSpire.Part.BASE)
                && part(level, base.above(), CollectorAutocraftSpire.Part.CHAMBER)
                && part(level, base.above(2), CollectorAutocraftSpire.Part.CROWN), "Three valid spire parts");
        check(level.getBlockEntity(base) instanceof CollectorAutocraftSpireBlockEntity
                && level.getBlockEntity(base.above()) == null && level.getBlockEntity(base.above(2)) == null,
                "Only the base has a block entity");
        level.destroyBlock(base.above(), true, player);
        check(level.getBlockState(base).isAir() && level.getBlockState(base.above()).isAir()
                && level.getBlockState(base.above(2)).isAir(), "Breaking the middle removes the rest");
        long drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(base).inflate(3)).stream()
                .filter(item -> item.getItem().is(MDKCosmetic.COLLECTOR_AUTOCRAFT_SPIRE_ITEM.get()))
                .mapToInt(item -> item.getItem().getCount()).sum();
        check(drops == 1, "Breaking any tier drops one item for the whole spire");
        helper.succeed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 100)
    public static void connectedSpirePositionsAndPulseFollowTheMeteoriteFaces(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(6, 7, 6));
        var base = center.below(2);
        CinderGameTests.shell(level, center);
        var player = AutomationGameTests.player(helper, base.north(4));
        player.setGameMode(GameType.SURVIVAL);
        helper.runAfterDelay(32, () -> {
            var memory = (CollectorMemoryCoreBlockEntity) level.getBlockEntity(base);
            memory.resonance().updatePower();
            check(memory.automationReady(), "Meteor test fixture has a live phase-two memory");
            check(place(player, base.east(5)) && place(player, base.south(5))
                    && place(player, base.north(5)), "Two side towers and one at the entrance are physically present");
            check(!CollectorAutocraftSpire.ready(memory), "Front never substitutes for the third non-front spire");
            check(place(player, base.west(5)), "Third correct spire places at the same floor height");
            check(CollectorAutocraftSpire.ready(memory), "Three non-front spires stand beyond two clear blocks");
            var input = Collections.nCopies(27, new ItemStack(Items.ENDER_EYE));
            CollectorAutocraftSpire.craft(memory, input);
            for (var side : List.of(Direction.EAST, Direction.SOUTH, Direction.WEST)) {
                var spire = (CollectorAutocraftSpireBlockEntity) level.getBlockEntity(base.relative(side, 5));
                check(base.equals(spire.core()) && spire.start() == level.getGameTime()
                        && spire.item(4).is(Items.ENDER_EYE)
                        && spire.getBlockState().getValue(CollectorAutocraftSpire.ACTIVE), "Linked beam carries the visual ingredient");
            }
            var entrance = (CollectorAutocraftSpireBlockEntity) level.getBlockEntity(base.north(5));
            check(entrance.core() == null && entrance.start() == -1, "No beam on the entrance side");
            CollectorAutocraftSpire.cancel(memory);
            var linked = (CollectorAutocraftSpireBlockEntity) level.getBlockEntity(base.east(5));
            check(base.equals(linked.core()) && linked.start() == -1 && linked.item(4).isEmpty()
                    && linked.getBlockState().getValue(CollectorAutocraftSpire.ACTIVE), "Cancel clears the beam and preserves the connection");
            CollectorAutocraftSpire.craft(memory, input);
            var shell = center.east(2);
            level.removeBlock(shell, false);
            check(!CollectorAutocraftSpire.ready(memory), "Removing a meteor face disables automatic meteor crafting");
            helper.runAfterDelay(19, () -> {
                var spire = (CollectorAutocraftSpireBlockEntity) level.getBlockEntity(base.east(5));
                check(spire.core() == null && !spire.getBlockState().getValue(CollectorAutocraftSpire.ACTIVE),
                        "Disconnect extinguishes the spire and clears its cast");
                helper.succeed();
            });
        });
    }

    private static boolean part(ServerLevel level, BlockPos pos, CollectorAutocraftSpire.Part part) {
        var state = level.getBlockState(pos);
        return state.is(MDKCosmetic.COLLECTOR_AUTOCRAFT_SPIRE.get()) && state.getValue(CollectorAutocraftSpire.PART) == part;
    }

    private static boolean place(ServerPlayer player, BlockPos base) {
        if (player.serverLevel().getBlockState(base.below()).isAir()) {
            player.serverLevel().setBlock(base.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        var stack = new ItemStack(MDKCosmetic.COLLECTOR_AUTOCRAFT_SPIRE_ITEM.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(base), Direction.UP, base.below(), false);
        var result = stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        check(result.consumesAction() == stack.isEmpty(), "One stack item is consumed only on a successful placement");
        return result.consumesAction();
    }
}
