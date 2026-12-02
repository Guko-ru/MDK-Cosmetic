package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.level.GameRules;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Launches existing native multiplayer scenarios inside two independent Modrinth pack copies. */
@EventBusSubscriber(modid = "mdkcosmetic_validation", value = Dist.CLIENT)
public final class CreatePackLanReview {
    private static boolean started;
    private static Class<?> lastScreen;
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        String run = System.getenv("MDK_CREATE_PAIR");
        if (run == null) return;
        var game = Minecraft.getInstance();
        game.options.pauseOnLostFocus = false;
        LegacyClientContext.TICKS.incrementAndGet();
        if (game.screen != null && game.screen.getClass() != lastScreen) {
            lastScreen = game.screen.getClass();
            LogUtils.getLogger().info("MDK_FULL_CREATE_SCREEN {}", lastScreen.getName());
        }
        if (started || game.getOverlay() != null || game.screen == null) return;
        // The pack's optional Vista video backend is unrelated to these scenarios.
        for (var widget : game.screen.children()) {
            if (widget instanceof net.minecraft.client.gui.components.Button button
                    && button.getMessage().getString().equals(net.minecraft.client.resources.language.I18n.get("gui.vista.welcome.disable"))) {
                button.onPress();
                return;
            }
        }
        if (!(game.screen instanceof TitleScreen)) return;
        started = true;
        System.setProperty("mdkcosmetic.clientRegressions", "true");
        var role = System.getenv("MDK_CREATE_ROLE");
        LogUtils.getLogger().info("MDK_FULL_CREATE_BEGIN {} {}", run, role);
        Thread worker = new Thread(() -> {
            try {
                var client = new LegacyClientContext();
                boolean ran = switch (run) {
                    case "air-movement" -> AirMovementLanTest.run(client);
                    case "first-person-body" -> FirstPersonBodyReview.run(client);
                    case "skin-overlays" -> SkinOverlayReview.run(client);
                    case "armor-visibility" -> ArmorVisibilityReview.run(client);
                    case "body" -> BodyLanClientTest.runIfRequested(client);
                    case "dual" -> DualCombatLanTest.run(client);
                    case "hud41" -> runPair(client,"StatusPeer",s->{},Status41Review::host,Status41Review::guest,()->client.worldBuilder().create());
                    case "geology42" -> runPair(client,"OrePeer",s->{},Geology42Review::host,Geology42Review::guest,()->client.worldBuilder().create());
                    case "systems41" -> runPair(client,"SystemsPeer",s->{},Systems41Review::host,Systems41Review::guest,()->client.worldBuilder().createFlat(0L,true));
                    case "crusher42" -> runPair(client,"OrePeer",s->{},OreCrusher42Review::host,OreCrusher42Review::guest,()->client.worldBuilder().createFlat(0L,true));
                    case "cities40" -> runPair(client,"CitiesPeer",s->{},Cities40Review::host,Cities40Review::guest,()->client.worldBuilder().createFlat(0L,true));
                    case "arena40","arena41" -> runPair(client,"ArenaPeer",server->{},Arena40Review::host,Arena40Review::guest,()->client.worldBuilder().createFlat(0L,true));
                    case "skills39","skills40" -> Skills39Test.run(client);
                    case "upgrades38" -> WeaponPedestalLanTest.run(client);
                    case "equipment-views" -> EquipmentViewsLanTest.run(client);
                    case "ground-orbit" -> GroundCombatLanCheck.run(client);
                    case "sword-rebind" -> DualCombatLanTest.rebind(client);
                    case "body-context" -> BodyContextLanTest.runIfRequested(client);
                    case "machinery36" -> MachinerySpeedLanTest.run(client);
                    case "industry" -> IndustryLanClientTest.runIfRequested(client);
                    case "admin" -> AdminLanClientTest.runIfRequested(client);
                    case "registry" -> RegistryLanClientTest.runIfRequested(client);
                    case "interaction" -> BlockInteractionLanTest.runIfRequested(client);
                    case "backpack" -> BackpackItemLanTest.runIfRequested(client);
                    case "mixing" -> MixingAutocraftLanTest.runIfRequested(client);
                    case "boss" -> EncounterBossLanTest.runIfRequested(client);
                    case "expedition" -> ExpeditionLanTest.runIfRequested(client);
                    case "ship", "flight36", "flight600", "bench37" -> ShipLanClientTest.runIfRequested(client);
                    default -> throw new IllegalArgumentException(run);
                };
                if (!ran) throw new IllegalStateException("Missing test flag " + run);
                Files.writeString(exchange().resolve(role + "-passed.txt"), run);
                LogUtils.getLogger().info("MDK_FULL_CREATE_LAN_PASSED {} {}", run, role);
            } catch (Throwable failure) {
                LogUtils.getLogger().error("MDK_FULL_CREATE_LAN_FAILED {} {}", run, role, failure);
                try { Files.writeString(exchange().resolve(role + "-failed.txt"), failure.toString()); }
                catch (IOException writeFailure) { LogUtils.getLogger().error("Could not record", writeFailure); }
            } finally { game.execute(game::stop); }
        }, "MDK full modpack review");
        worker.setDaemon(true);
        worker.start();
    }

    private static Path exchange() {
        return Path.of(System.getenv("MDK_CREATE_EXCHANGE"));
    }

    static boolean runPair(LegacyClientContext context, String guestName,
                           Consumer<LegacyClientContext.Server> setup,
                           LanClientFixture.HostScenario hostScenario, LanClientFixture.GuestScenario guestScenario,
                           Supplier<LegacyClientContext.World> world) {
        try (var fixture = LanClientFixture.external(exchange())) {
            if ("guest".equals(System.getenv("MDK_CREATE_ROLE"))) {
                if (!context.computeOnClient(game -> game.getUser().getName().equals(guestName)))
                    throw new IllegalStateException("Unexpected peer identity");
                Path ready = exchange().resolve("port");
                long limit = System.nanoTime() + TimeUnit.MINUTES.toNanos(7);
                while (!Files.isRegularFile(ready)) {
                    if (System.nanoTime() > limit) throw new AssertionError("Timed out starting host world");
                    context.waitTicks(3);
                }
                int port = Integer.parseInt(Files.readString(ready).trim());
                context.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc,
                        new ServerAddress("127.0.0.1", port), new ServerData("Local Create",
                                "127.0.0.1:" + port, ServerData.Type.LAN), false, null));
                context.waitFor(mc -> mc.level != null && mc.player != null && mc.screen == null && mc.getOverlay() == null);
                fixture.signal("peer-entered");
                guestScenario.run(context, fixture);
                fixture.signal("guest-finished");
                return true;
            }
            try (var opened = world.get()) {
                var server = opened.getServer();
                setup.accept(server);
                var loopback = InetAddress.getByName("127.0.0.1");
                int port;
                try (var reservation = new ServerSocket(0, 1, loopback)) { port = reservation.getLocalPort(); }
                server.runOnServer(mc -> {
                    mc.setUsesAuthentication(false);
                    mc.overworld().setDayTime(6000);
                    mc.overworld().getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, mc);
                    try { mc.getConnection().startTcpServerListener(loopback, port); }
                    catch (IOException error) { throw new UncheckedIOException(error); }
                });
                Files.writeString(exchange().resolve("host"), context.computeOnClient(mc -> mc.player.getScoreboardName()));
                var temporary = exchange().resolve("port.tmp");
                Files.writeString(temporary, Integer.toString(port));
                Files.move(temporary, exchange().resolve("port"));
                long joinDeadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(7);
                while (!fixture.has("peer-entered")) {
                    if (Files.exists(exchange().resolve("guest-failed.txt")) || System.nanoTime() >= joinDeadline) {
                        throw new AssertionError("Peer did not finish loading the full Create pack and enter the LAN world");
                    }
                    context.waitTicks(3);
                }
                context.waitFor(mc -> mc.getConnection().getPlayerInfo(guestName) != null);
                hostScenario.run(context, server, fixture);
                fixture.signal("finished");
                fixture.await(context, "second Create client completed the scenario", mc -> fixture.has("guest-finished"));
            }
        } catch (IOException error) { throw new UncheckedIOException(error); }
        return true;
    }
}
