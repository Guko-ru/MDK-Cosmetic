package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.progression.TraderContract;
import com.mdk.cosmetic.progression.MindShard;
import com.mdk.cosmetic.progression.VoidIslands;
import com.mdk.cosmetic.progression.VoidTrader;
import java.lang.reflect.Method;
import net.minecraft.server.level.ServerPlayer;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class TraderContractGameTests {
    @GameTest(template = "empty")
    public static void onlyAnotherIslandCompletesPersonalContractAndUnlockSurvivesReload(GameTestHelper test) throws ReflectiveOperationException {
        Method accept = tradingAction("accept"), defeat = tradingAction("defeat"), stage = tradingAction("stage"), unlock = tradingAction("unlock");
        ServerLevel level = test.getLevel();
        var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "pact-patron"));
        var guest = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "pact-guest"));
        var site = test.absolutePos(new BlockPos(2, 6, 2));
        var issuer = trader(level, site);
        var neighbor = trader(level, site);
        var rival = trader(level, site.east(64));

        accept.invoke(null, player, issuer);
        defeat.invoke(null, player, issuer);
        defeat.invoke(null, player, neighbor);
        test.assertTrue(stage.invoke(null, player, issuer) == TraderContract.Stage.HUNT,
                "The issuer and other residents of the issuer's island cannot complete the assignment");
        test.assertTrue(stage.invoke(null, guest, issuer) == TraderContract.Stage.OFFER,
                "A second player has an independent contract");
        defeat.invoke(null, player, rival);
        test.assertTrue(stage.invoke(null, player, rival) == TraderContract.Stage.REPLACE,
                "Visiting another merchant cannot redeem the assignment");
        test.assertTrue(stage.invoke(null, player, issuer) == TraderContract.Stage.RETURN,
                "Another island's resident counts for the original issuer");

        var snapshot = player.saveWithoutId(new CompoundTag());
        var restored = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "pact-restored"));
        restored.load(snapshot);
        var reloadedIssuer = VoidIslands.TRADER.get().create(level);
        reloadedIssuer.load(issuer.saveWithoutId(new CompoundTag()));
        test.assertTrue(stage.invoke(null, restored, reloadedIssuer) == TraderContract.Stage.RETURN,
                "Reloading the player and merchant preserves the issuer's identity and completed kill");

        unlock.invoke(null, restored, reloadedIssuer);
        accept.invoke(null, restored, rival);
        test.assertTrue(stage.invoke(null, restored, reloadedIssuer) == TraderContract.Stage.OPEN
                && stage.invoke(null, restored, rival) == TraderContract.Stage.HUNT,
                "A new contract keeps the previous merchant available to this player");
        test.assertTrue(stage.invoke(null, guest, reloadedIssuer) == TraderContract.Stage.OFFER,
                "The guest's access is still independent after the exchange");
        test.succeed();
    }

    private static VoidTrader trader(ServerLevel level, BlockPos island) {
        var trader = VoidIslands.TRADER.get().create(level);
        trader.establishIsland(island.below(), island);
        return trader;
    }

    @GameTest(template = "empty")
    public static void separateBoltsOfOneVolleyDamageOnlyTheMarkedPlayer(GameTestHelper test) throws ReflectiveOperationException {
        var level = test.getLevel();
        var source = trader(level, test.absolutePos(new BlockPos(2, 2, 2)));
        var target = CombatPlayerFactory.create(level);
        var witness = CombatPlayerFactory.create(level);
        target.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var grace = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
        grace.setAccessible(true);
        grace.setInt(target, 0);
        var projectile = MindShard.class.getDeclaredConstructor(VoidTrader.class, net.minecraft.world.entity.LivingEntity.class);
        projectile.setAccessible(true);
        var strike = MindShard.class.getDeclaredMethod("onHitEntity", net.minecraft.world.phys.EntityHitResult.class);
        strike.setAccessible(true);
        float before = target.getHealth();
        float bystanderHealth = witness.getHealth();
        for (int i = 1; i <= 3; i++) {
            var bolt = projectile.newInstance(source, target);
            strike.invoke(bolt, new net.minecraft.world.phys.EntityHitResult(witness));
            strike.invoke(bolt, new net.minecraft.world.phys.EntityHitResult(target));
            test.assertTrue(target.getHealth() == before - 2 * i, "Every bolt deals two points on the same tick");
        }
        test.assertTrue(witness.getHealth() == bystanderHealth && witness.getActiveEffects().isEmpty(), "A bystander receives no hit or status");
        test.assertTrue(target.getEffect(net.minecraft.world.effect.MobEffects.BLINDNESS).getDuration() == 100
                && target.getEffect(net.minecraft.world.effect.MobEffects.WITHER).getDuration() == 100, "Both hostile effects last five seconds");
        test.succeed();
    }

    private static Method tradingAction(String name) throws NoSuchMethodException {
        Method method = TraderContract.class.getDeclaredMethod(name, ServerPlayer.class, VoidTrader.class);
        method.setAccessible(true);
        return method;
    }

    private TraderContractGameTests() {}
}

