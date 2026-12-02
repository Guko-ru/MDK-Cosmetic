package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAdmin;
import com.mdk.cosmetic.CollectorInteractionMotion.Motion;
import com.mdk.cosmetic.CollectorLinkMenu;
import com.mdk.cosmetic.CollectorMemoryAccess;
import com.mdk.cosmetic.CollectorMemoryAutomation;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorMonitor;
import com.mdk.cosmetic.CollectorMonitorRegistry;
import com.mdk.cosmetic.CollectorShip;
import com.mdk.cosmetic.CollectorShipPose;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.MysteryBlocks;
import com.mdk.cosmetic.client.CollectorLinkScreen;
import com.mdk.cosmetic.client.CollectorMonitorScreen;
import com.mdk.cosmetic.client.CollectorShipRenderer;
import com.mdk.cosmetic.client.CollectorShipScreen;
import com.mdk.cosmetic.client.eyes.BodyInteractions;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

/** Native movement, rendering, and container packets between two actual NeoForge clients. */
final class ShipLanClientTest {
    private static final String GUEST = "ShipLanGuest";
    private static final boolean BENCH = "bench37".equals(System.getenv("MDK_CREATE_PAIR"));
    private static final boolean FULL_HULL = "flight600".equals(System.getenv("MDK_CREATE_PAIR"));
    private static final boolean FLIGHT_ONLY = FULL_HULL || "flight36".equals(System.getenv("MDK_CREATE_PAIR"));
    private static final boolean PHOTO = "1".equals(System.getenv("MDK_SHIP_LAN_PHOTO"));
    private static final BlockPos BASE = new BlockPos(112, FLIGHT_ONLY || PHOTO ? 100 : 187, 57);
    private static final BlockPos CHEST = new BlockPos(5, 0, -4);
    private static final BlockPos STONECUTTER = new BlockPos(5, 0, -7);
    private static final BlockPos LINK = new BlockPos(0, 2, -1);
    private static final BlockPos FURNACE = new BlockPos(5, 0, 2);
    private static final BlockPos LEVER = new BlockPos(6, 0, 2);
    private static final BlockPos MONITOR = new BlockPos(5, 0, 4);
    private static final BlockPos CONSOLE = new BlockPos(3, 0, 0);
    private static final Vec3 HOST_FEET = new Vec3(4, -.49, -6);
    private static final Vec3 GUEST_FEET = new Vec3(6, -.49, -6);
    private static final BlockPos WHEEL = new BlockPos(-12,1,3);
    private static final BlockPos GEARBOX = new BlockPos(-4,0,4);
    private static final BlockPos LAVA = new BlockPos(-12,0,6);
    private static float wheelSpeed;
    private static int streamLevel;
    private static final int LOOT = 19;
    private static final String PAGE = "Crew log 26";

    private ShipLanClientTest() {}

    static boolean runIfRequested(LegacyClientContext context) {
        return LanClientFixture.runIfRequested(context, "MDK_SHIP_LAN", "shipLanClient", "ship-lan", GUEST,
                ShipLanClientTest::build, ShipLanClientTest::host, ShipLanClientTest::guest);
    }

