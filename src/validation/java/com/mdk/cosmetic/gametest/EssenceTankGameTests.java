package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceTank;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_industry_validation")
@PrefixGameTestTemplate(false)
public final class EssenceTankGameTests {
    @GameTest(template = "automation_empty", timeoutTicks = 80)
    public static void sealsGlassAndConservesContentsWhenOpened(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        BlockPos corner = test.absolutePos(new BlockPos(3, 2, 5));
        var section = CollectorEssenceIndustry.TANK.get().defaultBlockState();
        level.setBlockAndUpdate(corner, section);
        require(section.getCollisionShape(level, corner).bounds().equals(new AABB(0, 0, 0, 1, 1, 1)),
                "An individual section fills a whole cube");
        require(lookup(level, corner) == null, "One section does not assemble a tank");
        for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) {
            level.setBlockAndUpdate(corner.offset(x, 0, z), section);
        }
        var tank = lookup(level, corner);
        require(tank != null && tank.formed(), "Six base sections assemble a tank");
        var glass = corner.offset(1, 1, 0);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) {
            BlockPos upper = corner.offset(x, 1, z);
            var state = level.getBlockState(upper);
            require(CollectorEssenceIndustry.isTankPart(state) && state.getCollisionShape(level, upper).bounds()
                    .equals(new AABB(0, 0, 0, 1, 1, 1)), "Every upper glass cell has collision");
            require(lookup(level, upper) == tank, "Every upper glass cell resolves to the same tank");
        }
        Vec3 impact = Vec3.atCenterOf(glass);
        var hit = level.clip(new ClipContext(impact.add(0, 0, -1.25), impact, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, CollisionContext.empty()));
        require(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(glass), "Raycast stops at the glass wall");

        Set<BlockPos> captured = new HashSet<>(Set.of(glass));
        invoke("includeCompleteTanks", new Class<?>[]{ServerLevel.class, Set.class}, null, level, captured);
        require(captured.size() == 12, "Ship assembly includes all twelve cells from one glass part");

        require((boolean) invoke("add", new Class<?>[]{String.class, long.class}, tank, "edelweiss", 1500L),
                "The tank accepts an essence");
        level.destroyBlock(glass, true);
        require(level.getBlockState(glass.below()).isAir() && level.getBlockState(corner.above()).isAir()
                && !tank.formed() && tank.amount() == 1500L, "Breaking the glass dismantles the shell without losing contents");
        level.setBlockAndUpdate(glass.below(), section);
        require(lookup(level, glass.below()) == tank && lookup(level, glass) == tank && tank.amount() == 1500L,
                "Repairing the shell restores access to the same contents");
        level.destroyBlock(corner, true);
        var sealed = level.getEntitiesOfClass(ItemEntity.class, new AABB(corner).inflate(3),
                item -> item.getItem().is(CollectorEssenceIndustry.VESSEL.get()));
        require(sealed.size() == 1, "Removing the anchor releases one recovery vessel");
        var item = sealed.getFirst().getItem();
        require("edelweiss".equals(invoke("vesselId", new Class<?>[]{ItemStack.class}, null, item))
                && (long) invoke("vesselAmount", new Class<?>[]{ItemStack.class}, null, item) == 1500L,
                "The sealed vessel preserves all of the liquid");

        BlockPos rotatedCorner = test.absolutePos(new BlockPos(9, 2, 6));
        var rotatedSection = section.rotate(Rotation.CLOCKWISE_90);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) {
            level.setBlockAndUpdate(rotatedCorner.offset(-z, 0, x), rotatedSection);
        }
        var rotated = lookup(level, rotatedCorner);
        require(rotated != null && rotated.getBlockPos().equals(rotatedCorner)
                && rotated.farCorner().equals(rotatedCorner.offset(-1, 0, 2))
                && lookup(level, rotated.farCorner().above()) == rotated,
                "A quarter turn preserves the physical shell and its anchor");
        test.succeed();
    }

    private static CollectorEssenceTank lookup(ServerLevel level, BlockPos pos) {
        return (CollectorEssenceTank) invoke("at", new Class<?>[]{ServerLevel.class, BlockPos.class}, null, level, pos);
    }

    private static Object invoke(String name, Class<?>[] params, Object target, Object... values) {
        try {
            var method = CollectorEssenceTank.class.getDeclaredMethod(name, params);
            method.setAccessible(true);
            return method.invoke(target, values);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
