package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAutomationRegistry;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssencePipe;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorExtractor;
import com.mdk.cosmetic.CollectorExtractorMenu;
import com.mdk.cosmetic.CollectorLiquidProcessor;
import com.mdk.cosmetic.CollectorLiquidProcessorMenu;
import com.mdk.cosmetic.CollectorMachineAssembly;
import com.mdk.cosmetic.CollectorTransferBlockEntity;
import com.mdk.cosmetic.CollectorTransferMenu;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

/** Checks the container contents, activation and render data on two real connected clients. */
final class IndustryLanClientTest {
    private static final String GUEST_NAME = "IndustryGuest";
    private static final String LIQUID = "edelweiss";
    private static final int DOSE = CollectorExtractCatalog.YIELD;
    private static final int FLOWER_COUNT = 4;
    private static final BlockPos PRESS = new BlockPos(0, 104, 0);
    private static final BlockPos PIPE = PRESS.east(2);
    private static final BlockPos TANK = PRESS.east(3);
    private static final BlockPos MIXER = PRESS.east(11);
    private static final BlockPos COURIER = PRESS.west(2).north();

    private IndustryLanClientTest() {}

    static boolean runIfRequested(LegacyClientContext context) {
        if (MixingAutocraftLanTest.runIfRequested(context)) return true;
        if ("true".equalsIgnoreCase(System.getenv("MDK_COURIER_LAN"))) {
            return LanClientFixture.runIfRequested(context, "MDK_COURIER_LAN", "industryClient", "courier-lan",
                    GUEST_NAME, IndustryLanClientTest::build, (client, server, fixture) -> {
                        fixture.await(client, "Guest joins before configuring the courier", mc ->
                                mc.getConnection().getPlayerInfo(GUEST_NAME) != null);
                        hostCourier(client, server, fixture);
                    }, (client, fixture) -> {
                        guestCourier(client, fixture);
                        fixture.await(client, "Host confirmed the shared filter change", mc -> fixture.has("finished"));
                    });
        }
        return LanClientFixture.runIfRequested(context, "MDK_INDUSTRY_LAN", "industryClient", "industry-lan",
                GUEST_NAME, IndustryLanClientTest::build, IndustryLanClientTest::host, IndustryLanClientTest::guest);
    }

    private static void build(LegacyClientContext.Server server) {
        server.runOnServer(mc -> {
            var level = mc.overworld();
            for (int x = -6; x <= 16; x++) for (int z = -6; z <= 6; z++)
                IndustryClientTest.set(level, new BlockPos(x, PRESS.getY() - 1, z), Blocks.POLISHED_DEEPSLATE);
            for (int y = 0; y <= 2; y++) for (int z = 0; z <= 2; z++) for (int x = -1; x <= 1; x++)
                if (CollectorLiquidProcessor.shell(x, y, z, false))
                    IndustryClientTest.set(level, PRESS.offset(x, y, z), CollectorEssenceIndustry.PLANT_PRESS_CASING.get());
            IndustryClientTest.set(level, PRESS, CollectorEssenceIndustry.PLANT_PRESS.get());
            IndustryClientTest.set(level, PIPE, CollectorEssenceIndustry.PIPE.get());
            IndustryClientTest.tank(level, TANK);
            for (int y = 0; y < 5; y++) for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++)
                if (CollectorExtractor.shell(x, y, z))
                    IndustryClientTest.set(level, MIXER.offset(x, y, z), CollectorEssenceIndustry.CASING.get());
            IndustryClientTest.set(level, MIXER, CollectorEssenceIndustry.EXTRACTOR.get());
            for (int x = 6; x <= 8; x++)
                IndustryClientTest.set(level, PRESS.east(x), CollectorEssenceIndustry.PIPE.get());
            IndustryClientTest.set(level, COURIER, CollectorAutomationRegistry.IMPORT.get());
            var courier = (CollectorTransferBlockEntity) level.getBlockEntity(COURIER);
            for (int i = 0; i < 9; i++) courier.filter(i, new ItemStack(Items.STICK));
            if ("true".equalsIgnoreCase(System.getenv("MDK_INDUSTRY_LAN"))) IndustryAssemblyLanChecks.build(level);

            var player = mc.getPlayerList().getPlayers().getFirst();
            prepare(player, .5, -3.5);
            player.getInventory().setItem(9, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
            player.inventoryMenu.broadcastFullState();
        });
    }

