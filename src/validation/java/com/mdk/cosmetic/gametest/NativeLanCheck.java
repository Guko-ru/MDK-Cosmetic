package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorGeologyBlockEntity;
import com.mdk.cosmetic.CollectorGeologyMenu;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.eyes.BodyNetwork;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;

final class NativeLanCheck {
    private static final String HOST = "NeoForgeHost42";
    private static final String GUEST = "NeoForgePeer42";
    private static final int FLAGS = BodyNetwork.ALL | BodyNetwork.armorBit(EquipmentSlot.HEAD);
    private static final String LOOPBACK = "127.0.0.1";

    private final boolean host;
    private final Path exchange;
    private int ticks;
    private boolean started;
    private boolean sentProfile;
    private boolean opened;
    private boolean startedCrusher;
    private CompletableFuture<Integer> port;
    private CompletableFuture<BlockPos> installation;
    private BlockPos controller;

    private NativeLanCheck(boolean host, Path exchange) {
        this.host = host;
        this.exchange = exchange;
    }

    static void install(String role, Path exchange) {
        var check = new NativeLanCheck(role.equals("host"), exchange);
        NeoForge.EVENT_BUS.addListener(check::tick);
    }

    private void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (++ticks > 4800) throw new AssertionError("Packaged Forge LAN timed out while " + (host ? "hosting" : "joining"));
        if (client.gui.screen() instanceof DisconnectedScreen) throw new AssertionError("Packaged Forge LAN disconnected");
        if (!started && client.gui.overlay() == null && client.gui.screen() instanceof TitleScreen) {
            if (host) {
                started = true;
                create(client);
            } else if (exists("port")) {
                started = true;
                int target = Integer.parseInt(read("port"));
                ConnectScreen.startConnecting(new TitleScreen(), client, new ServerAddress(LOOPBACK, target),
                        new ServerData("MDK NeoForge 26.2 validation", LOOPBACK + ":" + target, ServerData.Type.LAN),
                        false, null);
            }
        }
        if (client.player == null || client.level == null || client.gui.screen() instanceof DisconnectedScreen) return;
        if (host) hostTick(client);
        else guestTick(client);
    }

    private static void create(Minecraft client) {
        client.execute(() -> client.createWorldOpenFlows().createFreshLevel("forge42-lan-" + System.currentTimeMillis(),
                new LevelSettings("MDK NeoForge LAN", GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT), new WorldOptions(27L, false, false),
                registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                        .value().createWorldDimensions(), new TitleScreen()));
    }

    private void hostTick(Minecraft client) {
        var server = client.getSingleplayerServer();
        if (server == null || client.gui.screen() != null) return;
        if (!client.player.getScoreboardName().equals(HOST)) throw new AssertionError("Incorrect Forge test host");
        if (port == null) {
            port = server.submit(() -> {
                try {
                    var loopback = InetAddress.getByName(LOOPBACK);
                    int selected;
                    try (var reservation = new ServerSocket(0, 1, loopback)) {
                        selected = reservation.getLocalPort();
                    }
                    server.setUsesAuthentication(false);
                    server.getConnection().startTcpServerListener(loopback, selected);
                    return selected;
                } catch (IOException error) {
                    throw new UncheckedIOException(error);
                }
            });
        } else if (port.isDone() && !exists("port")) {
            signal("port", Integer.toString(port.join()));
        }
        var guest = client.level.players().stream().filter(player -> player.getScoreboardName().equals(GUEST))
                .findFirst().orElse(null);
        if (guest == null || BodyClient.flags(guest) != FLAGS) return;
        if (installation == null) {
            installation = server.submit(() -> {
                var player = server.getPlayerList().getPlayerByName(GUEST);
                var level = player.level();
                var at = player.blockPosition().offset(0, 0, 2);
                var center = at.south();
                for (var part : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
                    var block = part.equals(center) ? Blocks.AIR : part.equals(at)
                            ? CollectorGeology.CRUSHER.get() : CollectorGeology.CASING.get();
                    level.setBlockAndUpdate(part, block.defaultBlockState());
                }
                var crusher = (CollectorGeologyBlockEntity) level.getBlockEntity(at);
                crusher.setItem(0, new ItemStack(Items.DIAMOND_ORE));
                crusher.setItem(1, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
                return at;
            });
        } else if (installation.isDone() && controller == null) {
            controller = installation.join();
            signal("crusher", controller.getX() + " " + controller.getY() + " " + controller.getZ());
        }
        if (exists("guest-passed")) {
            signal("host-passed", "The host received the remote body-state packet and the guest saw Fortune output.");
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("NEOFORGE42_LAN_HOST_OK");
            client.stop();
        }
    }

    private void guestTick(Minecraft client) {
        if (!client.player.getScoreboardName().equals(GUEST)) throw new AssertionError("Incorrect Forge test peer");
        if (!sentProfile && client.gui.screen() == null) {
            sentProfile = true;
            if (!net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(client.getConnection(), BodyNetwork.Update.TYPE.id())) {
                throw new AssertionError("The native connection did not negotiate the Forge body payload");
            }
            ClientPacketDistributor.sendToServer(new BodyNetwork.Update(FLAGS));
        }
        if (!sentProfile || BodyClient.flags(client.player) != FLAGS) return;
        if (controller == null && exists("crusher")) {
            String[] at = read("crusher").split(" ");
            controller = new BlockPos(Integer.parseInt(at[0]), Integer.parseInt(at[1]), Integer.parseInt(at[2]));
        }
        if (controller == null || !client.level.getBlockState(controller).is(CollectorGeology.CRUSHER.get())) return;
        if (!opened && client.gui.screen() == null) {
            opened = true;
            var hit = new BlockHitResult(Vec3.atCenterOf(controller).add(0, 0, -.5), Direction.NORTH, controller, false);
            client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit);
        }
        if (!(client.player.containerMenu instanceof CollectorGeologyMenu menu)) return;
        if (!startedCrusher) {
            startedCrusher = true;
            client.gameMode.handleInventoryButtonClick(menu.containerId, 0);
        }
        if (!menu.getSlot(2).getItem().is(Items.DIAMOND)) return;
        signal("guest-passed", "Remote profile acknowledgement, native crusher menu, and synchronized diamond output.");
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("NEOFORGE42_LAN_GUEST_OK");
        client.stop();
    }

    private boolean exists(String name) {
        return Files.isRegularFile(exchange.resolve(name));
    }

    private String read(String name) {
        try {
            return Files.readString(exchange.resolve(name)).trim();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private void signal(String name, String value) {
        try {
            Files.writeString(exchange.resolve(name), value);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
