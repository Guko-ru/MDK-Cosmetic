package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

/** A paired measurement on the native client with identical skin, equipment and scenery. */
final class BodyLoadClientTest {
    private static final int ACTORS = 48, WINDOW = 90, WARMUP = 24;
    private BodyLoadClientTest() {}

    static boolean runIfRequested(LegacyClientContext context) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_BODY_LOAD"))) return false;
        try (var world = context.worldBuilder().create()) {
            context.getInput().resizeWindow(1280, 800);
            world.getServer().runOnServer(mc -> {
                for (var at : BlockPos.betweenClosed(-8, 99, -3, 8, 99, 26))
                    IndustryClientTest.set(mc.overworld(), at, Blocks.POLISHED_DEEPSLATE);
                mc.getPlayerList().getPlayers().getFirst().connection.teleport(.5, 100, .5, 0, 4);
            });
            var actors = context.computeOnClient(client -> {
                client.options.setCameraType(CameraType.FIRST_PERSON);
                client.options.enableVsync().set(false);
                client.options.framerateLimit().set(240);
                return spawn(client);
            });
            context.waitTicks(25);
            var counts = new int[1];
            Consumer<RenderPlayerEvent.Post> rendered = event -> {
                if (event.getEntity().getId() <= -700 && event.getEntity().getId() > -700 - ACTORS) counts[0]++;
            };
            Consumer<ClientTickEvent.Post> animate = event -> {
                for (int i = 0; i < actors.size(); i++) {
                    var player = actors.get(i);
                    player.setOnGround(true);
                    if (i % 3 == 0) continue;
                    player.walkAnimation.update(i % 3 == 1 ? .55f : .78f, 1);
                    if (i % 5 == 0 && (player.tickCount + i) % 16 == 0) player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                }
            };
            context.runOnClient(mc -> {
                NeoForge.EVENT_BUS.addListener(animate);
                NeoForge.EVENT_BUS.addListener(rendered);
            });
            try {
                double[] off = new double[2], on = new double[2];
                long[] flat = new long[WINDOW * 2], joints = new long[WINDOW * 2];
                int minimumDrawn = ACTORS;
                for (int phase = 0; phase < 4; phase++) {
                    boolean enabled = phase == 1 || phase == 2;
                    context.runOnClient(mc -> setBody(actors, enabled));
                    context.waitTicks(10);
                    var frames = measure(context, counts);
                    minimumDrawn = Math.min(minimumDrawn, frames.minimumDrawn());
                    System.arraycopy(frames.timings(), 0, enabled ? joints : flat, (phase > 1 ? 1 : 0) * WINDOW, WINDOW);
                    int index = phase > 1 ? 1 : 0;
                    (enabled ? on : off)[index] = context.computeOnClient(mc -> poseTime(mc, actors));
                }
                context.runOnClient(mc -> setBody(actors, true));
                context.waitTicks(3);
                context.takeScreenshot("body-48-players-native");
                LoggerFactory.getLogger("mdkcosmetic-test").info(
                        "MDK_BODY_LOAD_OK actors={} min draw count={} 1280x800 frames/profile={} rig-off p50={}ms p95={}ms rig-on p50={}ms p95={}ms CPU pose+skin off={}us on={}us per actor",
                        ACTORS, minimumDrawn, flat.length, quantile(flat, .5), quantile(flat, .95), quantile(joints, .5), quantile(joints, .95),
                        (off[0] + off[1]) / 2, (on[0] + on[1]) / 2);
            } finally {
                context.runOnClient(mc -> {
                    NeoForge.EVENT_BUS.unregister(animate);
                    NeoForge.EVENT_BUS.unregister(rendered);
                    for (var actor : actors) mc.level.removeEntity(actor.getId(), net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                });
            }
        }
        return true;
    }

    private static List<RemotePlayer> spawn(Minecraft client) {
        var actors = new ArrayList<RemotePlayer>();
        for (int i = 0; i < ACTORS; i++) {
            var actor = new RemotePlayer(client.level, new GameProfile(new UUID(0xC0FFEE11L, i + 10), "Bench" + i));
            actor.setId(-700 - i);
            actor.setNoGravity(true);
            actor.moveTo(.5 + (i % 8 - 3.5) * 1.22, 100, 6.5 + i / 8 * 2.2, 180, 0);
            actor.yHeadRot = actor.yHeadRotO = actor.yBodyRot = actor.yBodyRotO = 180;
            if (i % 3 == 2) actor.setSprinting(true);
            if (i % 2 == 0) actor.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(i % 4 == 0 ? Items.IRON_SWORD : Items.IRON_AXE));
            if (i % 4 == 0) actor.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            client.level.addEntity(actor);
            actors.add(actor);
        }
        return List.copyOf(actors);
    }

    private static void setBody(List<RemotePlayer> actors, boolean enabled) {
        for (var actor : actors)
            BodyClient.receive(new BodyNetwork.Sync(actor.getUUID(), enabled ? BodyNetwork.ALL : 0));
    }

    private record Frames(long[] timings, int minimumDrawn) {}

    private static Frames measure(LegacyClientContext context, int[] rendered) {
        long[] timings = new long[WINDOW], start = {0};
        int[] frames = {0}, readable = {0}, minimumDrawn = {ACTORS};
        Consumer<RenderFrameEvent.Pre> begin = event -> { rendered[0] = 0; start[0] = System.nanoTime(); };
        Consumer<RenderFrameEvent.Post> end = event -> {
            if (rendered[0] < ACTORS - 2 || frames[0] >= WINDOW) return;
            if (readable[0]++ >= WARMUP) {
                timings[frames[0]++] = System.nanoTime() - start[0];
                minimumDrawn[0] = Math.min(minimumDrawn[0], rendered[0]);
            }
        };
        context.runOnClient(mc -> {
            NeoForge.EVENT_BUS.addListener(begin);
            NeoForge.EVENT_BUS.addListener(end);
        });
        try {
            context.waitFor(mc -> frames[0] >= WINDOW);
        } finally {
            context.runOnClient(mc -> {
                NeoForge.EVENT_BUS.unregister(begin);
                NeoForge.EVENT_BUS.unregister(end);
            });
        }
        return new Frames(timings, minimumDrawn[0]);
    }

    private static double poseTime(Minecraft client, List<RemotePlayer> actors) {
        long start = System.nanoTime();
        for (int loop = 0; loop < 32; loop++) for (var actor : actors) {
            var renderer = (PlayerRenderer) client.getEntityRenderDispatcher().getRenderer(actor);
            var model = renderer.getModel();
            model.setupAnim(actor, actor.walkAnimation.position(.5f) + loop * .3f, actor.walkAnimation.speed(.5f),
                    actor.tickCount + .5f, 0, 0);
            BodyRig.weld(model.leftLeg);
            BodyRig.weld(model.rightLeg);
            BodyRig.weld(model.leftArm);
            BodyRig.weld(model.rightArm);
            BodyRig.weld(model.body);
            BodyRig.weld(model.body.getChild("mdk_upper_spine"));
            BodyRig.weld(model.leftSleeve);
            BodyRig.weld(model.rightSleeve);
            BodyRig.weld(model.leftPants);
            BodyRig.weld(model.rightPants);
            BodyRig.weld(model.jacket);
            BodyRig.weld(model.jacket.getChild("mdk_upper_spine"));
        }
        return (System.nanoTime() - start) / 1_000.0 / actors.size() / 32;
    }

    private static double quantile(long[] values, double percentile) {
        Arrays.sort(values);
        return values[(int) Math.floor(percentile * (values.length - 1))] / 1_000_000.0;
    }
}
