package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.io.IOException;
import java.nio.file.Files;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

/** Two clients see the real tank block entity and exact item for every liquid in both game modes. */
final class BucketCatalogLanTest {
    private static final String GUEST = "EssencePeer";
    private static final BlockPos TANK = new BlockPos(0, 107, 0);

    private BucketCatalogLanTest() {}

    static boolean runIfRequested(LegacyClientContext client) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_BUCKET_CATALOG_LAN"))) return false;
        return LanClientFixture.runIfRequested(client, "MDK_BUCKET_CATALOG_LAN", "industryClient", "bucket-catalog-lan", GUEST,
                BucketCatalogLanTest::build, (game, server, fixture) -> scenarios(game, server, fixture),
                (game, fixture) -> scenarios(game, null, fixture));
    }

    private static void build(LegacyClientContext.Server server) {
        server.runOnServer(mc -> {
            for (int x = -4; x <= 6; x++) for (int z = -5; z <= 5; z++)
                IndustryClientTest.set(mc.overworld(), new BlockPos(x, TANK.getY() - 1, z), Blocks.POLISHED_ANDESITE);
            IndustryClientTest.tank(mc.overworld(), TANK);
            prepare(mc.getPlayerList().getPlayers().getFirst(), GameType.SURVIVAL, .49);
        });
    }

    private static void scenarios(LegacyClientContext client, LegacyClientContext.Server server, LanClientFixture sync) {
        boolean host = server != null;
        if (host) {
            sync.await(client, "Essence peer registered", mc -> mc.getConnection().getPlayerInfo(GUEST) != null);
            server.runOnServer(mc -> prepare(mc.getPlayerList().getPlayerByName(GUEST), GameType.CREATIVE, 1.42));
        }
        sync.await(client, "Both roles loaded the formed tank", mc -> mc.player != null
                && mc.player.getAbilities().instabuild != host
                && mc.player.getY() > TANK.getY() - 1 && mc.level.getBlockEntity(TANK) instanceof CollectorEssenceTank);
        var evidence = new StringBuilder("mode\tliquid\tfill\tdrain\tserver_inventory\tobserver\n");
        for (boolean creative : new boolean[] {false, true}) {
            String mode = creative ? "creative" : "survival";
            String actor = creative ? GUEST : sync.read("host");
            boolean performs = creative != host;
            for (var liquid : CollectorExtractCatalog.LIQUIDS) {
                String id = liquid.id();
                Item filled = CollectorEssenceIndustry.bucket(id);
                String step = mode + "-" + id;
                transfer(client, server, sync, actor, performs, creative, filled, Items.BUCKET, id, true, step);
                transfer(client, server, sync, actor, performs, creative, Items.BUCKET, filled, id, false, step);
                if (host) evidence.append(mode).append('\t').append(id).append("\t1000\t0\tverified\tverified\n");
            }
        }
        if (host) {
            var output = client.computeOnClient(mc -> mc.gameDirectory.toPath().resolve("bucket-catalog-multiplayer.tsv"));
            try { Files.writeString(output, evidence); }
            catch (IOException failure) { throw new AssertionError("Could not write tank validation report", failure); }
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BUCKET_LAN_OK {} distinct essences placed and withdrawn in both modes", CollectorExtractCatalog.LIQUIDS.size());
        } else sync.await(client, "Host confirmed all synchronized liquid states", ignored -> sync.has("finished"));
    }

    private static void transfer(LegacyClientContext client, LegacyClientContext.Server server, LanClientFixture sync,
                                 String actor, boolean performs, boolean creative, Item input, Item output,
                                 String essence, boolean filling, String label) {
        String step = label + (filling ? "-fill" : "-drain");
        long amount = filling ? CollectorExtractCatalog.BUCKET : 0;
        String id = filling ? essence : "";
        if (server != null) {
            server.runOnServer(mc -> {
                var player = mc.getPlayerList().getPlayerByName(actor);
                player.getInventory().clearContent();
                player.getInventory().setItem(0, new ItemStack(input));
                player.inventoryMenu.broadcastFullState();
            });
            sync.signal(step);
        }
        if (performs) {
            sync.await(client, "Native input available for " + step, mc -> sync.has(step) && mc.player.getMainHandItem().is(input));
            IndustryClientTest.use(client, TANK, Direction.NORTH);
        }
        sync.await(client, "Synchronized tank for " + step, mc ->
                sync.has(step) && mc.level.getBlockEntity(TANK) instanceof CollectorEssenceTank tank
                && tank.formed() && tank.amount() == amount && tank.liquid().equals(id));
        if (server == null) {
            sync.signal(step + "-seen");
            return;
        }
        sync.await(client, "Peer acknowledged " + step, ignored -> sync.has(step + "-seen"));
        server.runOnServer(mc -> {
            var player = mc.getPlayerList().getPlayerByName(actor);
            if (!(mc.overworld().getBlockEntity(TANK) instanceof CollectorEssenceTank tank)
                    || tank.amount() != amount || !tank.liquid().equals(id)
                    || !player.getMainHandItem().is(creative ? input : output)
                    || creative && !player.getInventory().contains(new ItemStack(output))) {
                throw new AssertionError("Unexpected server inventory or tank after " + step);
            }
        });
    }

    private static void prepare(ServerPlayer player, GameType mode, double x) {
        player.setGameMode(mode);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(x, TANK.getY(), -1.09, 0, 25);
        player.inventoryMenu.broadcastFullState();
    }
}
