package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.city.CityHumanoid;
import com.mdk.cosmetic.city.CityRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class CityCombatTests {
    @GameTest(template = "empty")
    public static void guardExpirySurvivesReloadAndBossResistsFire(GameTestHelper h) {
        var level = h.getLevel();
        var boss = CityRegistry.BOSS.get().create(level);
        var guard = CityRegistry.GUARD.get().create(level);
        h.assertTrue(boss != null && guard != null, "Both city enemies must create");
        h.assertTrue(boss.fireImmune() && !guard.fireImmune(), "Only the colossus must be fireproof");
        h.assertTrue(!boss.hurt(level.damageSources().inFire(), 20) && !boss.hurt(level.damageSources().lava(), 20)
                && boss.getHealth() == 200, "Fire and lava must not harm the colossus");

        guard.equip();
        var state = guard.saveWithoutId(new CompoundTag());
        long now = level.getGameTime();
        h.assertTrue(state.getLong("GuardExpiresAt") == now + 1200, "The guard must expire in one minute");
        state.putLong("GuardExpiresAt", now + 2);
        var restored = CityRegistry.GUARD.get().create(level);
        h.assertTrue(restored != null, "The guard must be restorable");
        restored.load(state);
        restored.setPos(h.absolutePos(new BlockPos(3, 5, 3)).getCenter());
        h.assertTrue(level.addFreshEntity(restored), "The restored guard must be added");
        h.runAfterDelay(5, () -> {
            h.assertTrue(restored.isRemoved(), "The elapsed saved deadline must remove the guard");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void blockedColossusSpinsAndBreaksSurroundings(GameTestHelper h) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(3, 148, 3));
        for (int x = -4; x <= 8; x++) for (int z = -4; z <= 4; z++) {
            level.setBlockAndUpdate(center.offset(x, -1, z), Blocks.STONE.defaultBlockState());
        }
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            if (Math.abs(x) != 2 && Math.abs(z) != 2) continue;
            for (int y = 0; y < 4; y++) level.setBlockAndUpdate(center.offset(x, y, z), Blocks.TUFF.defaultBlockState());
        }
        var boss = CityRegistry.BOSS.get().create(level);
        h.assertTrue(boss != null, "The colossus must create");
        boss.setPos(center.getX() + .5, center.getY(), center.getZ() + .5);
        h.assertTrue(level.addFreshEntity(boss), "The colossus must spawn");
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(center.getX() + 6.5, center.getY(), center.getZ() + .5);
        boss.hear(player.position(), player);
        h.succeedWhen(() -> {
            h.assertTrue(boss.action() == CityHumanoid.SPIN, "An aggroed colossus pinned in place must spin");
            boolean damagedWalls = BlockPos.betweenClosedStream(center.offset(-2, 0, -2), center.offset(2, 3, 2))
                    .filter(p -> Math.abs(p.getX() - center.getX()) == 2 || Math.abs(p.getZ() - center.getZ()) == 2)
                    .anyMatch(p -> level.getBlockState(p).isAir());
            h.assertTrue(damagedWalls, "The spin must break blocks surrounding the colossus");
            boss.discard();
        });
    }
}
