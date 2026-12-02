package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAutocraft;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorExtractor;
import com.mdk.cosmetic.CollectorLinkMenu;
import com.mdk.cosmetic.CollectorMemoryAccess;
import com.mdk.cosmetic.CollectorMemoryAccessPayload;
import com.mdk.cosmetic.CollectorMemoryAutomation;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorMemoryStructure;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.CollectorLinkScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;

/** Exercises real terminal actions from both ends of a shared mixing queue. */
final class MixingAutocraftLanTest {
    private static final String FLAG = "MDK_MIXING_AUTOCRAFT_LAN";
    private static final String GUEST = "MixingGuest";
    private static final String TASK = "Shared iron batch";
    private static final BlockPos CENTER = new BlockPos(30, 110, 0);
    private static final BlockPos CORE = CENTER.below(2);
    private static final BlockPos TERMINAL = CENTER.north();
    private static final BlockPos MIXER = CENTER.east(10);
    private static final BlockPos FIRST = MIXER.east(4);
    private static final BlockPos SECOND = FIRST.north(3);
    private static final BlockPos OWNER_TERMINAL = CENTER.north(5);
    private static final BlockPos GUEST_TERMINAL = OWNER_TERMINAL.east();
    private static final BlockPos GUEST_TANK = SECOND.north(2);
    private static final ResourceLocation RECIPE = ResourceLocation.parse("mdkcosmetic:mix/refine/ferrous_nectar");
    private static final int QUANTITY = 2;
    private static final int DOSE = CollectorExtractCatalog.MIX_INPUT;
    private static final int SUPPLY = CollectorExtractCatalog.BUCKET;

    private MixingAutocraftLanTest() {}

    static boolean runIfRequested(LegacyClientContext client) {
        if (!"true".equalsIgnoreCase(System.getenv(FLAG))) return false;
        client.runOnClient(mc -> {
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
        });
        return LanClientFixture.runIfRequested(client, FLAG, "industryClient", "mixing-autocraft-lan", GUEST,
                MixingAutocraftLanTest::build, MixingAutocraftLanTest::host, MixingAutocraftLanTest::guest);
    }

