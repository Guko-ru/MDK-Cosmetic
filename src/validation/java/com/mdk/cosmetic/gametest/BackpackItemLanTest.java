package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorBackpackData;
import com.mdk.cosmetic.CollectorBackpackMenu;
import com.mdk.cosmetic.CollectorLinkMenu;
import com.mdk.cosmetic.CollectorMemoryAccess;
import com.mdk.cosmetic.CollectorMemoryAccessPayload;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorMemoryStructure;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.CollectorBackpackScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.LoggerFactory;

/** Real two-client backpack access, material transfer and timed item use. */
final class BackpackItemLanTest {
    private static final String GUEST = "BackpackGuest";
    private static final BlockPos CENTER = new BlockPos(0, 108, 0);
    private static final BlockPos CORE = CollectorMemoryStructure.memoryCorePos(CENTER);
    private static final BlockPos TERMINAL = CENTER.north();
    private static final AABB DECK = new AABB(-5, 106, -22, 6, 117, -2);
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private BackpackItemLanTest() {}

    static boolean runIfRequested(LegacyClientContext client) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_BACKPACK_LAN"))) return false;
        return LanClientFixture.runIfRequested(client, "MDK_BACKPACK_LAN", "industryClient", "backpack-lan", GUEST,
                BackpackItemLanTest::prepare, BackpackItemLanTest::host, BackpackItemLanTest::guest);
    }

    private static List<Item> modules() {
        return List.of(MDKCosmetic.COLLECTOR_BACKPACK_CRAFTING.get(), MDKCosmetic.COLLECTOR_BACKPACK_FURNACE.get());
    }

    private static void prepare(LegacyClientContext.Server server) {
        server.runOnServer(mc -> {
            var world = mc.overworld();
            for (int x = -5; x <= 5; x++) {
                for (int z = -4; z <= 3; z++) IndustryClientTest.set(world, new BlockPos(x, 103, z), Blocks.STONE);
                for (int z = -21; z <= -4; z++) IndustryClientTest.set(world, new BlockPos(x, 106, z), Blocks.STONE);
            }
            MachineGameTests.build(world, CENTER, true);
            var owner = owner(mc);
            MachineGameTests.gear(owner, 3);
            memory(mc).access().placedBy(owner);
            owner.setGameMode(GameType.SPECTATOR);
            owner.connection.teleport(-.5, 105, -1.5, 0, -7);
        });
    }

    private static void host(LegacyClientContext client, LegacyClientContext.Server server, LanClientFixture sync) {
        sync.await(client, "the backpack peer connected", game -> game.getConnection() != null && game.getConnection().getPlayerInfo(GUEST) != null);
        server.runOnServer(mc -> {
            prepareLink(owner(mc), GameType.SURVIVAL, -.5, Items.DIAMOND, 11);
            prepareLink(mc.getPlayerList().getPlayerByName(GUEST), GameType.CREATIVE, 1.5, Items.EMERALD, 7);
        });
        sync.await(client, "survival owner loaded the fixture and stood under its core", mc -> mc.player != null
                && !mc.player.getAbilities().instabuild && mc.player.getY() >= 104
                && mc.player.getMainHandItem().is(MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get())
                && mc.level.getBlockState(CORE).is(MDKCosmetic.COLLECTOR_MEMORY_CORE.get()));
        RegistryBlockClientTest.awaitServer(client, server, "the owned memory main structure formed",
                level -> CollectorMemoryStructure.ready(level, CENTER));
        sync.signal("link-stage");
        sync.await(client, "the unauthorized guest clicked the memory core", mc -> sync.has("guest-link-denied"));
        client.waitTicks(6);
        server.runOnServer(mc -> {
            var visitor = mc.getPlayerList().getPlayerByName(GUEST);
            expect(!CollectorBackpackData.linked(visitor.getMainHandItem()) && key(visitor.getOffhandItem())
                            && cargo(visitor, Items.EMERALD) == 7 && memory(mc).types() == 0,
                    "Denied link changed a private inventory, key or memory");
        });
        IndustryClientTest.use(client, CORE, Direction.DOWN);
        sync.await(client, "survival owner received the linked stack and reusable key",
                mc -> linked(mc) && key(mc.player.getOffhandItem()));
        server.runOnServer(mc -> expect(memoryAmount(memory(mc), Items.DIAMOND) == 11 && cargo(owner(mc), Items.DIAMOND) == 0,
                "Initial linking must transfer the surviving owner's storage once"));
        changeAccess(client, server, sync, CollectorMemoryAccess.STORAGE);
        sync.signal("guest-may-link");
        sync.await(client, "creative guest received the same remote memory", mc -> sync.has("guest-linked"));
        server.runOnServer(mc -> {
            var visitor = mc.getPlayerList().getPlayerByName(GUEST);
            expect(CollectorBackpackData.accessibleCore(visitor.getMainHandItem(), visitor) == memory(mc)
                            && CollectorBackpackData.accessibleCore(owner(mc).getMainHandItem(), owner(mc)) == memory(mc)
                            && memoryAmount(memory(mc), Items.EMERALD) == 7 && memoryAmount(memory(mc), Items.DIAMOND) == 11
                            && cargo(visitor, Items.EMERALD) == 0 && key(visitor.getOffhandItem()),
                    "Both backlinks must resolve one authorized core with conserved cargo");
            owner(mc).connection.teleport(-2.5, 107, -9.5, 0, 8);
            visitor.connection.teleport(2.5, 107, -8.5, 180, 10);
            for (int i = 0; i < modules().size(); i++) visitor.getInventory().setItem(i + 1, new ItemStack(modules().get(i)));
            visitor.inventoryMenu.broadcastFullState();
        });
        sync.signal("transfer-stage");
        sync.await(client, "both dropped modules appeared to their receiver", mc -> modules().stream().allMatch(item -> visibleDrop(mc, item)));
        sync.await(client, "creator also observed the physical module entities", mc -> sync.has("guest-dropped"));
        for (var module : modules()) {
            // A second module can land within pickup range of the first. Wait for flight to end before approaching.
            RegistryBlockClientTest.awaitServer(client, server, "module landed or was already picked up", level ->
                    owner(level.getServer()).getInventory().countItem(module) == 1 || level.getEntitiesOfClass(
                            ItemEntity.class, DECK, entity -> entity.getItem().is(module) && entity.onGround()).size() == 1);
            server.runOnServer(mc -> {
                var receiver = owner(mc);
                if (receiver.getInventory().countItem(module) == 1) return;
                var loose = mc.overworld().getEntitiesOfClass(ItemEntity.class, DECK, entity -> entity.getItem().is(module))
                        .stream().findFirst().orElseThrow();
                receiver.connection.teleport(loose.getX(), loose.getY(), loose.getZ(), 0, 6);
            });
            try {
                sync.await(client, "survival client picked up the module " + module.getDescriptionId(),
                        mc -> mc.player.getInventory().countItem(module) == 1);
            } catch (AssertionError failure) {
                server.runOnServer(mc -> {
                    var receiver = owner(mc);
                    var dropped = mc.overworld().getEntitiesOfClass(ItemEntity.class, DECK.inflate(16),
                            entity -> entity.getItem().is(module)).stream().map(entity -> entity.getItem()
                                    + " at " + entity.position() + ", pickup delay " + entity.hasPickUpDelay()).toList();
                    LoggerFactory.getLogger("mdkcosmetic-test").error("Module pickup: receiver {} at {}, inventory {}, drops {}",
                            receiver.getScoreboardName(), receiver.position(), receiver.getInventory().countItem(module), dropped);
                });
                throw failure;
            }
        }
        sync.signal("host-picked-up");
        sync.await(client, "guest observed both module entities disappear after pickup", mc -> sync.has("guest-saw-pickup"));
        useBackpack(client);
        sync.await(client, "survival owner opened the real linked backpack", BackpackItemLanTest::remoteScreen);
        for (int i = 0; i < modules().size(); i++) {
            int moduleSlot = i;
            var item = modules().get(i);
            client.runOnClient(mc -> {
                var menu = (CollectorBackpackMenu) mc.player.containerMenu;
                var source = menu.slots.stream().filter(slot -> slot.container == mc.player.getInventory() && slot.getItem().is(item))
                        .findFirst().orElseThrow();
                mc.gameMode.handleInventoryMouseClick(menu.containerId, source.index, 0, ClickType.QUICK_MOVE, mc.player);
            });
            sync.await(client, "transferred module appeared in its installed slot",
                    mc -> mc.player.containerMenu instanceof CollectorBackpackMenu menu && menu.moduleAt(moduleSlot).is(item));
        }
        server.runOnServer(mc -> {
            var player = owner(mc);
            var installed = CollectorBackpackData.upgradeItems(player.getMainHandItem(), player.registryAccess());
            for (var module : modules()) expect(installed.stream().filter(stack -> stack.is(module)).count() == 1
                            && player.getInventory().countItem(module) == 0
                            && mc.getPlayerList().getPlayerByName(GUEST).getInventory().countItem(module) == 0,
                    "Module transfer or installation duplicated or lost a module");
        });
        IndustryClientTest.close(client);
        sync.signal("revoke-stage");
        sync.await(client, "guest reopened the authorized backpack interface", mc -> sync.has("guest-remote-open"));
        changeAccess(client, server, sync, 0);
        sync.await(client, "revocation closed the guest's already open remote menu", mc -> sync.has("guest-remote-closed"));

        var greed = MDKCosmetic.GREED_ORB.get();
        var productivity = MDKCosmetic.PRODUCTIVITY_ORB.get();
        server.runOnServer(mc -> {
            setupSphere(owner(mc), greed, .5);
            setupSphere(mc.getPlayerList().getPlayerByName(GUEST), productivity, 2.5);
        });
        sync.signal("sphere-stage");
        sync.await(client, "both loaned spheres reached their actors", mc -> mc.player.getMainHandItem().is(greed) && sync.has("guest-sphere-ready"));
        eat(client, sync, greed, MDKCosmetic.GREED_AURA, false);
        sync.await(client, "creative observer saw survival eat and lose the sphere", mc -> sync.has("guest-saw-greed"));
        sync.signal("eat-productivity");
        observeUse(client, sync, GUEST, productivity, true);
        sync.await(client, "creative guest received the productivity effect locally", mc -> sync.has("guest-productivity-effect"));
        server.runOnServer(mc -> {
            var owner = owner(mc);
            var guest = mc.getPlayerList().getPlayerByName(GUEST);
            expect(owner.hasEffect(MDKCosmetic.GREED_AURA) && guest.hasEffect(MDKCosmetic.PRODUCTIVITY_AURA)
                            && owner.getMainHandItem().isEmpty() && guest.getMainHandItem().is(productivity),
                    "Authoritative effects or creative sphere consumption differed from both clients");
        });
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BACKPACK_ITEMS_LAN_OK survival/creative native links; owner grant/revoke; two physical module transfers + installation; both orb uses and local effects");
    }

    private static void guest(LegacyClientContext client, LanClientFixture sync) {
        String owner = sync.read("host");
        sync.await(client, "creative visitor loaded the core and offhand key",
                mc -> sync.has("link-stage") && mc.player != null && mc.player.getAbilities().instabuild
                        && mc.player.getMainHandItem().is(MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get())
                        && key(mc.player.getOffhandItem()) && mc.level.getBlockState(CORE).is(MDKCosmetic.COLLECTOR_MEMORY_CORE.get()));
        IndustryClientTest.use(client, CORE, Direction.DOWN);
        client.waitTicks(6);
        client.runOnClient(mc -> expect(!linked(mc) && key(mc.player.getOffhandItem()), "Unauthorized game client claimed the memory"));
        sync.signal("guest-link-denied");
        sync.await(client, "owner granted the right to store items", mc -> sync.has("guest-may-link"));
        IndustryClientTest.use(client, CORE, Direction.DOWN);
        sync.await(client, "creative client received its linked stack and reusable Heart", mc -> linked(mc) && key(mc.player.getOffhandItem()));
        sync.signal("guest-linked");

        sync.await(client, "creative actor received both transferable modules", mc -> sync.has("transfer-stage")
                && mc.player.getInventory().getItem(1).is(modules().getFirst())
                && mc.player.getInventory().getItem(2).is(modules().getLast()));
        for (int i = 0; i < modules().size(); i++) {
            int slot = i + 1;
            client.runOnClient(mc -> mc.player.getInventory().selected = slot);
            client.waitTicks(2);
            client.runOnClient(mc -> expect(mc.player.drop(false), "Creative client could not physically drop the selected module"));
        }
        sync.await(client, "creative client sees both dropped modules and neither in inventory", mc ->
                modules().stream().allMatch(item -> visibleDrop(mc, item) && mc.player.getInventory().countItem(item) == 0));
        sync.signal("guest-dropped");
        sync.await(client, "both dropped module entities despawned when the owner picked them up", mc ->
                sync.has("host-picked-up") && modules().stream().noneMatch(item -> visibleDrop(mc, item)));
        sync.signal("guest-saw-pickup");
        sync.await(client, "survival owner is ready to test a revoke", mc -> sync.has("revoke-stage"));
        useBackpack(client);
        sync.await(client, "creative visitor opened the authorized remote memory", BackpackItemLanTest::remoteScreen);
        sync.signal("guest-remote-open");
        sync.await(client, "guest was removed from the open menu after revocation", mc -> mc.screen == null && linked(mc));
        sync.signal("guest-remote-closed");

        var greed = MDKCosmetic.GREED_ORB.get();
        var productivity = MDKCosmetic.PRODUCTIVITY_ORB.get();
        sync.await(client, "creative guest received its orb", mc -> sync.has("sphere-stage") && mc.player.getMainHandItem().is(productivity));
        sync.signal("guest-sphere-ready");
        observeUse(client, sync, owner, greed, false);
        sync.signal("guest-saw-greed");
        sync.await(client, "creative player may begin its own test", mc -> sync.has("eat-productivity"));
        eat(client, sync, productivity, MDKCosmetic.PRODUCTIVITY_AURA, true);
        sync.signal("guest-productivity-effect");
        sync.await(client, "host validated all backpack and orb actions", mc -> sync.has("finished"));
    }

    private static void changeAccess(LegacyClientContext client, LegacyClientContext.Server server, LanClientFixture sync, int flags) {
        server.runOnServer(mc -> owner(mc).connection.teleport(.5, 107, -3.5, 0, 14));
        sync.await(client, "owner can reach the terminal", mc -> mc.player.getY() > 106 && mc.player.getZ() < -3);
        IndustryClientTest.use(client, TERMINAL, Direction.NORTH);
        sync.await(client, "memory management uses the real terminal menu", mc -> mc.player.containerMenu instanceof CollectorLinkMenu);
        client.runOnClient(mc -> PacketDistributor.sendToServer(new CollectorMemoryAccessPayload.Request(
                mc.player.containerMenu.containerId, GUEST, flags)));
        RegistryBlockClientTest.awaitServer(client, server, "the server updated the visitor's memory permission", level -> {
            var mc = level.getServer();
            var visitor = mc.getPlayerList().getPlayerByName(GUEST);
            return memory(mc).access().permits(visitor, CollectorMemoryAccess.STORAGE) == (flags != 0);
        });
        IndustryClientTest.close(client);
    }

    private static void prepareLink(ServerPlayer player, GameType mode, double x, Item cargo, int count) {
        player.setGameMode(mode);
        player.setInvulnerable(true);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        player.getInventory().clearContent();
        var pack = new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get());
        CollectorBackpackData.saveItems(pack, List.of(new ItemStack(cargo, count)), player.registryAccess());
        player.getInventory().selected = 0;
        player.setItemInHand(MAIN, pack);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));
        player.connection.teleport(x, 104, -1.5, 0, -7);
        player.inventoryMenu.broadcastFullState();
    }

    private static void useBackpack(LegacyClientContext client) {
        client.runOnClient(mc -> mc.player.getInventory().selected = 0);
        client.waitTicks(2);
        client.runOnClient(mc -> mc.gameMode.useItem(mc.player, MAIN));
    }

    private static boolean remoteScreen(Minecraft mc) {
        return mc.screen instanceof CollectorBackpackScreen screen && screen.getMenu().isRemote() && screen.getMenu().quantity(0) == 11;
    }

    private static int cargo(ServerPlayer player, Item item) {
        return CollectorBackpackData.items(player.getMainHandItem(), player.registryAccess()).stream()
                .filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static long memoryAmount(CollectorMemoryCoreBlockEntity core, Item item) {
        long result = 0;
        for (int i = 0; i < core.types(); i++) if (core.view(i).is(item)) result += core.countAt(i);
        return result;
    }

    private static void setupSphere(ServerPlayer player, Item item, double x) {
        player.getInventory().selected = 0;
        player.setItemInHand(MAIN, new ItemStack(item));
        player.connection.teleport(x, 107, -8.5, 0, -10);
        player.inventoryMenu.broadcastFullState();
    }

    private static void eat(LegacyClientContext client, LanClientFixture sync, Item sphere, Holder<MobEffect> aura, boolean creative) {
        client.runOnClient(mc -> {
            mc.options.keyUse.setDown(true);
            expect(mc.gameMode.useItem(mc.player, MAIN).consumesAction(), "Native sphere use did not start");
        });
        try {
            sync.await(client, "the actor's aura arrived after the eating duration", mc -> mc.player.hasEffect(aura)
                    && (creative ? mc.player.getMainHandItem().is(sphere) : mc.player.getMainHandItem().isEmpty()));
        } finally {
            client.runOnClient(mc -> mc.options.keyUse.setDown(false));
        }
    }

    private static void observeUse(LegacyClientContext client, LanClientFixture sync, String actor, Item sphere, boolean creative) {
        sync.await(client, "the peer sees the held sphere's real eating animation", mc -> {
            var player = peer(mc, actor);
            return player != null && player.isUsingItem() && player.getUseItem().is(sphere);
        });
        sync.await(client, "the peer sees the sphere use end and the correct held item", mc -> {
            var player = peer(mc, actor);
            return player != null && !player.isUsingItem()
                    && (creative ? player.getMainHandItem().is(sphere) : player.getMainHandItem().isEmpty());
        });
    }

    private static boolean visibleDrop(Minecraft mc, Item item) {
        return mc.level != null && !mc.level.getEntitiesOfClass(ItemEntity.class, DECK, entity -> entity.getItem().is(item)).isEmpty();
    }

    private static AbstractClientPlayer peer(Minecraft game, String name) {
        return game.level == null ? null : game.level.players().stream().filter(player -> player.getScoreboardName().equals(name)).findFirst().orElse(null);
    }

    private static boolean linked(Minecraft mc) {
        return mc.player != null && CollectorBackpackData.linked(mc.player.getInventory().getItem(0));
    }

    private static boolean key(ItemStack stack) {
        return stack.is(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()) && stack.getCount() == 1;
    }

    private static CollectorMemoryCoreBlockEntity memory(MinecraftServer server) {
        return (CollectorMemoryCoreBlockEntity) server.overworld().getBlockEntity(CORE);
    }

    private static ServerPlayer owner(MinecraftServer server) {
        return server.getPlayerList().getPlayers().stream().filter(player -> !player.getScoreboardName().equals(GUEST)).findFirst().orElseThrow();
    }

    private static void expect(boolean success, String problem) {
        if (!success) throw new AssertionError(problem);
    }
}
