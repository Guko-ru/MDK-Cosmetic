package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorInteractionMotion.Motion;
import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyInteractions;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.eyes.BodyNetwork.Feature;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.FurnaceScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.LoggerFactory;
import org.slf4j.Logger;

/** Uses the native right-click path with two real clients and both game modes. */
final class BlockInteractionLanTest {
    private static final Logger LOG = LoggerFactory.getLogger("mdkcosmetic-test");
    private static final String GUEST = "InteractionGuest";
    private static final BlockPos CHEST = new BlockPos(0, 108, 0);
    private static final BlockPos FURNACE = CHEST.east(4);
    private static final BlockPos TANK = CHEST.east(7);
    private static final BlockPos LEVER = CHEST.east(2);
    private static final BlockPos BED = CHEST.west(3).south(2);
    private static final double START = -1.7;
    private static final int BLOCKS_DISABLED = BodyNetwork.ALL & ~Feature.BLOCK_ACTIONS.bit();
    private static final Field AWAITING_TELEPORT = awaitingTeleportField();
    private static final ContactTarget LEVER_CONTACT = new ContactTarget(LEVER, Blocks.LEVER,
            new Vec3(LEVER.getX() + .5, LEVER.getY(), -.9), new Vec3(LEVER.getX() + 1.5, LEVER.getY(), -2.4));
    private static final ContactTarget BED_CONTACT = new ContactTarget(BED, Blocks.RED_BED,
            new Vec3(BED.getX() + .5, BED.getY(), .9), new Vec3(BED.getX() + 2.5, BED.getY(), -.2));

    private record ServerProfile(int flags, long tick) {}
    private record ContactTarget(BlockPos pos, Block block, Vec3 actor, Vec3 viewer) {}
    private record Aim(float yaw, float pitch) {}

    private BlockInteractionLanTest() {}

