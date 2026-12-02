package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.combat.DualCombat;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.Map;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import org.slf4j.LoggerFactory;

final class GroundCombatLanCheck {
    private static final BlockPos TARGET = new BlockPos(10, 159, 11);

    static boolean run(LegacyClientContext ctx) {
        return LanClientFixture.runIfRequested(ctx, "MDK_GROUND_ORBIT_LAN", "expressionsClient",
                "ground-orbit", "GroundPeer", server -> {}, GroundCombatLanCheck::host, GroundCombatLanCheck::guest);
    }

    private static void host(LegacyClientContext ctx, LegacyClientContext.Server server, LanClientFixture f) {
        ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        server.runOnServer(s -> {
            var owner = s.getPlayerList().getPlayerByName(f.read("host"));
            for (var pos : BlockPos.betweenClosed(8, 159, 9, 14, 159, 14)) {
                s.overworld().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            }
            owner.connection.teleport(10.5, 160, 10.5, 0, 59);
            s.getPlayerList().getPlayerByName("GroundPeer").connection.teleport(12.5, 160, 12.5, 135, 10);
        });
        for (var mode : new GameType[]{GameType.SURVIVAL, GameType.CREATIVE}) {
            server.runOnServer(s -> {
                var owner = s.getPlayerList().getPlayerByName(f.read("host"));
                owner.setGameMode(mode);
                s.overworld().setBlockAndUpdate(TARGET, Blocks.OAK_PLANKS.defaultBlockState());
                owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
                owner.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_SWORD));
            });
            f.await(ctx, "two weapons aiming at planks in " + mode, mc -> {
                mc.player.setYRot(0);
                mc.player.setXRot(59);
                mc.gameRenderer.pick(1);
                return mc.gameMode.getPlayerMode() == mode && DualCombat.equipped(mc.player)
                        && mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(TARGET)
                        && mc.level.getBlockState(TARGET).is(Blocks.OAK_PLANKS);
            });
            ctx.waitTicks(28);
            DualCombatLanTest.click(ctx, false);
            holdMining(ctx, 15);
            checkState(server, f, 2);
            DualCombatLanTest.click(ctx, false);
            ctx.waitTicks(6);
            checkState(server, f, 4);
            DualCombatLanTest.click(ctx, false);
            ctx.waitTicks(3);
            checkState(server, f, 8);
            f.await(ctx, "remote WHEEL over intact planks in " + mode, mc -> f.has("wheel-" + mode));
            server.runOnServer(s -> s.getPlayerList().getPlayerByName(f.read("host"))
                    .setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY));
            f.await(ctx, "single axe for control", mc -> {
                mc.gameRenderer.pick(1);
                return mc.player.getOffhandItem().isEmpty() && mc.hitResult instanceof BlockHitResult hit
                        && hit.getBlockPos().equals(TARGET);
            });
            DualCombatLanTest.click(ctx, false);
            try {
                f.await(ctx, "mining the same planks with only an axe in " + mode, mc -> {
                    mc.setWindowActive(true);
                    mc.mouseHandler.grabMouse();
                    mc.options.keyAttack.setDown(true);
                    return mc.level.isEmptyBlock(TARGET);
                });
            } finally { ctx.runOnClient(mc -> mc.options.keyAttack.setDown(false)); }
            f.await(ctx, "server replicated the mined planks in " + mode, mc -> f.has("mined-" + mode));
            server.runOnServer(s -> {
                if (!s.overworld().isEmptyBlock(TARGET)) throw new AssertionError("Single axe couldn't harvest planks in " + mode);
            });
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_GROUND_COMBAT_OK mode={} main=iron_axe off=iron_sword held=15 sequence=2,4,8 remote=wheel singleAxeMines=true", mode);
        }
        OrbitFacingLanCheck.host(ctx, server, f);
        SwordTierViews.host(ctx, server, f);
    }

    private static void holdMining(LegacyClientContext ctx, int ticks) {
        ctx.runOnClient(mc -> {
            mc.setWindowActive(true);
            mc.mouseHandler.grabMouse();
            mc.options.keyAttack.setDown(true);
        });
        try {
            ctx.waitTicks(ticks);
        } finally { ctx.runOnClient(mc -> mc.options.keyAttack.setDown(false)); }
    }

    private static void checkState(LegacyClientContext.Server server, LanClientFixture f, int expected) {
        server.runOnServer(s -> {
            ServerPlayer player = s.getPlayerList().getPlayerByName(f.read("host"));
            try {
                var field = DualCombat.class.getDeclaredField("CHAINS");
                field.setAccessible(true);
                var chain = ((Map<?,?>)field.get(null)).get(player);
                if (chain == null) throw new AssertionError("Server received no dual attack over block");
                var sequence = chain.getClass().getDeclaredField("sequence");
                sequence.setAccessible(true);
                if (sequence.getInt(chain) != expected || !s.overworld().getBlockState(TARGET).is(Blocks.OAK_PLANKS)) {
                    throw new AssertionError("Expected intact planks at sequence " + expected + ", got "
                            + s.overworld().getBlockState(TARGET) + " at " + sequence.getInt(chain));
                }
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
    }

    private static void guest(LegacyClientContext ctx, LanClientFixture f) {
        for (var mode : new GameType[]{GameType.SURVIVAL, GameType.CREATIVE}) {
            f.await(ctx, "watch ground finisher " + mode, mc -> {
                var actor = mc.level.players().stream().filter(p -> p != mc.player).findFirst().orElse(null);
                var action = BodyContextLanTest.action(actor, .5f);
                return action != null && action.id().equals("combat/dual/wheel")
                        && mc.level.getBlockState(TARGET).is(Blocks.OAK_PLANKS);
            });
            f.signal("wheel-" + mode);
            f.await(ctx, "single axe mines the same planks " + mode, mc -> mc.level.isEmptyBlock(TARGET));
            f.signal("mined-" + mode);
        }
        OrbitFacingLanCheck.guest(ctx, f);
        SwordTierViews.guest(ctx, f);
    }
}
