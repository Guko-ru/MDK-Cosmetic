package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.city.CityHumanoid;
import com.mdk.cosmetic.city.CityRegistry;
import com.mdk.cosmetic.city.ShardCityPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_combat_validation")
@PrefixGameTestTemplate(false)
public final class CityColossusBlinkTests {
    @GameTest(template = "automation_empty", timeoutTicks = 460)
    public static void colossusBlinksEveryTwoHundredCombatTicks(GameTestHelper test) {
        var level = test.getLevel();
        var start = test.absolutePos(new BlockPos(3, 104, 3));
        var far = start.east(24);
        for (var platform : new BlockPos[]{start, far}) {
            for (var support : BlockPos.betweenClosed(platform.offset(-4,-1,-4), platform.offset(4,-1,4))) {
                level.setBlockAndUpdate(support, Blocks.BEDROCK.defaultBlockState());
            }
        }
        var boss = CityRegistry.BOSS.get().create(level);
        boss.assign(start, null);
        boss.setPos(Vec3.atBottomCenterOf(start));
        var target = test.makeMockPlayer(GameType.SURVIVAL);
        target.setPos(Vec3.atBottomCenterOf(far));
        int[] elapsed = {0};
        // One actual entity tick per game tick. The mock and boss stay out of other concurrent tests' target selectors.
        test.onEachTick(() -> {
            int tick = ++elapsed[0];
            if (tick == 1) boss.hear(target.position(), test.makeMockPlayer(GameType.SPECTATOR));
            if (tick == 21) boss.hear(target.position(), target);
            if (tick == 221) target.setPos(Vec3.atBottomCenterOf(start));
            boss.tick();
            if (tick <= 20) {
                test.assertTrue(boss.getTarget() == null && cooldown(boss) == 200, "Sound and a spectator cannot charge the combat blink");
            } else if (tick == 219 || tick == 419) {
                test.assertTrue(cooldown(boss) == 1 && boss.distanceToSqr(target) > 9, "No early blink on combat tick 199");
            } else if (tick == 220 || tick == 420) {
                test.assertTrue(cooldown(boss) == 200 && boss.distanceToSqr(target) < 8, "Blink beside the opponent on combat tick 200");
                test.assertTrue(level.noCollision(boss,boss.getBoundingBox()) && level.getBlockState(boss.blockPosition().below()).is(Blocks.BEDROCK),
                        "The whole colossus must arrive clear of obstacles on the target platform");
                if (tick == 420) test.succeed();
            }
        });
    }

    @GameTest(template = "automation_empty")
    public static void colossusRejectsUnsafeOrForeignLanding(GameTestHelper test) {
        var level = test.getLevel();
        var feet = test.absolutePos(new BlockPos(3, 154, 3));
        var target = test.makeMockPlayer(GameType.SURVIVAL);
        var targetPos = feet.east(12);
        target.setPos(Vec3.atBottomCenterOf(targetPos));
        for (int i=0; i<3; i++) {
            var boss = CityRegistry.BOSS.get().create(level);
            boss.setPos(Vec3.atBottomCenterOf(feet));
            var home = i == 0 ? feet.west(ShardCityPiece.RADIUS - 2) : feet;
            boss.assign(home, null);
            var data = boss.saveWithoutId(new CompoundTag());
            data.putInt("BlinkCooldown", 1);
            boss.load(data);
            for (var pos : BlockPos.betweenClosed(targetPos.offset(-4,-1,-4), targetPos.offset(4,-1,4)))
                level.setBlockAndUpdate(pos, i == 1 ? Blocks.AIR.defaultBlockState() : Blocks.BEDROCK.defaultBlockState());
            if (i == 2) {
                for (var pos : BlockPos.betweenClosed(targetPos.offset(-4,0,-4), targetPos.offset(4,0,4)))
                    level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
            }
            boss.hear(target.position(),target);
            boss.tick();
            test.assertTrue(boss.distanceToSqr(target) > 64 && cooldown(boss) == 10,
                    "A boundary, missing support or flooded platform must leave the blink available for retry, case " + i);
        }
        test.succeed();
    }

    private static int cooldown(CityHumanoid boss) {
        return boss.saveWithoutId(new CompoundTag()).getInt("BlinkCooldown");
    }
}