    private static void build(LegacyClientContext.Server server) {
        server.runOnServer(mc -> {
            var level = mc.overworld();
            if (FLIGHT_ONLY) checkLaunchLimit(level);
            for (int x : new int[]{-10, 0, 10}) for (int z : new int[]{-10, 0, 10})
                level.getChunkAt(BASE.offset(x, 0, z));
            check(call(CollectorAdmin.class, "build",
                    new Class<?>[]{ServerLevel.class, BlockPos.class, Direction.class, int.class},
                    null, level, BASE.above(2), Direction.NORTH, 4) == null, "Full memory structure was placed");
            var floor = ((BlockItem) MysteryBlocks.whiteBlockItem()).getBlock().defaultBlockState();
            for (int x = -6; x <= 7; x++) for (int z = -7; z <= 5; z++)
                if (Math.abs(x) > 1 || Math.abs(z) > 1) level.setBlockAndUpdate(BASE.offset(x, -1, z), floor);
            for (int y = 0; y <= 2; y++) level.setBlockAndUpdate(BASE.offset(-5, y, -4), floor);
            level.setBlockAndUpdate(BASE.east(3), CollectorShip.CONTROL_ITEM.get().getBlock().defaultBlockState());
            level.setBlockAndUpdate(BASE.east(4), CollectorShip.HELM_ITEM.get().getBlock().defaultBlockState());
            BlockPos chest = BASE.offset(CHEST);
            if (BENCH) {
                level.setBlockAndUpdate(chest, Blocks.CRAFTING_TABLE.defaultBlockState());
                level.setBlockAndUpdate(BASE.offset(STONECUTTER), Blocks.STONECUTTER.defaultBlockState());
            } else {
                level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
                ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new ItemStack(Items.EMERALD, LOOT));
            }
            level.setBlockAndUpdate(BASE.offset(FURNACE), Blocks.FURNACE.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
            level.setBlockAndUpdate(BASE.offset(LEVER), Blocks.LEVER.defaultBlockState()
                    .setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR)
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
            level.setBlockAndUpdate(BASE.offset(MONITOR), CollectorMonitorRegistry.BLOCK.get().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));

            if(!FLIGHT_ONLY && !BENCH && net.neoforged.fml.ModList.get().isLoaded("create"))buildWaterwheel(level,floor);
            var host = mc.getPlayerList().getPlayers().getFirst();
            var core = (CollectorMemoryCoreBlockEntity) level.getBlockEntity(BASE);
            core.access().placedBy(host);
            core.deposit(new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 64));
            core.deposit(new ItemStack(Items.DIAMOND, 33));
            // Wait here until the structure's first activation wave has settled and the second client joins.
            host.setGameMode(GameType.CREATIVE);
            host.getAbilities().flying = true;
            host.onUpdateAbilities();
            var waiting = Vec3.atCenterOf(BASE).add(4, 6, -6);
            host.connection.teleport(waiting.x, waiting.y, waiting.z, 0, 0);
        });
    }

    private static void checkLaunchLimit(ServerLevel level) {
        BlockPos anchor = BASE.below(24), console=anchor.east(), helm=anchor.west();
        for (int x : new int[]{-12,0,12}) for (int z : new int[]{-12,0,12}) level.getChunkAt(anchor.offset(x,0,z));
        level.setBlockAndUpdate(anchor, ((BlockItem)MysteryBlocks.whiteBlockItem()).getBlock().defaultBlockState());
        var skin=(MysteryBlocks.Skin)level.getBlockEntity(anchor);
        var radius=skin.getUpdateTag(level.registryAccess());
        radius.putInt("MDKAttachmentRadius",5);
        skin.loadCustomOnly(radius,level.registryAccess());
        level.setBlockAndUpdate(console,CollectorShip.CONTROL_ITEM.get().getBlock().defaultBlockState());
        level.setBlockAndUpdate(helm,CollectorShip.HELM_ITEM.get().getBlock().defaultBlockState());
        var blocks=BlockPos.betweenClosedStream(anchor.offset(-5,-5,-5),anchor.offset(5,5,5))
                .filter(pos->!pos.equals(anchor) && !pos.equals(console) && !pos.equals(helm))
                .limit(598).map(BlockPos::immutable).toList();
        for(int count=0;count<blocks.size();count++) {
            level.setBlock(blocks.get(count),Blocks.STONE.defaultBlockState(),2);
            if(count<596)continue;
            var hull=call(type("CollectorShipWorld"),"readAttached",
                    new Class<?>[]{ServerLevel.class,BlockPos.class,java.util.function.Predicate.class},null,
                    level,console,(java.util.function.Predicate<UUID>)(owner->true));
            String error=(String)call(hull.getClass(),"error",new Class<?>[0],hull);
            check(count==596 ? error.isEmpty() && ((java.util.Set<?>)call(hull.getClass(),"blocks",new Class<?>[0],hull)).size()==600
                    : error.equals("max_blocks"), "Real assembly scanner at "+(count+4)+" blocks: "+error);
        }
    }

    private static void buildHeavyKeel(ServerLevel level) {
        var glue=((BlockItem)MysteryBlocks.whiteBlockItem()).getBlock().defaultBlockState();
        for(int x : new int[]{-3,4}) for(int z : new int[]{-4,2}) {
            BlockPos frame=BASE.offset(x,-2,z);
            level.setBlockAndUpdate(frame,glue);
            var block=(MysteryBlocks.Skin)level.getBlockEntity(frame);
            var tag=block.getUpdateTag(level.registryAccess());
            tag.putInt("MDKAttachmentRadius",5);
            block.loadCustomOnly(tag,level.registryAccess());
        }
        var initial=call(type("CollectorShipWorld"),"read",new Class<?>[]{ServerLevel.class,BlockPos.class},null,level,BASE);
        int count=((java.util.Set<?>)call(initial.getClass(),"blocks",new Class<?>[0],initial)).size();
        check(count>150 && count<600,"Starting deck is complete before adding the keel, blocks="+count);
        for(int depth=2;depth<=6 && count<600;depth++) {
            for(int z=-7;z<=5 && count<600;z++) {
                int taper=Math.max(0,Math.abs(z+1)-3)/2+(depth-2)/2;
                for(int x=-6+taper;x<=7-taper && count<600;x++) {
                    BlockPos at=BASE.offset(x,-depth,z);
                    if(level.isEmptyBlock(at)) {
                        level.setBlock(at,(depth%2==0 ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS).defaultBlockState(),2);
                        count++;
                    }
                }
            }
        }
        var full=call(type("CollectorShipWorld"),"read",new Class<?>[]{ServerLevel.class,BlockPos.class},null,level,BASE);
        int captured=((java.util.Set<?>)call(full.getClass(),"blocks",new Class<?>[0],full)).size();
        check(captured==600,"Heavy test hull captured exactly 600 blocks, got "+captured);
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_FULL_SIZE_FLIGHT_600 class={} gears={}",
                CollectorShip.weight(level,captured),CollectorShip.maxGear(level,captured));
    }

    private static void host(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        fixture.await(context, "Guest joins the real LAN connection", mc -> mc.getConnection().getPlayerInfo(GUEST) != null);
        var launchPoint = new AtomicReference<Vec3>();
        server.runOnServer(mc -> {
            var host = mc.getPlayerList().getPlayerByName(fixture.read("host"));
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            place(host, Vec3.atCenterOf(BASE).add(HOST_FEET));
            place(guest, Vec3.atCenterOf(BASE).add(GUEST_FEET));
            if (BENCH) {
                for (var player : java.util.List.of(host, guest)) {
                    player.getInventory().clearContent();
                    player.getInventory().setItem(1, new ItemStack(Items.OAK_LOG, 2));
                    player.inventoryMenu.broadcastChanges();
                }
            }
        });
        fixture.signal("source-deck");
        awaitStationaryDeck(context, fixture);
        fixture.await(context, "Both native clients are standing on the static deck before launching",
                mc -> fixture.has("guest-at-source"));
        if (BENCH) checkWorkbenchHost(context, server, fixture, null);
        if(!FLIGHT_ONLY && !BENCH && net.neoforged.fml.ModList.get().isLoaded("create")){
            for(int attempt=0;attempt<30;attempt++){
                var ready=new java.util.concurrent.atomic.AtomicBoolean();
                server.runOnServer(mc->{
                    var pos=BASE.offset(WHEEL);var world=mc.overworld();
                    float speed=rpm(world,pos);
                    ready.set(speed!=0 && rpm(world,pos.south())==speed);
                });
                if(ready.get())break;
                context.waitTicks(6);
            }
        }
        server.runOnServer(mc -> {
            var host = mc.getPlayerList().getPlayerByName(fixture.read("host"));
            var level = mc.overworld();
            var core = (CollectorMemoryCoreBlockEntity) level.getBlockEntity(BASE);
            check((Boolean) call(CollectorMemoryAccess.class, "edit", new Class<?>[]{ServerPlayer.class, String.class, int.class},
                    core.access(), host, GUEST, CollectorMemoryAccess.STORAGE), "The host grants the guest storage access");
            if(!FLIGHT_ONLY && !BENCH && net.neoforged.fml.ModList.get().isLoaded("create")){
                var pos=BASE.offset(WHEEL);
                wheelSpeed=rpm(level,pos);streamLevel=level.getFluidState(pos.below()).getAmount();
                check(wheelSpeed!=0 && rpm(level,pos.south())==wheelSpeed && streamLevel>0 && streamLevel<8,
                    "Before launch the real Create water wheel drives a shaft with flowing water: "+wheelSpeed+"/"+rpm(level,pos.south())+"/"+streamLevel+" fluid="+level.getFluidState(pos.below()).getFlow(level,pos.below())+" "+level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess()));
            }
            if (FULL_HULL) buildHeavyKeel(level);
            var hull = call(type("CollectorShipWorld"), "read", new Class<?>[]{ServerLevel.class, BlockPos.class}, null, level, BASE);
            String hullError = (String) call(hull.getClass(), "error", new Class<?>[0], hull);
            check(host.isAlive() && hullError.isEmpty(), "Ship launch fixture is available: host=" + host.isAlive() + ", hull=" + hullError);
            check((Boolean) call(type("CollectorAirships"), "launch",
                    new Class<?>[]{ServerPlayer.class, CollectorMemoryCoreBlockEntity.class, hull.getClass()},
                    null, host, core, hull), "The actual ship engine starts");
            var pose = serverPose(level, core.identity());
            launchPoint.set(pose.center());
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_LAN_START hull={} center={}", core.identity(), pose.center());
        });
        fixture.signal("launched");
        UUID ship = awaitDeck(context, fixture, "host");
        fixture.await(context, "Guest also has a live ship collision frame", mc -> fixture.has("guest-boarded"));
        server.runOnServer(mc -> {
            var flights = (Map<?, ?>) call(type("CollectorAirships"), "flights", new Class<?>[]{MinecraftServer.class}, null, mc);
            setField(flights.get(ship), "gear", 3);
        });
        fixture.signal("cruising");
        awaitCruise(context, fixture, ship);
        if (BENCH) {
            checkWorkbenchHost(context, server, fixture, ship);
            server.runOnServer(mc -> placeForChest(mc, ship));
            fixture.signal("stonecutter-ready");
            checkStonecutter(context, fixture, server, ship);
            return;
        }
        if (FLIGHT_ONLY) {
            if (FULL_HULL) {
                // Measure cruise separately from initial workshop construction, class loading and boarding.
                fixture.await(context, "600-block ship has cruised twelve blocks", mc ->
                        CollectorShipRenderer.renderPose(ship).center().distanceTo(launchPoint.get()) >= 12);
                fixture.signal("steady-flight");
            }
            server.runOnServer(mc -> {
                var level = mc.overworld();
                check(com.mdk.cosmetic.CollectorGameSettings.shipMax(level) == 600
                        && CollectorShip.weight(level,150)==0 && CollectorShip.weight(level,151)==1
                        && CollectorShip.weight(level,400)==1 && CollectorShip.weight(level,401)==2
                        && CollectorShip.weight(level,600)==2, "Default class boundaries and 600-block limit");
            });
            observeFromShore(context, server, fixture, ship);
            fixture.await(context, "Guest completed the F5 deck recording", mc -> fixture.has("deck-f5"));
            return;
        }
        server.runOnServer(mc -> verifyWheel((CollectorMemoryCoreBlockEntity) call(type("CollectorAirships"), "loadedMemory",
                new Class<?>[]{MinecraftServer.class, UUID.class}, null, mc, ship)));
        server.runOnServer(mc -> {
            if(!FLIGHT_ONLY && net.neoforged.fml.ModList.get().isLoaded("create")) verifyMobContacts(mc,ship);
        });
        verifyClientWheel(context,ship,"host");
        cameraHull(context, ship, "host");
        String poseFailure = crew(context, fixture, ship, "host", "guest", GUEST);
        server.runOnServer(mc -> {
            check(serverPose(mc.overworld(), ship).center().distanceTo(launchPoint.get()) > 2, "Both passengers moved with the cruising ship");
            placeForChest(mc, ship);
        });
        fixture.signal("chest");
        open(context, fixture, ship, CHEST);
        fixture.await(context, "Host views the shipped chest and its 19 emeralds",
                mc -> mc.player.containerMenu instanceof ChestMenu menu && menu.getSlot(0).getItem().getCount() == LOOT
                        && menu.getSlot(0).getItem().is(Items.EMERALD));
        fixture.signal("host-chest");
        fixture.await(context, "Host sees guest remove the goods from the shared moving chest",
                mc -> fixture.has("guest-loot") && mc.player.containerMenu instanceof ChestMenu menu && menu.getSlot(0).getItem().isEmpty());
        context.runOnClient(mc -> mc.player.closeContainer());

        server.runOnServer(mc -> {
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            place(guest, serverPose(mc.overworld(), ship).toWorld(new Vec3(0, .5, -3.5)));
        });
        fixture.signal("memory");
        fixture.await(context, "Guest deposited the chest loot through the in-flight memory screen",
                mc -> fixture.has("guest-memory"));
        server.runOnServer(mc -> {
            var core = (CollectorMemoryCoreBlockEntity) call(type("CollectorAirships"), "loadedMemory",
                    new Class<?>[]{MinecraftServer.class, UUID.class}, null, mc, ship);
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            verifyWheel(core);
            check(core != null && core.automationReady() && guest.containerMenu instanceof CollectorLinkMenu
                    && CollectorMemoryAutomation.count(core, new ItemStack(Items.EMERALD)) == LOOT
                    && CollectorMemoryAutomation.count(core, new ItemStack(Items.DIAMOND)) == 33
                    && guest.getInventory().countItem(Items.EMERALD) == 0, "Moving memory contains exactly the deposited loot");
        });
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_LAN_OK two native clients render each other, walk and jump on a cruising deck, "
                + "share a vanilla chest, and deposit exactly {} emeralds into live memory. Guest log: {}", LOOT, fixture.log());
        observeDevices(context, server, fixture, ship);
        context.runOnClient(mc -> mc.setScreen(null));
        if(!FLIGHT_ONLY && net.neoforged.fml.ModList.get().isLoaded("create")) wrenchGearbox(context,server,fixture,ship);
        observeFromShore(context,server,fixture,ship);
        boardFromShore(context,server,fixture,ship);
        fixture.signal("ship-devices-confirmed");
        if (poseFailure != null) throw new AssertionError(poseFailure);
    }

    private static void checkWorkbenchHost(LegacyClientContext context, LegacyClientContext.Server server,
                                           LanClientFixture fixture, UUID ship) {
        String phase = ship == null ? "ground" : "ship";
        craftAtWorkbench(context, fixture, ship);
        fixture.await(context, "Both survival players used the " + phase + " workbench",
                mc -> fixture.has(phase + "-guest-crafted"));
        long firstTick = context.computeOnClient(mc -> mc.level.getGameTime());
        fixture.await(context, "Workbench stays open across forty ticks", mc ->
                mc.player.containerMenu instanceof CraftingMenu && mc.level.getGameTime() >= firstTick + 40);
        server.runOnServer(mc -> {
            var host = mc.getPlayerList().getPlayerByName(fixture.read("host"));
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            for (var player : java.util.List.of(host, guest)) {
                check(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                                && player.containerMenu instanceof CraftingMenu
                                && player.getInventory().countItem(Items.OAK_PLANKS) == (ship == null ? 4 : 8)
                                && player.getInventory().countItem(Items.OAK_LOG) == (ship == null ? 1 : 0),
                        "Server confirmed " + phase + " workbench and crafted output for " + player.getScoreboardName());
            }
            // Remain inside the same dimension. Only the distance to the workbench changes.
            if (ship == null) {
                place(host, Vec3.atBottomCenterOf(BASE.offset(-6, 0, -5)));
                place(guest, Vec3.atBottomCenterOf(BASE.offset(-6, 0, -6)));
            } else {
                var pose = serverPose(mc.overworld(), ship);
                place(host, pose.toWorld(new Vec3(-6, -.49, -5)));
                place(guest, pose.toWorld(new Vec3(-6, -.49, -6)));
            }
        });
        fixture.await(context, "Both distant workbench screens close", mc ->
                mc.player.containerMenu == mc.player.inventoryMenu && fixture.has(phase + "-guest-closed"));
        if (ship == null) {
            server.runOnServer(mc -> {
                place(mc.getPlayerList().getPlayerByName(fixture.read("host")), Vec3.atCenterOf(BASE).add(HOST_FEET));
                place(mc.getPlayerList().getPlayerByName(GUEST), Vec3.atCenterOf(BASE).add(GUEST_FEET));
            });
        }
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BENCH37_OK phase={} players=2 holdTicks=40", phase);
    }

    private static void checkWorkbenchGuest(LegacyClientContext context, LanClientFixture fixture, UUID ship) {
        String phase = ship == null ? "ground" : "ship";
        craftAtWorkbench(context, fixture, ship);
        fixture.signal(phase + "-guest-crafted");
        fixture.await(context, "Guest receives the server's out-of-range close", mc -> mc.player.containerMenu == mc.player.inventoryMenu);
        fixture.signal(phase + "-guest-closed");
    }

    private static void checkStonecutter(LegacyClientContext context, LanClientFixture fixture,
                                         LegacyClientContext.Server server, UUID ship) {
        open(context, fixture, ship, STONECUTTER);
        fixture.await(context, "Moving vanilla stonecutter received its menu", mc ->
                mc.player.containerMenu instanceof StonecutterMenu);
        if (server == null) {
            fixture.signal("stonecutter-guest-open");
            fixture.await(context, "Guest's distant stonecutter closes", mc -> mc.player.containerMenu == mc.player.inventoryMenu);
            fixture.signal("stonecutter-guest-closed");
            return;
        }
        fixture.await(context, "Both stonecutter menus are open", mc -> fixture.has("stonecutter-guest-open"));
        long firstTick = context.computeOnClient(mc -> mc.level.getGameTime());
        fixture.await(context, "The generic moving workstation remains available", mc ->
                mc.level.getGameTime() >= firstTick + 40 && mc.player.containerMenu instanceof StonecutterMenu);
        server.runOnServer(mc -> {
            var host = mc.getPlayerList().getPlayerByName(fixture.read("host"));
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            var pose = serverPose(mc.overworld(), ship);
            for (var player : java.util.List.of(host, guest)) {
                check(player.containerMenu instanceof StonecutterMenu,
                        "Generic deck session remained valid for " + player.getScoreboardName());
            }
            place(host, pose.toWorld(new Vec3(-6, -.49, -5)));
            place(guest, pose.toWorld(new Vec3(-6, -.49, -6)));
        });
        fixture.await(context, "Distant generic workstations close on both clients", mc ->
                mc.player.containerMenu == mc.player.inventoryMenu && fixture.has("stonecutter-guest-closed"));
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BENCH37_OK phase=ship-stonecutter players=2 holdTicks=40");
    }

    private static void craftAtWorkbench(LegacyClientContext context, LanClientFixture fixture, UUID ship) {
        if (ship == null) {
            BlockPos block = BASE.offset(CHEST);
            context.runOnClient(mc -> {
                var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(block.north()).add(0, 0, .5),
                        Direction.NORTH, block, false);
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
            });
        } else {
            open(context, fixture, ship, CHEST);
        }
        // Vanilla CraftingMenu exposes the player's hotbar as slots 37..45.
        int logSlot = 38;
        fixture.await(context, "Workbench received the survival inventory", mc -> mc.player.containerMenu instanceof CraftingMenu menu
                && menu.getSlot(logSlot).getItem().is(Items.OAK_LOG));
        context.runOnClient(mc -> {
            var menu = mc.player.containerMenu;
            mc.gameMode.handleInventoryMouseClick(menu.containerId, logSlot, 0, ClickType.PICKUP, mc.player);
            mc.gameMode.handleInventoryMouseClick(menu.containerId, 1, 1, ClickType.PICKUP, mc.player);
            if (!menu.getCarried().isEmpty())
                mc.gameMode.handleInventoryMouseClick(menu.containerId, logSlot, 0, ClickType.PICKUP, mc.player);
        });
        fixture.await(context, "Server supplies four oak planks in the workbench result", mc ->
                mc.player.containerMenu instanceof CraftingMenu menu && menu.getSlot(0).getItem().is(Items.OAK_PLANKS)
                        && menu.getSlot(0).getItem().getCount() == 4);
        context.runOnClient(mc -> mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId,
                0, 0, ClickType.QUICK_MOVE, mc.player));
        fixture.await(context, "Crafted output reaches the player's inventory", mc ->
                mc.player.containerMenu instanceof CraftingMenu && mc.player.getInventory().countItem(Items.OAK_PLANKS) == (ship == null ? 4 : 8));
    }

    private static void verifyMobContacts(MinecraftServer server,UUID id) {
        var flights=(Map<?,?>) call(type("CollectorAirships"),"flights",new Class<?>[]{MinecraftServer.class},null,server);
        var flight=flights.get(id);
        var workshop=field(flight.getClass(),"workshop",flight);
        var world=server.overworld();
        var pose=serverPose(world,id);
        var core=(CollectorMemoryCoreBlockEntity) call(type("CollectorAirships"),"loadedMemory",
                new Class<?>[]{MinecraftServer.class,UUID.class},null,server,id);
        var backing=(ServerLevel)core.getLevel();
        var stream=core.getBlockPos().offset(WHEEL.below());
        Vec3 direction=backing.getFluidState(stream).getFlow(backing,stream);
        var cow=net.minecraft.world.entity.EntityType.COW.create(world);
        try {
            cow.setNoAi(true);
            cow.setPos(pose.toWorld(Vec3.atLowerCornerOf(WHEEL.below()).add(0,-.46,0)));
            check(world.addFreshEntity(cow),"Living test mob boards the running ship");
            cow.igniteForSeconds(8);
            call(workshop.getClass(),"tickContacts",new Class<?>[0],workshop);
            double push=cow.getDeltaMovement().dot(pose.toWorld(direction).subtract(pose.center()));
            check(push>.005 && !cow.isOnFire(),"Carried stream pushes and extinguishes the real mob: "+push);
            cow.setPos(pose.toWorld(Vec3.atLowerCornerOf(LAVA).add(0,-.46,0)));
            float initial=cow.getHealth();
            call(workshop.getClass(),"tickContacts",new Class<?>[0],workshop);
            check(cow.isOnFire() && cow.getHealth()<initial,"Carried lava burns and damages the mob");
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_MOB_FLUID_OK current={} extinguished=true lavaDamage={}",
                    push,initial-cow.getHealth());
        } finally {
            cow.discard();
        }
    }

    private static void verifyWheel(CollectorMemoryCoreBlockEntity core) {
        if (!net.neoforged.fml.ModList.get().isLoaded("create")) return;
        var plot = (ServerLevel) core.getLevel();
        var pos = core.getBlockPos().offset(WHEEL);
        float wheel = rpm(plot,pos), shaft = rpm(plot,pos.south());
        int amount = plot.getFluidState(pos.below()).getAmount();
        check(wheel == wheelSpeed && shaft == wheelSpeed && amount == streamLevel,
                "Moving wheel, shaft and stream: " + wheel + "/" + shaft + "/" + amount + ", before: " + wheelSpeed + "/" + streamLevel);
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_CREATE_SHIP_FLOW_OK wheel={} RPM shaft={} RPM water={}/8",wheel,shaft,amount);
    }

    private static void buildWaterwheel(ServerLevel level,net.minecraft.world.level.block.state.BlockState floor){
        for(int x=-16;x<=-6;x++){
            level.setBlockAndUpdate(BASE.offset(x,-1,3),floor);
            for(int z:new int[]{2,4})level.setBlockAndUpdate(BASE.offset(x,0,z),floor);
        }
        level.setBlockAndUpdate(BASE.offset(-16,0,3),floor);
        level.setBlockAndUpdate(BASE.offset(-7,0,3),floor);
        var registry=net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        var wheel=registry.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create","water_wheel"));
        var shaft=registry.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create","shaft"));
        var gear=registry.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create","gearbox"));
        level.setBlockAndUpdate(BASE.offset(GEARBOX),gear.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.Y));
        var at=BASE.offset(WHEEL);
        level.setBlockAndUpdate(at,wheel.defaultBlockState().setValue(BlockStateProperties.FACING,Direction.SOUTH));
        level.setBlockAndUpdate(at.south(),shaft.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        level.setBlockAndUpdate(BASE.offset(-15,0,3),Blocks.WATER.defaultBlockState());
        var hot=BASE.offset(LAVA);
        level.setBlockAndUpdate(hot.below(),floor);
        for(Direction side:Direction.Plane.HORIZONTAL)
            level.setBlockAndUpdate(hot.relative(side),floor);
        level.setBlockAndUpdate(hot,Blocks.LAVA.defaultBlockState());
    }

    private static void wrenchGearbox(LegacyClientContext context,LegacyClientContext.Server server,LanClientFixture fixture,UUID ship) {
        var wrench=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create","wrench"));
        server.runOnServer(mc -> {
            var player=mc.getPlayerList().getPlayerByName(fixture.read("host"));
            var pose=serverPose(mc.overworld(),ship);
            place(player,pose.toWorld(Vec3.atLowerCornerOf(GEARBOX).add(-2.1,-.48,0)));
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(wrench));
            player.inventoryMenu.broadcastFullState();
        });
        fixture.await(context,"The wrench reaches the operator's main hand",mc->mc.player.getMainHandItem().is(wrench));
        open(context,fixture,ship,GEARBOX);
        fixture.await(context,"Create wrench rotates the live gearbox on the moving hull",mc->gearboxRotated(ship));
        fixture.signal("gear-rotated");
        fixture.await(context,"Other client receives the changed gearbox axis",mc->fixture.has("peer-sees-gear"));
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_WRENCH_OK native use rotated Create gearbox on both clients");
    }

    private static boolean gearboxRotated(UUID ship){
        var ships=(Map<?,?>)field(CollectorShipRenderer.class,"SHIPS",null);
        var hull=ships.get(ship);
        var parts=(Map<?,?>)field(hull.getClass(),"parts",hull);
        var part=parts.get(GEARBOX);
        var state=(net.minecraft.world.level.block.state.BlockState)field(part.getClass(),"state",part);
        return state.getValue(BlockStateProperties.AXIS)!=Direction.Axis.Y;
    }

    private static void verifyClientWheel(LegacyClientContext context,UUID ship,String role) {
        if(!net.neoforged.fml.ModList.get().isLoaded("create"))return;
        context.runOnClient(mc -> {
            var ships=(Map<?,?>)field(CollectorShipRenderer.class,"SHIPS",null);
            var hull=ships.get(ship);
            var draws=(Map<?,?>)field(hull.getClass(),"entityDraws",hull);
            var wheel=draws.get(WHEEL);
            check(wheel!=null && !(boolean) field(wheel.getClass(),"skipEntity",wheel),"The real wheel renderer participates in the ship frame");
            var entity=(net.minecraft.world.level.block.entity.BlockEntity)field(wheel.getClass(),"entity",wheel);
            float speed=rpm(entity);
            check(speed!=0,"Create's detached renderer receives real wheel RPM on "+role);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_CLIENT_WHEEL_OK role={} moving wheel {} RPM",role,speed);
        });
    }

    private static float rpm(ServerLevel level,BlockPos at){ return rpm(level.getBlockEntity(at)); }
    private static float rpm(net.minecraft.world.level.block.entity.BlockEntity entity){
        try{
            return (float)entity.getClass().getMethod("getSpeed").invoke(entity);
        }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
    }

    private static void observeFromShore(LegacyClientContext context,LegacyClientContext.Server server,
            LanClientFixture fixture,UUID ship){
        server.runOnServer(mc->{
            var actor=mc.getPlayerList().getPlayerByName(fixture.read("host"));
            var pose=serverPose(mc.overworld(),ship);
            var feet=BlockPos.containing(pose.toWorld(new Vec3(-25,8,12)));
            mc.overworld().setBlockAndUpdate(feet.below(),Blocks.STONE.defaultBlockState());
            place(actor,Vec3.atBottomCenterOf(feet));
        });
        context.waitTicks(12);
        context.runOnClient(mc -> {
            mc.gui.getChat().clearMessages(true);
            mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                    CollectorShipRenderer.renderPose(ship).toWorld(new Vec3(-7,0,3)));
        });
        boolean previousHud=context.computeOnClient(mc -> mc.options.hideGui);
        context.runOnClient(mc -> {mc.options.hideGui=true;mc.getToasts().clear();});
        var samples=new java.util.ArrayList<Vec3>();
        var stamps=new java.util.ArrayList<Long>();
        var authoritative=new java.util.ArrayList<Double>();
        Consumer<net.neoforged.neoforge.client.event.RenderLevelStageEvent> trace=event->{
            if(event.getStage()==net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
                if(samples.size()>=120 && samples.getFirst().distanceToSqr(samples.getLast())>1)return;
                samples.add(CollectorShipRenderer.renderPose(ship).center());
                stamps.add(net.minecraft.Util.getMillis());
                authoritative.add(CollectorShipRenderer.authoritativePose(ship).center().z);
            }
        };
        context.runOnClient(mc->NeoForge.EVENT_BUS.addListener(trace));
        try{
            fixture.await(context,"Detached observer sees a moving ship for at least 120 real frames",mc->samples.size()>=120
                    && samples.getFirst().distanceToSqr(samples.getLast())>1);
        } finally {context.runOnClient(mc->NeoForge.EVENT_BUS.unregister(trace));}
        try {
            context.runOnClient(mc -> {
                mc.gui.getChat().clearMessages(true);
                mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                        CollectorShipRenderer.renderPose(ship).toWorld(Vec3.atLowerCornerOf(WHEEL)));
            });
            context.waitTicks(1);
            context.takeScreenshot("ship-observer-flowing-deck");
        }finally{context.runOnClient(mc->mc.options.hideGui=previousHud);}
        var direction=samples.getLast().subtract(samples.getFirst()).normalize();
        int advancing=0,backsteps=0,held=0,consecutiveHeld=0,waiting=0;
        for(int i=1;i<samples.size();i++){
            double travel=samples.get(i).subtract(samples.get(i-1)).dot(direction);
            if(travel>1E-6){advancing++;held=0;}
            else {held++;consecutiveHeld=Math.max(consecutiveHeld,held);}
            if (authoritative.get(i).equals(authoritative.get(i-1))) waiting++;
            if(travel< -1E-6)backsteps++;
        }
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_OBSERVER_TRACE t={} drawn={} confirmed={}",stamps,
                samples.stream().map(p->p.z).toList(),authoritative);
        double maximumError=0;
        for(int i=0;i<samples.size();i++) maximumError=Math.max(maximumError,Math.abs(samples.get(i).z-authoritative.get(i)));
        double finalError=Math.abs(samples.getLast().z-authoritative.getLast());
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_OBSERVER_ERROR max={} final={}",maximumError,finalError);
        check(maximumError<2.0 && finalError<1.2,"Cruise tracks the authoritative hull: max="+maximumError+" final="+finalError);
        check(backsteps==0 && advancing>=(samples.size()-1)*.85,"Detached view backsteps="+backsteps+" advancing="+advancing+"/"+samples.size()+" longest hold="+consecutiveHeld);
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_OBSERVER_OK frames={} advancing={} reverse={} distance={} longestHold={} repeatedAuthoritative={} durationMs={}",
                samples.size(),advancing,backsteps,samples.getFirst().distanceTo(samples.getLast()),consecutiveHeld,waiting,stamps.getLast()-stamps.getFirst());
    }

    private static void boardFromShore(LegacyClientContext context,LegacyClientContext.Server server,LanClientFixture fixture,UUID ship) {
        var pier=new AtomicReference<Vec3>();
        server.runOnServer(mc -> {
            var pose=serverPose(mc.overworld(),ship);
            var at=BlockPos.containing(pose.toWorld(new Vec3(9,0,-5)));
            mc.overworld().setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
            pier.set(Vec3.atBottomCenterOf(at));
            place(mc.getPlayerList().getPlayerByName(fixture.read("host")),pier.get());
        });
        fixture.await(context,"Operator stands on a fixed pier outside ship collision",mc->mc.player.position().distanceToSqr(pier.get())<.25
                && mc.player.onGround() && CollectorShipRenderer.stamp(mc.player)==null);
        context.runOnClient(mc->{
            aim(mc,mc.player.getEyePosition().add(-5,0,0));
            mc.options.keyUp.setDown(true);mc.options.keyJump.setDown(true);
        });
        try {
            context.waitTicks(3);
            context.runOnClient(mc->mc.options.keyJump.setDown(false));
            fixture.await(context,"Vanilla jump and forward input board the passing ship",mc->mc.player.onGround()
                    && CollectorShipRenderer.stamp(mc.player)!=null && local(mc,ship).x<7.3);
        } finally {
            context.runOnClient(mc->{mc.options.keyUp.setDown(false);mc.options.keyJump.setDown(false);});
        }
        context.waitTicks(10);
        var before=context.computeOnClient(mc->local(mc,ship));
        context.waitTicks(20);
        var after=context.computeOnClient(mc->local(mc,ship));
        check(before.distanceTo(after)<.15,"The boarded player stays on the moving deck without drifting");
        server.runOnServer(mc->{
            var actor=mc.getPlayerList().getPlayerByName(fixture.read("host"));
            double error=serverPose(mc.overworld(),ship).toLocal(actor.position()).distanceTo(after);
            check(error<.25,"The server agrees on the new crew member's local feet: "+error);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_REBOARD_OK walked and jumped from fixed pier, stable drift={} server local error={}",before.distanceTo(after),error);
        });
    }

    private static void cameraHull(LegacyClientContext context, UUID ship, String role) {
        double contact = context.computeOnClient(mc -> {
            var pose = CollectorShipRenderer.renderPose(ship);
            Vec3 start = new Vec3(-3, 1.05, -4), end = new Vec3(-7, 1.05, -4);
            double blocked = CollectorShipRenderer.cameraClip(pose.toWorld(start), pose.toWorld(end), .14);
            double clear = CollectorShipRenderer.cameraClip(pose.toWorld(start.add(0, 3, 0)), pose.toWorld(end.add(0, 3, 0)), .14);
            check(blocked > .28 && blocked < .45 && clear == 1,
                    "The moving hull clips the shoulder camera at its wall and leaves open air clear: " + blocked + " / " + clear);
            return blocked;
        });
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_SHIP_CAMERA_OK role={} first-wall fraction={}", role, contact);
    }

    private static void guest(LegacyClientContext context, LanClientFixture fixture) {
        String host = fixture.read("host");
        awaitStationaryDeck(context, fixture);
        fixture.signal("guest-at-source");
        if (BENCH) checkWorkbenchGuest(context, fixture, null);
        UUID ship = awaitDeck(context, fixture, "guest");
        fixture.signal("guest-boarded");
        awaitCruise(context, fixture, ship);
        if (BENCH) {
            checkWorkbenchGuest(context, fixture, ship);
            fixture.await(context, "Host has returned both players to the moving workstations", mc -> fixture.has("stonecutter-ready"));
            checkStonecutter(context, fixture, null, ship);
            return;
        }
        if (FLIGHT_ONLY) {
            if (FULL_HULL) fixture.await(context, "Heavy hull has reached cruising speed", mc -> fixture.has("steady-flight"));
            context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
            var positions = new java.util.ArrayList<Vec3>();
            var offsets = new java.util.ArrayList<Vec3>();
            Consumer<net.neoforged.neoforge.client.event.RenderLevelStageEvent> capture = event -> {
                if(event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
                var pose = CollectorShipRenderer.renderPose(ship);
                if (pose == null || positions.size() >= 180) return;
                positions.add(pose.center());
                offsets.add(pose.toLocal(event.getCamera().getPosition()));
            };
            context.runOnClient(mc -> NeoForge.EVENT_BUS.addListener(capture));
            try {
                fixture.await(context, "Guest draws 180 frames in F5 on the moving deck", mc -> positions.size() >= 180);
                context.takeScreenshot("guest-f5-cruising");
            } finally { context.runOnClient(mc -> NeoForge.EVENT_BUS.unregister(capture)); }
            double drift=0;
            for (int i=20;i<offsets.size();i++) drift=Math.max(drift,offsets.get(i).distanceTo(offsets.get(20)));
            check(drift<.55 && positions.getLast().distanceTo(positions.getFirst())>1, "F5 drift in deck coordinates "+drift);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_F5_DECK_OK frames={} maxDrift={} blocks",positions.size(),drift);
            fixture.signal("deck-f5");
            return;
        }
        verifyClientWheel(context,ship,"guest");
        cameraHull(context, ship, "guest");
        String poseFailure = crew(context, fixture, ship, "guest", "host", host);
        fixture.await(context, "Host opens the same moving chest", mc -> fixture.has("host-chest"));
        open(context, fixture, ship, CHEST);
        fixture.await(context, "Guest opens the chest and sees the real loot",
                mc -> mc.player.containerMenu instanceof ChestMenu menu && menu.getSlot(0).getItem().getCount() == LOOT
                        && menu.getSlot(0).getItem().is(Items.EMERALD));
        context.runOnClient(mc -> mc.gameMode.handleInventoryMouseClick(
                mc.player.containerMenu.containerId, 0, 0, ClickType.QUICK_MOVE, mc.player));
        fixture.await(context, "Actual chest shift-click puts the loot in the guest inventory",
                mc -> mc.player.getInventory().countItem(Items.EMERALD) == LOOT);
        context.runOnClient(mc -> mc.player.closeContainer());
        fixture.signal("guest-loot");

        fixture.await(context, "Guest reaches the in-flight Liaison", mc -> fixture.has("memory")
                && local(mc, ship).subtract(new Vec3(0, .5, -3.5)).horizontalDistanceSqr() < .2);
        open(context, fixture, ship, LINK);
        fixture.await(context, "Guest opens the moving Liaison screen by its native ray",
                mc -> mc.screen instanceof CollectorLinkScreen);
        fixture.signal("guest-memory-open");
        fixture.await(context, "Guest's memory screen is connected and contains the host's diamonds",
                mc -> mc.screen instanceof CollectorLinkScreen screen && screen.getMenu().isMemoryReady()
                        && !screen.getMenu().isMemoryOwner() && quantity(screen.getMenu(), Items.DIAMOND) == 33);
        fixture.signal("guest-memory-read");
        context.runOnClient(mc -> {
            var menu = mc.player.containerMenu;
            for (int slot = CollectorLinkMenu.PLAYER_START; slot < CollectorLinkMenu.PLAYER_END; slot++) {
                if (!menu.getSlot(slot).getItem().is(Items.EMERALD)) continue;
                mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, 0, ClickType.QUICK_MOVE, mc.player);
                return;
            }
            throw new AssertionError("Guest inventory has the chest loot in a real menu slot");
        });
        fixture.signal("guest-memory-click");
        fixture.await(context, "Guest sees the transferred emeralds in live memory",
                mc -> mc.screen instanceof CollectorLinkScreen screen && mc.player.getInventory().countItem(Items.EMERALD) == 0
                        && quantity(screen.getMenu(), Items.EMERALD) == LOOT);
        fixture.signal("guest-memory");
        operateDevices(context, fixture, ship, host);
        if(!FLIGHT_ONLY && net.neoforged.fml.ModList.get().isLoaded("create")){
            fixture.await(context,"Peer sees the real gearbox rotation",mc->fixture.has("gear-rotated") && gearboxRotated(ship));
            fixture.signal("peer-sees-gear");
        }
        fixture.await(context, "Host verified the authoritative memory and devices", mc -> fixture.has("ship-devices-confirmed"));
        if (poseFailure != null) throw new AssertionError(poseFailure);
    }

    private static void observeDevices(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture, UUID ship) {
        fixture.signal("deck-memory-verified");
        fixture.await(context, "Guest closes the moving memory terminal", mc -> fixture.has("guest-closed-memory"));
        server.runOnServer(mc -> {
            var pose = serverPose(mc.overworld(), ship);
            var actor = mc.getPlayerList().getPlayerByName(GUEST);
            place(actor, pose.toWorld(new Vec3(5, -.49, .74)));
            place(mc.getPlayerList().getPlayerByName(fixture.read("host")), pose.toWorld(new Vec3(6.35, -.49, .45)));
            actor.getInventory().setItem(9, new ItemStack(Items.CHARCOAL, 2));
            actor.getInventory().setItem(10, new ItemStack(Items.RAW_IRON));
            actor.getInventory().setItem(2, new ItemStack(Items.COAL));
            actor.inventoryMenu.broadcastFullState();
        });
        var firstContact = new AtomicReference<Vec3>();
        var travelled = new java.util.concurrent.atomic.AtomicBoolean();
        Consumer<net.neoforged.neoforge.client.event.RenderLevelStageEvent> probe = frame -> {
            if (frame.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
            var actor = remote(Minecraft.getInstance(),GUEST);
            if (!contact(actor,ship,Motion.FURNACE_OPEN,FURNACE,null)) {
                firstContact.set(null);
                return;
            }
            Vec3 target=BodyInteractions.pose(actor,0).target();
            Vec3 start=firstContact.updateAndGet(old->old==null?target:old);
            if (start.distanceToSqr(target)>.09) travelled.set(true);
        };
        context.runOnClient(mc->NeoForge.EVENT_BUS.addListener(probe));
        try {
            fixture.signal("moving-furnace");
            for (int attempt=1;attempt<=3;attempt++) {
                String opened="guest-opened-furnace-"+attempt;
                fixture.await(context,"Guest opened the actual furnace",mc->fixture.has(opened));
                for(int tick=0;tick<24 && !travelled.get();tick++)context.waitTick();
                if(travelled.get())break;
                if(attempt<3)fixture.signal("repeat-furnace-"+attempt);
            }
            check(travelled.get(),"One continuous opening gesture must visibly travel at least 0.30 blocks with the ship");
        } finally {
            context.runOnClient(mc->NeoForge.EVENT_BUS.unregister(probe));
        }
        fixture.signal("observed-" + Motion.FURNACE_OPEN);
        observe(context, fixture, ship, GUEST, Motion.FURNACE_FUEL, FURNACE, Items.CHARCOAL);
        observe(context, fixture, ship, GUEST, Motion.FURNACE_SMELT_INPUT, FURNACE, Items.RAW_IRON);
        observe(context, fixture, ship, GUEST, Motion.FURNACE_TAKE, FURNACE, Items.IRON_INGOT);
        fixture.await(context, "Guest completed a native hotbar fuel swap", mc -> fixture.has("guest-fuel-exchanged"));
        server.runOnServer(mc -> {
            var actor = mc.getPlayerList().getPlayerByName(GUEST);
            check(actor.containerMenu instanceof AbstractFurnaceMenu menu && menu.getSlot(1).getItem().is(Items.COAL)
                            && menu.getSlot(1).getItem().getCount() == 1 && actor.getInventory().getItem(2).is(Items.CHARCOAL),
                    "The server confirms a real one-for-one coal and charcoal exchange");
        });
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_FUEL_EXCHANGE_APPLIED: one charcoal replaced with one coal in the moving furnace");
        fixture.await(context, "Observer sees coal substituted for charcoal at the same stack count",
                mc -> contact(remote(mc, GUEST), ship, Motion.FURNACE_FUEL, FURNACE, Items.COAL));
        fixture.signal("observed-fuel-swap");
        observe(context, fixture, ship, GUEST, Motion.LEVER, LEVER, null);
        fixture.await(context, "Actor has seen the in-flight lever gesture", mc -> fixture.has("actor-used-lever"));
        server.runOnServer(mc -> {
            var flights = (Map<?, ?>) call(type("CollectorAirships"), "flights", new Class<?>[]{MinecraftServer.class}, null, mc);
            var flight = flights.get(ship);
            var workshop = field(flight.getClass(), "workshop", flight);
            var room = (ServerLevel) call(workshop.getClass(), "level", new Class<?>[0], workshop);
            var lever = (BlockPos) call(workshop.getClass(), "pos", new Class<?>[]{BlockPos.class}, workshop, LEVER);
            check(room.getBlockState(lever).getValue(BlockStateProperties.POWERED), "The transported lever changed the server redstone state");
            var pose = serverPose(mc.overworld(), ship);
            place(mc.getPlayerList().getPlayerByName(GUEST), pose.toWorld(new Vec3(5, -.49, 3.05)));
            place(mc.getPlayerList().getPlayerByName(fixture.read("host")), pose.toWorld(new Vec3(6.4, -.49, 3.05)));
        });
        fixture.signal("moving-monitor");
        observe(context, fixture, ship, GUEST, Motion.COLLECTOR_MONITOR, MONITOR, null);
        fixture.await(context, "Guest saved the edited monitor and closed it", mc -> fixture.has("guest-monitor-saved"));
        open(context, fixture, ship, MONITOR);
        fixture.await(context, "Other player sees the saved monitor frame, with read access", mc -> {
            var snapshot = monitorSnapshot(mc);
            return snapshot != null && !snapshot.editable() && snapshot.frame().toString().contains(PAGE);
        });
        context.runOnClient(mc -> mc.screen.onClose());

        server.runOnServer(mc -> {
            var pose = serverPose(mc.overworld(), ship);
            place(mc.getPlayerList().getPlayerByName(GUEST), pose.toWorld(new Vec3(3, -.49, -1.26)));
            place(mc.getPlayerList().getPlayerByName(fixture.read("host")), pose.toWorld(new Vec3(4.14, -.49, -1.52)));
        });
        fixture.signal("moving-console-denied");
        whileWaitingForNoContact(context, fixture, GUEST, Motion.COLLECTOR_CONTROL, "guest-console-denied");
        fixture.signal("moving-console-owner");
        open(context, fixture, ship, CONSOLE);
        fixture.await(context, "The owner opened the moving ship control panel", mc -> mc.screen instanceof CollectorShipScreen);
        fixture.await(context, "Guest saw the owner's authorized control gesture", mc -> fixture.has("guest-saw-console"));
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_DEVICE_MOTIONS_OK furnace open, fuel, ore, smelted result, lever, monitor save and observer view, denied guest console and authorized host, continuous ship-local contacts");
    }

    private static void operateDevices(LegacyClientContext context, LanClientFixture fixture, UUID ship, String host) {
        fixture.await(context, "Server checked live memory", mc -> fixture.has("deck-memory-verified"));
        context.runOnClient(mc -> mc.player.closeContainer());
        fixture.await(context, "Guest has exited the memory terminal", mc -> mc.screen == null);
        fixture.signal("guest-closed-memory");
        fixture.await(context, "Guest gets test fuel and ingot ingredients on moving deck", mc -> fixture.has("moving-furnace")
                && mc.player.getInventory().getItem(9).is(Items.CHARCOAL) && closeTo(mc, ship, new Vec3(5, -.49, .74)));
        for(int attempt=1;attempt<=3;attempt++) {
            open(context,fixture,ship,FURNACE);
            fixture.await(context,"Furnace opens and shows its own contact",mc->mc.player.containerMenu instanceof AbstractFurnaceMenu
                    && contact(mc.player,ship,Motion.FURNACE_OPEN,FURNACE,null));
            fixture.signal("guest-opened-furnace-"+attempt);
            String repeat="repeat-furnace-"+attempt;
            fixture.await(context,"Observer sees a single continuous opening gesture",mc->fixture.has("observed-"+Motion.FURNACE_OPEN) || fixture.has(repeat));
            if(fixture.has("observed-"+Motion.FURNACE_OPEN))break;
            context.runOnClient(mc->mc.player.closeContainer());
        }
        shift(context, 3);
        fixture.await(context, "Furnace really receives fuel", mc -> mc.player.containerMenu instanceof AbstractFurnaceMenu menu
                && menu.getSlot(1).getItem().getCount() == 2);
        seen(context, fixture, Motion.FURNACE_FUEL);
        shift(context, 4);
        fixture.await(context, "Furnace really receives raw iron", mc -> mc.player.containerMenu instanceof AbstractFurnaceMenu menu
                && menu.getSlot(0).getItem().is(Items.RAW_IRON));
        seen(context, fixture, Motion.FURNACE_SMELT_INPUT);
        fixture.await(context, "Furnace smelts while the ship keeps flying", mc -> mc.player.containerMenu instanceof AbstractFurnaceMenu menu
                && menu.getSlot(2).getItem().is(Items.IRON_INGOT));
        shift(context, 2);
        fixture.await(context, "Actual smelted ingot reached player's inventory", mc -> mc.player.getInventory().countItem(Items.IRON_INGOT) == 1);
        seen(context, fixture, Motion.FURNACE_TAKE);
        fixture.await(context, "One charcoal remains and a coal is in the third hotbar slot", mc ->
                mc.player.containerMenu instanceof AbstractFurnaceMenu menu && menu.getSlot(1).getItem().is(Items.CHARCOAL)
                        && menu.getSlot(1).getItem().getCount() == 1 && mc.player.getInventory().getItem(2).is(Items.COAL));
        context.runOnClient(mc -> mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, 1, 2,
                ClickType.SWAP, mc.player));
        fixture.await(context, "A native hotbar swap really replaces the single fuel item", mc ->
                mc.player.containerMenu instanceof AbstractFurnaceMenu menu && menu.getSlot(1).getItem().is(Items.COAL)
                        && menu.getSlot(1).getItem().getCount() == 1 && mc.player.getInventory().getItem(2).is(Items.CHARCOAL));
        fixture.signal("guest-fuel-exchanged");
        fixture.await(context, "Peer confirms the fuel exchange gesture", mc -> fixture.has("observed-fuel-swap"));
        context.runOnClient(mc -> mc.player.closeContainer());
        fixture.await(context, "Guest has closed the furnace", mc -> mc.screen == null);
        open(context, fixture, ship, LEVER);
        fixture.await(context, "Lever gesture follows its moving block", mc -> contact(mc.player, ship, Motion.LEVER, LEVER, null));
        fixture.signal("actor-used-lever");

        fixture.await(context, "Guest is ready at the moving display", mc -> fixture.has("moving-monitor")
                && closeTo(mc, ship, new Vec3(5, -.49, 3.05)));
        open(context, fixture, ship, MONITOR);
        fixture.await(context, "Guest sees the editor", mc -> monitorSnapshot(mc) != null && monitorSnapshot(mc).editable());
        seen(context, fixture, Motion.COLLECTOR_MONITOR);
        context.runOnClient(ShipLanClientTest::editMonitor);
        fixture.await(context, "Server saved document to the moving monitor", mc -> {
            var snapshot = monitorSnapshot(mc);
            return snapshot != null && snapshot.page().toString().contains(PAGE);
        });
        context.runOnClient(mc -> mc.screen.onClose());
        fixture.signal("guest-monitor-saved");

        fixture.await(context, "Guest approaches the owner's console without engine permission", mc -> fixture.has("moving-console-denied")
                && closeTo(mc, ship, new Vec3(3, -.49, -1.26)));
        open(context, fixture, ship, CONSOLE);
        context.waitTicks(8);
        check(context.computeOnClient(mc -> mc.screen == null && !contact(mc.player, ship, Motion.COLLECTOR_CONTROL, CONSOLE, null)),
                "Engine permissions prevent the guest from opening or animating the controls");
        fixture.signal("guest-console-denied");
        fixture.await(context, "Guest sees the owner activate the moving controls", mc -> fixture.has("moving-console-owner")
                && contact(remote(mc, host), ship, Motion.COLLECTOR_CONTROL, CONSOLE, null));
        fixture.signal("guest-saw-console");
    }

    private static void whileWaitingForNoContact(LegacyClientContext context, LanClientFixture fixture, String actor,
                                                  Motion motion, String finish) {
        fixture.await(context, "Guest completes the console permission check", mc -> {
            var target = remote(mc, actor);
            var pose = target == null ? null : BodyInteractions.pose(target, 0);
            check(pose == null || pose.motion() != motion, "Unauthorized interaction must not animate remotely");
            return fixture.has(finish);
        });
    }

    private static void observe(LegacyClientContext context, LanClientFixture fixture, UUID ship, String actor,
                                Motion motion, BlockPos part, Item prop) {
        fixture.await(context, "Observer sees " + motion + " at its moving part", mc -> contact(remote(mc, actor), ship, motion, part, prop));
        fixture.signal("observed-" + motion);
    }

    private static boolean contact(AbstractClientPlayer actor, UUID ship, Motion motion, BlockPos part, Item prop) {
        if (actor == null) return false;
        var contact = BodyInteractions.pose(actor, 0);
        var frame = CollectorShipRenderer.renderPose(ship);
        if (contact == null || frame == null || contact.motion() != motion) return false;
        var local = frame.toLocal(contact.target());
        if (motion == Motion.FURNACE_FUEL) {
            check(local.distanceTo(Vec3.atLowerCornerOf(part).add(0, -.17, -.503)) < .08,
                    "Fuel is anchored to the moving furnace's intake, not the original position: " + local);
        } else check(local.distanceToSqr(Vec3.atLowerCornerOf(part)) < 1.45, "Interaction is anchored to the intended moving block: " + local);
        return prop == null || BodyInteractions.handItem(actor, ItemStack.EMPTY, InteractionHand.MAIN_HAND, 0).is(prop);
    }

    private static boolean closeTo(Minecraft mc, UUID ship, Vec3 resting) {
        return local(mc, ship).distanceToSqr(resting) < .3;
    }

    private static void seen(LegacyClientContext context, LanClientFixture fixture, Motion motion) {
        fixture.await(context, "Peer confirmed " + motion, mc -> fixture.has("observed-" + motion));
    }

    private static void shift(LegacyClientContext context, int slot) {
        context.runOnClient(mc -> mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId,
                slot, 0, ClickType.QUICK_MOVE, mc.player));
    }

    private static CollectorMonitor.Snapshot monitorSnapshot(Minecraft mc) {
        if (!(mc.screen instanceof CollectorMonitorScreen screen)) return null;
        return (CollectorMonitor.Snapshot) field(CollectorMonitorScreen.class, "snapshot", screen);
    }

    private static void editMonitor(Minecraft mc) {
        var screen = (CollectorMonitorScreen) mc.screen;
        float scale = Math.max(.2f, Math.min(1, Math.min((screen.width - 8f) / 574, (screen.height - 8f) / 316)));
        int x = Math.round((screen.width / scale - 574) / 2);
        int y = Math.round((screen.height / scale - 316) / 2);
        screen.mouseClicked((x + 45) * scale, (y + 113) * scale, 0);
        for (char c : PAGE.toCharArray()) screen.charTyped(c, 0);
        screen.mouseClicked((x + 475) * scale, (y + 291) * scale, 0);
    }

    private static long quantity(CollectorLinkMenu menu, Item item) {
        for (int cell = 0; cell < CollectorLinkMenu.MEMORY_SIZE; cell++)
            if (menu.getSlot(CollectorLinkMenu.MEMORY_START + cell).getItem().is(item)) return menu.getMemoryQuantity(cell);
        return 0;
    }

    private static void awaitStationaryDeck(LegacyClientContext context, LanClientFixture fixture) {
        fixture.await(context, "Player loaded the static deck and stands on its blocks", mc -> fixture.has("source-deck")
                && mc.player != null && mc.screen == null && mc.player.onGround()
                && mc.player.distanceToSqr(Vec3.atCenterOf(BASE)) < 144);
    }

    private static UUID awaitDeck(LegacyClientContext context, LanClientFixture fixture, String role) {
        long[] nextDiagnostic = {0};
        fixture.await(context, role + " renderer and passenger use the same live deck", mc -> {
            if (!fixture.has("launched") || mc.player == null || mc.screen != null) return false;
            var stamp = CollectorShipRenderer.stamp(mc.player);
            if (mc.player.onGround() && stamp != null) return true;
            long now = System.nanoTime();
            if (now > nextDiagnostic[0]) {
                nextDiagnostic[0] = now + 8_000_000_000L;
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_LAN_BOARDING role={} position={} grounded={} stamp={} render={}",
                        role, mc.player.position(), mc.player.onGround(), stamp, CollectorShipRenderer.visualStats());
            }
            return false;
        });
        UUID ship = context.computeOnClient(mc -> CollectorShipRenderer.stamp(mc.player).id());
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_LAN_BOARDED role={} hull={}", role, ship);
        return ship;
    }

    private static void awaitCruise(LegacyClientContext context, LanClientFixture fixture, UUID ship) {
        fixture.await(context, "Hull advances under gear three while both players stand on deck", mc -> {
            var pose = CollectorShipRenderer.physicsPose(ship);
            return fixture.has("cruising") && pose != null && pose.center().distanceTo(Vec3.atCenterOf(BASE)) > 1.5;
        });
    }

    private static String crew(LegacyClientContext context, LanClientFixture fixture, UUID ship, String role, String peerRole, String name) {
        fixture.await(context, role + " receives the teammate on deck",
                mc -> visibleCrew(mc, ship, name) && remote(mc, name).distanceToSqr(mc.player) < 16);
        int[] visible = {0};
        float[] stationaryBend = {0};
        Consumer<RenderPlayerEvent.Post> rendered = event -> {
            if (event.getEntity().getGameProfile().getName().equals(name)) {
                visible[0]++;
                stationaryBend[0] = Math.max(stationaryBend[0], knee(event.getRenderer()));
            }
        };
        context.runOnClient(mc -> {
            aim(mc, remote(mc, name).getEyePosition());
            NeoForge.EVENT_BUS.addListener(rendered);
        });
        try {
            fixture.await(context, role + " genuinely draws the remote crew model", mc -> visible[0] >= 15);
        } finally {
            context.runOnClient(mc -> NeoForge.EVENT_BUS.unregister(rendered));
        }
        String poseFailure = stationaryBend[0] < .23f ? null :
                "Cruising deck carries the stationary crew without playing a running cycle: " + stationaryBend[0]
                        + context.computeOnClient(mc -> " speed=" + remote(mc, name).walkAnimation.speed()
                        + " deck pace=" + CollectorShipRenderer.relativeMovement(remote(mc, name))
                        + " grounded=" + CollectorShipRenderer.groundedForAnimation(remote(mc, name)));
        if (PHOTO) {
            context.runOnClient(mc -> {
                mc.gui.getChat().clearMessages(true);
                aim(mc, remote(mc, name).position().add(0, 1.1, 0));
            });
            context.waitTicks(3);
        }
        context.takeScreenshot("ship-lan-" + role + (PHOTO ? "-crew-daylight" : "-crew-visible"));
        var before = context.computeOnClient(mc -> local(mc, ship));
        var remoteBefore = context.computeOnClient(mc -> CollectorShipRenderer.physicsPose(ship).toLocal(remote(mc, name).position()));
        double[] peak = {before.y, remoteBefore.y};
        int[] jumpInput = {0};
        float[] walkBend = {0, 0};
        float[] jumpBend = {0, 0};
        float[] maxWalkSpeed = {0, 0};
        double[] maxDeckPace = {0, 0};
        int[] walkSamples = {0, 0};
        int[] flags = {0, 0};
        var peerTrace = new CrewPlaybackTrace(remoteBefore.y);
        Consumer<ClientTickEvent.Post> motion = event -> {
            var mc = Minecraft.getInstance();
            var pose = CollectorShipRenderer.physicsPose(ship);
            var teammate = remote(mc, name);
            if (pose == null || teammate == null) return;
            double localY = pose.toLocal(mc.player.position()).y;
            double peerY = pose.toLocal(teammate.position()).y;
            peerTrace.sample(teammate, peerY);
            peak[0] = Math.max(peak[0], localY);
            peak[1] = Math.max(peak[1], peerY);
            boolean otherGrounded = CollectorShipRenderer.groundedForAnimation(teammate);
            var walking = java.util.List.of(mc.player, teammate);
            for (int i = 0; i < walking.size(); i++) {
                var actor = walking.get(i);
                float speed = actor.walkAnimation.speed();
                maxWalkSpeed[i] = Math.max(maxWalkSpeed[i], speed);
                var pace = CollectorShipRenderer.relativeMovement(actor);
                if (pace != null) maxDeckPace[i] = Math.max(maxDeckPace[i], pace.horizontalDistance());
                flags[i] = com.mdk.cosmetic.client.eyes.BodyClient.flags(actor);
                if (speed > .25f && (i == 0 ? actor.onGround() : otherGrounded)) {
                    walkSamples[i]++;
                    walkBend[i] = Math.max(walkBend[i], knee(mc, actor));
                }
            }
            if (!mc.player.onGround() && localY > before.y + .3)
                jumpBend[0] = Math.max(jumpBend[0], knee(mc, mc.player));
            if (!otherGrounded && peerY > remoteBefore.y + .3)
                jumpBend[1] = Math.max(jumpBend[1], knee(mc, teammate));
            if (mc.player.input.jumping) jumpInput[0]++;
        };
        float[] drawnJump={0};
        int[] drawnFrames={0};
        Consumer<RenderPlayerEvent.Post> renderedJump=event->{
            var actor=event.getEntity();
            if(!actor.getGameProfile().getName().equals(name))return;
            if(CollectorShipRenderer.crewLocalHeight(actor)>remoteBefore.y+.3 && !CollectorShipRenderer.groundedForAnimation(actor)){
                drawnFrames[0]++;
                drawnJump[0]=Math.max(drawnJump[0],knee(event.getRenderer()));
            }
        };
        context.runOnClient(mc -> {
            NeoForge.EVENT_BUS.addListener(motion);
            NeoForge.EVENT_BUS.addListener(renderedJump);
        });
        fixture.signal(role + "-ready");
        fixture.await(context, role + " waits until both motion probes are active", mc -> fixture.has(peerRole + "-ready"));
        context.runOnClient(mc -> {
            var pose = CollectorShipRenderer.physicsPose(ship);
            aim(mc, mc.player.getEyePosition().add(pose.toWorld(new Vec3(0, 0, 1)).subtract(pose.center())));
            mc.options.keyUp.setDown(true);
        });
        try {
            fixture.await(context, role + " walks along the deck", mc -> {
                mc.options.keyUp.setDown(true);
                return local(mc, ship).z > before.z + 1.25;
            });
            context.runOnClient(mc -> mc.options.keyUp.setDown(false));
            fixture.signal(role + "-walked");
            fixture.await(context, role + " sees its peer also walk", mc -> fixture.has(peerRole + "-walked"));
            context.waitTicks(6);
            context.runOnClient(mc -> {
                aim(mc,remote(mc,name).getEyePosition());
                mc.options.keyJump.setDown(true);
            });
            context.waitTicks(3);
            context.runOnClient(mc -> mc.options.keyJump.setDown(false));
            context.waitTicks(24);
            context.runOnClient(mc -> {
                var pose = CollectorShipRenderer.physicsPose(ship);
                var teammate = remote(mc, name);
                LoggerFactory.getLogger("mdkcosmetic-test").info(
                        "MDK_SHIP_LAN_JUMP role={} localStart={} localEnd={} ground={} peerStart={} peerEnd={} peaks={}/{} jumpInputs={}",
                        role, before, local(mc, ship), mc.player.onGround(), remoteBefore,
                        pose == null || teammate == null ? null : pose.toLocal(teammate.position()),
                        peak[0] - before.y, peak[1] - remoteBefore.y, jumpInput[0]);
            });
            fixture.await(context, role + " jumps and lands while observing the same on its peer", mc -> {
                var pose = CollectorShipRenderer.physicsPose(ship);
                var teammate = remote(mc, name);
                if (pose == null || teammate == null) return false;
                Vec3 other = pose.toLocal(teammate.position());
                return peak[0] > before.y + .8 && peak[1] > remoteBefore.y + .8 && mc.player.onGround()
                        && Math.abs(local(mc, ship).y - before.y) < .2 && Math.abs(other.y - remoteBefore.y) < .2
                        && other.z > remoteBefore.z + .8 && visibleCrew(mc, ship, name);
            });
        } finally {
            context.runOnClient(mc -> {
                mc.options.keyUp.setDown(false);
                mc.options.keyJump.setDown(false);
                NeoForge.EVENT_BUS.unregister(motion);
                NeoForge.EVENT_BUS.unregister(renderedJump);
                peerTrace.report(role);
            });
        }
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_LAN_CREW role={} rendered={} jumpHeight={} peerJumpHeight={}",
                role, visible[0], peak[0] - before.y, peak[1] - remoteBefore.y);
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_DECK_PROBE role={} flags={} speed={} deckPace={} groundedSamples={} walk={} jump={}",
                role, flags, maxWalkSpeed, maxDeckPace, walkSamples, walkBend, jumpBend);
        if (poseFailure == null && !(walkBend[0] > .29f && walkBend[1] > .29f)) {
            poseFailure = "Both crew members bend their knees while walking on the moving deck";
        }
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_DRAWN_JUMP role={} realAirFrames={} realKnee={} tickKnee={}",
                role,drawnFrames[0],drawnJump[0],jumpBend[1]);
        if (poseFailure == null && !(jumpBend[0] > .20f && jumpBend[1] > .20f && drawnJump[0] > .20f)) {
            poseFailure = "Both crew members bend their knees when jumping over the deck";
        }
        if (poseFailure == null) LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_DECK_OK role={} still={} walk={}/{} jump={}/{} radians",
                role, stationaryBend[0], walkBend[0], walkBend[1], jumpBend[0], jumpBend[1]);
        else LoggerFactory.getLogger("mdkcosmetic-test").warn("MDK_BODY_DECK_FAIL role={} {}", role, poseFailure);
        fixture.signal(role + "-motion");
        fixture.await(context, role + " confirms both observers finished the flight motion checks",
                mc -> fixture.has(peerRole + "-motion"));
        return poseFailure;
    }

    /** Compares received server samples to the actual remote positions sampled by this client. */
    private static final class CrewPlaybackTrace {
        private final double ground;
        private final java.util.NavigableMap<Long, Double> received = new java.util.TreeMap<>();
        private final java.util.NavigableMap<Double, Double> played = new java.util.TreeMap<>();
        private final java.util.ArrayList<String> airborneFrames = new java.util.ArrayList<>();
        private static final java.lang.reflect.Field CREW = field(CollectorShipRenderer.class, "CREW");
        private static final Class<?> MEMBER = nested(CollectorShipRenderer.class, "CrewMember");
        private static final Class<?> SHIP = nested(CollectorShipRenderer.class, "Ship");
        private static final Class<?> STEPS = com.mdk.cosmetic.CollectorShipFootsteps.class;
        private static final Class<?> SNAPSHOT = nested(STEPS, "Sample");
        private static final java.lang.reflect.Field FEET = field(MEMBER, "feet");
        private static final java.lang.reflect.Field CARRIER = field(MEMBER, "ship");
        private static final java.lang.reflect.Field CURSOR = field(SHIP, "crewTick");
        private static final java.lang.reflect.Field HISTORY = field(STEPS, "history");
        private static final java.lang.reflect.Field TICK = field(SNAPSHOT, "tick");
        private static final java.lang.reflect.Field POSITION = field(SNAPSHOT, "feet");

        CrewPlaybackTrace(double ground) { this.ground = ground; }

        void sample(AbstractClientPlayer actor, double y) {
            try {
                var member = ((java.util.Map<?, ?>) CREW.get(null)).get(actor.getId());
                if (member == null) return;
                var steps = (Iterable<?>) HISTORY.get(FEET.get(member));
                for (var point : steps) {
                    long tick = TICK.getLong(point);
                    double height = ((Vec3) POSITION.get(point)).y - ground;
                    if (height > .15) received.put(tick, height);
                }
                double tick = CURSOR.getDouble(CARRIER.get(member));
                if (y > ground + .15) {
                    played.put(tick, y-ground);
                    if(airborneFrames.size()<40)airborneFrames.add(String.format(java.util.Locale.ROOT,
                            "t=%.2f,y=%.3f,ground=%s,knee=%.3f",tick,
                            CollectorShipRenderer.crewLocalHeight(actor)-ground,CollectorShipRenderer.groundedForAnimation(actor),
                            knee(Minecraft.getInstance(),actor)));
                }
            } catch (IllegalAccessException failure) { throw new IllegalStateException(failure); }
        }

        void report(String role) {
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHIP_LAN_TRACE role={} received={} played={} airborne={}", role, received, played,airborneFrames);
        }

        private static Class<?> nested(Class<?> owner, String name) {
            return java.util.Arrays.stream(owner.getDeclaredClasses()).filter(type -> type.getSimpleName().equals(name)).findFirst().orElseThrow();
        }

        private static java.lang.reflect.Field field(Class<?> owner, String name) {
            try {
                var field = owner.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (ReflectiveOperationException failure) { throw new IllegalStateException(failure); }
        }
    }

    private static float knee(Minecraft client, AbstractClientPlayer actor) {
        var renderer = (PlayerRenderer) client.getEntityRenderDispatcher().getRenderer(actor);
        var model = renderer.getModel();
        model.crouching = actor.isCrouching();
        model.attackTime = actor.getAttackAnim(.5f);
        model.setupAnim(actor, actor.walkAnimation.position(.5f), actor.walkAnimation.speed(.5f), actor.tickCount + .5f, 0, 0);
        return knee(renderer);
    }

    private static float knee(PlayerRenderer renderer) {
        var model = renderer.getModel();
        return Math.max(Math.abs(model.leftLeg.getChild("mdk_lower_limb").xRot),
                Math.abs(model.rightLeg.getChild("mdk_lower_limb").xRot));
    }

    private static boolean visibleCrew(Minecraft mc, UUID ship, String name) {
        var pose = CollectorShipRenderer.physicsPose(ship);
        var teammate = remote(mc, name);
        if (pose == null || teammate == null || CollectorShipRenderer.cameraOffset(teammate, 1) == null) return false;
        Vec3 feet = pose.toLocal(teammate.position());
        return feet.x > 3 && feet.x < 7.5 && feet.y > -.9 && feet.y < 1.1 && feet.z > -6.8 && feet.z < 5;
    }

    private static RemotePlayer remote(Minecraft mc, String name) {
        if (mc.level == null) return null;
        for (var candidate : mc.level.players())
            if (candidate instanceof RemotePlayer player && player.getGameProfile().getName().equals(name)) return player;
        return null;
    }

    private static Vec3 local(Minecraft mc, UUID ship) {
        var pose = CollectorShipRenderer.physicsPose(ship);
        return pose == null ? Vec3.ZERO : pose.toLocal(mc.player.position());
    }

    private static void placeForChest(MinecraftServer server, UUID ship) {
        var pose = serverPose(server.overworld(), ship);
        place(server.getPlayerList().getPlayers().stream().filter(player -> !player.getScoreboardName().equals(GUEST)).findFirst().orElseThrow(),
                pose.toWorld(HOST_FEET));
        place(server.getPlayerList().getPlayerByName(GUEST), pose.toWorld(GUEST_FEET));
    }

    private static void open(LegacyClientContext context, LanClientFixture fixture, UUID ship, BlockPos target) {
        fixture.await(context, "Native ray can hit attached " + target.toShortString(), mc -> aimedHit(mc, ship, target));
        context.runOnClient(mc -> {
            check(aimedHit(mc, ship, target), "Player still aims at the intended moving block");
            call(Minecraft.class, "startUseItem", new Class<?>[0], mc);
        });
    }

    private static boolean aimedHit(Minecraft mc, UUID ship, BlockPos target) {
        var pose = CollectorShipRenderer.physicsPose(ship);
        if (pose == null || mc.player == null || mc.screen != null) return false;
        var center = Vec3.atLowerCornerOf(target);
        aim(mc, pose.toWorld(target.equals(LEVER) ? center.add(0, -.35, 0) : center));
        var eye = mc.player.getEyePosition();
        var hit = CollectorShipRenderer.pick(eye, eye.add(mc.player.getLookAngle().scale(mc.player.blockInteractionRange())));
        return hit != null && hit.id().equals(ship) && hit.relative().equals(target);
    }

    private static void aim(Minecraft mc, Vec3 target) {
        var direction = target.subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) (Mth.atan2(-direction.x, direction.z) * Mth.RAD_TO_DEG));
        mc.player.setXRot((float) (-Mth.atan2(direction.y, direction.horizontalDistance()) * Mth.RAD_TO_DEG));
    }

    private static void place(ServerPlayer player, Vec3 at) {
        player.setGameMode(GameType.SURVIVAL);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(at.x, at.y, at.z, 0, 0);
    }

    private static CollectorShipPose serverPose(ServerLevel level, UUID ship) {
        return (CollectorShipPose) call(type("CollectorAirships"), "shipPose",
                new Class<?>[]{ServerLevel.class, UUID.class}, null, level, ship);
    }

    private static Class<?> type(String name) {
        try { return Class.forName("com.mdk.cosmetic." + name); }
        catch (ClassNotFoundException failure) { throw new AssertionError(failure); }
    }

    private static Object call(Class<?> owner, String name, Class<?>[] signature, Object target, Object... args) {
        try {
            var method = owner.getDeclaredMethod(name, signature);
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static void setField(Object target, String name, int value) {
        try {
            var field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.setInt(target, value);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static Object field(Class<?> owner, String name, Object target) {
        try {
            var field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
