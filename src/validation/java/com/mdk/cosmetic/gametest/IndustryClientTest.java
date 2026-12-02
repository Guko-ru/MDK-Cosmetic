package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssencePipe;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorExtractor;
import com.mdk.cosmetic.CollectorExtractorMenu;
import com.mdk.cosmetic.CollectorFarm;
import com.mdk.cosmetic.CollectorFarmMenu;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorLiquidProcessor;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

/** Exercises the production screens and block interactions over the native client/server link. */
public final class IndustryClientTest implements LegacyClientContext.Fixture {
    private static final BlockPos CROP = new BlockPos(0, 104, 0), TREE = new BlockPos(-19, 104, 0);
    private static final BlockPos EXTRACTOR = new BlockPos(11, 103, 0);
    private static final BlockPos FIRST = new BlockPos(15, 103, -3), SECOND = new BlockPos(15, 103, 2);
    private static final BlockPos THIRD = new BlockPos(16, 103, 0);
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("mdkcosmetic-test");

    @Override public void runTest(LegacyClientContext client) {
        if (MachineAssemblyClientTest.runIfRequested(client)) return;
        if (ExpeditionLanTest.runIfRequested(client)) return;
        if (AshCitadelLanTest.runIfRequested(client)) return;
        if (BlockInteractionLanTest.runIfRequested(client)) return;
        if (BucketCatalogLanTest.runIfRequested(client)) return;
        if (BackpackItemLanTest.runIfRequested(client)) return;
        if (GeologyClientTest.runIfRequested(client)) return;
        if (IndustryLanClientTest.runIfRequested(client)) return;
        try (var world = client.worldBuilder().create()) {
            var server = world.getServer();
            client.runOnClient(mc -> {
                mc.options.languageCode = "ru_ru";
                mc.getLanguageManager().setSelected("ru_ru");
                mc.options.guiScale().set(2);
                mc.options.gamma().set(1D);
                mc.resizeDisplay();
                mc.reloadResourcePacks();
            });
            client.waitFor(mc -> mc.getOverlay() == null);
            server.runOnServer(s -> {
                var level = s.overworld();
                level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, s);
                level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, s);
                level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, s);
                level.setDayTime(6000);
                for (int x = -27; x <= 24; x++) for (int z = -9; z <= 8; z++)
                    set(level, new BlockPos(x, 102, z), Blocks.POLISHED_DEEPSLATE);
                setUpFarm(level, CROP, false);
                setUpFarm(level, TREE, true);
                for (int y = 0; y < 5; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                    if (!CollectorExtractor.shell(x, y, z)) continue;
                    var pos = EXTRACTOR.offset(x, y, z);
                    set(level, pos, pos.equals(EXTRACTOR) ? CollectorEssenceIndustry.EXTRACTOR.get() : CollectorEssenceIndustry.CASING.get());
                }
                var trunk = EXTRACTOR.east(3);
                for (var pos : List.of(trunk, trunk.north(), trunk.north(2), trunk.south(), trunk.south(2), trunk.east()))
                    set(level, pos, CollectorEssenceIndustry.PIPE.get());
                tank(level, FIRST);
                tank(level, SECOND);
                var player = s.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.SURVIVAL);
                player.getInventory().clearContent();
                player.connection.teleport(.5, 103, -2.5, 0, 0);
            });
            client.waitTicks(15);
            exerciseFarm(client, server, CROP, false);
            exerciseFarm(client, server, TREE, true);
            exerciseExtractor(client, server);
            recordProcessorConnections(client, server);
            farmAndVesselPhotographs(client, server);
            if (Boolean.getBoolean("mdkcosmetic.industryLoad")) IndustryLoadProfile.run(client, server);
            LOG.info("MDK_INDUSTRY_CLIENT_OK: both farms, central mixer production and all liquid machine connections");
        }
    }

    private static void exerciseFarm(LegacyClientContext client, LegacyClientContext.Server server,
                                     BlockPos center, boolean tree) {
        var seed = item(tree ? "silver_fir_sapling" : "edelweiss_seeds");
        var product = item(tree ? "silver_fir_log" : "edelweiss_flower");
        var root = center.offset(-2, -1, -2);
        move(client, server, center.getX() + .5, 103, -2.5, 0, 0, ItemStack.EMPTY,
                new ItemStack(seed, 8), ItemStack.EMPTY);
        use(client, center.north(), Direction.NORTH);
        waitFarm(client, menu -> menu.trees() == tree, "controller opened");
        // Left inventory slot to cursor, then configure the ghost and load the very same stack.
        click(client, 35, 223);
        waitFarm(client, menu -> menu.getCarried().getCount() == 8, "planting stock picked up");
        click(client, 35, 84);
        waitFarm(client, menu -> menu.getSlot(0).getItem().is(seed) && menu.getCarried().getCount() == 8, "ghost copy");
        click(client, 35, 130);
        waitFarm(client, menu -> menu.getSlot(9).getItem().getCount() == 8, "physical stock loaded");
        click(client, 390, 86);
        waitFarm(client, menu -> menu.size() == menu.maxSize(), "size slider maximum");
        click(client, 232, 86);
        waitFarm(client, menu -> menu.size() == menu.minSize(), "size slider minimum");
        if (tree) {
            client.getInput().resizeWindow(854, 480);
            client.runOnClient(mc -> mc.resizeDisplay());
            client.waitTicks(4);
        }
        assertFits(client);
        click(client, 300, 121);
        waitFarm(client, menu -> menu.enabled() && menu.slots.subList(18, 27).stream()
                .anyMatch(slot -> slot.getItem().is(product)), "harvest delivered");
        client.waitFor(mc -> mc.level.getBlockState(root).is(((net.minecraft.world.item.BlockItem) seed).getBlock()));
        shot(client, tree ? "02-tree-farm-compact" : "01-crop-farm");
        click(client, 300, 121);
        waitFarm(client, menu -> !menu.enabled(), "pause");
        close(client);
        LOG.info("MDK_INDUSTRY_FARM_OK {}", tree ? "silver_fir" : "edelweiss");
    }

    private static void exerciseExtractor(LegacyClientContext client, LegacyClientContext.Server server) {
        var blend = CollectorExtractCatalog.BLENDS.getFirst();
        Item fir = CollectorEssenceIndustry.bucket(blend.second());
        Item product = CollectorEssenceIndustry.bucket(blend.liquid().id());
        move(client, server, 16.5, 103, -4.5, 0, 12, new ItemStack(fir), ItemStack.EMPTY, ItemStack.EMPTY);
        use(client, FIRST, Direction.NORTH);
        client.waitFor(mc -> mc.player.getMainHandItem().is(Items.BUCKET));

        move(client, server, 16.5, 103, 4.5, 180, 12, new ItemStack(CollectorEssenceIndustry.bucket(blend.first())), ItemStack.EMPTY, ItemStack.EMPTY);
        use(client, SECOND, Direction.SOUTH);
        client.waitFor(mc -> mc.player.getMainHandItem().is(Items.BUCKET));

        move(client, server, 11.5, 103, -3.5, 0, 6, ItemStack.EMPTY,
                new ItemStack(MDKCosmetic.POWER_ESSENCE.get()), new ItemStack(Items.GLASS_BOTTLE, 2));
        // Reactor menu opens from an exterior casing, as it does in normal play.
        use(client, EXTRACTOR.north(2), Direction.NORTH);
        waitExtractor(client, menu -> menu.tankCount() == 2 && menu.balance(blend.second()) == 1000, "bucket on first tank");
        assertFits(client);
        click(client, 239, 227, true);
        waitExtractor(client, menu -> menu.getSlot(CollectorExtractor.FUEL).getItem().is(MDKCosmetic.POWER_ESSENCE.get()),
                "standalone fuel through shift-click");
        click(client, 257, 227, true);
        waitExtractor(client, menu -> menu.getSlot(1).getItem().getCount() == 2, "glass stock through shift-click");
        waitExtractor(client, menu -> menu.mode() == CollectorExtractor.MIX && !menu.running(), "mix mode");
        click(client, 81, 151);
        waitExtractor(client, menu -> menu.selection() != 0, "another blend selected");
        click(client, 81, 133);
        waitExtractor(client, menu -> menu.selection() == 0, "Alpine Veil selected");
        click(client, 310, 183);
        waitExtractor(client, menu -> menu.status() == CollectorExtractor.DESTINATION, "waiting for an output tank");
        waitExtractor(client, menu -> menu.balance(blend.first()) == 1000 && menu.balance(blend.second()) == 1000, "inputs retained");
        shot(client, "03-extractor-waiting-compact");
        close(client);
        server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SPECTATOR));
        client.getInput().resizeWindow(1280, 800);
        client.runOnClient(mc -> { mc.options.hideGui = true; mc.options.fov().set(48); });
        move(client, server, 5.6, 107.1, -6.7, -39, 19, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        server.runOnServer(s -> tank(s.overworld(), THIRD));
        if ("true".equalsIgnoreCase(System.getenv("MDK_CHAMBER_MOVIE"))) recordChamberCycle(client);
        client.waitFor(mc -> mc.level.getBlockEntity(EXTRACTOR) instanceof CollectorExtractor plant
                && plant.chamber().assembled() && plant.chamber().phase() == CollectorExtractor.PROCESSING
                && plant.chamber().first() > 0 && plant.chamber().second() > 0);
        shot(client, "06-flask-mixing");
        move(client, server, 19.6, 106, -5.3, 38, 28, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        client.waitFor(mc -> mc.level.getBlockEntity(EXTRACTOR.east(3)) instanceof CollectorEssencePipe pipe
                && pipe.color() == blend.liquid().color() && pipe.input() == Direction.WEST && pipe.output() == Direction.EAST);
        shot(client, "07-pipe-outlet");
        client.runOnClient(mc -> { mc.options.hideGui = false; mc.options.fov().set(70); });
        client.getInput().resizeWindow(854, 480);
        server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SURVIVAL));
        move(client, server, 11.5, 103, -3.5, 0, 6, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        use(client, EXTRACTOR.north(2), Direction.NORTH);
        waitExtractor(client, menu -> menu.tankCount() == 3 && menu.balance(blend.liquid().id()) == 2000
                && menu.phase() == 0, "four branch transfers");
        click(client, 158, 65);
        waitExtractor(client, menu -> menu.mode() == CollectorExtractor.BOTTLE && !menu.running(), "bottle mode");
        click(client, 310, 183);
        waitExtractor(client, menu -> menu.getSlot(2).getItem().is(Items.POTION) && menu.balance(blend.liquid().id()) == 1750, "real potion");
        click(client, 310, 183);
        waitExtractor(client, menu -> !menu.running(), "bottling paused");
        shot(client, "04-extractor-potion-compact");
        click(client, 369, 161, true);
        waitExtractor(client, menu -> menu.getSlot(2).getItem().isEmpty(), "potion collected");
        click(client, 260, 65);
        waitExtractor(client, menu -> menu.mode() == CollectorExtractor.HARDEN, "solid mode");
        click(client, 310, 183);
        waitExtractor(client, menu -> menu.getSlot(2).getItem().is(CollectorEssenceIndustry.element(blend.solid())), "real solid");
        click(client, 310, 183);
        waitExtractor(client, menu -> !menu.running() && menu.balance(blend.liquid().id()) == 1250, "solid uses 500 mB");
        close(client);

        move(client, server, 19.5, 103, .5, 90, 15, new ItemStack(Items.BUCKET), ItemStack.EMPTY, ItemStack.EMPTY);
        use(client, THIRD.east(2), Direction.EAST);
        client.waitFor(mc -> mc.player.getMainHandItem().is(product));
        use(client, THIRD.east(2), Direction.EAST);
        client.waitFor(mc -> mc.player.getMainHandItem().is(Items.BUCKET));
        move(client, server, 21.5, 105, -5.5, 47, 15, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        client.waitTicks(12);
        shot(client, "05-tanks-and-pipes");
        move(client, server, 11.5, 103, -3.5, 0, 6, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        use(client, EXTRACTOR.north(2), Direction.NORTH);
        waitExtractor(client, menu -> menu.balance(blend.liquid().id()) == 1250, "bucket round trip conserved volume");
        close(client);
        var iron = CollectorExtractCatalog.BLENDS.stream().filter(candidate -> candidate.solid().equals("ferroseed"))
                .findFirst().orElseThrow().liquid().id();
        move(client, server, 16.5, 103, -4.5, 0, 12, new ItemStack(CollectorEssenceIndustry.bucket(iron)), ItemStack.EMPTY, ItemStack.EMPTY);
        use(client, FIRST, Direction.NORTH);
        client.waitFor(mc -> mc.player.getMainHandItem().is(Items.BUCKET));
        move(client, server, 11.5, 103, -3.5, 0, 6, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        use(client, EXTRACTOR.north(2), Direction.NORTH);
        waitExtractor(client, menu -> menu.mode() == CollectorExtractor.HARDEN, "mixer reopened before refining");
        click(client, 369, 161, true);
        waitExtractor(client, menu -> menu.getSlot(CollectorExtractor.OUTPUT).getItem().isEmpty(), "element collected");
        click(client, 356, 65);
        waitExtractor(client, menu -> menu.mode() == CollectorExtractor.REFINE && menu.balance(iron) == 1000, "resource mode");
        click(client, 310, 183);
        waitExtractor(client, menu -> menu.getSlot(CollectorExtractor.OUTPUT).getItem().is(Items.IRON_INGOT), "real iron resource");
        click(client, 310, 183);
        waitExtractor(client, menu -> !menu.running() && menu.balance(iron) == 500
                && menu.getSlot(CollectorExtractor.OUTPUT).getItem().getCount() == 1, "exact 500 mB for a single refined resource");
        shot(client, "08-mixer-resource-mode");
        close(client);
        LOG.info("MDK_INDUSTRY_EXTRACTOR_OK: 1,000+1,000 to 2,000 mB, potion 250 mB, element 500 mB, bucket round trip 1,000 mB");
    }

    private static void recordChamberCycle(LegacyClientContext client) {
        client.getInput().resizeWindow(960, 600);
        client.waitFor(mc -> mc.level.getBlockEntity(EXTRACTOR) instanceof CollectorExtractor plant
                && plant.chamber().phase() == CollectorExtractor.INTAKE);
        long start = client.computeOnClient(mc -> mc.level.getGameTime());
        var times = new StringBuilder("frame,tick,phase\n");
        var seen = new java.util.HashSet<Integer>();
        int count = 0;
        for (long next = start; next <= start + 600; ) {
            long requested = next;
            client.waitFor(mc -> mc.level.getGameTime() >= requested);
            var sample = client.computeOnClient(mc -> {
                var c = ((CollectorExtractor) mc.level.getBlockEntity(EXTRACTOR)).chamber();
                return new long[]{mc.level.getGameTime(), c.phase()};
            });
            int phase = (int) sample[1];
            if (seen.contains(CollectorExtractor.OUTGOING) && phase != CollectorExtractor.OUTGOING) break;
            seen.add(phase);
            client.takeScreenshot("chamber-film-" + String.format(java.util.Locale.ROOT, "%03d", count));
            times.append(count++).append(',').append(sample[0] - start).append(',').append(phase).append('\n');
            next = sample[0] + 2;
        }
        if (!seen.containsAll(java.util.List.of(CollectorExtractor.INTAKE, CollectorExtractor.PROCESSING,
                CollectorExtractor.OUTGOING)) || count < 20) throw new AssertionError("Incomplete working cycle " + seen);
        client.runOnClient(mc -> {
            try {
                java.nio.file.Files.writeString(mc.gameDirectory.toPath().resolve("screenshots/chamber-film.csv"), times);
            } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
        });
        LOG.info("MDK_FARM_VESSEL_REAL_FILM frames={} phases={} firstTick={}", count, seen, start);
        client.getInput().resizeWindow(1280, 800);
    }

    private static void recordProcessorConnections(LegacyClientContext client, LegacyClientContext.Server server) {
        server.runOnServer(s -> {
            var level = s.overworld();
            for (int x = -12; x <= 14; x++) for (int z = 11; z < 35; z++)
                set(level, new BlockPos(x, 102, z), Blocks.POLISHED_DEEPSLATE);
            var plant = new BlockPos(-5, 103, 19);
            var wood = new BlockPos(1, 103, 19);
            var generator = new BlockPos(-5, 103, 31);
            var compressor = new BlockPos(1, 103, 31);
            for (var machine : List.of(plant, wood, generator, compressor)) {
                boolean wooden = machine.equals(wood), mineral = machine.equals(generator) || machine.equals(compressor);
                var casing = mineral ? CollectorGeology.CASING.get() : wooden
                        ? CollectorEssenceIndustry.WOOD_PRESS_CASING.get() : CollectorEssenceIndustry.PLANT_PRESS_CASING.get();
                var controller = machine.equals(generator) ? CollectorGeology.GENERATOR.get() : machine.equals(compressor)
                        ? CollectorGeology.COMPRESSOR.get() : wooden ? CollectorEssenceIndustry.WOOD_PRESS.get() : CollectorEssenceIndustry.PLANT_PRESS.get();
                int length = wooden ? 4 : 3;
                for (int y = 0; y <= 2; y++) for (int x = -1; x <= 1; x++) for (int z = 0; z < length; z++) {
                    if (CollectorLiquidProcessor.shell(x, y, z, wooden)) set(level, machine.offset(x, y, z), casing);
                }
                set(level, mineral ? machine.above() : machine, controller);
                for (var pipe : List.of(machine.north().west(), machine.north().west(2),
                        machine.above(2).east(2), machine.above(3).east())) set(level, pipe, CollectorEssenceIndustry.PIPE.get());
                if (!wooden) set(level, machine.north(), CollectorEssenceIndustry.PIPE.get());
            }
            // A vertical glass riser and lateral pipe meet the same display tank.
            var display = new BlockPos(5, 103, 19);
            tank(level, display);
            for (var pipe : List.of(display.west(), display.west().above(), display.west(2).above(), display.west(2)))
                set(level, pipe, CollectorEssenceIndustry.PIPE.get());
            s.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SPECTATOR);
        });
        client.waitTicks(24);
        move(client, server, -.5, 106, 12.5, 2, 21, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        shot(client, "09-press-and-tank-sockets");
        move(client, server, -1.5, 106, 24.0, 3, 25, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        shot(client, "10-geology-sockets");
        for (var controller : List.of(new BlockPos(-5, 103, 19), new BlockPos(1, 103, 19),
                new BlockPos(-5, 103, 31), new BlockPos(1, 103, 31))) {
            move(client, server, controller.getX() - 1.15, controller.getY() + .1, controller.getZ() - 2.55,
                    -31, 23, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
            shot(client, "controller-" + controller.getX() + "-" + controller.getZ());
            move(client, server, controller.getX() - 2.25, controller.getY() + 1.2, controller.getZ() - 4.15,
                    -28, 15, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
            shot(client, "assembly-" + controller.getX() + "-" + controller.getZ());
        }
    }

    private static void farmAndVesselPhotographs(LegacyClientContext client, LegacyClientContext.Server server) {
        var tankOrigin = new BlockPos(24,103,25);
        server.runOnServer(s -> {
            for (int x=14; x<37; x++) for (int z=18; z<35; z++)
                set(s.overworld(),new BlockPos(x,102,z),Blocks.POLISHED_DEEPSLATE);
            tank(s.overworld(),tankOrigin);
            s.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SURVIVAL);
        });
        client.waitFor(mc -> mc.level.getBlockEntity(tankOrigin) instanceof com.mdk.cosmetic.CollectorEssenceTank tank
                && tank.formed());
        for (int i=1; i<=5; i++) {
            var fluid = CollectorExtractCatalog.BLENDS.getFirst().liquid().id();
            move(client,server,25.5,103,22.5,0,0,new ItemStack(CollectorEssenceIndustry.bucket(fluid)),ItemStack.EMPTY,ItemStack.EMPTY);
            use(client,tankOrigin.east(),Direction.NORTH);
            final int target=i*1000;
            client.waitFor(mc -> mc.player.getMainHandItem().is(Items.BUCKET) &&
                    mc.level.getBlockEntity(tankOrigin) instanceof com.mdk.cosmetic.CollectorEssenceTank tank && tank.amount()==target);
        }
        server.runOnServer(s->s.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SPECTATOR));
        client.getInput().resizeWindow(1280,800);
        client.runOnClient(mc -> { mc.options.hideGui=true; mc.options.fov().set(52); mc.resizeDisplay(); });
        for (var center:List.of(CROP,TREE)) {
            var focus=Vec3.atCenterOf(center).add(0,-.04,0);
            var label=center.equals(CROP)?"collector_crop_farm":"collector_tree_farm";
            artFrame(client,server,focus,4.7,3.15,-5.7,label+"-front");
            artFrame(client,server,focus,-4.6,3.28,5.3,label+"-rear");
            artFrame(client,server,focus,.5,6.7,-2.5,label+"-roof");
        }
        var focus=Vec3.atCenterOf(tankOrigin).add(1,.45,.5);
        artFrame(client,server,focus,4.2,2.1,-4.8,"collector_essence_tank-front");
        artFrame(client,server,focus,-4.4,2.6,3.7,"collector_essence_tank-rear");
        var reactor=Vec3.atBottomCenterOf(EXTRACTOR).add(0,2.45,0);
        artFrame(client,server,reactor,-6.6,3.75,-7.9,"collector_extractor-front");
        artFrame(client,server,reactor,-5.8,5.7,6.9,"collector_extractor-rear");
        client.runOnClient(mc->{mc.options.hideGui=false;mc.options.fov().set(70);});
        LOG.info("MDK_FARM_VESSEL_ART_OK both complete farms, five bucket loads, tank 5000 mB, reactor from both sides");
    }

    private static void artFrame(LegacyClientContext client,LegacyClientContext.Server server,Vec3 target,
                                 double dx,double dy,double dz,String name) {
        var camera=target.add(dx,dy,dz);
        var ray=target.subtract(camera);
        var yaw=(float)Math.toDegrees(Math.atan2(-ray.x,ray.z));
        var pitch=(float)-Math.toDegrees(Math.atan2(ray.y,ray.horizontalDistance()));
        server.runOnServer(s->s.getPlayerList().getPlayers().getFirst().connection.teleport(camera.x,camera.y-1.62,camera.z,yaw,pitch));
        client.waitFor(mc->mc.player.distanceToSqr(camera.x,camera.y-1.62,camera.z)<.20);
        client.waitTicks(8);
        shot(client,name);
    }

    private static void setUpFarm(ServerLevel level, BlockPos center, boolean tree) {
        for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            if (CollectorFarm.casingCell(x, y, z)) set(level, center.offset(x, y, z), CollectorFarm.CASING.get());
        }
        set(level, center.north(), tree ? CollectorFarm.TREE.get() : CollectorFarm.CROP.get());
        var root = center.offset(-2, -1, -2);
        if (tree) {
            set(level, root.below(), Blocks.DIRT);
            var log = block("silver_fir_log");
            set(level, root, log);
            set(level, root.above(), log);
            var leaves = block("silver_fir_leaves").defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
            level.setBlockAndUpdate(root.above(2), leaves);
        } else {
            var crop = (CropBlock) block("edelweiss_crop");
            level.setBlockAndUpdate(root.below(), Blocks.FARMLAND.defaultBlockState());
            level.setBlockAndUpdate(root, crop.getStateForAge(crop.getMaxAge()));
        }
    }

    static void tank(ServerLevel level, BlockPos corner) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++)
            set(level, corner.offset(x, 0, z), CollectorEssenceIndustry.TANK.get());
    }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("mdkcosmetic", path); }
    private static Item item(String path) { return BuiltInRegistries.ITEM.get(id(path)); }
    private static Block block(String path) { return BuiltInRegistries.BLOCK.get(id(path)); }
    static void set(ServerLevel level, BlockPos pos, Block block) { level.setBlockAndUpdate(pos, block.defaultBlockState()); }

    private static void move(LegacyClientContext client, LegacyClientContext.Server server, double x, double y, double z,
                             float yaw, float pitch, ItemStack held, ItemStack first, ItemStack second) {
        server.runOnServer(s -> {
            var player = s.getPlayerList().getPlayers().getFirst();
            player.getInventory().clearContent();
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, held);
            player.getInventory().setItem(9, first);
            player.getInventory().setItem(10, second);
            player.setDeltaMovement(Vec3.ZERO);
            player.connection.teleport(x, y, z, yaw, pitch);
            player.inventoryMenu.broadcastFullState();
        });
        client.waitTicks(6);
    }
    static void use(LegacyClientContext client, BlockPos pos, Direction side) {
        client.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).relative(side, .5), side, pos, false)));
    }
    static void close(LegacyClientContext client) {
        client.runOnClient(mc -> mc.player.closeContainer());
        client.waitForScreen(null);
    }
    static void shot(LegacyClientContext client, String name) {
        client.getInput().setCursorPos(0, 0);
        client.runOnClient(mc -> mc.getToasts().clear());
        client.waitTicks(2);
        client.takeScreenshot(name);
    }
    private static void waitFarm(LegacyClientContext client, Predicate<CollectorFarmMenu> predicate, String step) {
        waitFor(client, CollectorFarmMenu.class, predicate, step);
    }
    private static void waitExtractor(LegacyClientContext client, Predicate<CollectorExtractorMenu> predicate, String step) {
        waitFor(client, CollectorExtractorMenu.class, predicate, step);
    }
    private static <T> void waitFor(LegacyClientContext client, Class<T> type, Predicate<T> predicate, String step) {
        int limit = type == CollectorExtractorMenu.class ? 2000 : 240;
        for (int i = 0; i < limit; i++) {
            if (client.computeOnClient(mc -> mc.screen instanceof AbstractContainerScreen<?> screen
                    && type.isInstance(screen.getMenu()) && predicate.test(type.cast(screen.getMenu())))) return;
            client.waitTick();
        }
        throw new AssertionError("Timed out: " + step);
    }
    static void click(LegacyClientContext client, int x, int y) { click(client, x, y, false); }
    static void click(LegacyClientContext client, int x, int y, boolean shift) {
        click(client, x, y, shift, 0);
    }
    static void click(LegacyClientContext client, int x, int y, boolean shift, int button) {
        double[] point = client.computeOnClient(mc -> {
            var screen = mc.screen;
            var factor = field(screen, "scale", 1) * mc.getWindow().getGuiScale();
            return new double[]{(field(screen, "leftPos", 0) + x) * factor, (field(screen, "topPos", 0) + y) * factor};
        });
        client.getInput().setCursorPos(point[0], point[1]);
        client.waitTick();
        if (shift) client.getInput().holdShift();
        try { client.getInput().pressMouse(button); }
        finally { if (shift) client.getInput().releaseShift(); }
        client.waitTicks(2);
    }
    static void scroll(LegacyClientContext client, int x, int y, int direction) {
        client.runOnClient(mc -> {
            var screen = mc.screen;
            var factor = field(screen, "scale", 1);
            screen.mouseScrolled((field(screen, "leftPos", 0) + x) * factor,
                    (field(screen, "topPos", 0) + y) * factor, 0, direction);
        });
    }
    private static void assertFits(LegacyClientContext client) {
        client.runOnClient(mc -> {
            var screen = mc.screen;
            var scale = field(screen, "scale", 1);
            var x = field(screen, "leftPos", -1) * scale;
            var y = field(screen, "topPos", -1) * scale;
            check(x >= 0 && y >= 0 && x + field(screen, "imageWidth", 0) * scale <= screen.width + 1
                    && y + field(screen, "imageHeight", 0) * scale <= screen.height + 1, "Entire menu fits at current GUI scale");
        });
    }
    private static double field(Object target, String name, double fallback) {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                var field = type.getDeclaredField(name);
                field.setAccessible(true);
                return ((Number) field.get(target)).doubleValue();
            } catch (NoSuchFieldException ignored) {
            } catch (IllegalAccessException error) { throw new AssertionError(error); }
        }
        return fallback;
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
