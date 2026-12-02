package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.level.GameRules;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Starts an isolated second dev client with the same NeoForge classpath and a temporary loopback server. */
final class LanClientFixture implements AutoCloseable {
    private static final String GUEST_DIRECTORY = "mdkcosmetic.lanFixture";
    private static final String LOOPBACK = "127.0.0.1";
    private final Path exchange;
    private final Process guest;

    private LanClientFixture(Path exchange, Process guest) {
        this.exchange = exchange;
        this.guest = guest;
    }

    static LanClientFixture external(Path exchange) {
        return new LanClientFixture(exchange, null);
    }

    static boolean runIfRequested(LegacyClientContext context, String environmentFlag, String run, String results,
                                  String name, Consumer<LegacyClientContext.Server> setup,
                                  HostScenario hostScenario, GuestScenario guestScenario) {
        return runIfRequested(context, environmentFlag, run, results, name, setup, hostScenario, guestScenario,
                () -> context.worldBuilder().create());
    }

    static boolean runIfRequested(LegacyClientContext context, String environmentFlag, String run, String results,
                                  String name, Consumer<LegacyClientContext.Server> setup,
                                  HostScenario hostScenario, GuestScenario guestScenario,
                                  Supplier<LegacyClientContext.World> world) {
        if (System.getenv("MDK_CREATE_PAIR") != null) {
            return CreatePackLanReview.runPair(context, name, setup, hostScenario, guestScenario, world);
        }
        String directory = System.getProperty(GUEST_DIRECTORY);
        if (directory != null) {
            var fixture = new LanClientFixture(Path.of(directory), null);
            int port = Integer.parseInt(fixture.read("port"));
            context.runOnClient(mc -> ConnectScreen.startConnecting(new TitleScreen(), mc, new ServerAddress(LOOPBACK, port),
                    new ServerData(run, LOOPBACK + ":" + port, ServerData.Type.LAN), false, null));
            guestScenario.run(context, fixture);
            return true;
        }
        if (!"true".equalsIgnoreCase(System.getenv(environmentFlag))) return false;
        Path project = context.computeOnClient(mc -> mc.gameDirectory.toPath().toAbsolutePath().normalize()).getParent().getParent();
        try (var opened = world.get()) {
            var server = opened.getServer();
            setup.accept(server);
            try (var fixture = launch(context, server, project, run, results, name)) {
                hostScenario.run(context, server, fixture);
                fixture.signal("finished");
                if (!fixture.guest.waitFor(30, TimeUnit.SECONDS) || fixture.guest.exitValue() != 0)
                    throw new AssertionError("Guest did not finish cleanly. Log: " + fixture.log());
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AssertionError(ex);
        }
        return true;
    }

    private static LanClientFixture launch(LegacyClientContext context, LegacyClientContext.Server server,
                                           Path project, String run, String results, String name) throws IOException {
        Path exchange = Files.createTempDirectory(Files.createDirectories(project.resolve("build").resolve(results)), "run-");
        InetAddress loopback = InetAddress.getByName(LOOPBACK);
        int port;
        try (ServerSocket reservation = new ServerSocket(0, 1, loopback)) {
            port = reservation.getLocalPort();
        }
        server.runOnServer(mc -> {
            mc.setUsesAuthentication(false);
            mc.overworld().setDayTime(6000);
            mc.overworld().getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, mc);
            try {
                mc.getConnection().startTcpServerListener(loopback, port);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        });
        Files.writeString(exchange.resolve("port"), Integer.toString(port));
        Files.writeString(exchange.resolve("host"), context.computeOnClient(mc -> mc.player.getScoreboardName()));

        Path args = project.resolve("build/moddev");
        String java = ProcessHandle.current().info().command().orElseThrow();
        String classPath = System.getProperty("java.class.path").replace("\\", "\\\\").replace("\"", "\\\"");
        Files.writeString(exchange.resolve("guest-classpath.txt"), "-cp\n\"" + classPath + "\"\n");
        List<String> command = new ArrayList<>(List.of(java, "@" + args.resolve(run + "RunVmArgs.txt"),
                "@" + exchange.resolve("guest-classpath.txt"),
                "-Xmx1536m", "-XX:ActiveProcessorCount=4", "-D" + GUEST_DIRECTORY + "=" + exchange,
                "-Dminecraft.api.session.host=http://127.0.0.1:1", "-Dminecraft.api.services.host=http://127.0.0.1:1"));
        for (String key : List.of("fml.modFolders", "fml.modFoldersFile")) {
            String value = System.getProperty(key);
            if (value != null) command.add("-D" + key + "=" + value);
        }
        command.addAll(List.of("net.neoforged.devlaunch.Main", "@" + args.resolve(run + "RunProgramArgs.txt"),
                "--username", name));
        Process guest = new ProcessBuilder(command)
                .directory(Files.createDirectory(exchange.resolve("guest")).toFile())
                .redirectErrorStream(true).redirectOutput(exchange.resolve("guest-console.log").toFile()).start();
        return new LanClientFixture(exchange, guest);
    }

    void await(LegacyClientContext context, String label, Predicate<Minecraft> ready) {
        check(context, guest, label, ready);
    }

    void await(LegacyClientContext context, String label, long timeoutSeconds, Predicate<Minecraft> ready) {
        check(context, guest, label, timeoutSeconds, ready);
    }

    static void check(LegacyClientContext context, Process guest, String label, Predicate<Minecraft> ready) {
        check(context, guest, label, 45, ready);
    }

    private static void check(LegacyClientContext context, Process guest, String label, long timeoutSeconds,
            Predicate<Minecraft> ready) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
        do {
            if (guest != null && !guest.isAlive()) throw new AssertionError(label + ": guest exited with " + guest.exitValue());
            if (context.computeOnClient(ready::test)) return;
            context.waitTick();
        } while (System.nanoTime() < deadline);
        throw new AssertionError("Timed out waiting for " + label);
    }

    boolean has(String name) { return Files.isRegularFile(exchange.resolve(name)); }

    String read(String name) {
        try {
            return Files.readString(exchange.resolve(name));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    void signal(String name) {
        try {
            Files.createFile(exchange.resolve(name));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    Path log() { return exchange.resolve("guest-console.log"); }

    @Override public void close() {
        if (guest != null && guest.isAlive()) guest.destroyForcibly();
    }

    @FunctionalInterface interface HostScenario {
        void run(LegacyClientContext context, LegacyClientContext.Server server, LanClientFixture fixture);
    }

    @FunctionalInterface interface GuestScenario {
        void run(LegacyClientContext context, LanClientFixture fixture);
    }
}
