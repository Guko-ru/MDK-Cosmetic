package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;

/** Observes production cameras while the local player walks a temporary test lane. */
final class BodyCameraClientChecks {
    private BodyCameraClientChecks() {}

    static void run(LegacyClientContext context, LegacyClientContext.World world, Consumer<Boolean> setSwayInEditor) {
        var server = world.getServer();
        server.runOnServer(mc -> {
            for (BlockPos at : BlockPos.betweenClosed(-4, 99, -8, 4, 99, 18))
                IndustryClientTest.set(mc.overworld(), at, Blocks.POLISHED_DEEPSLATE);
            var player = mc.getPlayerList().getPlayers().getFirst();
            player.connection.teleport(.5, 100, .5, 0, 0);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        });
        context.runOnClient(mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.bobView().set(true);
        });
        context.waitTicks(12);

        var on = context.computeOnClient(client -> BodyClient.view());
        int movementProfile = context.computeOnClient(client -> BodyClient.flags(client.player));
        setSwayInEditor.accept(true);
        float partial = .5f;
        context.waitFor(mc -> mc.player.walkAnimation.speed() < .02f && mc.player.onGround());
        var breath = stationary(context);
        check(breath.lift() > .024 && breath.pitch() > .25, "Stationary first-person view shows a full inhale and exhale");
        walk(context, client -> client.player.walkAnimation.speed() > .32f
                && camera(client, false, partial).getPosition().distanceTo(client.player.getEyePosition(partial)) > .018);
        context.runOnClient(client -> check(renderedHand(client).is(Items.IRON_AXE), "First-person item renderer holds the axe with camera sway enabled"));
        IndustryClientTest.shot(context, "body-first-person-sway-on");
        stop(context);

        setSwayInEditor.accept(false);
        context.runOnClient(client -> {
            check(BodyClient.view().shoulder() == on.shoulder() && BodyClient.view().amount() == on.amount(),
                    "Sway toggle preserves shoulder camera and its stored settings");
            check(BodyClient.flags(client.player) == movementProfile, "Camera controls leave the multiplayer body profile unchanged");
        });
        var calm = stationary(context);
        check(calm.lift() < .002 && calm.pitch() < .005, "Stationary first-person view stays still when the setting is off");
        walk(context, client -> client.player.walkAnimation.speed() > .32f
                && camera(client, false, partial).getPosition().distanceTo(client.player.getEyePosition(partial)) < .001);
        context.runOnClient(client -> {
            check(renderedHand(client).is(Items.IRON_AXE), "First-person item renderer still holds the axe with sway disabled");
            check(noVanillaBob(client), "Disabling first-person motion eliminates the vanilla fallback bob while walking");
        });
        IndustryClientTest.shot(context, "body-first-person-sway-off");
        stop(context);

