package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAdmin;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractor;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorGeologyMenu;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorMemoryStructure;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.function.Predicate;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

/** Exercises geology controls and inventory packets in the native Minecraft client. */
final class GeologyClientTest {
    private static final BlockPos GENERATOR = new BlockPos(0, 104, 0);
    private static final BlockPos COMPRESSOR = new BlockPos(12, 104, 0);
    private static final BlockPos TANK = new BlockPos(16, 104, 0);
    private static final BlockPos MIXER = new BlockPos(12, 104, -9);
    private static final BlockPos DISCONNECT = new BlockPos(12, 104, -5);
    private static final BlockPos MEMORY = new BlockPos(0, 107, -10);
    private static final CollectorGeology.Ore ORE = CollectorGeology.Ore.MALACHITE;
    private static final int INPUT = CollectorGeologyMenu.INPUT;
    private static final int FUEL = CollectorGeologyMenu.FUEL;
    private static final int OUTPUT = 2;
    private static final int FIRST_INVENTORY_SLOT = 4;
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("mdkcosmetic-test");

    private GeologyClientTest() {}

    static boolean runIfRequested(LegacyClientContext client) {
        if (!"true".equals(System.getenv("MDK_GEOLOGY_CLIENT"))) return false;
        try (var world = client.worldBuilder().create()) {
            var server = world.getServer();
            build(server);
            move(client, server, GENERATOR, -1.65);
            client.waitFor(mc -> mc.level.getBlockState(GENERATOR).is(CollectorGeology.GENERATOR.get()));
            exerciseGenerator(client, server);
            LOG.info("MDK_GEOLOGY_GENERATOR_OK: cobblestone produced and paused, 8 shards paid for diorite");
            exerciseCompressor(client, server);
            LOG.info("MDK_GEOLOGY_COMPRESSOR_OK: 250 mB malachite replicated using one ore and one shard");
            client.runOnClient(mc -> {
                mc.options.languageCode = "ru_ru";
                mc.getLanguageManager().setSelected("ru_ru");
                mc.reloadResourcePacks();
            });
            client.waitFor(mc -> mc.getOverlay() == null);
            exerciseNetwork(client, server);
            LOG.info("MDK_GEOLOGY_CLIENT_OK: localized titles, paused fuel slots hidden by a real Heart link and restored on disconnect");
        }
        return true;
    }

    private static void exerciseGenerator(LegacyClientContext client, LegacyClientContext.Server server) {
        stock(server, ItemStack.EMPTY, shards(1), shards(8));
        open(client, GENERATOR, false);
        await(client, "unlinked generator exposes fuel", menu -> !menu.powered() && menu.getSlot(FUEL).isActive());
        IndustryClientTest.click(client, 239, 226, true);
        await(client, "shard moved from player into generator", menu -> menu.getSlot(FUEL).getItem().getCount() == 1);
        toggle(client, true);
        await(client, "cobblestone produced", menu -> menu.getSlot(OUTPUT).getItem().is(Items.COBBLESTONE)
                && menu.getSlot(OUTPUT).getItem().getCount() == 1 && menu.fuelSeconds() > 580);
        toggle(client, false);
        client.waitTicks(140);
        await(client, "no second cobblestone after pause", menu -> !menu.enabled() && menu.getSlot(OUTPUT).getItem().getCount() == 1);

        IndustryClientTest.click(client, 70, 128);
        await(client, "first-tier diorite locked", menu -> menu.selection() == CollectorGeology.Stone.COBBLESTONE.ordinal());
        IndustryClientTest.click(client, 100, 274);
        await(client, "generator upgrades to tier two and charges eight shards", menu -> menu.tier() == 2
                && menu.getSlot(FIRST_INVENTORY_SLOT + 1).getItem().isEmpty());
        IndustryClientTest.click(client, 70, 128);
        await(client, "diorite selected", menu -> menu.selection() == CollectorGeology.Stone.DIORITE.ordinal());
        IndustryClientTest.click(client, 337, 103);
        await(client, "cobblestone picked up from output", menu -> menu.getCarried().is(Items.COBBLESTONE));
        IndustryClientTest.click(client, 245, 103);
        await(client, "cobblestone returned to input", menu -> menu.getSlot(INPUT).getItem().is(Items.COBBLESTONE));
        toggle(client, true);
        await(client, "diorite produced from one cobblestone", menu -> menu.getSlot(OUTPUT).getItem().is(Items.DIORITE)
                && menu.getSlot(OUTPUT).getItem().getCount() == 1 && menu.getSlot(INPUT).getItem().isEmpty());
        toggle(client, false);
        IndustryClientTest.close(client);
    }

