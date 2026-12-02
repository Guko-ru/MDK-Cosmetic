package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyMotionLibrary;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.lang.reflect.Method;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.LoggerFactory;

/** Exercise real gesture inputs, ownership and profile lifecycle in two connected clients. */
final class BodyContextLanTest {
    private static final String GUEST = "BodyContextGuest";
    private static final String LOWER = "mdk_lower_limb";
    private static final int COMBAT_FLAGS = BodyNetwork.ALL & ~BodyNetwork.Feature.IDLE.bit() & ~BodyNetwork.Feature.BREATHING.bit();
    private static final int DISABLED_COMBAT = COMBAT_FLAGS & ~BodyNetwork.Feature.COMBAT.bit();
    private static final List<Weapon> WEAPONS = List.of(
            new Weapon("iron", Items.IRON_SWORD, InteractionHand.MAIN_HAND, HumanoidArm.RIGHT, false, false,
                    List.of("iron_sword/guard_cross", "iron_sword/iron_riposte", "iron_sword/guard_thrust")),
            new Weapon("diamond", Items.DIAMOND_SWORD, InteractionHand.MAIN_HAND, HumanoidArm.LEFT, true, false,
                    List.of("diamond_sword/facet_cross", "diamond_sword/facet_rise", "diamond_sword/clear_point")),
            new Weapon("trident", Items.TRIDENT, InteractionHand.OFF_HAND, HumanoidArm.LEFT, false, false,
                    List.of("trident/forked_thrust", "trident/fork_sweep")),
            new Weapon("mace-hidden", Items.MACE, InteractionHand.MAIN_HAND, HumanoidArm.RIGHT, false, true,
                    List.of("mace/falling_weight", "mace/outer_crush")),
            new Weapon("collector-t1", CollectorSwordProgress.create(1), InteractionHand.MAIN_HAND, HumanoidArm.RIGHT,
                    false, false, List.of("collector_t1/shard_arc", "collector_t1/anchor_point", "collector_t1/glass_cut")),
            new Weapon("collector-t2", CollectorSwordProgress.create(2), InteractionHand.MAIN_HAND, HumanoidArm.LEFT,
                    true, false, List.of("collector_t2/memory_cross", "collector_t2/relay_backcut", "collector_t2/vault_rise")),
            new Weapon("collector-t3", CollectorSwordProgress.create(3), InteractionHand.MAIN_HAND, HumanoidArm.RIGHT,
                    false, false, List.of("collector_t3/rift_diagonal", "collector_t3/echo_needle", "collector_t3/rift_return")),
            new Weapon("collector-t4", CollectorSwordProgress.create(4), InteractionHand.MAIN_HAND, HumanoidArm.LEFT,
                    true, false, List.of("collector_t4/cinder_meteor", "collector_t4/ash_sun", "collector_t4/void_column")),
            new Weapon("multitool", MDKCosmetic.COLLECTOR_PICKAXE.get(), InteractionHand.MAIN_HAND, HumanoidArm.RIGHT,
                    false, false, List.of("multitool/guided_pick", "multitool/bit_sweep")));

    private record Weapon(String name, ItemStack stack, InteractionHand hand, HumanoidArm dominant, boolean mirrored,
                          boolean lookAway, List<String> sequence) {
        private Weapon(String name, Item item, InteractionHand hand, HumanoidArm dominant, boolean mirrored,
                       boolean lookAway, List<String> sequence) {
            this(name, new ItemStack(item), hand, dominant, mirrored, lookAway, sequence);
        }

        boolean inHand(AbstractClientPlayer player) {
            var held = player.getItemInHand(hand);
            return held.is(stack.getItem()) && (!stack.is(MDKCosmetic.COLLECTOR_SWORD.get())
                    || CollectorSwordProgress.tier(held) == CollectorSwordProgress.tier(stack));
        }
    }
    record Action(String id, boolean mirrored, InteractionHand hand) {}

