package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

public final class SwordTierViews {
    private static final int[][] PAIRS = {{1, 2}, {3, 4}, {4, 0}, {4, 3}};
    private static final float[][] COLORS = {{.19f,.89f,1}, {.72f,.27f,1}, {1,.82f,.33f}, {1,.23f,.06f}};
    private static final List<Vec3> MOTES = new ArrayList<>();
    private static int expectedMote;

    static void host(LegacyClientContext ctx, LegacyClientContext.Server server, LanClientFixture f) {
        server.runOnServer(s -> {
            var world = s.overworld();
            var owner = s.getPlayerList().getPlayerByName(f.read("host"));
            var observer = s.getPlayerList().getPlayerByName("GroundPeer");
            var top = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 32, 32);
            for (var p : BlockPos.betweenClosed(27, top, 26, 37, top, 38)) {
                world.setBlockAndUpdate(p, p.getX() == 27 || p.getX() == 37 || p.getZ() == 26 || p.getZ() == 38
                        ? Blocks.ANDESITE.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState());
            }
            owner.connection.teleport(32.5, top + 1, 32.5, 0, 0);
            observer.setGameMode(GameType.SPECTATOR);
            observer.connection.teleport(31.36, top + 1, 36.05, -162.2f, 12.6f);
        });
        ctx.runOnClient(mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = true;
            mc.gui.getChat().clearMessages(true);
        });
        for (int[] pair : PAIRS) {
            int main = pair[0], off = pair[1];
            String label = "t" + main + (off == 0 ? "-single" : "-t" + off);
            server.runOnServer(s -> {
                var owner = s.getPlayerList().getPlayerByName(f.read("host"));
                owner.setItemInHand(InteractionHand.MAIN_HAND, CollectorSwordProgress.create(main));
                owner.setItemInHand(InteractionHand.OFF_HAND, off == 0 ? ItemStack.EMPTY : CollectorSwordProgress.create(off));
            });
            f.await(ctx, "held tiers on local player " + label, mc -> ready(mc.player, main, off)
                    && mc.player.onGround() && Math.abs(mc.player.getYRot()) < .1f);
            ctx.runOnClient(mc -> {
                mc.player.setXRot(0);
                mc.player.xRotO = 0;
                checkBaked(mc, mc.player, main, off);
            });
            ctx.waitTicks(20);
            f.signal("weapon-equipped-" + label);
            if (main == 4) {
                ctx.takeScreenshot("sword-first-horizon-" + label);
                ctx.runOnClient(mc -> mc.player.setXRot(28));
                ctx.waitTicks(8);
                ctx.takeScreenshot("sword-first-grip-" + label);
                ctx.runOnClient(mc -> mc.player.setXRot(0));
                ctx.waitTicks(9);
            }
            f.await(ctx, "sword mesh photographed on observer " + label, mc -> f.has("sword-seen-" + label));
            if (main == 1 || main == 3) {
                for (int i = 0; i < pair.length; i++) {
                    int tier = pair[i];
                    f.await(ctx, "observer ready for weapon effect " + tier, mc -> f.has("observe-effect-" + tier));
                    ctx.runOnClient(mc -> beginEffect(mc, tier));
                    DualCombatLanTest.click(ctx, i == 1);
                    checkEffect(ctx, f, f.read("host"), tier, i == 1);
                    f.await(ctx, "remote effect " + tier, mc -> f.has("observed-effect-" + tier));
                }
            }
        }
        ctx.runOnClient(mc -> mc.options.hideGui = false);
    }

    static void guest(LegacyClientContext ctx, LanClientFixture f) {
        ctx.runOnClient(mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = true;
            mc.gui.getChat().clearMessages(true);
        });
        for (int[] pair : PAIRS) {
            int main = pair[0], off = pair[1];
            String label = "t" + main + (off == 0 ? "-single" : "-t" + off);
            f.await(ctx, "actor holding intended pair on remote client " + label, mc -> {
                var actor = mc.level.players().stream().filter(p -> p != mc.player).findFirst().orElse(null);
                if (actor == null || !ready(actor, main, off) || !f.has("weapon-equipped-" + label)) return false;
                var delta = actor.position().add(0, .78, .12).subtract(mc.player.getEyePosition());
                mc.player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x, delta.z)));
                mc.player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())));
                checkBaked(mc, actor, main, off);
                return true;
            });
            ctx.waitTicks(12);
            ctx.takeScreenshot("sword-observer-" + label);
            f.signal("sword-seen-" + label);
            if (main == 1 || main == 3) {
                for (int i = 0; i < pair.length; i++) {
                    int tier = pair[i];
                    ctx.runOnClient(mc -> beginEffect(mc, tier));
                    f.signal("observe-effect-" + tier);
                    checkEffect(ctx, f, f.read("host"), tier, i == 1);
                    f.signal("observed-effect-" + tier);
                }
            }
        }
        ctx.runOnClient(mc -> mc.options.hideGui = false);
    }

    private static boolean ready(AbstractClientPlayer actor, int main, int off) {
        return tier(actor.getMainHandItem()) == main && tier(actor.getOffhandItem()) == off;
    }

    private static void beginEffect(Minecraft mc, int tier) {
        mc.options.particles().set(ParticleStatus.ALL);
        MOTES.clear();
        expectedMote = tier;
    }

    public static void onParticle(ParticleOptions particle, double x, double y, double z) {
        if (expectedMote == 0 || !(particle instanceof DustParticleOptions dust) || Math.abs(dust.getScale() - .54f) > .0001f) return;
        var color = COLORS[expectedMote - 1];
        if (dust.getColor().distanceSquared(color[0], color[1], color[2]) < .00001f) MOTES.add(new Vec3(x, y, z));
    }

    private static void checkEffect(LegacyClientContext ctx, LanClientFixture f, String name, int tier, boolean off) {
        f.await(ctx, "five colored weapon particles at tier " + tier, mc -> MOTES.size() >= 5);
        ctx.waitTicks(6);
        ctx.runOnClient(mc -> {
            var actor = mc.level.players().stream().filter(p -> p.getScoreboardName().equals(name)).findFirst().orElseThrow();
            var center = MOTES.stream().reduce(Vec3.ZERO, Vec3::add).scale(1d / MOTES.size()).subtract(actor.getEyePosition());
            double forward = center.dot(actor.getLookAngle());
            double right = center.dot(Vec3.directionFromRotation(0, actor.getYRot() + 90));
            int sign = (actor.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) != off ? 1 : -1;
            if (MOTES.size() != 5 || forward < .85 || forward > 1.6 || sign * right < .2) {
                throw new AssertionError("Blade particles tier=" + tier + " count=" + MOTES.size() + " forward=" + forward + " side=" + right);
            }
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BLADE_EFFECT tier={} motes={} forward={} right={} offhand={}", tier, MOTES.size(), forward, right, off);
            expectedMote = 0;
        });
    }

    private static int tier(ItemStack stack) {
        return stack.is(MDKCosmetic.COLLECTOR_SWORD.get()) ? CollectorSwordProgress.tier(stack) : 0;
    }

    private static void checkBaked(Minecraft mc, AbstractClientPlayer actor, int main, int off) {
        for (var hand : InteractionHand.values()) {
            int expected = hand == InteractionHand.MAIN_HAND ? main : off;
            if (expected == 0) continue;
            var model = mc.getItemRenderer().getModel(actor.getItemInHand(hand), mc.level, actor, actor.getId());
            var faces = model.getQuads(null, null, RandomSource.create(0));
            if (faces.stream().noneMatch(q -> q.getSprite().contents().name().getPath()
                    .equals("item/swords/t" + expected + "_blade"))) {
                throw new AssertionError("Missing baked blade in hand " + hand + " for tier " + expected + ": "
                        + faces.stream().map(q -> q.getSprite().contents().name().toString()).distinct().toList());
            }
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_HELD_SWORD tier={} actor={} hand={} quads={}",
                    expected, actor.getScoreboardName(), hand, faces.size());
        }
    }
}