    private static void exerciseCompressor(LegacyClientContext client, LegacyClientContext.Server server) {
        stock(server, ItemStack.EMPTY, new ItemStack(ORE.raw()), shards(1));
        move(client, server, COMPRESSOR, -1.65);
        open(client, COMPRESSOR, true);
        IndustryClientTest.click(client, 239, 226, true);
        IndustryClientTest.click(client, 257, 226, true);
        await(client, "raw ore and standalone fuel loaded into compressor", menu -> menu.getSlot(INPUT).getItem().is(ORE.raw())
                && menu.getSlot(FUEL).getItem().getCount() == 1);
        toggle(client, true);
        await(client, "compressor consumes one raw ore and one shard", menu -> menu.getSlot(INPUT).getItem().isEmpty()
                && menu.getSlot(FUEL).getItem().isEmpty() && menu.fuelSeconds() > 580);
        client.waitFor(mc -> mc.level.getBlockEntity(TANK) instanceof CollectorEssenceTank tank
                && tank.formed() && tank.amount() == 250 && tank.liquid().equals(ORE.liquid()));
        toggle(client, false);
        IndustryClientTest.close(client);
    }

    private static void exerciseNetwork(LegacyClientContext client, LegacyClientContext.Server server) {
        stock(server, new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()), shards(1), ItemStack.EMPTY);
        move(client, server, MEMORY, 0);
        IndustryClientTest.use(client, MEMORY, Direction.DOWN);
        client.waitFor(mc -> !mc.player.getMainHandItem().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().isEmpty());
        move(client, server, MIXER, 3.5);
        IndustryClientTest.use(client, MIXER, Direction.SOUTH);
        server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().getInventory().selected = 1);
        client.runOnClient(mc -> mc.player.getInventory().selected = 1);
        client.waitTicks(4);

        move(client, server, GENERATOR, -1.65);
        open(client, GENERATOR, false);
        expectPoweredIdle(client);
        IndustryClientTest.shot(client, "geology-generator-linked");
        IndustryClientTest.close(client);

        move(client, server, COMPRESSOR, -1.65);
        open(client, COMPRESSOR, true);
        expectPoweredIdle(client);
        IndustryClientTest.shot(client, "geology-compressor-linked");
        server.runOnServer(s -> IndustryClientTest.set(s.overworld(), DISCONNECT, Blocks.AIR));
        await(client, "fuel slot restored in the open screen when pipe is removed", menu -> !menu.enabled()
                && !menu.powered() && menu.getSlot(FUEL).isActive());
        IndustryClientTest.click(client, 239, 226, true);
        await(client, "standalone fuel input accepts a shard again", menu ->
                menu.getSlot(FUEL).getItem().is(MDKCosmetic.POWER_ESSENCE.get()));
        IndustryClientTest.close(client);
    }

    private static void expectPoweredIdle(LegacyClientContext client) {
        await(client, "network powered while paused and empty", menu -> menu.powered() && !menu.enabled()
                && menu.getSlot(INPUT).getItem().isEmpty() && !menu.getSlot(FUEL).isActive());
        IndustryClientTest.click(client, 239, 226, true);
        await(client, "hidden fuel slot rejects real shift-click", menu -> menu.getSlot(FIRST_INVENTORY_SLOT).getItem().getCount() == 1
                && menu.getSlot(FUEL).getItem().isEmpty());
    }

    private static void open(LegacyClientContext client, BlockPos pos, boolean compressor) {
        IndustryClientTest.use(client, pos, Direction.NORTH);
        await(client, compressor ? "opened compressor" : "opened generator", menu -> menu.compressor() == compressor);
        client.runOnClient(mc -> {
            String title = mc.screen.getTitle().getString();
            var block = compressor ? CollectorGeology.COMPRESSOR.get() : CollectorGeology.GENERATOR.get();
            String expected = block.getName().getString();
            if (expected.equals(block.getDescriptionId()) || !expected.equals(title))
                throw new AssertionError("Expected translated block name in geology UI: " + expected + ", got " + title);
        });
    }

    private static void toggle(LegacyClientContext client, boolean enabled) {
        IndustryClientTest.click(client, 311, 150);
        await(client, enabled ? "machine running" : "machine paused", menu -> menu.enabled() == enabled);
    }

    private static void await(LegacyClientContext client, String step, Predicate<CollectorGeologyMenu> predicate) {
        for (int tick = 0; tick < 360; tick++) {
            if (client.computeOnClient(mc -> mc.screen instanceof AbstractContainerScreen<?> screen
                    && screen.getMenu() instanceof CollectorGeologyMenu menu && predicate.test(menu))) return;
            client.waitTick();
        }
        throw new AssertionError("Geology UI timed out: " + step);
    }

    private static void build(LegacyClientContext.Server server) {
        server.runOnServer(s -> {
            var level = s.overworld();
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, s);
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, s);
            level.setDayTime(6000);
            for (int x = -6; x <= 22; x++) for (int z = -14; z <= 5; z++)
                IndustryClientTest.set(level, new BlockPos(x, 102, z), Blocks.POLISHED_DEEPSLATE);
            machine(level, GENERATOR, false);
            machine(level, COMPRESSOR, true);
            IndustryClientTest.tank(level, TANK);
            for (int y = 0; y < 5; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                if (!CollectorExtractor.shell(x, y, z)) continue;
                var pos = MIXER.offset(x, y, z);
                IndustryClientTest.set(level, pos, pos.equals(MIXER)
                        ? CollectorEssenceIndustry.EXTRACTOR.get() : CollectorEssenceIndustry.CASING.get());
            }
            for (int x = 0; x <= 14; x++) pipe(level, new BlockPos(x, 104, -3));
            for (int z = -3; z <= 0; z++) pipe(level, new BlockPos(14, 104, z));
            for (int z = -3; z < 0; z++) pipe(level, new BlockPos(0, 104, z));
            for (int z = -6; z < 0; z++) pipe(level, new BlockPos(12, 104, z));
            pipe(level, TANK.west());
            buildMemory(level);
            var player = s.getPlayerList().getPlayers().getFirst();
            var core = (CollectorMemoryCoreBlockEntity) level.getBlockEntity(MEMORY);
            core.access().placedBy(player);
            core.deposit(shards(32));
            player.setGameMode(GameType.SURVIVAL);
        });
    }

    private static void machine(ServerLevel level, BlockPos controller, boolean compressor) {
        var center = controller.south();
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            var pos = center.offset(x, y, z);
            var block = pos.equals(center) ? Blocks.AIR : pos.equals(controller)
                    ? (compressor ? CollectorGeology.COMPRESSOR.get() : CollectorGeology.GENERATOR.get())
                    : CollectorGeology.CASING.get();
            IndustryClientTest.set(level, pos, block);
        }
    }

    private static void buildMemory(ServerLevel level) {
        try {
            var method = CollectorAdmin.class.getDeclaredMethod("build", ServerLevel.class, BlockPos.class, Direction.class, int.class);
            method.setAccessible(true);
            var conflict = method.invoke(null, level, CollectorMemoryStructure.soulCenter(MEMORY), Direction.NORTH, 2);
            if (conflict != null) throw new AssertionError("Memory placement obstructed at " + conflict);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static void pipe(ServerLevel level, BlockPos pos) {
        IndustryClientTest.set(level, pos, CollectorEssenceIndustry.PIPE.get());
    }

    private static void stock(LegacyClientContext.Server server, ItemStack held, ItemStack first, ItemStack second) {
        server.runOnServer(s -> {
            var player = s.getPlayerList().getPlayers().getFirst();
            player.getInventory().clearContent();
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, held);
            player.getInventory().setItem(9, first);
            player.getInventory().setItem(10, second);
            player.inventoryMenu.broadcastFullState();
        });
    }

    private static void move(LegacyClientContext client, LegacyClientContext.Server server, BlockPos pos, double northSouth) {
        server.runOnServer(s -> {
            var player = s.getPlayerList().getPlayers().getFirst();
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.teleport(pos.getX() + 1.15, 103, pos.getZ() + northSouth, northSouth > 0 ? 180 : 0,
                    northSouth == 0 ? -75 : 12);
        });
        client.waitTicks(6);
    }

    private static ItemStack shards(int count) { return new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), count); }
}