    static boolean runIfRequested(LegacyClientContext client) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_INTERACTION_LAN"))) return false;
        return LanClientFixture.runIfRequested(client, "MDK_INTERACTION_LAN", "industryClient", "interaction-lan", GUEST,
                BlockInteractionLanTest::build, BlockInteractionLanTest::host, BlockInteractionLanTest::guest);
    }

    private static void build(LegacyClientContext.Server server) {
        server.runOnServer(mc -> {
            var level = mc.overworld();
            for (int x = -4; x <= 9; x++) for (int z = -5; z <= 3; z++)
                IndustryClientTest.set(level, new BlockPos(x, CHEST.getY() - 1, z), Blocks.POLISHED_ANDESITE);
            level.setBlockAndUpdate(CHEST, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
            level.setBlockAndUpdate(FURNACE, Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
            level.setBlockAndUpdate(LEVER, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,
                    net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
            var foot = Blocks.RED_BED.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)
                    .setValue(BlockStateProperties.BED_PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT);
            level.setBlockAndUpdate(BED, foot);
            level.setBlockAndUpdate(BED.east(), foot.setValue(BlockStateProperties.BED_PART,
                    net.minecraft.world.level.block.state.properties.BedPart.HEAD));
            IndustryClientTest.tank(level, TANK);
            prepare(mc.getPlayerList().getPlayers().getFirst(), GameType.SURVIVAL, CHEST.getX() + .5, START, 0, 28);
        });
    }

    private static void host(LegacyClientContext client, LegacyClientContext.Server server, LanClientFixture sync) {
        String host = sync.read("host");
        sync.await(client, "Guest connected to the interaction test", mc -> mc.getConnection().getPlayerInfo(GUEST) != null);
        server.runOnServer(mc -> prepare(mc.getPlayerList().getPlayerByName(GUEST), GameType.CREATIVE, 2.5, -2.4, 43, 17));
        sync.await(client, "Guest has acknowledged test scene", mc -> sync.has("guest-ready"));
        sync.await(client, "Survival native cursor hits the chest face", mc -> mc.player.onGround()
                && mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(CHEST));
        client.runOnClient(mc -> {
            nativeUse(mc);
            mc.player.setYRot(mc.player.getYRot() + 25);
        });
        client.waitTicks(14);
        if (client.computeOnClient(mc -> mc.screen != null || mc.player.getZ() > START + .20))
            throw new AssertionError("Looking away did not cancel the automatic approach");
        client.runOnClient(mc -> mc.player.setYRot(0));
        sync.await(client, "Survival retargets the chest after cancelling", mc ->
                mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(CHEST));
        client.runOnClient(BlockInteractionLanTest::nativeUse);
        sync.await(client, "Survival chest opens after a real forward step and sends its pose", mc -> mc.screen instanceof ContainerScreen
                && mc.player.getZ() > START + .35 && active(mc.player, Motion.CHEST_OPEN, CHEST));
        sync.await(client, "Creative peer observes the same chest-open action", mc -> sync.has("guest-chest-seen"));
        IndustryClientTest.close(client);

        server.runOnServer(mc -> {
            var owner = mc.getPlayerList().getPlayers().getFirst();
            prepare(owner, GameType.SURVIVAL, FURNACE.getX() - 1.5, -2.1, -48, 17);
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            prepare(guest, GameType.CREATIVE, FURNACE.getX() + .5, -.72, 0, 34);
            guest.getInventory().setItem(9, new ItemStack(Items.CHARCOAL, 2));
            guest.getInventory().setItem(10, new ItemStack(Items.RAW_IRON));
            guest.getInventory().setItem(2, new ItemStack(Items.RAW_GOLD));
            guest.inventoryMenu.broadcastFullState();
        });
        sync.signal("furnace-stage");
        sync.await(client, "Survival peer observes creative opening the furnace", mc -> active(peer(mc, GUEST), Motion.FURNACE_OPEN, FURNACE));
        sync.signal("peer-sees-furnace");
        sync.await(client, "Survival peer sees fuel placement and a real charcoal prop", mc ->
                active(peer(mc, GUEST), Motion.FURNACE_FUEL, FURNACE) && hasProp(peer(mc, GUEST), Items.CHARCOAL));
        IndustryClientTest.shot(client, "body-lan-furnace-fuel");
        sync.signal("peer-sees-fuel");
        sync.await(client, "Survival peer sees actual smelting input transferred", mc ->
                active(peer(mc, GUEST), Motion.FURNACE_SMELT_INPUT, FURNACE) && hasProp(peer(mc, GUEST), Items.RAW_IRON));
        sync.signal("peer-sees-iron");
        sync.await(client, "Peer sees the same-count swap to raw gold", mc ->
                active(peer(mc, GUEST), Motion.FURNACE_SMELT_INPUT, FURNACE) && hasProp(peer(mc, GUEST), Items.RAW_GOLD));
        sync.signal("peer-sees-gold");
        sync.await(client, "Peer sees iron return to the input slot", mc ->
                active(peer(mc, GUEST), Motion.FURNACE_SMELT_INPUT, FURNACE) && hasProp(peer(mc, GUEST), Items.RAW_IRON));
        sync.signal("peer-sees-restored-iron");
        sync.await(client, "Creative actor confirmed both actual inventory transfers", mc -> sync.has("guest-inserted"));
        server.runOnServer(mc -> {
            var furnace = (AbstractFurnaceBlockEntity) mc.overworld().getBlockEntity(FURNACE);
            var actor = mc.getPlayerList().getPlayerByName(GUEST);
            if (!furnace.getItem(0).is(Items.RAW_IRON)
                    || actor.getInventory().contains(new ItemStack(Items.CHARCOAL))
                    || actor.getInventory().contains(new ItemStack(Items.RAW_IRON))
                    || !actor.getInventory().getItem(2).is(Items.RAW_GOLD)) {
                throw new AssertionError("Inventory did not match the observed charcoal and ore poses");
            }
            prepare(actor, GameType.CREATIVE, TANK.getX() + .5, -.9, 0, 32);
        });
        sync.signal("tank-stage");
        sync.await(client, "Survival peer receives the valid assembled tank interaction", mc -> active(peer(mc, GUEST), Motion.COLLECTOR_PIPE, TANK));
        sync.await(client, "Creative actor observed the tank pose before moving", ignored -> sync.has("guest-tank-seen"));
        performContact(client, server, sync, host, "lever", LEVER_CONTACT);
        sync.await(client, "Native lever state actually changed", mc -> mc.level.getBlockState(LEVER).getValue(BlockStateProperties.POWERED));
        sync.await(client, "Creative peer observed native lever contact", mc -> sync.has("guest-lever-seen"));
        server.runOnServer(mc -> {
            var state = mc.overworld().getBlockState(LEVER);
            if (!state.is(Blocks.LEVER) || !state.getValue(BlockStateProperties.POWERED))
                throw new AssertionError("Authoritative lever did not change after the acknowledged use: " + state);
        });
        performContact(client, server, sync, host, "bed", BED_CONTACT);
        sync.await(client, "Daytime bed remains solid and player touches without sleeping", mc ->
                !mc.player.isSleeping() && active(mc.player, Motion.BED, BED));
        sync.await(client, "Creative peer observed the bed interaction", ignored -> sync.has("guest-bed-seen"));

        server.runOnServer(mc -> {
            prepare(mc.getPlayerList().getPlayers().getFirst(), GameType.SURVIVAL, CHEST.getX() + .5, START, 0, 28);
            prepare(mc.getPlayerList().getPlayerByName(GUEST), GameType.CREATIVE, 2.5, -2.4, 43, 17);
        });
        setFlags(client, BLOCKS_DISABLED);
        awaitProfile(client, server, host, BLOCKS_DISABLED, "chest opt out");
        sync.await(client, "Survival chest is targeted with block animations disabled", mc -> mc.player.onGround()
                && BodyClient.flags(mc.player) == BLOCKS_DISABLED
                && mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(CHEST));
        sync.await(client, "Creative peer received the block-animation opt out", ignored -> sync.has("guest-opt-out-ready"));
        client.runOnClient(BlockInteractionLanTest::nativeUse);
        sync.await(client, "Opting out still opens the chest through the usual input", mc -> mc.screen instanceof ContainerScreen);
        client.runOnClient(mc -> {
            if (Math.abs(mc.player.getZ() - START) > .12 || active(mc.player, Motion.CHEST_OPEN, CHEST))
                throw new AssertionError("Disabling block animations should also disable the chest approach");
        });
        sync.signal("opt-out-chest-open");
        sync.await(client, "Peer saw the chest open without a contact pose", ignored -> sync.has("guest-opt-out-verified"));
        IndustryClientTest.close(client);
        setFlags(client, BodyNetwork.ALL);
        awaitProfile(client, server, host, BodyNetwork.ALL, "restore after chest");
        awaitSelfProfile(client, sync, server, host, BodyNetwork.ALL, "restore after chest");
        sync.signal("block-profile-restored");
        sync.await(client, "Creative peer confirmed the restored block profile", ignored -> sync.has("guest-profile-restored"));
        verifyEarlyPreference(client, server, sync, host);
        LOG.info("MDK_BLOCK_INTERACTION_LAN_OK approach cancel, chest, creative furnace and equal-count ore swaps, tank, lever, daytime bed, exact props and anchors, block animation opt out and same-tick restore");
    }

    private static void guest(LegacyClientContext client, LanClientFixture sync) {
        String host = sync.read("host");
        sync.await(client, "Creative mode and native chest model synced", mc -> mc.player != null && mc.player.getAbilities().instabuild
                && mc.level.getBlockState(CHEST).is(Blocks.CHEST) && peer(mc, host) != null);
        sync.signal("guest-ready");
        sync.await(client, "Creative peer receives the survival chest contact", mc -> active(peer(mc, host), Motion.CHEST_OPEN, CHEST));
        IndustryClientTest.shot(client, "body-lan-chest-contact");
        sync.signal("guest-chest-seen");
        sync.await(client, "Creative actor is staged by furnace", mc -> sync.has("furnace-stage") && mc.player.getX() > FURNACE.getX()
                && mc.player.getInventory().getItem(9).is(Items.CHARCOAL));
        IndustryClientTest.use(client, FURNACE, Direction.NORTH);
        sync.await(client, "Native furnace screen and local lean pose", mc -> mc.screen instanceof FurnaceScreen
                && active(mc.player, Motion.FURNACE_OPEN, FURNACE));
        sync.await(client, "Peer observed the lean pose", mc -> sync.has("peer-sees-furnace"));
        quickMove(client, 3);
        sync.await(client, "Native fuel slot holds two charcoal", mc -> mc.player.containerMenu instanceof AbstractFurnaceMenu menu
                && menu.getSlot(1).getItem().is(Items.CHARCOAL) && menu.getSlot(1).getItem().getCount() == 2);
        sync.await(client, "Peer observed the fuel pose", mc -> sync.has("peer-sees-fuel"));
        quickMove(client, 4);
        sync.await(client, "Native input slot holds iron ore", mc -> mc.player.containerMenu instanceof AbstractFurnaceMenu menu
                && menu.getSlot(0).getItem().is(Items.RAW_IRON));
        sync.await(client, "Observer saw the original iron input", ignored -> sync.has("peer-sees-iron"));
        swapOre(client);
        sync.await(client, "Native input slot now holds one raw gold", mc -> mc.player.containerMenu instanceof AbstractFurnaceMenu menu
                && menu.getSlot(0).getItem().is(Items.RAW_GOLD) && menu.getSlot(0).getItem().getCount() == 1
                && mc.player.getInventory().getItem(2).is(Items.RAW_IRON));
        sync.await(client, "Observer saw the gold substitution", ignored -> sync.has("peer-sees-gold"));
        swapOre(client);
        sync.await(client, "Observer saw iron returned to the slot", ignored -> sync.has("peer-sees-restored-iron"));
        sync.signal("guest-inserted");
        IndustryClientTest.close(client);
        sync.await(client, "Creative player staged beside the assembled tank", mc -> sync.has("tank-stage") && mc.player.getX() > TANK.getX());
        IndustryClientTest.use(client, TANK, Direction.NORTH);
        sync.await(client, "Creative tank inspection produces the real contact pose", mc -> active(mc.player, Motion.COLLECTOR_PIPE, TANK));
        sync.signal("guest-tank-seen");
        awaitViewer(client, sync, host, "lever", LEVER_CONTACT);
        sync.await(client, "Creative peer sees the survival lever touch", mc -> active(peer(mc, host), Motion.LEVER, LEVER));
        sync.signal("guest-lever-seen");
        awaitViewer(client, sync, host, "bed", BED_CONTACT);
        sync.await(client, "Creative peer sees the survival bed touch", mc -> active(peer(mc, host), Motion.BED, BED));
        sync.signal("guest-bed-seen");
        sync.await(client, "Creative observer received the block-animation opt out", mc -> {
            var actor = peer(mc, host);
            return actor != null && mc.player.getX() > 2 && BodyClient.flags(actor) == BLOCKS_DISABLED;
        });
        sync.signal("guest-opt-out-ready");
        sync.await(client, "Creative observer sees the chest lid still open", mc -> sync.has("opt-out-chest-open")
                && mc.level.getBlockEntity(CHEST) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest && chest.getOpenNess(1) > .25f);
        for (int tick = 0; tick < 12; tick++) {
            if (client.computeOnClient(mc -> active(peer(mc, host), Motion.CHEST_OPEN, CHEST)))
                throw new AssertionError("The other client rendered a chest pose after opt out");
            client.waitTicks(1);
        }
        sync.signal("guest-opt-out-verified");
        awaitPeerProfile(client, sync, host, BodyNetwork.ALL, "block-profile-restored");
        sync.signal("guest-profile-restored");
        awaitPeerProfile(client, sync, host, BLOCKS_DISABLED, "rapid-profile-frozen");
        sync.signal("rapid-off-peer");
        awaitPeerProfile(client, sync, host, BodyNetwork.ALL, "rapid-profile-thawed");
        sync.signal("rapid-on-peer");
        sync.await(client, "Host validated all interactions", mc -> sync.has("finished"));
    }

    private static void setFlags(LegacyClientContext client, int flags) {
        client.runOnClient(mc -> PacketDistributor.sendToServer(new BodyNetwork.Update(flags)));
    }

    private static void performContact(LegacyClientContext client, LegacyClientContext.Server server,
                                       LanClientFixture sync, String owner, String label, ContactTarget target) {
        var confirmedAim = new AtomicReference<Aim>();
        server.runOnServer(mc -> {
            var actor = mc.getPlayerList().getPlayerByName(owner);
            var viewer = mc.getPlayerList().getPlayerByName(GUEST);
            var state = actor.serverLevel().getBlockState(target.pos());
            if (!state.is(target.block())) throw new AssertionError(label + " expected block missing: " + state);
            var center = state.getShape(actor.serverLevel(), target.pos()).bounds().getCenter();
            var hit = Vec3.atLowerCornerOf(target.pos()).add(center);
            var delta = hit.subtract(target.actor().add(0, actor.getEyeHeight(), 0));
            float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90);
            float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance()));
            prepare(actor, GameType.SURVIVAL, target.actor().x, target.actor().z, yaw, pitch);
            prepare(viewer, GameType.CREATIVE, target.viewer().x, target.viewer().z, 30, 20);
            confirmedAim.set(new Aim(yaw, pitch));
        });
        Aim aim = confirmedAim.get();
        sync.signal(label + "-stage");
        sync.await(client, "Creative observer saw both players settle near " + label, ignored -> sync.has("guest-ready-" + label));
        try {
            sync.await(client, "Survival native cursor points to " + label, mc -> mc.screen == null
                    && mc.player.onGround() && near(mc.player.position(), target.actor())
                    && Math.abs(Mth.wrapDegrees(mc.player.getYRot() - aim.yaw())) < 2
                    && Math.abs(mc.player.getXRot() - aim.pitch()) < 2
                    && mc.level.getBlockState(target.pos()).is(target.block())
                    && mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(target.pos()));
        } catch (AssertionError error) {
            String current = client.computeOnClient(mc -> mc.player.position() + " yaw=" + mc.player.getYRot()
                    + " pitch=" + mc.player.getXRot() + " target=" + mc.hitResult);
            throw new AssertionError(label + " ray missing at expected " + target.actor() + " " + aim + ", actual " + current, error);
        }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        var status = new AtomicReference<String>();
        do {
            server.runOnServer(mc -> {
                var actor = mc.getPlayerList().getPlayerByName(owner);
                var viewer = mc.getPlayerList().getPlayerByName(GUEST);
                if (near(actor.position(), target.actor()) && near(viewer.position(), target.viewer())
                        && !hasPendingTeleport(actor) && !hasPendingTeleport(viewer)) {
                    LOG.info("MDK_NATIVE_CONTACT_READY kind={} tick={} actor={} observer={} yaw={} pitch={}",
                            label, actor.serverLevel().getGameTime(), actor.position(), viewer.position(), aim.yaw(), aim.pitch());
                    status.set(null);
                } else status.set("actor=" + actor.position() + " teleport_pending=" + hasPendingTeleport(actor)
                        + " observer=" + viewer.position() + " teleport_pending=" + hasPendingTeleport(viewer));
            });
            if (status.get() == null) {
                client.runOnClient(BlockInteractionLanTest::nativeUse);
                return;
            }
            client.waitTick();
        } while (System.nanoTime() < deadline);
        throw new AssertionError(label + " server did not acknowledge its staged positions. " + status.get());
    }

    private static void awaitViewer(LegacyClientContext client, LanClientFixture sync, String owner, String label,
                                    ContactTarget target) {
        sync.await(client, "Creative viewer sees " + label + " and both positions", mc -> {
            var actor = peer(mc, owner);
            return sync.has(label + "-stage") && actor != null && near(actor.position(), target.actor())
                    && near(mc.player.position(), target.viewer()) && mc.level.getBlockState(target.pos()).is(target.block());
        });
        sync.signal("guest-ready-" + label);
    }

    private static boolean near(Vec3 actual, Vec3 expected) {
        return actual.distanceToSqr(expected) < .04;
    }

    private static Field awaitingTeleportField() {
        try {
            var field = ServerGamePacketListenerImpl.class.getDeclaredField("awaitingPositionFromClient");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    private static boolean hasPendingTeleport(ServerPlayer player) {
        try {
            return AWAITING_TELEPORT.get(player.connection) != null;
        } catch (IllegalAccessException error) {
            throw new AssertionError(error);
        }
    }

    private static void awaitPeerProfile(LegacyClientContext client, LanClientFixture sync, String owner,
                                         int flags, String phase) {
        try {
            sync.await(client, phase + " reached the Creative observer", mc -> {
                var actor = peer(mc, owner);
                return sync.has(phase) && actor != null && BodyClient.flags(actor) == flags;
            });
        } catch (AssertionError error) {
            String diagnostic = client.computeOnClient(mc -> {
                var actor = peer(mc, owner);
                return actor == null ? "not tracking " + owner : "remote flags=0x" + Integer.toHexString(BodyClient.flags(actor));
            });
            throw new AssertionError(phase + " expected mask=0x" + Integer.toHexString(flags) + ", " + diagnostic, error);
        }
    }

    private static ServerProfile serverProfile(LegacyClientContext.Server server, String owner) {
        var result = new AtomicReference<ServerProfile>();
        server.runOnServer(mc -> {
            var player = mc.getPlayerList().getPlayerByName(owner);
            if (player == null) throw new AssertionError("Server profile owner disconnected: " + owner);
            int flags = 0;
            for (var feature : Feature.values()) {
                if (BodyNetwork.enabled(player, feature)) flags |= feature.bit();
            }
            result.set(new ServerProfile(flags, player.serverLevel().getGameTime()));
        });
        return result.get();
    }

    private static ServerProfile awaitProfile(LegacyClientContext client, LegacyClientContext.Server server,
                                               String owner, int flags, String label) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        ServerProfile current;
        do {
            current = serverProfile(server, owner);
            if (current.flags() == flags) {
                LOG.info("MDK_BLOCK_PROFILE_SERVER phase={} tick={} flags=0x{}", label, current.tick(), Integer.toHexString(flags));
                return current;
            }
            client.waitTick();
        } while (System.nanoTime() < deadline);
        throw new AssertionError(label + " did not reach the server at tick " + current.tick()
                + ", expected=0x" + Integer.toHexString(flags) + " actual=0x" + Integer.toHexString(current.flags()));
    }

    private static void awaitSelfProfile(LegacyClientContext client, LanClientFixture sync, LegacyClientContext.Server server,
                                         String owner, int flags, String label) {
        try {
            sync.await(client, label + " acknowledged to the Survival actor", mc -> BodyClient.flags(mc.player) == flags);
        } catch (AssertionError error) {
            ServerProfile authoritative = serverProfile(server, owner);
            int actual = client.computeOnClient(mc -> BodyClient.flags(mc.player));
            throw new AssertionError(label + " server=" + authoritative + " expected=0x" + Integer.toHexString(flags)
                    + " self=0x" + Integer.toHexString(actual), error);
        }
    }

    private static void verifyEarlyPreference(LegacyClientContext client, LegacyClientContext.Server server,
                                               LanClientFixture sync, String owner) {
        long begin = serverProfile(server, owner).tick();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        while (serverProfile(server, owner).tick() - begin < 5) {
            if (System.nanoTime() >= deadline) throw new AssertionError("Waiting five authoritative ticks before the burst");
            client.waitTick();
        }
        server.runOnServer(mc -> mc.tickRateManager().setFrozen(true));
        try {
            sync.signal("rapid-profile-frozen");
            setFlags(client, BLOCKS_DISABLED);
            var first = awaitProfile(client, server, owner, BLOCKS_DISABLED, "first click during frozen game time");
            awaitSelfProfile(client, sync, server, owner, BLOCKS_DISABLED, "first click");
            sync.await(client, "Creative observer acknowledged the first click", ignored -> sync.has("rapid-off-peer"));
            setFlags(client, BodyNetwork.ALL);
            var second = awaitProfile(client, server, owner, BodyNetwork.ALL, "single early restore");
            if (second.tick() != first.tick()) throw new AssertionError("Packets were not received in the same authority window: "
                    + first + " then " + second);
            int acknowledged = client.computeOnClient(mc -> BodyClient.flags(mc.player));
            if (acknowledged != BLOCKS_DISABLED)
                throw new AssertionError("The throttled preference was broadcast before the server clock advanced");
            LOG.info("MDK_BLOCK_PROFILE_SAME_TICK tick={} effective_server=0x{} awaiting_client=0x{}",
                    first.tick(), Integer.toHexString(second.flags()), Integer.toHexString(acknowledged));
        } finally {
            server.runOnServer(mc -> mc.tickRateManager().setFrozen(false));
        }
        sync.signal("rapid-profile-thawed");
        awaitSelfProfile(client, sync, server, owner, BodyNetwork.ALL, "early click without retransmission");
        sync.await(client, "Creative observer acknowledged the early click after thaw", ignored -> sync.has("rapid-on-peer"));
    }

    private static AbstractClientPlayer peer(Minecraft game, String name) {
        return game.level == null ? null : game.level.players().stream()
                .filter(player -> player.getGameProfile().getName().equals(name)).findFirst().orElse(null);
    }

    private static boolean active(AbstractClientPlayer player, Motion type, BlockPos block) {
        if (player == null) return false;
        var pose = BodyInteractions.pose(player, 0);
        return pose != null && pose.motion() == type && pose.target().distanceToSqr(Vec3.atCenterOf(block)) < .4;
    }

    private static boolean hasProp(AbstractClientPlayer player, net.minecraft.world.item.Item item) {
        return BodyInteractions.handItem(player, ItemStack.EMPTY, InteractionHand.MAIN_HAND, 0).is(item);
    }

    private static void prepare(ServerPlayer player, GameType mode, double x, double z, float yaw, float pitch) {
        player.setGameMode(mode);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(x, CHEST.getY(), z, yaw, pitch);
        player.inventoryMenu.broadcastFullState();
    }

    static void nativeUse(Minecraft game) {
        try {
            var use = Minecraft.class.getDeclaredMethod("startUseItem");
            use.setAccessible(true);
            use.invoke(game);
        } catch (ReflectiveOperationException error) { throw new AssertionError("Could not invoke native right-click input", error); }
    }

    private static void quickMove(LegacyClientContext client, int slot) {
        client.runOnClient(mc -> mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId,
                slot, 0, ClickType.QUICK_MOVE, mc.player));
    }

    private static void swapOre(LegacyClientContext client) {
        client.runOnClient(mc -> mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId,
                0, 2, ClickType.SWAP, mc.player));
    }
}
