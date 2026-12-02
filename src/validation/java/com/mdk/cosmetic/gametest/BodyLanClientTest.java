package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyInteractions;
import com.mdk.cosmetic.CollectorInteractionMotion.Motion;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;
import java.util.function.Predicate;

/** Two real NeoForge clients, with a temporary loopback-only integrated server. */
final class BodyLanClientTest {
    private static final String GUEST = "BodyGuest";
    private static final String LOWER = "mdk_lower_limb";
    private static final BlockPos LADDER = new BlockPos(4, 100, 0);
    private static final BlockPos BED = new BlockPos(-4, 100, -1);
    private static final BlockPos CONTACT_CHEST = new BlockPos(6, 100, -3);
    private static final BlockPos CONTACT_FURNACE = new BlockPos(9, 100, -3);
    private static final int HOST_FLAGS = BodyNetwork.ALL & ~BodyNetwork.Feature.WALK.bit();
    private static final int GUEST_FLAGS = BodyNetwork.ALL & ~BodyNetwork.Feature.IDLE.bit() & ~BodyNetwork.Feature.BREATHING.bit();

    private BodyLanClientTest() {}

    static boolean runIfRequested(LegacyClientContext context) {
        return LanClientFixture.runIfRequested(context, "MDK_BODY_LAN", "expressionsClient", "body-lan", GUEST,
                server -> {}, BodyLanClientTest::host, BodyLanClientTest::guest);
    }