    private static void host(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        fixture.await(context, "Guest joins the industry world", mc ->
                mc.getConnection().getPlayerInfo(GUEST_NAME) != null);
        server.runOnServer(mc -> {
            var player = mc.getPlayerList().getPlayerByName(GUEST_NAME);
            prepare(player, 1.5, -3.5);
            player.getInventory().setItem(9, new ItemStack(CollectorExtractCatalog.sourceItem(LIQUID), FLOWER_COUNT));
            player.getInventory().setItem(1, new ItemStack(Items.BUCKET));
            player.inventoryMenu.broadcastFullState();
        });
        seeSetup(context, fixture);
        IndustryPackJeiChecks.run(context, fixture, "host");
        IndustryClientTest.use(context, PRESS, Direction.NORTH);
        seePress(context, fixture, "Host opens the controller", menu -> menu.tanks() == 1 && !menu.running());
        IndustryClientTest.click(context, 39, 136, true);
        seePress(context, fixture, "Host loads fuel through the screen",
                menu -> menu.getSlot(CollectorLiquidProcessor.FUEL).getItem().is(MDKCosmetic.POWER_ESSENCE.get()));
        var trace = new PulseTrace("host");
        context.runOnClient(mc -> NeoForge.EVENT_BUS.addListener(trace.recorder));
        try {
            for (int dose = 1; dose <= FLOWER_COUNT; dose++) {
                runDose(context, server, fixture, trace, dose);
            }
        } finally {
            context.runOnClient(mc -> NeoForge.EVENT_BUS.unregister(trace.recorder));
        }
        IndustryClientTest.close(context);
        fixture.await(context, "Guest opens central mixer and draws its product bucket", mc ->
                fixture.has("guest-bucket") && volume(mc) == 0);
        IndustryAssemblyLanChecks.host(context, server, fixture, GUEST_NAME);
        LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_INDUSTRY_LAN_OK both clients open the press, share inputs and work state, observe {}→{} mB and synchronized pipe flow,"
                        + " guest opens the mixer and empties the same tank via bucket. Guest log: {}", DOSE, FLOWER_COUNT * DOSE, fixture.log());
    }

    private static void guest(LegacyClientContext context, LanClientFixture fixture) {
        seeSetup(context, fixture);
        fixture.await(context, "Guest receives inventory and reaches press", mc ->
                mc.player.getY() > 100 && mc.player.getInventory().getItem(9).is(CollectorExtractCatalog.sourceItem(LIQUID)));
        IndustryPackJeiChecks.run(context, fixture, "guest");
        context.runOnClient(mc -> {
            var column = PRESS.east().above();
            var point = Vec3.atCenterOf(column).add(.22, 0, -.23);
            var hit = mc.level.clip(new ClipContext(mc.player.getEyePosition(), point,
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
            check(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(column),
                    "The guest's native ray hits the visible plant-press post");
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        });
        seePress(context, fixture, "Guest opens press via casing", menu -> menu.tanks() == 1 && !menu.running());
        var trace = new PulseTrace("guest");
        context.runOnClient(mc -> NeoForge.EVENT_BUS.addListener(trace.recorder));
        try {
            for (int dose = 1; dose <= FLOWER_COUNT; dose++) {
                loadDose(context, fixture, FLOWER_COUNT - dose + 1);
                fixture.signal("guest-dose-ready-" + dose);
                seePulse(context, fixture, trace, dose, null);
                fixture.signal("guest-dose-seen-" + dose);
                int expected = dose * DOSE;
                String stopped = "host-dose-stopped-" + dose;
                fixture.await(context, "Guest sees stopped press at " + expected + " mB", mc ->
                        fixture.has(stopped) && idleAt(mc, expected));
            }
        } finally {
            context.runOnClient(mc -> NeoForge.EVENT_BUS.unregister(trace.recorder));
        }
        IndustryClientTest.close(context);

        walk(context, fixture, MIXER.getX());
        IndustryClientTest.use(context, MIXER.north(2), Direction.NORTH);
        fixture.await(context, "Guest reads the completed batch in the central mixer UI", mc ->
                mc.screen instanceof AbstractContainerScreen<?> screen && screen.getMenu() instanceof CollectorExtractorMenu menu
                        && menu.tankCount() == 1 && menu.balance(LIQUID) == FLOWER_COUNT * DOSE);
        IndustryClientTest.shot(context, "industry-lan-guest-mixer");
        IndustryClientTest.close(context);
        walk(context, fixture, TANK.getX() + 1);
        context.runOnClient(mc -> {
            mc.player.getInventory().selected = 1;
        });
        IndustryClientTest.use(context, TANK.east(), Direction.NORTH);
        fixture.await(context, "Guest withdraws one bucket from a tank part", mc ->
                mc.player.getMainHandItem().is(CollectorEssenceIndustry.bucket(LIQUID)) && volume(mc) == 0);
        fixture.signal("guest-bucket");
        IndustryAssemblyLanChecks.guest(context, fixture);
        fixture.await(context, "Host confirmed the same empty tank", mc -> fixture.has("finished"));
    }

    private static void hostCourier(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture) {
        server.runOnServer(mc -> {
            var guest = mc.getPlayerList().getPlayerByName(GUEST_NAME);
            prepare(guest, -1.5, -3.5);
            guest.getInventory().setItem(9, new ItemStack(Items.COPPER_INGOT, 17));
            guest.inventoryMenu.broadcastFullState();
        });
        IndustryClientTest.use(context, COURIER, Direction.NORTH);
        seeCourier(context, fixture, "Host opens courier on first filter page", menu -> menu.filterCount() == 9
                && menu.visibleFilterRow() == 0 && menu.visibleLastFilterRow() == 1);
        fixture.signal("host-courier");
        fixture.await(context, "Guest sees its new filter", mc -> fixture.has("guest-courier-visible"));
        seeCourier(context, fixture, "Guest extends list without moving host's viewport", menu -> menu.filterCount() == 10
                && menu.visibleFilterRow() == 0 && menu.visibleLastFilterRow() == 2);
        IndustryClientTest.scroll(context, 45, 83, -1);
        seeCourier(context, fixture, "Host scrolls to the new ghost entry", menu -> menu.visibleFilterRow() == 1
                && menu.getSlot(6).getItem().is(Items.COPPER_INGOT));
        IndustryClientTest.shot(context, "industry-lan-courier-page");
        IndustryClientTest.click(context, 34, 115, false, 1);
        seeCourier(context, fixture, "Host clears extra filter and retains the spare row", menu ->
                menu.visibleFilterRow() == 1 && menu.visibleLastFilterRow() == 1 && menu.filterCount() == 9
                && menu.getSlot(6).getItem().isEmpty());
        fixture.await(context, "Guest confirms shared filter removal", mc -> fixture.has("guest-courier-confirmed"));
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_COURIER_LAN_OK native shift-click, ghost entry 10, independent cursors, shared right-click removal and preserved inventory");
    }

    private static void guestCourier(LegacyClientContext context, LanClientFixture fixture) {
        fixture.await(context, "Guest reaches courier with filter material", mc -> fixture.has("host-courier")
                && mc.player.getX() < 0 && mc.player.getInventory().getItem(9).is(Items.COPPER_INGOT));
        IndustryClientTest.use(context, COURIER, Direction.NORTH);
        seeCourier(context, fixture, "Guest opens courier", menu -> menu.filterCount() == 9);
        IndustryClientTest.click(context, 34, 220, true);
        seeCourier(context, fixture, "Shift-click extends list and keeps guest's stack", menu -> menu.filterCount() == 10
                && menu.visibleFilterRow() == 1 && menu.getSlot(6).getItem().is(Items.COPPER_INGOT)
                && menu.getSlot(CollectorTransferMenu.PLAYER_START).getItem().getCount() == 17);
        fixture.signal("guest-courier-visible");
        seeCourier(context, fixture, "Guest observes removal without stack loss", menu -> menu.filterCount() == 9
                && menu.visibleFilterRow() == 1 && menu.getSlot(6).getItem().isEmpty()
                && menu.getSlot(CollectorTransferMenu.PLAYER_START).getItem().getCount() == 17);
        fixture.signal("guest-courier-confirmed");
    }

    private static void seeCourier(LegacyClientContext context, LanClientFixture fixture, String label,
                                   Predicate<CollectorTransferMenu> matches) {
        fixture.await(context, label, mc -> mc.screen instanceof AbstractContainerScreen<?> screen
                && screen.getMenu() instanceof CollectorTransferMenu menu && matches.test(menu));
    }

    private static void prepare(ServerPlayer player, double x, double z) {
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.connection.teleport(x, PRESS.getY(), z, 0, 0);
    }

    private static void walk(LegacyClientContext context, LanClientFixture fixture, int x) {
        context.runOnClient(mc -> {
            mc.options.keyLeft.setDown(mc.player.getX() < x + .5);
            mc.options.keyRight.setDown(mc.player.getX() > x + .5);
        });
        try {
            fixture.await(context, "Guest walks within reach of x=" + x,
                    mc -> Math.abs(mc.player.getX() - x - .5) < .55);
        } finally {
            context.runOnClient(mc -> {
                mc.options.keyRight.setDown(false);
                mc.options.keyLeft.setDown(false);
            });
        }
        context.waitTicks(4);
    }

    private static void seeSetup(LegacyClientContext context, LanClientFixture fixture) {
        fixture.await(context, "Assembled press, idle pipe and empty tank were replicated", mc ->
                mc.level != null && mc.level.getBlockEntity(PRESS) instanceof CollectorLiquidProcessor
                && mc.level.getBlockState(PRESS.east().above()).is(CollectorEssenceIndustry.PLANT_PRESS_CASING.get())
                && CollectorMachineAssembly.assembled(mc.level.getBlockState(PRESS))
                && CollectorMachineAssembly.assembled(mc.level.getBlockState(PRESS.east().above()))
                && mc.level.getBlockEntity(MIXER) instanceof CollectorExtractor
                && pipe(mc) != null && pipe(mc).color() == -1
                && !mc.level.getBlockState(TANK.above()).isAir()
                && volume(mc) == 0 && !active(mc));
    }

    private static void loadDose(LegacyClientContext context, LanClientFixture fixture, int remaining) {
        seePress(context, fixture, "Guest begins with an idle press and " + remaining + " flowers", menu ->
                !menu.running() && menu.getSlot(CollectorLiquidProcessor.RAW).getItem().isEmpty()
                        && menu.getSlot(CollectorLiquidProcessor.SLOTS).getItem().getCount() == remaining && menu.getCarried().isEmpty());
        IndustryClientTest.click(context, 39, 136);
        seePress(context, fixture, "Guest holds the native flower stack", menu -> menu.getCarried().getCount() == remaining);
        IndustryClientTest.click(context, 82, 72, false, 1);
        seePress(context, fixture, "Guest places exactly one flower in the native raw slot", menu ->
                menu.getSlot(CollectorLiquidProcessor.RAW).getItem().is(CollectorExtractCatalog.sourceItem(LIQUID))
                        && menu.getSlot(CollectorLiquidProcessor.RAW).getItem().getCount() == 1
                        && menu.getCarried().getCount() == remaining - 1);
        if (remaining > 1) {
            IndustryClientTest.click(context, 39, 136);
            seePress(context, fixture, "Guest puts the remaining flowers back into inventory", menu ->
                    menu.getCarried().isEmpty()
                            && menu.getSlot(CollectorLiquidProcessor.SLOTS).getItem().getCount() == remaining - 1);
        }
    }

    private static void runDose(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture,
                                PulseTrace trace, int dose) {
        int expected = dose * DOSE;
        fixture.await(context, "Host sees one flower and an idle line before dose " + dose, mc ->
                fixture.has("guest-dose-ready-" + dose) && idleAt(mc, expected - DOSE)
                        && press(mc, menu -> menu.getSlot(CollectorLiquidProcessor.RAW).getItem().getCount() == 1));
        IndustryClientTest.click(context, 180, 101);
        seePulse(context, fixture, trace, dose, server);
        fixture.await(context, "Guest must also observe the real pulse and " + expected + " mB",
                ignored -> fixture.has("guest-dose-seen-" + dose));
        IndustryClientTest.click(context, 180, 101);
        fixture.await(context, "Host sees a stopped line at exactly " + expected + " mB", mc -> idleAt(mc, expected));
        fixture.signal("host-dose-stopped-" + dose);
    }

    private static boolean idleAt(Minecraft mc, long expected) {
        var pipe = pipe(mc);
        return press(mc, menu -> !menu.running()) && volume(mc) == expected && !active(mc)
                && pipe != null && pipe.color() == -1;
    }

    private static void seePulse(LegacyClientContext context, LanClientFixture fixture, PulseTrace trace,
                                 int dose, LegacyClientContext.Server server) {
        long expected = (long) dose * DOSE;
        try {
            fixture.await(context, trace.role + " sees active model, exact pulse and " + expected + " mB",
                    ignored -> trace.complete.containsKey(expected));
        } catch (AssertionError error) {
            String client = context.computeOnClient(mc -> trace.recent.toString());
            var authority = new AtomicReference<String>("available in host log");
            if (server != null) server.runOnServer(mc -> {
                var level = mc.overworld();
                var tank = (CollectorEssenceTank) level.getBlockEntity(TANK);
                var line = (CollectorEssencePipe) level.getBlockEntity(PIPE);
                var processor = (CollectorLiquidProcessor) level.getBlockEntity(PRESS);
                authority.set("tick=" + level.getGameTime() + " tank=" + tank.liquid() + "/" + tank.amount()
                        + " active=" + level.getBlockState(PRESS).getValue(CollectorEssenceIndustry.PRESS_ACTIVE)
                        + " pipe=" + line.color() + " " + line.input() + "->" + line.output()
                        + " raw=" + processor.getItem(CollectorLiquidProcessor.RAW).getCount());
            });
            throw new AssertionError(trace.role + " did not see dose " + dose + " (" + expected
                    + " mB). Client samples " + client + " Server " + authority.get(), error);
        }
        if (dose == 1) IndustryClientTest.shot(context, "industry-lan-" + trace.role + "-working");
    }

    private record Pulse(long tick, long volume, String liquid, boolean formed, boolean active, int tint, Direction input,
                         Direction output, int menuStatus, boolean running, int rawItems, int litVertices) {
        boolean sameState(Pulse previous) {
            return previous != null && volume == previous.volume && liquid.equals(previous.liquid) && formed == previous.formed
                    && active == previous.active && tint == previous.tint
                    && input == previous.input && output == previous.output && menuStatus == previous.menuStatus
                    && running == previous.running && rawItems == previous.rawItems && litVertices == previous.litVertices;
        }
    }

    private static final class PulseTrace {
        private final String role;
        private final ArrayDeque<Pulse> recent = new ArrayDeque<>();
        private final HashMap<Long, Pulse> complete = new HashMap<>();
        private final Consumer<ClientTickEvent.Post> recorder = this::capture;

        PulseTrace(String role) {
            this.role = role;
        }

        private void capture(ClientTickEvent.Post event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || !(mc.level.getBlockEntity(PRESS) instanceof CollectorLiquidProcessor processor)) return;
            var conduit = pipe(mc);
            if (conduit == null) return;
            var menu = mc.screen instanceof AbstractContainerScreen<?> screen
                    && screen.getMenu() instanceof CollectorLiquidProcessorMenu press ? press : null;
            var tank = mc.level.getBlockEntity(TANK) instanceof CollectorEssenceTank cell ? cell : null;
            long amount = tank == null ? -1 : tank.amount();
            String liquid = tank == null ? "<missing>" : tank.liquid();
            boolean formed = tank != null && tank.formed();
            boolean active = active(mc);
            int color = conduit.color();
            Direction input = conduit.input(), output = conduit.output();
            int status = menu == null ? -1 : menu.status();
            boolean running = menu != null && menu.running();
            int raw = menu == null ? -1 : menu.getSlot(CollectorLiquidProcessor.RAW).getItem().getCount();
            boolean candidate = formed && LIQUID.equals(liquid) && active && running && status == CollectorLiquidProcessor.WORKING
                    && amount > 0 && amount <= FLOWER_COUNT * DOSE && amount % DOSE == 0
                    && color == CollectorExtractCatalog.get(LIQUID).color()
                    && input == Direction.WEST && output == Direction.EAST;
            int lit = 0;
            if (candidate) {
                Pulse confirmed = complete.get(amount);
                lit = confirmed == null ? activeGeometry(mc, processor) : confirmed.litVertices();
            }
            var frame = new Pulse(mc.level.getGameTime(), amount, liquid, formed, active, color, input, output, status, running, raw, lit);
            if (!frame.sameState(recent.peekLast())) {
                if (recent.size() == 40) recent.removeFirst();
                recent.addLast(frame);
            }
            if (candidate && lit > 0 && complete.putIfAbsent(amount, frame) == null)
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_INDUSTRY_PULSE role={} {}", role, frame);
        }
    }

    private static int activeGeometry(Minecraft mc, CollectorLiquidProcessor processor) {
        if (!CollectorMachineAssembly.assembled(processor.getBlockState())) return 0;
        var renderer = mc.getBlockEntityRenderDispatcher().getRenderer(processor);
        if (renderer == null) return 0;
        var probe = new BrightVertexProbe();
        // The formed block's static baked model is shared. Its actual active indicator is a full-bright BER layer.
        renderer.render(processor, 0, new PoseStack(), ignored -> probe, 0, OverlayTexture.NO_OVERLAY);
        return probe.vertices;
    }

    private static final class BrightVertexProbe implements VertexConsumer {
        private int vertices;
        public VertexConsumer addVertex(float x, float y, float z) { return this; }
        public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        public VertexConsumer setUv(float u, float v) { return this; }
        public VertexConsumer setUv1(int u, int v) { return this; }
        public VertexConsumer setUv2(int u, int v) {
            if ((u | v << 16) == LightTexture.FULL_BRIGHT) vertices++;
            return this;
        }
        public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    private static void seePress(LegacyClientContext context, LanClientFixture fixture, String label,
                                 Predicate<CollectorLiquidProcessorMenu> matches) {
        fixture.await(context, label, mc -> press(mc, matches));
    }

    private static boolean press(Minecraft mc, Predicate<CollectorLiquidProcessorMenu> matches) {
        return mc.screen instanceof AbstractContainerScreen<?> screen && screen.getMenu() instanceof CollectorLiquidProcessorMenu menu
                && matches.test(menu);
    }

    private static boolean active(Minecraft mc) {
        var state = mc.level.getBlockState(PRESS);
        var property = state.getBlock().getStateDefinition().getProperty("active");
        return property != null && Boolean.TRUE.equals(state.getValue(property));
    }

    private static CollectorEssencePipe pipe(Minecraft mc) {
        return mc.level.getBlockEntity(PIPE) instanceof CollectorEssencePipe pipe ? pipe : null;
    }

    private static long volume(Minecraft mc) {
        if (mc.level.getBlockEntity(TANK) instanceof CollectorEssenceTank tank && tank.formed()
                && (tank.amount() == 0 || tank.liquid().equals(LIQUID))) return tank.amount();
        return -1;
    }
}