        server.runOnServer(mc -> mc.getPlayerList().getPlayers().getFirst().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
        context.waitFor(client -> renderedHand(client).isEmpty());
        context.waitTicks(8); // Let the newly unequipped hand rise fully into the frame.
        IndustryClientTest.shot(context, "body-first-person-empty-hand");

        server.runOnServer(mc -> {
            for (BlockPos at : BlockPos.betweenClosed(-3,100,-5,3,104,2))
                IndustryClientTest.set(mc.overworld(),at,Blocks.AIR);
            mc.getPlayerList().getPlayers().getFirst().connection.teleport(.5, 100, .5, 0, 0);
        });
        context.waitFor(mc->mc.player.position().distanceToSqr(.5,100,.5)<.004
                && Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot()))<1
                && mc.level.getBlockState(new BlockPos(0,101,-2)).isAir());
        context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        context.waitTicks(12);
        double free = context.computeOnClient(client -> {
            var eye = client.player.getEyePosition(partial);
            var camera = client.gameRenderer.getMainCamera();
            var offset=camera.getPosition().subtract(eye);
            float lateral=Math.abs(camera.getLeftVector().dot((float)offset.x,(float)offset.y,(float)offset.z));
            check(lateral > .36, "Shoulder perspective has visible lateral offset: "+lateral
                    +" yaw="+camera.getYRot()+" offset="+offset+" settings="+BodyClient.view()
                    +" orbit="+com.mdk.cosmetic.client.eyes.BodyOrbitCamera.active(client.player));
            return camera.getPosition().distanceTo(eye);
        });
        server.runOnServer(mc -> {
            for (BlockPos at : BlockPos.betweenClosed(-3, 100, -2, 3, 104, -2))
                IndustryClientTest.set(mc.overworld(), at, Blocks.STONE_BRICKS);
        });
        context.waitFor(client -> client.level.getBlockState(new BlockPos(0, 101, -2)).is(Blocks.STONE_BRICKS));
        context.waitTicks(2);
        double constrained = context.computeOnClient(client -> {
            var camera = client.gameRenderer.getMainCamera();
            var pos = camera.getPosition();
            check(pos.z > -1 && client.level.getBlockState(camera.getBlockPosition()).isAir(),
                    "Shoulder camera stopped on the player's side of the wall");
            return pos.distanceTo(client.player.getEyePosition(partial));
        });
        check(free > 3 && constrained > .5 && constrained < free * .55, "Shoulder wall should shorten the boom");
        IndustryClientTest.shot(context, "body-shoulder-camera-wall");
        setSwayInEditor.accept(on.sway());
        context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_BODY_CAMERA_OK actual render breath {} blocks/{} degrees off {} blocks/{} degrees; axe renderer retained; shoulder wall {} to {} blocks",
                breath.lift(), breath.pitch(), calm.lift(), calm.pitch(), free, constrained);
    }

    private record Breath(double lift, double pitch) {}

    private static Breath stationary(LegacyClientContext context) {
        double[] ranges = {Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        int[] samples = {0};
        Consumer<RenderFrameEvent.Post> sample = event -> {
            var client = Minecraft.getInstance();
            if (client.screen != null || client.player == null || !client.player.onGround()) return;
            var camera = client.gameRenderer.getMainCamera();
            double y = camera.getPosition().y, pitch = camera.getXRot();
            ranges[0] = Math.min(ranges[0], y);
            ranges[1] = Math.max(ranges[1], y);
            ranges[2] = Math.min(ranges[2], pitch);
            ranges[3] = Math.max(ranges[3], pitch);
            samples[0]++;
        };
        context.runOnClient(mc -> NeoForge.EVENT_BUS.addListener(sample));
        try {
            context.waitTicks(94);
        } finally {
            context.runOnClient(mc -> NeoForge.EVENT_BUS.unregister(sample));
        }
        check(samples[0] >= 30, "Camera probes saw the live render frames of a full breathing cycle");
        return new Breath(ranges[1] - ranges[0], ranges[3] - ranges[2]);
    }

    private static void walk(LegacyClientContext context, java.util.function.Predicate<Minecraft> until) {
        context.runOnClient(mc -> mc.options.keyUp.setDown(true));
        LanClientFixture.check(context, null, "Moving first-person camera matches the configured view", until);
    }

    private static void stop(LegacyClientContext context) {
        context.runOnClient(mc -> mc.options.keyUp.setDown(false));
        context.waitTicks(8);
    }

    private static Camera camera(Minecraft client, boolean detached, float partial) {
        var camera = new Camera();
        camera.setup(client.level, client.player, detached, false, partial);
        for (int i = 0; i < 26; i++) camera.tick();
        camera.setup(client.level, client.player, detached, false, partial);
        return camera;
    }

    private static ItemStack renderedHand(Minecraft client) {
        try {
            var held = ItemInHandRenderer.class.getDeclaredField("mainHandItem");
            held.setAccessible(true);
            return (ItemStack) held.get(client.gameRenderer.itemInHandRenderer);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static boolean noVanillaBob(Minecraft client) {
        try {
            var bob = GameRenderer.class.getDeclaredMethod("bobView", PoseStack.class, float.class);
            bob.setAccessible(true);
            var pose = new PoseStack();
            bob.invoke(client.gameRenderer, pose, .5f);
            return pose.last().pose().equals(new Matrix4f(), .0001f);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private static void check(boolean valid, String detail) {
        if (!valid) throw new AssertionError(detail);
    }
}