    private static void host(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        var trace = lowRate() ? context.computeOnClient(mc -> BodyFrameTrace.begin(GUEST)) : null;
        if (trace != null) context.runOnClient(mc -> {
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            mc.options.hideGui = true;
        });
        context.runOnClient(mc -> PacketDistributor.sendToServer(new BodyNetwork.Update(HOST_FLAGS)));
        fixture.await(context, "Host profile confirmation", mc -> BodyClient.flags(mc.player) == HOST_FLAGS);
        fixture.await(context, "Guest join and profile update",
                mc -> remote(mc, GUEST) != null && BodyClient.flags(remote(mc, GUEST)) == GUEST_FLAGS);
        server.runOnServer(mc -> {
            ServerPlayer host = mc.getPlayerList().getPlayers().stream()
                    .filter(player -> !player.getScoreboardName().equals(GUEST)).findFirst().orElseThrow();
            ServerPlayer participant = mc.getPlayerList().getPlayerByName(GUEST);
            for (BlockPos at : BlockPos.betweenClosed(-12, 99, -10, 18, 99, 10))
                IndustryClientTest.set(mc.overworld(), at, Blocks.POLISHED_ANDESITE);
            participant.connection.teleport(.5, 100, .5, -90, 0);
            participant.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            participant.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            participant.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            host.connection.teleport(.5, 100, -5.5, 0, 0);
        });
        fixture.await(context, "Guest checked host StartTracking and settled", mc ->
                fixture.has("ready") && pose(mc, GUEST, player -> !player.isSprinting()
                        && player.walkAnimation.speed() < .02f, sample -> sample.knee == 0 && sample.elbow == 0));
        context.takeScreenshot("body-lan-standing");

        traceStage(context, trace, "walk");
        fixture.signal("walk");
        try {
            fixture.await(context, "Remote walk with visible knee movement", mc ->
                    pose(mc, GUEST, player -> !player.isSprinting() && player.walkAnimation.speed() > .24f,
                            sample -> sample.knee > .08f));
        } catch (AssertionError failure) {
            String observed = context.computeOnClient(mc -> {
                var player = remote(mc, GUEST);
                return player == null ? "missing" : player.position() + " motion=" + player.walkAnimation.speed();
            });
            throw new AssertionError("Guest walk state: " + observed + "; guest local walk=" + fixture.has("walk-moving"), failure);
        }
        context.takeScreenshot("body-lan-walking");

        traceStage(context, trace, "crouch");
        fixture.signal("crouch");
        fixture.await(context, "Remote crouch gait lowers the torso and bends the knee while walking", mc ->
                pose(mc, GUEST, player -> player.isCrouching() && player.walkAnimation.speed() > .10f,
                        sample -> sample.lean >= .32f && sample.knee > .20f));
        context.takeScreenshot("body-lan-crouch");

        traceStage(context, trace, "sprint");
        fixture.signal("sprint");
        fixture.await(context, "Remote sprint flag and forward lean", mc ->
                pose(mc, GUEST, player -> player.isSprinting() && player.walkAnimation.speed() > .4f,
                        sample -> sample.lean > .04f && sample.knee > .15f));
        context.takeScreenshot("body-lan-sprinting");

        traceStage(context, trace, "sword");
        fixture.signal("swing");
        var sword = weapon(context, fixture, "sword", Items.IRON_SWORD);
        context.takeScreenshot("body-lan-sword");

        server.runOnServer(mc -> mc.getPlayerList().getPlayerByName(GUEST)
                .setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE)));
        traceStage(context, trace, "axe");
        fixture.signal("axe");
        var axe = weapon(context, fixture, "axe", Items.IRON_AXE);
        check(sword.distance(axe) > .24f, "Real axe and sword swings use different observed arm poses");
        context.takeScreenshot("body-lan-axe");

        if (trace != null) {
            traceStage(context, trace, "look");
            fixture.signal("look");
            fixture.await(context, "Guest completed controlled yaw and pitch movement", mc -> fixture.has("look-complete"));
            captureContacts(context, server, fixture, trace);
        }
        server.runOnServer(mc -> {
            var level = mc.overworld();
            for (int y = 0; y < 6; y++) {
                IndustryClientTest.set(level, LADDER.south().above(y), Blocks.STONE);
                level.setBlockAndUpdate(LADDER.above(y), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
            }
            var player = mc.getPlayerList().getPlayerByName(GUEST);
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            player.connection.teleport(LADDER.getX() + .5, LADDER.getY(), LADDER.getZ() + .35, 0, 0);
            if (trace != null) mc.getPlayerList().getPlayerByName(fixture.read("host"))
                    .connection.teleport(.5, 100, -5.5, -35, 0);
        });
        fixture.signal("ladder");
        traceStage(context, trace, "ladder");
        try {
            fixture.await(context, "Both clients observe vanilla ladder ascent and the observer sees articulated limbs", mc ->
                    fixture.has("ladder-moving") &&
                    pose(mc, GUEST, player -> player.onClimbable() && player.getY() > LADDER.getY() + .50,
                            sample -> sample.leftArm < -.9f && sample.elbow > .2f && sample.knee > .1f));
        } catch (AssertionError failure) {
            String observed = context.computeOnClient(mc -> {
                var player = remote(mc, GUEST);
                return player == null ? "missing" : player.position() + " climbable=" + player.onClimbable();
            });
            throw new AssertionError("Guest ladder state: " + observed + "; guest local ascent=" + fixture.has("ladder-moving"), failure);
        }
        context.takeScreenshot("body-lan-ladder");

        server.runOnServer(mc -> {
            var level = mc.overworld();
            level.setDayTime(13500);
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, mc);
            var bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
            level.setBlockAndUpdate(BED, bed.setValue(BedBlock.PART, BedPart.FOOT));
            level.setBlockAndUpdate(BED.south(), bed.setValue(BedBlock.PART, BedPart.HEAD));
            var player = mc.getPlayerList().getPlayerByName(GUEST);
            player.connection.teleport(BED.getX() + .5, BED.getY(), BED.getZ() - .5, 0, 0);
        });
        fixture.signal("bed");
        fixture.await(context, "Sleeping in a real bed preserves the custom sleep pose on the observer", mc ->
                pose(mc, GUEST, LivingEntity::isSleeping, sample -> sample.headRoll > .03f
                        && sample.knee > .23f && sample.knee < .36f && sample.elbow > .27f && sample.elbow < .5f));
        context.takeScreenshot("body-lan-sleeping");

        fixture.signal("disable");
        fixture.await(context, "Remote opt-out resets joints while movement still replicates", mc ->
                pose(mc, GUEST, player -> BodyClient.flags(player) == 0 && player.walkAnimation.speed() > .25f,
                        sample -> sample.knee == 0 && sample.elbow == 0));
        if (trace != null) context.runOnClient(mc -> {
            trace.write(mc.gameDirectory.toPath().resolve("body-lan-low-rate.tsv"));
            check(trace.size() > 80, "Low-rate observer must have rendered the actual guest poses");
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_LOW_RATE_OBSERVER_OK frames={}", trace.size());
        });
        LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_BODY_LAN_OK two clients: StartTracking, standing, walk, crouch walk, sprint, sword, axe, armor and held joints, ladder, sleep, opt-out. Guest log: {}",
                fixture.log());
    }

    private static void guest(LegacyClientContext context, LanClientFixture fixture) {
        String host = fixture.read("host");
        fixture.await(context, "Guest received host's stored tracked profile",
                mc -> remote(mc, host) != null && BodyClient.flags(remote(mc, host)) == HOST_FLAGS);
        context.runOnClient(mc -> PacketDistributor.sendToServer(new BodyNetwork.Update(GUEST_FLAGS)));
        fixture.await(context, "Guest has loaded the test lane and equipped the sword", mc ->
                mc.screen == null && mc.player != null && mc.player.onGround() && mc.player.blockPosition().getY() == 100
                        && mc.player.getMainHandItem().is(Items.IRON_SWORD));
        fixture.signal("ready");
        fixture.await(context, "Walk requested", mc -> fixture.has("walk"));
        holdUntil(context, fixture, "crouch", mc -> {
            mc.options.keyUp.setDown(true);
            if (mc.player.walkAnimation.speed() > .24f && !fixture.has("walk-moving")) fixture.signal("walk-moving");
        });
        holdUntil(context, fixture, "sprint", mc -> {
            mc.options.keyUp.setDown(true);
            mc.options.keyShift.setDown(true);
        });
        holdUntil(context, fixture, "swing", mc -> {
            mc.options.keyUp.setDown(true);
            mc.options.keyShift.setDown(false);
            mc.options.keySprint.setDown(true);
        });
        context.runOnClient(mc -> {
            mc.options.keySprint.setDown(false);
            mc.options.keyUp.setDown(false);
            mc.player.setSprinting(false);
        });
        swing(context, fixture, "sword", "axe");
        fixture.await(context, "Axe appears in the actual selected slot", mc -> mc.player.getMainHandItem().is(Items.IRON_AXE));
        if (lowRate()) exerciseContacts(context, fixture);
        else swing(context, fixture, "axe", "ladder");
        fixture.await(context, "Guest placed in the vanilla ladder", mc -> mc.player.onClimbable());
        fixture.await(context, "Guest climbs above the bottom ladder rung", mc -> {
            mc.options.keyUp.setDown(true);
            mc.options.keyJump.setDown(true);
            return mc.player.onClimbable() && mc.player.getY() > LADDER.getY() + .85;
        });
        context.runOnClient(mc -> {
            mc.options.keyJump.setDown(false);
            mc.options.keyUp.setDown(false);
        });
        fixture.signal("ladder-moving");
        holdUntil(context, fixture, "bed", mc -> mc.options.keyShift.setDown(true));
        context.runOnClient(mc -> mc.options.keyShift.setDown(false));
        fixture.await(context, "Real bed and guest approach loaded", mc ->
                mc.level.getBlockState(BED).is(Blocks.RED_BED) && mc.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(BED)) < 4);
        IndustryClientTest.use(context, BED, Direction.UP);
        fixture.await(context, "Vanilla bed accepts the guest", mc -> mc.player.isSleeping());
        fixture.await(context, "Opt-out requested", mc -> fixture.has("disable"));
        context.runOnClient(mc -> mc.getConnection().send(
                new ServerboundPlayerCommandPacket(mc.player, ServerboundPlayerCommandPacket.Action.STOP_SLEEPING)));
        fixture.await(context, "Guest left the bed", mc -> !mc.player.isSleeping() && mc.screen == null);
        context.runOnClient(mc -> PacketDistributor.sendToServer(new BodyNetwork.Update(0)));
        holdUntil(context, fixture, "finished", mc -> mc.options.keyDown.setDown(true));
        context.runOnClient(mc -> mc.options.keyDown.setDown(false));
        if (lowRate()) {
            int allowed = BodyFrameTrace.movementAllowed(), skipped = BodyFrameTrace.movementDeferred();
            check(allowed >= 12 && skipped >= allowed * 3, "Movement updates were really reduced on the guest");
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_LOW_RATE_GUEST_OK updates={} deferred={}", allowed, skipped);
        }
    }

    private static boolean lowRate() { return "true".equalsIgnoreCase(System.getenv("MDK_BODY_LOW_RATE")); }

    private static void traceStage(LegacyClientContext context, BodyFrameTrace.Trace trace, String stage) {
        if (trace != null) context.runOnClient(mc -> trace.stage = stage);
    }

    private static void captureContacts(LegacyClientContext context, LegacyClientContext.Server server,
                                        LanClientFixture fixture, BodyFrameTrace.Trace trace) {
        traceStage(context, trace, "chest");
        server.runOnServer(mc -> {
            var level = mc.overworld();
            level.setBlockAndUpdate(CONTACT_CHEST, Blocks.CHEST.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            guest.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            guest.connection.teleport(6.5, 100, -1.55, 180, 35);
            mc.getPlayerList().getPlayerByName(fixture.read("host")).connection.teleport(9.5, 100.45, -1.10, 103, 8);
        });
        fixture.signal("contact-chest");
        fixture.await(context, "Observer receives a real chest-opening gesture", mc -> liveContact(mc, Motion.CHEST_OPEN));
        context.takeScreenshot("body-lan-chest-contact");
        fixture.signal("contact-chest-observed");
        fixture.await(context, "Guest closes the chest", mc -> fixture.has("contact-chest-closed"));

        traceStage(context, trace, "furnace");
        server.runOnServer(mc -> {
            var level = mc.overworld();
            level.setBlockAndUpdate(CONTACT_FURNACE, Blocks.FURNACE.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            guest.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.COAL, 3));
            guest.connection.teleport(9.5, 100, -1.55, 180, 35);
            mc.getPlayerList().getPlayerByName(fixture.read("host")).connection.teleport(12.5, 100.45, -1.10, 103, 8);
        });
        fixture.signal("contact-furnace");
        fixture.await(context, "Observer receives the real fuel placement gesture", mc -> liveContact(mc, Motion.FURNACE_FUEL));
        context.takeScreenshot("body-lan-furnace-contact");
        fixture.signal("contact-furnace-observed");
        fixture.await(context, "Guest closes the furnace", mc -> fixture.has("contact-furnace-closed"));
    }

    private static boolean liveContact(Minecraft mc, Motion motion) {
        var actor = remote(mc, GUEST);
        if (actor == null) return false;
        var contact = BodyInteractions.pose(actor, .5f);
        return contact != null && contact.motion() == motion && contact.progress() >= .43f;
    }

    private static void exerciseContacts(LegacyClientContext context, LanClientFixture fixture) {
        swing(context, fixture, "axe", "look");
        for (int tick = 0; tick < 38; tick++) {
            int frame = tick;
            context.runOnClient(mc -> {
                mc.player.setYRot((float) (-90 + 45 * Math.sin(frame * Math.PI / 38)));
                mc.player.setXRot((float) (24 * Math.sin(frame * Math.PI / 38)));
            });
            context.waitTick();
        }
        fixture.signal("look-complete");
        fixture.await(context, "Chest and guest are in place", mc -> fixture.has("contact-chest")
                && mc.level.getBlockState(CONTACT_CHEST).is(Blocks.CHEST)
                && mc.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(CONTACT_CHEST)) < 4);
        IndustryClientTest.use(context, CONTACT_CHEST, Direction.SOUTH);
        fixture.await(context, "Guest actually opens the chest", mc ->
                mc.player.containerMenu instanceof net.minecraft.world.inventory.ChestMenu);
        fixture.await(context, "Chest gesture appeared on the other client", mc -> fixture.has("contact-chest-observed"));
        context.runOnClient(mc -> mc.player.closeContainer());
        context.waitForScreen(null);
        fixture.signal("contact-chest-closed");

        fixture.await(context, "Furnace and coal are ready", mc -> fixture.has("contact-furnace")
                && mc.level.getBlockState(CONTACT_FURNACE).is(Blocks.FURNACE) && mc.player.getMainHandItem().is(Items.COAL)
                && mc.player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(CONTACT_FURNACE)) < 4);
        IndustryClientTest.use(context, CONTACT_FURNACE, Direction.SOUTH);
        fixture.await(context, "Guest actually opens the furnace", mc ->
                mc.player.containerMenu instanceof net.minecraft.world.inventory.AbstractFurnaceMenu);
        context.waitTicks(7);
        context.runOnClient(mc -> {
            var menu = mc.player.containerMenu;
            var coal = menu.slots.stream().filter(slot -> slot.getItem().is(Items.COAL)).findFirst().orElseThrow();
            mc.gameMode.handleInventoryMouseClick(menu.containerId, coal.index, 0, ClickType.QUICK_MOVE, mc.player);
        });
        fixture.await(context, "Coal actually reached the fuel slot", mc -> mc.player.containerMenu.getSlot(1).getItem().is(Items.COAL));
        fixture.await(context, "Fuel gesture appeared on the other client", mc -> fixture.has("contact-furnace-observed"));
        context.runOnClient(mc -> mc.player.closeContainer());
        context.waitForScreen(null);
        fixture.signal("contact-furnace-closed");
        fixture.await(context, "Host moves guest to the ladder", mc -> fixture.has("ladder"));
    }

    private static void holdUntil(LegacyClientContext context, LanClientFixture fixture, String stage, Consumer<Minecraft> keys) {
        fixture.await(context, "Host reaches " + stage, client -> {
            if (fixture.has(stage)) return true;
            // Keep virtual movement keys down even if focus changes between the two real windows.
            keys.accept(client);
            return false;
        });
    }

    private static void swing(LegacyClientContext context, LanClientFixture fixture, String weapon, String next) {
        fixture.await(context, "Observer is recording " + weapon, mc -> fixture.has(weapon + "-recording"));
        int attempts = 0;
        for (int attempt = 0; attempt < 18 && !fixture.has(next); attempt++) {
            context.runOnClient(mc -> mc.player.swing(InteractionHand.MAIN_HAND));
            attempts++;
            // Give every authored sword or axe clip its full turn before a retry.
            context.waitTicks(16);
        }
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_LAN_SWING_INPUT weapon={} attempts={}", weapon, attempts);
        fixture.await(context, "Host observed the swing before " + next, mc -> fixture.has(next));
    }

    private record Swing(float pitch, float yaw, float roll, float elbow) {
        float distance(Swing other) {
            return (float) Math.sqrt(Math.pow(pitch - other.pitch, 2) + Math.pow(yaw - other.yaw, 2)
                    + Math.pow(roll - other.roll, 2) + Math.pow(elbow - other.elbow, 2));
        }
    }

    private static Swing weapon(LegacyClientContext context, LanClientFixture fixture, String name, Item weapon) {
        fixture.await(context, "Remote weapon is equipped and the previous swing completed for " + weapon, mc -> {
            var actor = remote(mc, GUEST);
            return actor != null && actor.getMainHandItem().is(weapon) && !actor.swinging && actor.getAttackAnim(0) == 0;
        });
        var observation = new SwingObservation(weapon);
        Consumer<RenderPlayerEvent.Post> record = observation::sample;
        Consumer<RenderFrameEvent.Post> frame = ignored -> observation.renderFrames++;
        Consumer<RenderLivingEvent.Post<?, ?>> living = event -> {
            if (event.getEntity() instanceof RemotePlayer actor && actor.getGameProfile().getName().equals(GUEST))
                observation.livingPosts++;
        };
        context.runOnClient(mc -> {
            NeoForge.EVENT_BUS.addListener(record);
            NeoForge.EVENT_BUS.addListener(frame);
            NeoForge.EVENT_BUS.addListener(living);
        });
        try {
            fixture.await(context, "Observer actually draws the remote player before using " + weapon, mc -> {
                aimAt(mc, remote(mc, GUEST));
                return observation.actorFrames >= 3;
            });
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_LAN_CAMERA {} {}", name,
                    context.computeOnClient(mc -> describeCamera(mc, remote(mc, GUEST))));
            fixture.signal(name + "-recording");
            fixture.await(context, "Remote swing, grip and armor alignment for " + weapon,
                    mc -> observation.nativeFrames > 0 && observation.pose != null);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_LAN_RENDER {} {}", name, observation.describe());
            return observation.pose;
        } catch (AssertionError failure) {
            String observed = context.computeOnClient(mc -> observation.describe() + " " + describeCamera(mc, remote(mc, GUEST)));
            context.takeScreenshot("body-lan-" + name + "-not-observed");
            throw new AssertionError("Remote " + name + " " + observed, failure);
        } finally {
            context.runOnClient(mc -> {
                NeoForge.EVENT_BUS.unregister(record);
                NeoForge.EVENT_BUS.unregister(frame);
                NeoForge.EVENT_BUS.unregister(living);
            });
        }
    }

    private static final class SwingObservation {
        private final Item weapon;
        private final String family;
        private Swing pose;
        private int renderFrames, playerEvents, livingPosts, actorFrames, equippedFrames, stationaryFrames, nativeFrames, clipFrames;
        private float minimumElbow;
        private String lastClip = "none";

        SwingObservation(Item weapon) {
            this.weapon = weapon;
            family = "combat/" + BuiltInRegistries.ITEM.getKey(weapon).getPath() + "/";
        }

        void sample(RenderPlayerEvent.Post event) {
            playerEvents++;
            if (!(event.getEntity() instanceof RemotePlayer actor) || !actor.getGameProfile().getName().equals(GUEST)) return;
            actorFrames++;
            if (!actor.getMainHandItem().is(weapon)) return;
            equippedFrames++;
            float partial = event.getPartialTick();
            if (actor.getAttackAnim(partial) >= .25f) nativeFrames++;
            if (actor.walkAnimation.speed() > .04f) return;
            stationaryFrames++;
            var action = BodyContextLanTest.action(actor, partial);
            if (action == null) return;
            lastClip = action.id();
            if (!action.id().startsWith(family) || action.mirrored() || action.hand() != InteractionHand.MAIN_HAND) return;
            clipFrames++;
            var model = event.getRenderer().getModel();
            minimumElbow = Math.min(minimumElbow, model.rightArm.getChild(LOWER).xRot);
            if (pose == null && minimumElbow <= -.2f) pose = checkRenderedSwing(model);
        }

        String describe() {
            return "frames=" + renderFrames + " playerEvents=" + playerEvents + " actor=" + actorFrames
                    + " actorLivingPosts=" + livingPosts + " equipped=" + equippedFrames + " stationary=" + stationaryFrames
                    + " vanilla=" + nativeFrames + " clip=" + clipFrames + " last=" + lastClip + " minElbow=" + minimumElbow;
        }
    }

    static void aimAt(Minecraft mc, AbstractClientPlayer actor) {
        if (mc.player == null || actor == null) return;
        if (mc.getCameraEntity() != mc.player) mc.setCameraEntity(mc.player);
        if (mc.options.getCameraType() != CameraType.FIRST_PERSON) mc.options.setCameraType(CameraType.FIRST_PERSON);
        var direction = actor.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) (Mth.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG));
        mc.player.setXRot((float) (-Mth.atan2(direction.y, direction.horizontalDistance()) * Mth.RAD_TO_DEG));
    }

    static String describeCamera(Minecraft mc, AbstractClientPlayer actor) {
        var camera = mc.gameRenderer.getMainCamera();
        var view = Vec3.directionFromRotation(camera.getXRot(), camera.getYRot());
        String cameraEntity = camera.getEntity() == null ? "none" : camera.getEntity().getScoreboardName();
        String result = "camera=" + mc.options.getCameraType() + "/" + cameraEntity + "@" + camera.getPosition()
                + " look=" + view + " screen=" + (mc.screen == null ? "none" : mc.screen.getClass().getSimpleName());
        if (actor == null) return result + " actorMissing";
        double dot = view.dot(actor.getBoundingBox().getCenter().subtract(camera.getPosition()).normalize());
        return result + " actorPos=" + actor.position() + " facingDot=" + dot + " alive=" + actor.isAlive()
                + " sleeping=" + actor.isSleeping() + " invisible=" + actor.isInvisible();
    }

    private static <T extends LivingEntity> Swing checkRenderedSwing(PlayerModel<T> model) {
        var lead = model.rightArm;
        var elbow = lead.getChild(LOWER);
        var armor = new HumanoidModel<T>(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));
        model.copyPropertiesTo(armor);
        check(Math.abs(armor.rightArm.getChild(LOWER).xRot - elbow.xRot) < .0001,
                "Vanilla iron chestplate follows the articulated arm");
        PoseStack hand = new PoseStack();
        model.translateToHand(HumanoidArm.RIGHT, hand);
        PoseStack rigid = new PoseStack();
        float saved = elbow.xRot;
        try {
            elbow.xRot = 0;
            model.translateToHand(HumanoidArm.RIGHT, rigid);
        } finally {
            elbow.xRot = saved;
        }
        check(!rigid.last().pose().equals(hand.last().pose(), .01f), "Weapon transform tracks the forearm joint");
        return new Swing(lead.xRot, lead.yRot, lead.zRot, elbow.xRot);
    }

    private static RemotePlayer remote(Minecraft client, String name) {
        if (client.level != null) {
            for (var player : client.level.players()) {
                if (player instanceof RemotePlayer remote && remote.getScoreboardName().equals(name)) return remote;
            }
        }
        return null;
    }

    private record Pose(float knee, float elbow, float lean, float leftArm, float headRoll) {}

    private static boolean pose(Minecraft client, String name, Predicate<RemotePlayer> state, Predicate<Pose> expected) {
        RemotePlayer player = remote(client, name);
        if (player == null || !state.test(player)) return false;
        var model = ((PlayerRenderer) client.getEntityRenderDispatcher().getRenderer(player)).getModel();
        model.crouching = player.isCrouching();
        model.attackTime = player.getAttackAnim(.5f);
        model.setupAnim(player, player.walkAnimation.position(.5f), player.walkAnimation.speed(.5f),
                player.tickCount + .5f, 0, 0);
        float knee = Math.max(Math.abs(model.leftLeg.getChild(LOWER).xRot), Math.abs(model.rightLeg.getChild(LOWER).xRot));
        float elbow = Math.max(Math.abs(model.leftArm.getChild(LOWER).xRot), Math.abs(model.rightArm.getChild(LOWER).xRot));
        return expected.test(new Pose(knee, elbow, model.body.xRot, model.leftArm.xRot, model.head.zRot));
    }

    private static void check(boolean valid, String detail) {
        if (!valid) throw new AssertionError(detail);
    }
}