    private static void build(LegacyClientContext.Server server) {
        server.runOnServer(mc -> {
            var level = mc.overworld();
            MachineGameTests.build(level, CENTER, true);
            var owner = owner(mc);
            memory(mc).access().placedBy(owner);
            memory(mc).deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), CollectorAutocraft.taskPrice()));
            IndustryIntegrationGameTests.mixer(level, MIXER);
            for (int z = 0; z <= 3; z++)
                IndustryClientTest.set(level, MIXER.east(3).north(z), CollectorEssenceIndustry.PIPE.get());
            var first = IndustryIntegrationGameTests.tank(level, FIRST);
            IndustryIntegrationGameTests.tank(level, SECOND);
            check(IndustryIntegrationGameTests.fill(first, blend().first(), DOSE * QUANTITY), "Fixture supplies the first fluid");
            for (var floor : List.of(OWNER_TERMINAL, GUEST_TERMINAL, CORE.below(2), MIXER.below(2), GUEST_TANK))
                IndustryClientTest.set(level, floor.below(), Blocks.STONE);
            owner.setGameMode(GameType.SPECTATOR);
            move(owner, CENTER.north(27), null);
        });
    }

    private static void host(LegacyClientContext client, LegacyClientContext.Server server, LanClientFixture sync) {
        sync.await(client, "creative peer connects to the same memory world",
                mc -> mc.getConnection() != null && mc.getConnection().getPlayerInfo(GUEST) != null);
        RegistryBlockClientTest.awaitServer(client, server, "memory construction formed", level -> CollectorMemoryStructure.ready(level, CENTER));

        server.runOnServer(mc -> {
            owner(mc).setGameMode(GameType.SURVIVAL);
            visitor(mc).setGameMode(GameType.CREATIVE);
            move(owner(mc), OWNER_TERMINAL, ItemStack.EMPTY);
            move(visitor(mc), GUEST_TERMINAL, ItemStack.EMPTY);
        });
        sync.signal("terminal-stage");
        sync.await(client, "owner reached the terminal in Survival", mc -> within(mc, OWNER_TERMINAL) && !mc.player.getAbilities().instabuild);
        openTerminal(client, sync, true);
        sync.await(client, "nonmember's creative terminal does not expose storage", ignored -> sync.has("denied"));
        setAccess(client, CollectorMemoryAccess.STORAGE);
        RegistryBlockClientTest.awaitServer(client, server, "owner granted storage rights",
                level -> memory(level.getServer()).access().permits(visitor(level.getServer()), CollectorMemoryAccess.STORAGE));
        IndustryClientTest.close(client);

        server.runOnServer(mc -> move(owner(mc), CORE.below(2), new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get())));
        sync.await(client, "owner has Heart under memory", mc -> within(mc, CORE.below(2))
                && mc.player.getMainHandItem().is(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));
        IndustryClientTest.use(client, CORE, Direction.DOWN);
        client.waitTicks(8);
        server.runOnServer(mc -> move(owner(mc), MIXER.below(2), null));
        sync.await(client, "owner has selected Heart under extractor", mc -> within(mc, MIXER.below(2)));
        IndustryClientTest.use(client, MIXER, Direction.DOWN);
        RegistryBlockClientTest.awaitServer(client, server, "own Heart linked the live extractor",
                level -> CollectorExtractor.linkedMixers(memory(level.getServer())).stream().anyMatch(mixer -> MIXER.equals(mixer.getBlockPos())));

        server.runOnServer(mc -> move(owner(mc), OWNER_TERMINAL, ItemStack.EMPTY));
        sync.await(client, "owner returned to terminal", mc -> within(mc, OWNER_TERMINAL) && mc.player.getMainHandItem().isEmpty());
        openTerminal(client, sync, true);
        openQueue(client, sync);
        sync.signal("linked-and-granted");
        sync.await(client, "creative peer opened the same newly unlocked mode", ignored -> sync.has("guest-queue"));

        createTask(client, sync);
        openTask(client, sync);
        sync.await(client, "another already-open queue sees the owner's newly saved task", ignored -> sync.has("guest-task"));
        click(client, 218, 58);
        sync.await(client, "owner sees one exact missing dose", MixingAutocraftLanTest::waiting);
        sync.signal("owner-waiting");
        sync.await(client, "peer received the same missing dose and pressed Stop", ignored -> sync.has("guest-stopped"));
        sync.await(client, "owner's open details reflect the peer's Stop", MixingAutocraftLanTest::stopped);

        server.runOnServer(mc -> {
            check(tank(mc.overworld(), FIRST).amount() == DOSE * QUANTITY && stored(mc) == 0,
                    "Waiting and stopping did not use the first dose or create items");
            move(visitor(mc), GUEST_TANK, new ItemStack(CollectorEssenceIndustry.bucket(blend().second())));
        });
        sync.signal("guest-fill");
        sync.await(client, "the filling interaction updates the actual shared tank on the owner client", mc -> sync.has("guest-filled")
                && tankHasSupply(mc));
        server.runOnServer(mc -> {
            check(tank(mc.overworld(), FIRST).amount() == DOSE * QUANTITY && stored(mc) == 0,
                    "Supply in a paused queue must not start processing");
            move(visitor(mc), GUEST_TERMINAL, ItemStack.EMPTY);
        });
        sync.signal("guest-restart");
        sync.await(client, "restarted task shows exactly two new items in the owner's open inventory", MixingAutocraftLanTest::done);
        sync.await(client, "creative peer receives the same completed task and memory", ignored -> sync.has("guest-done"));
        IndustryClientTest.shot(client, "mixing-autocraft-lan-owner-complete");
        server.runOnServer(mc -> {
            var level = mc.overworld();
            check(stored(mc) == QUANTITY && tank(level, FIRST).amount() == 0
                            && tank(level, SECOND).amount() == SUPPLY - DOSE * QUANTITY,
                    "Authoritative memory and both tanks conserve the exact two recipe doses");
            check(CollectorMemoryAutomation.count(memory(mc), new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get())) == 0,
                    "Creating the only task debited exactly one fee");
        });

        click(client, 26, 38);
        click(client, 249, 81);
        click(client, 206, 111);
        sync.await(client, "owner removed the finished row using its gear menu", MixingAutocraftLanTest::emptyQueue);
        sync.signal("owner-removed");
        sync.await(client, "peer confirms the deletion reached its open detail view", ignored -> sync.has("guest-received-removal"));
        sync.await(client, "peer automatically leaves the deleted task's open details", ignored -> sync.has("guest-saw-removal"));

        setAccess(client, 0);
        sync.signal("guest-revoked");
        sync.await(client, "revocation closes the old screen and a fresh visit cannot see storage", ignored -> sync.has("guest-denied-again"));
        check(client.computeOnClient(mc -> emptyQueue(mc) && outputVisible(mc)),
                "Revoking the visitor keeps the owner's terminal and manufactured items");
        LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_MIXING_AUTOCRAFT_LAN_OK two real clients, owner Survival and member Creative; denied/granted/revoked; shared live task row, {} mB shortage, guest stop, native bucket fill while paused, guest restart, {} iron ingots, exact residual balances, and peer receives deletion in task details; guest log {}",
                DOSE, QUANTITY, sync.log());
    }

    private static void guest(LegacyClientContext client, LanClientFixture sync) {
        sync.await(client, "creative guest is correctly staged at the terminal", mc -> sync.has("terminal-stage")
                && within(mc, GUEST_TERMINAL) && mc.player.getAbilities().instabuild);
        openTerminal(client, sync, false);
        IndustryClientTest.close(client);
        sync.signal("denied");
        sync.await(client, "owner linked the extractor and granted access", ignored -> sync.has("linked-and-granted"));
        openTerminal(client, sync, true);
        openQueue(client, sync);
        sync.signal("guest-queue");
        openTask(client, sync);
        sync.signal("guest-task");
        sync.await(client, "guest sees the exact same insufficient fluid notification", mc -> sync.has("owner-waiting") && waiting(mc));
        IndustryClientTest.shot(client, "mixing-autocraft-lan-guest-waiting");
        click(client, 218, 58);
        sync.await(client, "guest's Stop action updates its shared task", MixingAutocraftLanTest::stopped);
        IndustryClientTest.close(client);
        sync.signal("guest-stopped");

        sync.await(client, "guest positioned beside the missing fluid tank with the matching bucket",
                mc -> sync.has("guest-fill") && within(mc, GUEST_TANK)
                        && mc.player.getMainHandItem().is(CollectorEssenceIndustry.bucket(blend().second())));
        IndustryClientTest.use(client, SECOND, Direction.NORTH);
        sync.await(client, "creative guest sees the tank receive exactly one bucket", MixingAutocraftLanTest::tankHasSupply);
        sync.signal("guest-filled");
        sync.await(client, "guest returned to the same terminal", mc -> sync.has("guest-restart") && within(mc, GUEST_TERMINAL));
        openTerminal(client, sync, true);
        openQueue(client, sync);
        openTask(client, sync);
        sync.await(client, "reopening retains the paused task after the pipe received liquid", MixingAutocraftLanTest::stopped);
        click(client, 218, 58);
        sync.await(client, "guest sees output made by its Start action", MixingAutocraftLanTest::done);
        IndustryClientTest.shot(client, "mixing-autocraft-lan-guest-complete");
        sync.signal("guest-done");
        sync.await(client, "visitor receives a fresh snapshot without the deleted task", mc -> {
            var state = queueState(mc);
            return sync.has("owner-removed") && state != null && state.taskTotal() == 0;
        });
        sync.signal("guest-received-removal");
        check(client.computeOnClient(mc -> emptyQueue(mc) && outputVisible(mc)),
                "Owner's deletion should close the visitor's open details without hiding the manufactured items");
        sync.signal("guest-saw-removal");
        sync.await(client, "removal of the visitor's access closes the live terminal", mc -> sync.has("guest-revoked") && mc.screen == null);
        openTerminal(client, sync, false);
        sync.signal("guest-denied-again");
        sync.await(client, "server confirms no owner data changed", ignored -> sync.has("finished"));
    }

    private static void createTask(LegacyClientContext client, LanClientFixture sync) {
        click(client, 75, 57);
        click(client, 47, 56);
        client.getInput().type(TASK);
        click(client, 236, 77);
        click(client, 81, 177);
        click(client, 25, 56);
        client.getInput().type(new ItemStack(Items.IRON_INGOT).getHoverName().getString());
        sync.await(client, "native search returned the exact mixing recipe", mc ->
                ExchangeClientTest.autocraftField(mc, "filtered") instanceof List<?> rows && rows.size() == 1
                        && rows.getFirst() instanceof CollectorAutocraft.RecipeEntry entry && entry.id().equals(RECIPE));
        click(client, 27, 80);
        click(client, 153, 173);
        client.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE);
        client.getInput().type(Integer.toString(QUANTITY));
        click(client, 230, 173);
        click(client, 217, 177);
    }

    private static void openTask(LegacyClientContext client, LanClientFixture sync) {
        sync.await(client, "the task row arrived in the continuously open queue", mc -> {
            var view = queueState(mc);
            return view != null && view.tasks().stream().anyMatch(task -> task.mixing() && task.name().equals(TASK));
        });
        click(client, 54, 80);
        sync.await(client, "the detail pane received the selected two-ingot recipe", mc ->
                detail(mc, task -> task.steps().getFirst().recipe().equals(RECIPE) && task.steps().getFirst().amount() == QUANTITY));
    }

    private static void openTerminal(LegacyClientContext client, LanClientFixture sync, boolean ready) {
        IndustryClientTest.use(client, TERMINAL, Direction.NORTH);
        sync.await(client, ready ? "terminal exposes formed memory" : "terminal protects owned memory", mc ->
                mc.screen instanceof CollectorLinkScreen screen
                        && (ready ? screen.getMenu().isMemoryReady() : screen.getMenu().isPrivateMemory()));
    }

    private static void openQueue(LegacyClientContext client, LanClientFixture sync) {
        click(client, 365, 280);
        sync.await(client, "the unlocked third mode and recipe catalog arrived", mc -> {
            var view = queueState(mc);
            return view != null && view.ready() && view.mixingReady() && !view.smelt()
                    && Boolean.FALSE.equals(ExchangeClientTest.autocraftField(mc, "catalogLoading"));
        });
    }

    private static void setAccess(LegacyClientContext client, int flags) {
        client.runOnClient(mc -> PacketDistributor.sendToServer(new CollectorMemoryAccessPayload.Request(
                mc.player.containerMenu.containerId, GUEST, flags)));
    }

    private static boolean waiting(Minecraft mc) {
        return detail(mc, task -> {
            var step = task.steps().getFirst();
            if (!task.running() || !step.status().equals("waiting") || step.completed() != 0 || step.missingFluids().size() != 1)
                return false;
            var shortage = step.missingFluids().getFirst();
            return shortage.liquidIndex() == CollectorExtractCatalog.index(blend().second()) && shortage.millibuckets() == DOSE;
        });
    }

    private static boolean stopped(Minecraft mc) {
        return detail(mc, task -> !task.running() && task.status().equals("stopped") && task.steps().getFirst().completed() == 0);
    }

    private static boolean done(Minecraft mc) {
        return detail(mc, task -> !task.running() && task.status().equals("done") && task.steps().getFirst().completed() == QUANTITY)
                && outputVisible(mc);
    }

    private static boolean emptyQueue(Minecraft mc) {
        var state = queueState(mc);
        return state != null && state.taskTotal() == 0
                && "TASKS".equals(String.valueOf(ExchangeClientTest.autocraftField(mc, "view")));
    }

    private static boolean outputVisible(Minecraft mc) {
        if (!(mc.screen instanceof CollectorLinkScreen screen)) return false;
        var menu = screen.getMenu();
        for (int slot = CollectorLinkMenu.MEMORY_START; slot < CollectorLinkMenu.CRAFT_START; slot++) {
            if (menu.getSlot(slot).getItem().is(Items.IRON_INGOT) && menu.getMemoryQuantity(slot - CollectorLinkMenu.MEMORY_START) == QUANTITY)
                return true;
        }
        return false;
    }

    private static boolean detail(Minecraft mc, Predicate<CollectorAutocraft.TaskView> predicate) {
        var state = queueState(mc);
        var task = state == null ? null : state.detail();
        return task != null && task.name().equals(TASK) && task.steps().size() == 1 && predicate.test(task);
    }

    private static CollectorAutocraft.Snapshot queueState(Minecraft mc) {
        return mc.screen instanceof CollectorLinkScreen ? ExchangeClientTest.autocraftState(mc) : null;
    }

    private static void click(LegacyClientContext client, int x, int y) {
        ExchangeClientTest.pointLink(client, x, y);
        client.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        client.waitTicks(3);
    }

    private static void move(ServerPlayer player, BlockPos at, ItemStack held) {
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        if (held != null) player.getInventory().setItem(player.getInventory().selected, held);
        player.inventoryMenu.broadcastFullState();
        player.connection.teleport(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
    }

    private static boolean within(Minecraft mc, BlockPos at) {
        return mc.player != null && mc.player.getY() > at.getY() - .1
                && mc.player.position().distanceToSqr(Vec3.atBottomCenterOf(at)) < .16;
    }

    private static ServerPlayer owner(MinecraftServer mc) {
        return mc.getPlayerList().getPlayers().getFirst();
    }

    private static ServerPlayer visitor(MinecraftServer mc) {
        return mc.getPlayerList().getPlayerByName(GUEST);
    }

    private static CollectorMemoryCoreBlockEntity memory(MinecraftServer mc) {
        return (CollectorMemoryCoreBlockEntity) mc.overworld().getBlockEntity(CORE);
    }

    private static long stored(MinecraftServer mc) {
        return CollectorMemoryAutomation.count(memory(mc), new ItemStack(Items.IRON_INGOT));
    }

    private static CollectorEssenceTank tank(net.minecraft.world.level.Level level, BlockPos pos) {
        return (CollectorEssenceTank) level.getBlockEntity(pos);
    }

    private static boolean tankHasSupply(Minecraft mc) {
        return mc.level != null && mc.level.getBlockEntity(SECOND) instanceof CollectorEssenceTank tank && tank.amount() == SUPPLY;
    }

    private static CollectorExtractCatalog.Blend blend() {
        return CollectorAutocraft.mixingRecipe(RECIPE);
    }

    private static void check(boolean condition, String issue) {
        if (!condition) throw new AssertionError(issue);
    }
}
