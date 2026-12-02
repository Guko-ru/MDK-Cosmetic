package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.eyes.BodyOrbitCamera;
import com.mdk.cosmetic.combat.DualCombat;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.LinkedHashSet;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

final class DualGuardClientTest {
    private static final String JOINT = "mdk_lower_limb";

    private DualGuardClientTest() {}

    static boolean runIfRequested(LegacyClientContext context) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_DUAL_GUARD_REVIEW"))) return false;
        try (var world = context.worldBuilder().create()) {
            var server = world.getServer();
            server.runOnServer(s -> {
                for (var pos : BlockPos.betweenClosed(-12, 99, -12, 12, 99, 16))
                    s.overworld().setBlockAndUpdate(pos, Blocks.POLISHED_ANDESITE.defaultBlockState());
                var player = s.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.SURVIVAL);
                player.connection.teleport(.5, 100, .5, 0, 0);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DIAMOND_SWORD));
            });
            context.getInput().resizeWindow(960, 640);
            context.runOnClient(mc -> {
                mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                mc.options.hideGui = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                mc.player.setYRot(0);
                mc.player.setXRot(9);
            });
            var frames = new Frames();
            Consumer<RenderPlayerEvent.Post> sample = frames::read;
            context.runOnClient(mc -> NeoForge.EVENT_BUS.addListener(sample));
            try {
                context.waitFor(mc -> mc.player.onGround() && DualCombat.equipped(mc.player) && frames.guard);
                context.takeScreenshot("dual-guard-front");
                oblique(context, frames, "dual-guard-oblique");
                context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                context.waitTicks(3);
                context.takeScreenshot("dual-guard-back");
                double origin = context.computeOnClient(mc -> mc.player.getZ());
                context.runOnClient(mc -> {
                    mc.setWindowActive(true);
                    mc.options.keyUp.setDown(true);
                });
                try {
                    context.waitFor(mc -> mc.player.getZ() > origin + 1 && frames.openWhileMoving);
                    context.takeScreenshot("dual-guard-walk");
                } finally {
                    context.runOnClient(mc -> mc.options.keyUp.setDown(false));
                }
                context.waitFor(mc -> mc.player.walkAnimation.speed() < .04f && frames.guard);
                context.runOnClient(mc -> {
                    mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    mc.player.setXRot(0);
                });
                DualCombatLanTest.click(context, false);
                context.waitFor(mc -> frames.actions.contains("combat/dual/cut"));
                context.takeScreenshot("dual-guard-opening");
                var sequence = java.util.List.of("combat/dual/cut", "combat/dual/return_cut", "combat/dual/scissors");
                for (int repetition = 0; repetition < 3; repetition++) {
                    context.waitTicks(29);
                    context.runOnClient(mc -> frames.actions.clear());
                    DualCombatLanTest.click(context, false);
                    context.waitTicks(3);
                    DualCombatLanTest.click(context, false);
                    context.waitTicks(3);
                    DualCombatLanTest.click(context, true);
                    context.waitFor(mc -> java.util.List.copyOf(frames.actions).equals(sequence));
                    if (repetition == 2) context.takeScreenshot("dual-guard-finisher");
                    context.waitFor(mc -> BodyContextLanTest.action(mc.player, .5f) == null && frames.guard);
                }
                context.takeScreenshot("dual-guard-recovered");
                if (frames.transitions < 6) throw new AssertionError("Missing animated links between the three attacks");

                server.runOnServer(s -> {
                    var player = s.getPlayerList().getPlayers().getFirst();
                    player.setItemInHand(InteractionHand.MAIN_HAND, CollectorSwordProgress.create(4));
                    player.setItemInHand(InteractionHand.OFF_HAND, CollectorSwordProgress.create(3));
                });
                context.waitFor(mc -> frames.bladeClearance != null);
                context.runOnClient(mc -> mc.options.fov().set(92));
                context.waitTicks(3);
                oblique(context, frames, "dual-guard-long-blades");
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_DUAL_BLADE_MEASURE floorClearance={}", frames.bladeClearance);
                if (frames.shortStep > .5f) throw new AssertionError("A sudden hand displacement at a combo link: " + frames.shortStep * 16);
                if (frames.bladeClearance < 0)
                    throw new AssertionError("A long blade reaches " + (-frames.bladeClearance) + " blocks through the floor in guard");
                LoggerFactory.getLogger("mdkcosmetic-test").info(
                        "MDK_DUAL_GUARD_NATIVE_OK clips={} links={} largestHandStepAtLinkPx={} fastestWithinClipPx={} bladeFloorClearance={} pose={}",
                        frames.actions, frames.transitions, frames.largestHandStep * 16, frames.fastestWithin, frames.bladeClearance, frames.description);
            } finally {
                context.runOnClient(mc -> NeoForge.EVENT_BUS.unregister(sample));
            }
        }
        return true;
    }

    private static void oblique(LegacyClientContext context, Frames frames, String screenshot) {
        float priorYaw = context.computeOnClient(mc -> mc.gameRenderer.getMainCamera().getYRot());
        int before = context.computeOnClient(mc -> {
            if (!BodyOrbitCamera.turn(mc.player, -257, 26))
                throw new AssertionError("Third-person orbit rejected the review camera movement");
            return frames.worldFrames;
        });
        try {
            context.waitFor(mc -> frames.worldFrames >= before + 3
                    && Math.abs(Mth.wrapDegrees(mc.gameRenderer.getMainCamera().getYRot() - priorYaw)) > 25);
            context.takeScreenshot(screenshot);
        } finally {
            context.runOnClient(mc -> BodyOrbitCamera.turn(mc.player, 257, -26));
        }
    }

    private static final class Frames {
        private final LinkedHashSet<String> actions = new LinkedHashSet<>();
        private String previous;
        private int transitions;
        private int worldFrames;
        private float largestHandStep, shortStep;
        private String fastestWithin = "none";
        private float withinStep;
        private float previousAge;
        private Vector3f previousRight, previousLeft;
        private boolean guard, openWhileMoving;
        private String description;
        private Float bladeClearance;

        void read(RenderPlayerEvent.Post event) {
            var minecraft = Minecraft.getInstance();
            if (event.getEntity() != minecraft.player
                    || minecraft.options.getCameraType() == CameraType.FIRST_PERSON) return;
            worldFrames++;
            var actor = minecraft.player;
            var model = event.getRenderer().getModel();
            var action = BodyContextLanTest.action(actor, event.getPartialTick());
            var clip = action == null ? null : action.id();
            var right = grip(model, HumanoidArm.RIGHT);
            var left = grip(model, HumanoidArm.LEFT);
            float age = actor.tickCount + event.getPartialTick();
            if (clip != null && clip.startsWith("combat/dual/")) {
                actions.add(clip);
                if (model.attackTime != 0) throw new AssertionError("Vanilla rewrites the anchor of the active paired swing");
                if (previous != null) {
                    float step = Math.max(right.distance(previousRight), left.distance(previousLeft));
                    float elapsed = age - previousAge;
                    if (!previous.equals(clip)) {
                        transitions++;
                        largestHandStep = Math.max(largestHandStep, step);
                        if (elapsed < .5f) shortStep = Math.max(shortStep, step);
                        LoggerFactory.getLogger("mdkcosmetic-test").info(
                                "MDK_DUAL_GUARD_LINK from={} to={} handStepPx={} elapsedTicks={}",
                                previous, clip, step * 16, elapsed);
                    } else if (elapsed > 0 && elapsed <= .5f && step > withinStep) {
                        withinStep = step;
                        fastestWithin = (step * 16) + " by " + clip + " across " + elapsed + " ticks";
                    }
                }
            }
            previous = clip;
            previousAge = age;
            previousRight = right;
            previousLeft = left;
            float rightFold = -model.rightArm.getChild(JOINT).xRot;
            float leftFold = -model.leftArm.getChild(JOINT).xRot;
            boolean open = right.x < -.38f && left.x > .38f && right.y > .55f && left.y > .55f;
            guard = clip == null && DualCombat.equipped(actor) && open
                    && rightFold > .12f && rightFold < .38f && leftFold > .12f && leftFold < .38f;
            if (guard && bladeClearance == null
                    && actor.getMainHandItem().is(MDKCosmetic.COLLECTOR_SWORD.get())
                    && actor.getOffhandItem().is(MDKCosmetic.COLLECTOR_SWORD.get())) {
                boolean leftMain = actor.getMainArm() == HumanoidArm.LEFT;
                var rightItem = leftMain ? actor.getOffhandItem() : actor.getMainHandItem();
                var leftItem = leftMain ? actor.getMainHandItem() : actor.getOffhandItem();
                float low = Math.max(bladeBottom(minecraft, actor, model, HumanoidArm.RIGHT, rightItem),
                        bladeBottom(minecraft, actor, model, HumanoidArm.LEFT, leftItem));
                bladeClearance = 24.016f / 16 - low;
            }
            openWhileMoving |= clip == null && open && actor.walkAnimation.speed() > .24f;
            description = "right=" + right + " left=" + left + " elbows=" + rightFold + "," + leftFold;
        }

        private Vector3f grip(PlayerModel<?> model, HumanoidArm arm) {
            var pose = new PoseStack();
            model.translateToHand(arm, pose);
            return pose.last().pose().transformPosition(0, 10f / 16, -2f / 16, new Vector3f());
        }

        private float bladeBottom(Minecraft mc, LocalPlayer actor, PlayerModel<?> model, HumanoidArm arm, ItemStack stack) {
            var pose = new PoseStack();
            var left = arm == HumanoidArm.LEFT;
            model.translateToHand(arm, pose);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate((left ? -1 : 1) / 16f, .125f, -.625f);
            var context = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            var blade = mc.getItemRenderer().getModel(stack, actor.level(), actor, actor.getId()).applyTransform(context, pose, left);
            pose.translate(-.5, -.5, -.5);
            var random = RandomSource.create(42);
            var quads = new java.util.ArrayList<BakedQuad>(blade.getQuads(null, null, random));
            for (var face : Direction.values()) quads.addAll(blade.getQuads(null, face, random));
            if (quads.isEmpty()) throw new AssertionError("No visible baked blade geometry for " + stack);
            float bottom = -Float.MAX_VALUE;
            var point = new Vector3f();
            for (var quad : quads) {
                var data = quad.getVertices();
                int step = data.length / 4;
                for (int i = 0; i < data.length; i += step) {
                    pose.last().pose().transformPosition(Float.intBitsToFloat(data[i]), Float.intBitsToFloat(data[i + 1]),
                            Float.intBitsToFloat(data[i + 2]), point);
                    bottom = Math.max(bottom, point.y);
                }
            }
            return bottom;
        }
    }
}
