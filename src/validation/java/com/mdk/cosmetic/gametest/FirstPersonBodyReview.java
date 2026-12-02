package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mdk.cosmetic.client.eyes.DualCombatClient;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.nio.file.Files;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

public final class FirstPersonBodyReview {
    private static int rightGrips, leftGrips, remoteRight, remoteLeft, remoteSwings;
    private static int nativeCalls, meshCalls;
    private static net.minecraft.world.entity.LivingEntity actorForMesh;
    private static net.minecraft.world.entity.HumanoidArm meshArm;
    private static ItemStack handStack = ItemStack.EMPTY;
    private static String lastGrip = "";
    public static int receivedSequence;
    public static void accepted(com.mdk.cosmetic.combat.DualCombat.Swing swing) {
        var mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getId() == swing.actor()) {
            receivedSequence = swing.sequence();
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_FP_SERVER_SWING move={} seq={} off={}", swing.move(), receivedSequence, swing.secondary());
        }
    }

    public static void withItemHand(net.minecraft.world.entity.LivingEntity actor, net.minecraft.world.entity.HumanoidArm arm,
                                    ItemStack stack, Runnable draw) {
        nativeCalls++;
        var previousActor = actorForMesh;
        var previousArm = meshArm;
        var previousStack = handStack;
        actorForMesh = actor;
        meshArm = arm;
        handStack = stack;
        try { draw.run(); }
        finally { actorForMesh = previousActor; meshArm = previousArm; handStack = previousStack; }
    }

    public static void observeMesh(ItemStack stack, net.minecraft.world.item.ItemDisplayContext context) {
        var actor = actorForMesh;
        if (actor == null || !stack.is(handStack.getItem())) return;
        if (!(actor instanceof net.minecraft.world.entity.player.Player)
                || !actor.getMainHandItem().is(Items.IRON_PICKAXE) || !actor.getOffhandItem().is(Items.TORCH)) return;
        meshCalls++;
        lastGrip = stack.getHoverName().getString() + "/" + meshArm + "/" + context.name();
        boolean right = meshArm == net.minecraft.world.entity.HumanoidArm.RIGHT && stack.is(Items.IRON_PICKAXE)
                && context == net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        // Amendments calls ArmedModel.translateToHand itself, then draws its torch mesh with NONE.
        boolean left = meshArm == net.minecraft.world.entity.HumanoidArm.LEFT && stack.is(Items.TORCH)
                && (context == net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                        || context == net.minecraft.world.item.ItemDisplayContext.NONE);
        if (FirstPersonBody.drawing(actor)) {
            if (right) rightGrips++;
            if (left) leftGrips++;
        } else if (actor != Minecraft.getInstance().player) {
            if (right) remoteRight++;
            if (left) remoteLeft++;
            if (right && actor.swinging) remoteSwings++;
        }
    }
    static boolean run(LegacyClientContext c) {
        return CreatePackLanReview.runPair(c, "BodyViewGuest", s -> {}, FirstPersonBodyReview::host,
                FirstPersonBodyReview::guest, () -> c.worldBuilder().create());
    }

    private static void setup(LegacyClientContext.Server server, String owner, boolean equip) {
        server.runOnServer(s -> {
            var level = s.overworld();
            s.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false, s);
            if (!equip) for (var cell : BlockPos.betweenClosed(-4, 169, -8, 8, 169, 9))
                level.setBlockAndUpdate(cell, Blocks.SMOOTH_STONE.defaultBlockState());
            for (var player : s.getPlayerList().getPlayers()) {
                boolean host = player.getScoreboardName().equals(owner);
                if (!equip) {
                    player.setGameMode(GameType.SURVIVAL);
                    player.getInventory().clearContent();
                    player.teleportTo(level, host ? .5 : 3.5, 170, .5, Set.of(), 0, 0);
                }
                if (equip) {
                    player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                    player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                    player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                    player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
                }
            }
        });
    }

    static void host(LegacyClientContext c, LegacyClientContext.Server server, LanClientFixture f) {
        String owner = f.read("host");
        setup(server, owner, false);
        c.waitFor(mc -> mc.player.getY() >= 169.9 && mc.player.getMainHandItem().isEmpty());
        f.signal("fp-ready");
        try (var probe = new Probe(c)) {
            boolean external = FirstPersonBody.externalRendererPresent();
            check(!external, "Host must exercise built-in renderer");
            look(c, 0);
            probe.reset(c);
            c.waitTicks(12);
            check(probe.draws > 0 && probe.worldHands == probe.draws && probe.bad == 0,
                    "Forward view must submit both real arms, torso and legs");
            c.takeScreenshot("fp-frontal");
            server.runOnServer(s -> {
                var p = s.getPlayerList().getPlayerByName(owner);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
                p.inventoryMenu.sendAllDataToRemote();
            });
            c.waitTicks(12);
            c.takeScreenshot("fp-ordinary-equipped");
            c.runOnClient(mc -> LoggerFactory.getLogger("mdkcosmetic-test").info(
                    "MDK_FP_EQUIPPED main={} off={} body={} modelHands={} nativeCalls={} meshCalls={} right={} left={} last={}",
                    mc.player.getMainHandItem(), mc.player.getOffhandItem(), probe.draws, probe.worldHands,
                    nativeCalls, meshCalls, rightGrips, leftGrips, lastGrip));
            f.await(c, "Pickaxe and torch at the two native hand attachment points", mc -> rightGrips >= 3 && leftGrips >= 3);
            c.takeScreenshot("fp-ordinary-front");
            f.signal("fp-ordinary-ready");
            f.await(c, "Peer saw both ordinary item attachments on the owner", mc -> f.has("fp-ordinary-peer"));
            for (float pitch : new float[]{-65, 15, 45}) {
                look(c, pitch);
                probe.reset(c);
                c.runOnClient(mc -> { rightGrips = 0; leftGrips = 0; });
                f.await(c, "Body and ordinary items at pitch " + pitch, mc -> rightGrips >= 3 && leftGrips >= 3 && probe.draws >= 3);
                check(probe.bad == 0 && probe.duplicateHands == 0 && probe.hiddenArms == 0, "Missing body or duplicate hands at " + pitch);
                if (pitch == 45) c.takeScreenshot("fp-ordinary-grip");
            }
            var rock = new BlockPos(0, 170, 3);
            server.runOnServer(s -> s.overworld().setBlockAndUpdate(rock, Blocks.STONE.defaultBlockState()));
            c.waitFor(mc -> mc.level.getBlockState(rock).is(Blocks.STONE));
            c.runOnClient(mc -> {
                mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                        rock.getCenter().add(0, .1, -.45));
                mc.player.xRotO = mc.player.getXRot();
                mc.player.yRotO = mc.player.getYRot();
                mc.options.keyAttack.setDown(true);
                mc.options.keyUp.setDown(true);
                probe.dig = true;
            });
            try {
                DualCombatLanTest.click(c, false);
                f.await(c, "Pickaxe swing at the block during a real step", mc -> !probe.dig);
                c.runOnClient(mc -> mc.options.keyUp.setDown(false));
                c.waitTicks(7);
                f.await(c, "Remote swing received", mc -> f.has("fp-dig-peer"));
            } finally {
                c.runOnClient(mc -> { mc.options.keyAttack.setDown(false); mc.options.keyUp.setDown(false); probe.followDig = false; });
                server.runOnServer(s -> s.overworld().removeBlock(rock, false));
            }
            server.runOnServer(s -> {
                var p = s.getPlayerList().getPlayerByName(owner);
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            });
            c.waitFor(mc -> mc.player.getMainHandItem().isEmpty() && mc.player.getOffhandItem().isEmpty());
            look(c, 88);
            probe.reset(c);
            f.await(c, "Visible first-person torso, legs and real hands", mc -> probe.draws >= 3);
            check(probe.bad == 0 && probe.worldHands > 0, "Visible head, legs missing or arms missing");
            check(probe.duplicateHands == 0, "Vanilla arm also submitted after the real arm");
            c.takeScreenshot("fp-down-skin");
            var z = c.computeOnClient(mc -> mc.player.getZ());
            c.runOnClient(mc -> mc.options.keyUp.setDown(true));
            try {
                f.await(c, "First-person walk changes knee position", mc -> mc.player.getZ() > z + .8
                        && probe.kneeMax - probe.kneeMin > .04);
                c.takeScreenshot("fp-walking");
            } finally { c.runOnClient(mc -> mc.options.keyUp.setDown(false)); }
            setup(server, owner, true);
            c.waitFor(mc -> mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE));
            c.waitTicks(6);
            c.runOnClient(mc -> mc.getToasts().clear());
            c.takeScreenshot("fp-down-armor");
            server.runOnServer(s -> s.getPlayerList().getPlayerByName(owner)
                    .setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.MapItem.create(s.overworld(), 0, 0, (byte)0, true, false)));
            c.waitFor(mc -> mc.player.getMainHandItem().is(Items.FILLED_MAP));
            look(c, 40);
            c.waitTicks(14);
            probe.reset(c);
            f.await(c, "Map retains its native hands while the lower body remains visible",
                    mc -> probe.draws >= 3 && probe.nativeHands > 0);
            check(probe.hiddenArms == probe.draws, "Map has duplicate world arms");
            c.takeScreenshot("fp-down-map");
            server.runOnServer(s -> s.getPlayerList().getPlayerByName(owner)
                    .setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH)));
            c.waitFor(mc -> mc.player.getOffhandItem().is(Items.TORCH));
            c.waitTicks(14);
            probe.reset(c);
            f.await(c, "One-handed map and an independently animated torch", mc -> probe.draws >= 3 && probe.nativeHands >= 1
                    && probe.rightHiddenOnly >= 3);
            check(probe.duplicateHands == 0, "Map duplicated the opposite torch hand");
            c.takeScreenshot("fp-one-handed-map");
            server.runOnServer(s -> s.getPlayerList().getPlayerByName(owner).setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY));
            server.runOnServer(s -> s.getPlayerList().getPlayerByName(owner)
                    .setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD)));
            c.waitFor(mc -> mc.player.getMainHandItem().is(Items.SHIELD));
            c.runOnClient(mc -> mc.options.keyUse.setDown(true));
            try {
                DualCombatLanTest.click(c, true);
                f.await(c, "Shield raised through normal input", mc -> mc.player.isBlocking());
                probe.reset(c);
                f.await(c, "Shield blocking in the animated hand with the lower body",
                        mc -> probe.worldHands >= 2 && probe.draws >= 2 && probe.hiddenArms == 0);
                check(probe.duplicateHands == 0 && probe.bad == 0, "Shield duplicated its hands or obscured the rig");
                c.takeScreenshot("fp-shield");
            } finally { c.runOnClient(mc -> mc.options.keyUse.setDown(false)); }
            server.runOnServer(s -> {
                var p = s.getPlayerList().getPlayerByName(owner);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DIAMOND_AXE));
            });
            c.waitFor(mc -> mc.player.getOffhandItem().is(Items.DIAMOND_AXE));
            look(c, 0);
            c.waitTicks(10);
            c.takeScreenshot("fp-dual-stance");
            spin(c, f, probe, false, false);
            // Clear the block underneath the downward crosshair without disabling block interactions.
            server.runOnServer(s -> {
                var p = s.getPlayerList().getPlayerByName(owner);
                var level = s.overworld();
                level.setBlockAndUpdate(new BlockPos(0, 169, 14), Blocks.SMOOTH_STONE.defaultBlockState());
                p.teleportTo(level, .5, 170, 14.93, Set.of(), 0, 74);
            });
            c.waitFor(mc -> mc.player.getZ() > 14.8);
            spin(c, f, probe, true, true);
            var before = BodyClient.view();
            try {
                c.runOnClient(mc -> save(mc, before.firstPersonBody(false)));
                look(c, 78);
                probe.reset(c);
                c.waitTicks(12);
                check(probe.draws == 0 && probe.nativeHands > 0, "Local off did not restore ordinary hands");
                c.takeScreenshot("fp-down-disabled");
            } finally { c.runOnClient(mc -> save(mc, before)); }
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_FIRST_PERSON_BODY_OK native, pitch -65 / 0 / 15 / 45 / 88, two ordinary item attachments, shield, map, wheel/front, windmill/down, local off");
        }
        f.signal("fp-host-done");
        f.await(c, "External player also captured the world", mc -> f.has("fp-guest-done"));
    }

    private static void spin(LegacyClientContext c, LanClientFixture f, Probe probe, boolean secondary, boolean down) {
        look(c, down ? 74 : 0);
        c.waitTicks(32);
        probe.reset(c);
        c.runOnClient(mc -> probe.take = secondary ? "fp-spin-windmill" : "fp-spin-wheel");
        for (int i = 0; i < 3; i++) {
            int sequence = (secondary ? 2 : 1) * (1 << (i + 1)) - (secondary ? 1 : 0);
            c.runOnClient(mc -> receivedSequence = 0);
            for (int attempt = 0; attempt < 2; attempt++) {
                DualCombatLanTest.click(c, secondary);
                c.waitTicks(6);
                if (c.computeOnClient(mc -> receivedSequence == sequence)) break;
                c.runOnClient(mc -> LoggerFactory.getLogger("mdkcosmetic-test").info(
                        "MDK_FP_INPUT_DIAG want={} received={} hit={} using={} y={} pitch={}", sequence,
                        receivedSequence, mc.hitResult, mc.player.isUsingItem(), mc.player.getY(), mc.player.getXRot()));
            }
            check(c.computeOnClient(mc -> receivedSequence == sequence), "Server combo expected " + sequence + " got " + receivedSequence);
        }
        f.await(c, "Native circular finisher and both rendered hands: " + secondary, mc -> probe.take == null);
        check(probe.bad == 0 && probe.worldHands >= 1, "Circular finisher did not draw both arms");
    }

    static void guest(LegacyClientContext c, LanClientFixture f) {
        f.await(c, "Body QA stage ready", mc -> f.has("fp-ready") && mc.player.getY() >= 169.9);
        try (var probe = new Probe(c)) {
            look(c, 78);
            boolean external = c.computeOnClient(mc -> FirstPersonBody.externalRendererPresent());
            if (external) {
                f.await(c, "Real external renderer renders its own local player", mc -> probe.externalDraws >= 2);
                check(probe.draws == 0, "Both first-person renderers ran");
                check(!c.computeOnClient(mc -> FirstPersonBody.showBody(mc.gameRenderer.getMainCamera())),
                        "Native body active alongside First-person Model");
                c.takeScreenshot("fp-down-firstperson-mod");
            } else {
                f.await(c, "Peer has its own native lower body", mc -> probe.draws >= 2);
            }
            look(c, 0);
            f.await(c, "Armed with ordinary items", mc -> f.has("fp-ordinary-ready"));
            c.runOnClient(mc -> {
                var host = mc.level.players().stream().filter(p -> p != mc.player).findFirst().orElseThrow();
                mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                        host.getEyePosition().add(0, -.57, 0));
            });
            f.await(c, "Observer rendered the same two items from their third-person grips", mc -> remoteRight >= 2 && remoteLeft >= 2);
            c.takeScreenshot("fp-ordinary-peer");
            f.signal("fp-ordinary-peer");
            f.await(c, "Rendering remote player's real pickaxe swing", mc -> remoteSwings >= 1);
            f.signal("fp-dig-peer");
            f.signal("fp-guest-done");
            f.await(c, "Host finished checking both swings", 150, mc -> f.has("fp-host-done"));
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_FIRST_PERSON_BODY_PEER_OK external={} observedExternalDraws={} nativeDraws={}",
                    external, probe.externalDraws, probe.draws);
        }
    }

    private static void look(LegacyClientContext c, float pitch) {
        c.runOnClient(mc -> {
            mc.setScreen(null);
            mc.options.hideGui = false;
            mc.getToasts().clear();
            mc.gui.getChat().clearMessages(false);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.setYRot(0);
            mc.player.yRotO = 0;
            mc.player.yHeadRot = mc.player.yHeadRotO = 0;
            mc.player.yBodyRot = mc.player.yBodyRotO = 0;
            mc.player.setXRot(pitch);
            mc.player.xRotO = pitch;
        });
        c.waitTicks(2);
    }

    private static void save(Minecraft mc, BodyClient.View value) {
        try {
            var m = BodyClient.class.getDeclaredMethod("save", int.class, BodyClient.View.class);
            m.setAccessible(true);
            check((boolean)m.invoke(null, BodyClient.flags(mc.player), value), "Settings save failed");
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static final class Probe implements AutoCloseable {
        private final LegacyClientContext c;
        int draws, externalDraws, bad, hiddenArms, rightHiddenOnly, worldHands, nativeHands, duplicateHands;
        float kneeMin, kneeMax;
        String take;
        private boolean posed;
        private boolean modelMain, modelOff, dig, followDig;
        private int swingFrames;
        private float armAngle, elbow;
        private float angle;
        private final Consumer<RenderPlayerEvent.Post> body = this::body;
        private final Consumer<RenderPlayerEvent.Pre> externalBody = event -> {
            var mc = Minecraft.getInstance();
            if (event.getEntity() != mc.player || !mc.options.getCameraType().isFirstPerson()
                    || !FirstPersonBody.externalRendererPresent()) return;
            try {
                var api = Class.forName("dev.tr7zw.firstperson.api.FirstPersonAPI");
                if ((boolean)api.getMethod("isRenderingPlayer").invoke(null)) externalDraws++;
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        };
        private final Consumer<RenderHandEvent> hand = e -> {
            if (!e.isCanceled()) {
                nativeHands++;
                if (posed && (e.getHand() == InteractionHand.MAIN_HAND ? modelMain : modelOff)) duplicateHands++;
            }
        };
        private final Consumer<RenderFrameEvent.Pre> start = e -> posed = false;
        private final Consumer<RenderFrameEvent.Post> end = e -> shot();

        Probe(LegacyClientContext c) {
            this.c = c;
            c.runOnClient(mc -> {
                NeoForge.EVENT_BUS.addListener(body);
                NeoForge.EVENT_BUS.addListener(externalBody);
                NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, hand);
                NeoForge.EVENT_BUS.addListener(start);
                NeoForge.EVENT_BUS.addListener(end);
            });
        }
        void reset(LegacyClientContext c) {
            c.runOnClient(mc -> {
                draws = bad = worldHands = nativeHands = hiddenArms = rightHiddenOnly = duplicateHands = 0;
                kneeMin = 100;
                kneeMax = -100;
            });
        }
        private void body(RenderPlayerEvent.Post event) {
            var mc = Minecraft.getInstance();
            if (event.getEntity() != mc.player || !mc.options.getCameraType().isFirstPerson()) return;
            if (!FirstPersonBody.drawing(event.getEntity())) return;
            posed = true;
            modelMain = !FirstPersonBody.excludesItem(mc.player, InteractionHand.MAIN_HAND);
            modelOff = !FirstPersonBody.excludesItem(mc.player, InteractionHand.OFF_HAND);
            var m = event.getRenderer().getModel();
            if (m.head.visible || m.hat.visible || !m.body.visible || !m.leftLeg.visible || !m.rightLeg.visible) bad++;
            if (m.leftArm.visible && m.rightArm.visible) worldHands++;
            if (!m.leftArm.visible && !m.rightArm.visible) hiddenArms++;
            if (!m.rightArm.visible && m.leftArm.visible) rightHiddenOnly++;
            armAngle = m.rightArm.xRot;
            elbow = BodyRig.bend(m.rightArm);
            kneeMin = Math.min(kneeMin, BodyRig.bend(m.leftLeg));
            kneeMax = Math.max(kneeMax, BodyRig.bend(m.leftLeg));
            angle = DualCombatClient.spin(mc.player, event.getPartialTick());
            draws++;
        }
        private void shot() {
            var mc = Minecraft.getInstance();
            if (posed && dig && mc.player.swinging && mc.player.swingingArm == InteractionHand.MAIN_HAND
                    && mc.player.swingTime >= 2 && Math.abs(armAngle) + Math.abs(elbow) > .24 && mc.player.walkAnimation.isMoving()) {
                capture(mc, "fp-ordinary-mining");
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_FP_PICKAXE_SWING arm={} elbow={} ticks={} pitch={}",
                        armAngle, elbow, mc.player.swingTime, mc.gameRenderer.getMainCamera().getXRot());
                dig = false;
                followDig = true;
            }
            if (posed && followDig && mc.player.swinging && mc.player.swingingArm == InteractionHand.MAIN_HAND) {
                int tick = mc.player.swingTime;
                if (tick >= 0 && tick < 7 && (swingFrames & 1 << tick) == 0) {
                    swingFrames |= 1 << tick;
                    capture(mc, "fp-mining-tick-" + tick);
                }
            }
            if (!posed || take == null || Math.abs(angle) < 30 || Math.abs(angle) > 330) return;
            if ((take.endsWith("windmill") && mc.gameRenderer.getMainCamera().getXRot() < 50)
                    || (take.endsWith("wheel") && Math.abs(mc.gameRenderer.getMainCamera().getXRot()) > 3)) return;
            capture(mc, take);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_FP_SPIN_CAPTURE {} spin={} pitch={}",
                    take, angle, mc.gameRenderer.getMainCamera().getXRot());
            take = null;
        }
        private static void capture(Minecraft mc, String name) {
            try (var frame = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                var out = mc.gameDirectory.toPath().resolve("screenshots");
                Files.createDirectories(out);
                frame.writeToFile(out.resolve(name + ".png"));
            } catch (Exception error) { throw new AssertionError(error); }
        }
        @Override public void close() {
            c.runOnClient(mc -> {
                actorForMesh = null;
                NeoForge.EVENT_BUS.unregister(body);
                NeoForge.EVENT_BUS.unregister(externalBody);
                NeoForge.EVENT_BUS.unregister(hand);
                NeoForge.EVENT_BUS.unregister(start);
                NeoForge.EVENT_BUS.unregister(end);
            });
        }
    }
    private static void check(boolean condition, String why) { if (!condition) throw new AssertionError(why); }
    private FirstPersonBodyReview() {}
}