    private static final Method STATE_OF = getMethod("com.mdk.cosmetic.client.eyes.BodyMotionState", "of",
            AbstractClientPlayer.class);
    private static final Method STATE_ACTION = getMethod("com.mdk.cosmetic.client.eyes.BodyMotionState", "action",
            AbstractClientPlayer.class, float.class);
    private static final Method ACTION_CLIP = getMethod("com.mdk.cosmetic.client.eyes.BodyMotionState$Action", "clip");
    private static final Method ACTION_MIRRORED = getMethod("com.mdk.cosmetic.client.eyes.BodyMotionState$Action", "mirrored");
    private static final Method ACTION_HAND = getMethod("com.mdk.cosmetic.client.eyes.BodyMotionState$Action", "hand");

    private static boolean collectFrames;
    private static final LinkedHashSet<Action> FRAMES = new LinkedHashSet<>();
    private static boolean recordDeferred;
    private static int resumedFrames;
    private static final LinkedHashSet<Action> RESUMED_ACTIONS = new LinkedHashSet<>();
    private static final RenderWarmup WARMUP = new RenderWarmup();
    private BodyContextLanTest() {}

    private static void sampleFrame(RenderPlayerEvent.Post event) {
        WARMUP.playerEvents++;
        if (!(event.getEntity() instanceof RemotePlayer actor) || !actor.getGameProfile().getName().equals(GUEST)) return;
        var model = event.getRenderer().getModel();
        WARMUP.frame(actor.tickCount, System.nanoTime());
        if (!collectFrames && !recordDeferred) return;
        var pose = action(actor, event.getPartialTick());
        if (recordDeferred) {
            resumedFrames++;
            if (pose != null && pose.id().startsWith("combat/")) RESUMED_ACTIONS.add(pose);
            return;
        }
        if (pose == null || !pose.id().startsWith("combat/") || FRAMES.contains(pose)) return;
        float bend = (pose.mirrored() ? model.leftArm : model.rightArm).getChild(LOWER).xRot;
        if (Math.abs(bend) > .12f) {
            FRAMES.add(pose);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_RENDERED_STRIKE clip={} actorTick={} elbow={}",
                    pose.id(), actor.tickCount, bend);
        }
    }

    private static final class RenderWarmup {
        private static final long FRAME_GAP = TimeUnit.MILLISECONDS.toNanos(180);
        private static final long SERVER_GAP = TimeUnit.MILLISECONDS.toNanos(135);
        private static final long WARM_SPAN = TimeUnit.MILLISECONDS.toNanos(400);
        private long firstFrame, lastFrame;
        private int initialTick, distinctTicks, frames, lastTick, frameEvents, playerEvents, actorEvents, livingPosts;
        private volatile long lastServerTick;
        private volatile int serverTicks;

        void reset() {
            resetStreak();
            frameEvents = playerEvents = actorEvents = livingPosts = 0;
        }

        private void resetStreak() {
            firstFrame = lastFrame = 0;
            frames = distinctTicks = 0;
        }

        void frame(int tick, long now) {
            actorEvents++;
            if (lastFrame == 0 || now - lastFrame > FRAME_GAP) {
                resetStreak();
                firstFrame = now;
                initialTick = tick;
                lastTick = tick;
            } else if (lastTick != tick) {
                distinctTicks++;
                lastTick = tick;
            }
            frames++;
            lastFrame = now;
        }

        void serverTick(ServerTickEvent.Post ignored) {
            long now = System.nanoTime();
            serverTicks = now - lastServerTick > SERVER_GAP ? 0 : Math.min(serverTicks + 1, 10);
            lastServerTick = now;
        }

        boolean ready(long now) {
            return frames >= 8 && distinctTicks >= 7 && lastFrame - firstFrame >= WARM_SPAN
                    && now - lastFrame <= FRAME_GAP && serverTicks >= 8 && now - lastServerTick <= SERVER_GAP;
        }

        String describe() {
            return "renderFrames=" + frameEvents + " playerEvents=" + playerEvents + " actorEvents=" + actorEvents
                    + " actorLivingPosts=" + livingPosts + " stableFrames=" + frames + " actorTicks=" + (lastTick - initialTick)
                    + " distinctTicks=" + distinctTicks
                    + " serverTicks=" + serverTicks;
        }
    }

    private static void warm(LegacyClientContext context, LanClientFixture fixture, String stage) {
        context.runOnClient(mc -> WARMUP.reset());
        try {
            fixture.await(context, "Stable server ticks and visible actor frames before " + stage, mc -> {
                BodyLanClientTest.aimAt(mc, remote(mc));
                return WARMUP.ready(System.nanoTime());
            });
        } catch (AssertionError error) {
            String diagnostic = context.computeOnClient(mc -> WARMUP.describe() + " " + BodyLanClientTest.describeCamera(mc, remote(mc)));
            context.takeScreenshot("body-context-" + stage.replace(' ', '-') + "-not-observed");
            throw new AssertionError("Warm scene " + stage + " " + diagnostic, error);
        }
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_WARM_SCENE {} {}", stage,
                context.computeOnClient(mc -> WARMUP.describe() + " " + BodyLanClientTest.describeCamera(mc, remote(mc))));
    }

    static boolean runIfRequested(LegacyClientContext context) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_BODY_CONTEXT_LAN"))) return false;
        return LanClientFixture.runIfRequested(context, "MDK_BODY_CONTEXT_LAN", "expressionsClient", "body-context-lan",
                GUEST, server -> server.runOnServer(game -> {
                    for (var pos : BlockPos.betweenClosed(-7, 99, -7, 7, 99, 7))
                        IndustryClientTest.set(game.overworld(), pos, Blocks.POLISHED_ANDESITE);
                }), BodyContextLanTest::host, BodyContextLanTest::guest);
    }

    private static void host(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        fixture.await(context, "Real guest joined", mc -> mc.getConnection().getPlayerInfo(GUEST) != null);
        server.runOnServer(mc -> {
            var host = mc.getPlayerList().getPlayerByName(fixture.read("host"));
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            place(host, .5, -4.5, 0);
            place(guest, .5, .5, 180);
        });
        fixture.signal("arena");
        fixture.await(context, "Remote actor enabled combat and disabled idle and breathing",
                mc -> remote(mc) != null && BodyClient.flags(remote(mc)) == COMBAT_FLAGS);

        Consumer<RenderPlayerEvent.Post> recorder = BodyContextLanTest::sampleFrame;
        Consumer<RenderFrameEvent.Post> frame = ignored -> WARMUP.frameEvents++;
        Consumer<RenderLivingEvent.Post<?, ?>> living = event -> {
            if (event.getEntity() instanceof RemotePlayer actor && actor.getGameProfile().getName().equals(GUEST))
                WARMUP.livingPosts++;
        };
        Consumer<ServerTickEvent.Post> serverPulse = WARMUP::serverTick;
        context.runOnClient(mc -> {
            NeoForge.EVENT_BUS.addListener(recorder);
            NeoForge.EVENT_BUS.addListener(frame);
            NeoForge.EVENT_BUS.addListener(living);
            NeoForge.EVENT_BUS.addListener(serverPulse);
        });
        try {
            for (var weapon : WEAPONS) {
                context.runOnClient(mc -> { collectFrames = false; FRAMES.clear(); });
                stage(server, weapon.hand(), weapon.stack());
                fixture.signal(weapon.name());
                fixture.await(context, "Weapon and dominant arm replicated for " + weapon.name(), mc -> equipped(remote(mc), weapon));
                warm(context, fixture, weapon.name());
                if (weapon.lookAway()) {
                    context.runOnClient(mc -> mc.player.setYRot(mc.player.getYRot() + 180));
                    context.waitTicks(5);
                }
                context.runOnClient(mc -> collectFrames = !weapon.lookAway());
                fixture.signal(weapon.name() + "-start");
                for (int i = 0; i < weapon.sequence().size(); i++) {
                    String id = "combat/" + weapon.sequence().get(i);
                    String step = weapon.name() + "-" + i;
                    if (weapon.lookAway() && i == 0) {
                        fixture.await(context, "Hidden swing completed locally " + id, mc -> fixture.has(step + "-actor"));
                        continue;
                    }
                    if (weapon.lookAway()) {
                        fixture.await(context, "Hidden swing finished while the observer looked away",
                                mc -> fixture.has("hidden-ready-to-face"));
                        context.runOnClient(mc -> BodyLanClientTest.aimAt(mc, remote(mc)));
                        context.waitTicks(3);
                        context.runOnClient(mc -> collectFrames = true);
                        fixture.signal("face-combo");
                    }
                    observe(context, fixture, id, weapon.hand(), weapon.mirrored(), true);
                    fixture.await(context, "Actor confirmed same animation " + id, mc -> fixture.has(step + "-actor"));
                    fixture.signal(step + "-observer");
                }
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_COMBO_LAN series={} dominant={} hand={} clips={}",
                        weapon.name(), weapon.dominant(), weapon.hand(), weapon.sequence());
            }
            stressObserver(context, server, fixture);
        } finally {
            context.runOnClient(mc -> {
                collectFrames = false;
                FRAMES.clear();
                NeoForge.EVENT_BUS.unregister(recorder);
                NeoForge.EVENT_BUS.unregister(frame);
                NeoForge.EVENT_BUS.unregister(living);
                NeoForge.EVENT_BUS.unregister(serverPulse);
            });
        }
        stage(server, InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        fixture.signal("shield");
        observe(context, fixture, "use/shield_raise", InteractionHand.OFF_HAND, true, false);
        fixture.signal("shield-seen");
        observe(context, fixture, "use/shield_relax", InteractionHand.OFF_HAND, true, false);
        fixture.signal("shield-relaxed");

        stage(server, InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
        fixture.signal("opt-out");
        fixture.await(context, "Combat-only toggle is visible to the other client",
                mc -> remote(mc) != null && BodyClient.flags(remote(mc)) == DISABLED_COMBAT);
        fixture.signal("opt-out-seen");
        fixture.await(context, "Native fallback swing is still visible, with rigid elbows", mc -> fallback(remote(mc), mc));
        fixture.signal("opt-out-swing");

        fixture.await(context, "The guest disconnects from the live game", mc -> mc.getConnection().getPlayerInfo(GUEST) == null);
        fixture.signal("rejoin-allowed");
        fixture.await(context, "A newly tracked actor still uses the persisted opt-out",
                mc -> remote(mc) != null && BodyClient.flags(remote(mc)) == DISABLED_COMBAT && fixture.has("rejoined"));
        fixture.signal("restore");
        fixture.await(context, "Re-enabled combat replicated to the observer",
                mc -> remote(mc) != null && BodyClient.flags(remote(mc)) == COMBAT_FLAGS);
        fixture.signal("restore-seen");
        observe(context, fixture, "combat/diamond_sword/facet_cross", InteractionHand.MAIN_HAND, false, true);
        LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_BODY_CONTEXT_LAN_OK weapon sequences, mirrored main arm, off hand, hidden tracking, shield raise/release, native opt-out fallback, reconnect and restore; guest log: {}",
                fixture.log());
    }

    private static void guest(LegacyClientContext context, LanClientFixture fixture) {
        fixture.await(context, "Guest stage has a real floor and observer", mc -> fixture.has("arena") && mc.player != null
                && mc.player.onGround() && mc.player.getY() == 100 && mc.screen == null);
        context.runOnClient(mc -> PacketDistributor.sendToServer(new BodyNetwork.Update(COMBAT_FLAGS)));
        for (var weapon : WEAPONS) {
            fixture.await(context, weapon.name() + " ready on native inventory", mc -> fixture.has(weapon.name())
                    && weapon.inHand(mc.player));
            context.runOnClient(mc -> {
                mc.options.mainHand().set(weapon.dominant());
                mc.options.broadcastOptions();
            });
            fixture.await(context, "Ready for " + weapon.name(), mc -> fixture.has(weapon.name() + "-start"));
            for (int i = 0; i < weapon.sequence().size(); i++) {
                if (weapon.lookAway() && i == 1) {
                    fixture.signal("hidden-ready-to-face");
                    fixture.await(context, "Observer faces the tracked actor again", mc -> fixture.has("face-combo"));
                }
                String id = "combat/" + weapon.sequence().get(i);
                String step = weapon.name() + "-" + i;
                int swingTick = context.computeOnClient(mc -> {
                    mc.player.swing(weapon.hand());
                    return mc.player.tickCount;
                });
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_ACTOR_SWING weapon={} variant={} tick={}",
                        weapon.name(), i, swingTick);
                fixture.await(context, "Actor sees " + id,
                        mc -> matches(action(mc.player), id, weapon.hand(), weapon.mirrored()));
                fixture.signal(step + "-actor");
                // A player keeps their own rhythm even when watching their peer takes several frames.
                context.waitFor(mc -> mc.player.tickCount >= swingTick + 11);
            }
            String last = weapon.name() + "-" + (weapon.sequence().size()-1) + "-observer";
            fixture.await(context, "Observer saw the full " + weapon.name() + " series", mc -> fixture.has(last));
        }
        stressActor(context, fixture);
        fixture.await(context, "Actual shield reached the offhand slot", mc -> fixture.has("shield")
                && mc.player.getOffhandItem().is(Items.SHIELD) && mc.player.getMainArm() == HumanoidArm.RIGHT);
        context.runOnClient(mc -> {
            mc.options.keyUse.setDown(true);
            mc.gameMode.useItem(mc.player, InteractionHand.OFF_HAND);
        });
        fixture.await(context, "Observer confirmed the raised shield", mc -> fixture.has("shield-seen"));
        context.runOnClient(mc -> {
            mc.options.keyUse.setDown(false);
            mc.gameMode.releaseUsingItem(mc.player);
        });
        fixture.await(context, "Observer confirmed the animated shield release", mc -> fixture.has("shield-relaxed"));

        fixture.await(context, "Ready to disable model combat", mc -> fixture.has("opt-out")
                && mc.player.getMainHandItem().is(Items.DIAMOND_SWORD));
        context.runOnClient(mc -> PacketDistributor.sendToServer(new BodyNetwork.Update(DISABLED_COMBAT)));
        fixture.await(context, "Observer confirmed combat disable", mc -> fixture.has("opt-out-seen"));
        context.runOnClient(mc -> mc.player.swing(InteractionHand.MAIN_HAND));
        fixture.await(context, "Observer confirmed rigid joint fallback", mc -> fixture.has("opt-out-swing"));
        context.runOnClient(mc -> {
            mc.level.disconnect();
            mc.disconnect(new TitleScreen());
        });
        fixture.await(context, "Ready to reconnect with the same player ID", mc -> mc.level == null && fixture.has("rejoin-allowed"));
        int port = Integer.parseInt(fixture.read("port"));
        context.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, new ServerAddress("127.0.0.1", port),
                new ServerData("Body context", "127.0.0.1:" + port, ServerData.Type.LAN), false, null));
        fixture.await(context, "Rejoined player loaded the old profile without sending any Update",
                mc -> mc.player != null && mc.screen == null && BodyClient.flags(mc.player) == DISABLED_COMBAT);
        fixture.signal("rejoined");
        fixture.await(context, "Ready to restore combat", mc -> fixture.has("restore"));
        context.runOnClient(mc -> PacketDistributor.sendToServer(new BodyNetwork.Update(COMBAT_FLAGS)));
        fixture.await(context, "Observer saw combat restored", mc -> fixture.has("restore-seen"));
        context.runOnClient(mc -> mc.player.swing(InteractionHand.MAIN_HAND));
        fixture.await(context, "Restored action played on both clients", mc -> fixture.has("finished"));
    }

    private static void stressObserver(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        var weapon = WEAPONS.getFirst();
        var expected = List.of(0, 1, 2);
        stage(server, weapon.hand(), weapon.stack());
        fixture.signal("deferred");
        fixture.await(context, "Stress weapon replicated before the deliberate render pause", mc -> equipped(remote(mc), weapon));
        warm(context, fixture, "deferred strikes");
        BodyStrikeTrace.pauseWindow(weapon.stack().getItem());
        try {
            context.runOnClient(mc -> {
                FRAMES.clear();
                collectFrames = false;
                resumedFrames = 0;
                RESUMED_ACTIONS.clear();
                recordDeferred = true;
                fixture.signal("deferred-armed");
                long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (BodyStrikeTrace.sent().size() < expected.size() && System.nanoTime() < limit)
                    LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(10));
                // The integrated server and transport remain live while the observer's render thread is held.
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(120));
            });
            if (!BodyStrikeTrace.sent().equals(expected))
                throw new AssertionError("Paused observer only received a relay for " + BodyStrikeTrace.sent());
            var latest = new Action("combat/" + weapon.sequence().getLast(), weapon.mirrored(), weapon.hand());
            fixture.await(context, "Observer processes every packet and renders the actor again",
                    mc -> BodyStrikeTrace.accepted().size() >= expected.size() && resumedFrames >= 3);
            context.waitTicks(18);
            var shown = context.computeOnClient(mc -> List.copyOf(RESUMED_ACTIONS));
            var installed = BodyStrikeTrace.latestInstalled();
            if (!BodyStrikeTrace.accepted().equals(expected) || !latest.equals(installed)
                    || shown.stream().anyMatch(pose -> !latest.equals(pose))) {
                throw new AssertionError("Resumed observer: accepted " + BodyStrikeTrace.accepted() + ", installed "
                        + installed + ", rendered " + shown);
            }
            LoggerFactory.getLogger("mdkcosmetic-test").info(
                    "MDK_BODY_DEFERRED_LAN relayed={} accepted={} latestInstalled={} resumedFrames={} visibleActions={}",
                    BodyStrikeTrace.sent(), BodyStrikeTrace.accepted(), installed,
                    context.computeOnClient(mc -> resumedFrames), shown);
            fixture.signal("deferred-observed");
        } finally {
            context.runOnClient(mc -> recordDeferred = false);
            BodyStrikeTrace.endWindow();
        }
    }

    private static void stressActor(LegacyClientContext context, LanClientFixture fixture) {
        var weapon = WEAPONS.getFirst();
        fixture.await(context, "Observer armed a controlled render pause", mc -> fixture.has("deferred-armed")
                && mc.player != null && weapon.inHand(mc.player) && mc.player.getMainArm() == weapon.dominant());
        for (var variant : weapon.sequence()) {
            int start = context.computeOnClient(mc -> {
                mc.player.swing(weapon.hand());
                return mc.player.tickCount;
            });
            fixture.await(context, "Actor kept its cadence during the pause " + variant,
                    mc -> matches(action(mc.player), "combat/" + variant, weapon.hand(), weapon.mirrored()));
            context.waitFor(mc -> mc.player.tickCount >= start + 11);
        }
        fixture.await(context, "Observer verified the resumed combat pose", mc -> fixture.has("deferred-observed"));
    }

    private static void place(net.minecraft.server.level.ServerPlayer player, double x, double z, float yaw) {
        player.setGameMode(GameType.SURVIVAL);
        player.connection.teleport(x, 100, z, yaw, 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
    }

    private static void stage(LegacyClientContext.Server server, InteractionHand hand, ItemStack stack) {
        server.runOnServer(mc -> {
            var actor = mc.getPlayerList().getPlayerByName(GUEST);
            actor.setItemSlot(EquipmentSlot.MAINHAND, hand == InteractionHand.MAIN_HAND ? stack.copy() : ItemStack.EMPTY);
            actor.setItemSlot(EquipmentSlot.OFFHAND, hand == InteractionHand.OFF_HAND ? stack.copy() : ItemStack.EMPTY);
        });
    }

    private static boolean equipped(AbstractClientPlayer actor, Weapon weapon) {
        return actor != null && weapon.inHand(actor) && actor.getMainArm() == weapon.dominant();
    }

    private static RemotePlayer remote(Minecraft mc) {
        if (mc.level != null) {
            for (var player : mc.level.players()) {
                if (player instanceof RemotePlayer remote && player.getScoreboardName().equals(GUEST)) return remote;
            }
        }
        return null;
    }

    private static void observe(LegacyClientContext context, LanClientFixture fixture, String id, InteractionHand hand,
                                boolean mirrored, boolean checkElbow) {
        String[] last = {"none"};
        try {
            fixture.await(context, "Remote action matches " + id, mc -> {
                var actor = remote(mc);
                Action action = action(actor);
                if (action != null) last[0] = action.id() + " / " + action.hand() + " / mirrored=" + action.mirrored();
                // The QA worker may poll after the next attack has already started.
                // Preserve frames whose real model displayed the requested hand, direction and elbow.
                if (checkElbow && collectFrames) return FRAMES.contains(new Action(id, mirrored, hand));
                if (!matches(action, id, hand, mirrored)) return false;
                return !checkElbow || Math.abs(elbow(mc, actor, mirrored)) > .12f;
            });
        } catch (AssertionError error) {
            var scene = context.computeOnClient(mc -> WARMUP.describe() + " " + BodyLanClientTest.describeCamera(mc, remote(mc))
                    + " visibleActions=" + FRAMES);
            throw new AssertionError("For " + id + " the remote observer last saw " + last[0] + " " + scene, error);
        }
    }

    private static boolean fallback(AbstractClientPlayer actor, Minecraft mc) {
        return actor != null && actor.swinging && actor.getAttackAnim(.5f) > .15f
                && elbow(mc, actor, true) == 0 && elbow(mc, actor, false) == 0;
    }

    private static float elbow(Minecraft mc, AbstractClientPlayer actor, boolean left) {
        var model = ((PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(actor)).getModel();
        model.attackTime = actor.getAttackAnim(.5f);
        model.setupAnim(actor, 0, 0, actor.tickCount + .5f, 0, 0);
        return (left ? model.leftArm : model.rightArm).getChild(LOWER).xRot;
    }

    private static boolean matches(Action action, String id, InteractionHand hand, boolean mirrored) {
        return action != null && action.id().equals(id) && action.hand() == hand && action.mirrored() == mirrored;
    }

    private static Action action(AbstractClientPlayer actor) {
        return action(actor, .5f);
    }

    static Action action(AbstractClientPlayer actor, float partialTick) {
        if (actor == null) return null;
        try {
            Object state = STATE_OF.invoke(null, actor);
            Object value = STATE_ACTION.invoke(state, actor, partialTick);
            if (value == null) return null;
            var clip = (BodyMotionLibrary.Clip) ACTION_CLIP.invoke(value);
            return new Action(clip.id(), (boolean) ACTION_MIRRORED.invoke(value),
                    (InteractionHand) ACTION_HAND.invoke(value));
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static Method getMethod(String type, String name, Class<?>... arguments) {
        try {
            Method method = Class.forName(type).getDeclaredMethod(name, arguments);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }
}

