package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssencePipe;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorExtractor;
import com.mdk.cosmetic.CollectorExtractorMenu;
import com.mdk.cosmetic.CollectorLiquidProcessor;
import com.mdk.cosmetic.CollectorLiquidProcessorMenu;
import com.mdk.cosmetic.CollectorTransferLink;
import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_industry_validation")
@PrefixGameTestTemplate(false)
public final class IndustryGameTests {
    private record BlendStation(CollectorExtractCatalog.Blend blend, CollectorExtractor machine, CollectorExtractorMenu menu,
                                net.minecraft.server.level.ServerPlayer player, CollectorEssenceTank first,
                                CollectorEssenceTank second, CollectorEssenceTank output) {
        long volume() { return first.amount() + second.amount() + output.amount(); }
        long volume(String id) {
            return java.util.stream.Stream.of(first, second, output).filter(tank -> tank.liquid().equals(id))
                    .mapToLong(CollectorEssenceTank::amount).sum();
        }
    }

    @GameTest(template = "blend_catalog", timeoutTicks = 1100)
    public static void everyBlendProducesItsRegisteredSolid(GameTestHelper game) {
        var level = game.getLevel();
        var stations = new java.util.ArrayList<BlendStation>();
        for (int index = 0; index < CollectorExtractCatalog.BLENDS.size(); index++) {
            var blend = CollectorExtractCatalog.BLENDS.get(index);
            // Each complete network remains inside the test template's reserved space.
            var center = game.absolutePos(new BlockPos(3 + index % 3 * 12, 2 + index / 9 * 8, 3 + index / 3 % 3 * 8));
            // Include adjacent legacy floor controllers with a misleading casing four blocks below; also cover current roof controllers.
            var corePos = index < 18 ? center : center.above(4);
            for (int y = 0; y < 5; y++) for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++) {
                if (!CollectorExtractor.shell(x, y, z)) continue;
                var at = center.offset(x, y, z);
                level.setBlockAndUpdate(at, (at.equals(corePos) ? CollectorEssenceIndustry.EXTRACTOR : CollectorEssenceIndustry.CASING)
                        .get().defaultBlockState());
            }
            var machine = (CollectorExtractor) level.getBlockEntity(corePos);
            var actor = AutomationGameTests.player(game, corePos, "MixerCase" + index);
            var menu = (CollectorExtractorMenu) machine.createMenu(index + 1, actor.getInventory(), actor);
            var trunk = center.east(4);
            for (BlockPos at : java.util.List.of(trunk.west(), trunk, trunk.north(), trunk.south(), trunk.south(2), trunk.east()))
                level.setBlockAndUpdate(at, CollectorEssenceIndustry.PIPE.get().defaultBlockState());
            var first = tank(game, trunk.east().north(2));
            var second = tank(game, trunk.east().south(2));
            var output = tank(game, trunk.east(2));
            int dose = CollectorExtractCatalog.MIX_INPUT;
            if (blend.first().equals(blend.second())) require(add(first, blend.first(), 2 * dose), blend.first());
            else require(add(first, blend.first(), dose) && add(second, blend.second(), dose), blend.liquid().id());
            machine.setItem(CollectorExtractor.FUEL, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
            require(menu.clickMenuButton(actor, CollectorExtractor.MIX)
                            && menu.clickMenuButton(actor, CollectorExtractorMenu.CHOOSE + index)
                            && menu.clickMenuButton(actor, CollectorExtractorMenu.TOGGLE),
                    "Native mixer buttons accepted the indexed recipe " + blend.liquid().id());
            stations.add(new BlendStation(blend, machine, menu, actor, first, second, output));
        }
        game.startSequence().thenWaitUntil(() -> {
            for (BlendStation row : stations) {
                String id = row.blend().liquid().id();
                require(row.volume() == CollectorExtractCatalog.MIX_OUTPUT
                        && row.volume(id) == CollectorExtractCatalog.MIX_OUTPUT && row.menu().phase() == 0,
                        "Waiting for one dose of " + id + ": volume=" + row.volume(id) + ", phase=" + row.menu().phase()
                                + ", status=" + row.menu().status() + ", tanks=" + row.menu().tankCount());
            }
        }).thenExecute(() -> {
            for (BlendStation row : stations) {
                require(row.menu().clickMenuButton(row.player(), CollectorExtractor.HARDEN)
                                && row.menu().clickMenuButton(row.player(), CollectorExtractorMenu.TOGGLE),
                        "Native hardening controls accepted " + row.blend().solid());
            }
        }).thenWaitUntil(() -> {
            for (BlendStation row : stations) {
                var item = row.machine().getItem(CollectorExtractor.OUTPUT);
                require(item.is(CollectorEssenceIndustry.element(row.blend().solid())) && item.getCount() == 1
                                && row.volume() == 0,
                        "Waiting for one exact item from " + row.blend().liquid().id());
            }
        }).thenExecute(() -> org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test")
                .info("MDK_SOLID_CATALOG_OK {} recipes completed through mixer controls, fluid networks and hardening", stations.size()))
                .thenSucceed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 1200)
    public static void extractionUsesBranchedTanksAndPreservesEveryInput(GameTestHelper game) {
        var level = game.getLevel();
        BlockPos center = game.absolutePos(new BlockPos(5, 2, 5));
        for (int y = 0; y < 5; y++) for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++) {
            if (!CollectorExtractor.shell(x, y, z)) continue;
            var at = center.offset(x, y, z);
            level.setBlockAndUpdate(at, (at.equals(center) ? CollectorEssenceIndustry.EXTRACTOR : CollectorEssenceIndustry.CASING)
                    .get().defaultBlockState());
        }
        var extractor = (CollectorExtractor) level.getBlockEntity(center);
        var player = AutomationGameTests.player(game, center);
        var menu = (CollectorExtractorMenu) extractor.createMenu(1, player.getInventory(), player);
        var casing = center.above(2).north(2);
        var wall = level.getBlockState(casing);
        require(extractor.chamber().assembled() && wall.getValue(CollectorEssenceIndustry.CHAMBER_CELL) == 53
                        && wall.getRenderShape() == RenderShape.MODEL && level.getBlockEntity(casing) == null
                        && !wall.getCollisionShape(level,casing).isEmpty(),
                "The front window has its own baked role and solid collision; only the controller renders glass and fluid");
        var blend = CollectorExtractCatalog.BLENDS.getFirst();
        var pipe = center.east(4);
        for (BlockPos pos : java.util.List.of(pipe.west(), pipe, pipe.north(), pipe.south(), pipe.south(2), pipe.south(3), pipe.east()))
            level.setBlockAndUpdate(pos, CollectorEssenceIndustry.PIPE.get().defaultBlockState());
        var first = tank(game, pipe.east().north(2));
        var second = tank(game, pipe.east().south(2));
        require(add(first, blend.first(), 500), "First tank accepts compatible essence");
        require(add(second, blend.second(), 500), "Second tank accepts compatible essence");
        require(!add(first, blend.second(), 250), "Tank never mixes liquids implicitly");
        extractor.setItem(CollectorExtractor.FUEL, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
        menu.clickMenuButton(player, CollectorExtractor.MIX);
        menu.clickMenuButton(player, CollectorExtractorMenu.TOGGLE);
        var mainPipe = (CollectorEssencePipe) level.getBlockEntity(pipe);
        var unused = (CollectorEssencePipe) level.getBlockEntity(pipe.east());
        game.startSequence()
                .thenWaitUntil(() -> require(menu.status() == CollectorExtractor.DESTINATION, "Machine reports no compatible destination"))
                .thenExecute(() -> {
                    require(first.amount() == 500 && second.amount() == 500 && mainPipe.color() == -1,
                            "Blocked mix preserves all inputs; idle pipes display no transfer");
                    tank(game, pipe.east(2));
                })
                .thenWaitUntil(() -> require(first.amount() == 400, "First 100 mB pulse arrives"))
                .thenExecute(() -> {
                    require(mainPipe.input() == Direction.NORTH && mainPipe.output() == Direction.WEST
                                    && mainPipe.color() == CollectorExtractCatalog.get(blend.first()).color(),
                            "Source pulse moves from the north branch into the extractor");
                    require(unused.color() == -1 && second.amount() == 500, "Unselected branches stay idle");
                    var saved = extractor.saveWithoutMetadata(level.registryAccess()).getCompound("Batch");
                    require(saved.getInt("First") == 100 && saved.getInt("Second") == 0, "The in-flight quantity survives in saved batch data");
                })
                .thenWaitUntil(() -> require(amount(level, pipe.east(2)) == 100, "First output pulse arrives"))
                .thenExecute(() -> {
                    require(mainPipe.input() == Direction.WEST && mainPipe.output() == Direction.EAST
                                    && mainPipe.color() == blend.liquid().color(), "Output flows east in the color of the finished mixture");
                    require(first.amount() + second.amount() == 500, "Two unblended reserves remain for the next batch");
                })
                .thenWaitUntil(() -> require(amount(level, pipe.east(2)) == 1000 && menu.phase() == 0, "Both complete blends conserved every mB"))
                .thenExecute(() -> {
                    require(first.amount() == 0 && second.amount() == 0, "Exactly 500 mB of each input was used");
                    menu.clickMenuButton(player, CollectorExtractor.BOTTLE);
                    extractor.setItem(CollectorExtractor.GLASS, new ItemStack(Items.GLASS_BOTTLE, 2));
                    menu.clickMenuButton(player, CollectorExtractorMenu.TOGGLE);
                })
                .thenWaitUntil(() -> require(extractor.getItem(CollectorExtractor.OUTPUT).is(Items.POTION), "A filled bottle is delivered"))
                .thenWaitUntil(() -> require(menu.status() == CollectorExtractor.OUTPUT_FULL, "A second bottle waits for a free slot"))
                .thenExecute(() -> {
                    require(amount(level, pipe.east(2)) == 750 && extractor.getItem(CollectorExtractor.GLASS).getCount() == 1,
                            "Waiting consumes no more liquid or empty bottles");
                    extractor.setItem(CollectorExtractor.OUTPUT, ItemStack.EMPTY);
                    menu.clickMenuButton(player, CollectorExtractor.HARDEN);
                    menu.clickMenuButton(player, CollectorExtractorMenu.TOGGLE);
                })
                .thenWaitUntil(() -> require(extractor.getItem(CollectorExtractor.OUTPUT).is(CollectorEssenceIndustry.element(blend.solid())),
                        "One solid forms from a complete dose"))
                .thenExecute(() -> {
                    require(amount(level, pipe.east(2)) == 250, "Unused mixture stays in its own vessel");
                    level.setBlockAndUpdate(casing, Blocks.AIR.defaultBlockState());
                })
                .thenWaitUntil(() -> require(!extractor.chamber().assembled()
                                && level.getBlockState(casing.east()).getRenderShape() == RenderShape.MODEL,
                        "Breaking the flask restores separate casing models"))
                .thenSucceed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 200)
    public static void plantAndWoodPressesRequireFuelAndPreserveOneDose(GameTestHelper game) {
        var level = game.getLevel();
        var plantCore = game.absolutePos(new BlockPos(2, 2, 3));
        var woodCore = game.absolutePos(new BlockPos(2, 2, 9));
        var plant = press(game, plantCore, false);
        var wood = press(game, woodCore, true);
        var plantTank = tank(game, plantCore.east(3));
        var woodTank = tank(game, woodCore.east(3));
        var player = AutomationGameTests.player(game, plantCore.east(2));
        var plantMenu = (CollectorLiquidProcessorMenu) plant.createMenu(1, player.getInventory(), player);
        var woodMenu = (CollectorLiquidProcessorMenu) wood.createMenu(1, player.getInventory(), player);
        var flower = new ItemStack(CollectorExtractCatalog.sourceItem("edelweiss"));
        var log = new ItemStack(CollectorExtractCatalog.sourceItem("silver_fir"));
        require(!plant.canPlaceItem(CollectorLiquidProcessor.RAW, log) && !wood.canPlaceItem(CollectorLiquidProcessor.RAW, flower),
                "The two presses accept different raw materials");
        plant.setItem(CollectorLiquidProcessor.RAW, flower);
        wood.setItem(CollectorLiquidProcessor.RAW, log);
        plantMenu.clickMenuButton(player, 0);
        woodMenu.clickMenuButton(player, 0);
        game.startSequence().thenWaitUntil(() -> require(plantMenu.status() == CollectorLiquidProcessor.FUEL_REQUIRED
                        && woodMenu.status() == CollectorLiquidProcessor.FUEL_REQUIRED, "Both unconnected presses wait for a shard"))
                .thenExecute(() -> {
                    require(!plant.getItem(CollectorLiquidProcessor.RAW).isEmpty()
                            && !wood.getItem(CollectorLiquidProcessor.RAW).isEmpty()
                            && plantTank.amount() == 0 && woodTank.amount() == 0, "Missing fuel cannot consume any raw material");
                    plant.setItem(CollectorLiquidProcessor.FUEL, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
                    wood.setItem(CollectorLiquidProcessor.FUEL, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
                })
                .thenWaitUntil(() -> require(plantTank.amount() == CollectorExtractCatalog.YIELD && woodTank.amount() == CollectorExtractCatalog.YIELD,
                        "Each machine transfers one complete 250 mB dose to its tank"))
                .thenExecute(() -> require(plantTank.liquid().equals("edelweiss") && woodTank.liquid().equals("silver_fir")
                        && plant.getItem(CollectorLiquidProcessor.RAW).isEmpty() && wood.getItem(CollectorLiquidProcessor.RAW).isEmpty()
                        && plantMenu.fuelTicks() > 0 && woodMenu.fuelTicks() > 0, "Raw is consumed only after transfer and fuel remains"))
                .thenSucceed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 160)
    public static void automaticRefiningDebitsTwoSourcesAndAnimatesBoth(GameTestHelper game) {
        AutomationGameTests.machine(game, core -> {
            var level = game.getLevel();
            var center = core.getBlockPos().above(9);
            for (int y = 0; y < 5; y++) for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++) {
                if (!CollectorExtractor.shell(x, y, z)) continue;
                var at = center.offset(x, y, z);
                level.setBlockAndUpdate(at, (at.equals(center) ? CollectorEssenceIndustry.EXTRACTOR : CollectorEssenceIndustry.CASING)
                        .get().defaultBlockState());
            }
            var mixer = (CollectorExtractor) level.getBlockEntity(center);
            var owner = AutomationGameTests.player(game, center);
            require(core.resonance().bind(owner), "Memory fixture is bound to its actual owner");
            var link = new CollectorTransferLink();
            link.bind(core, owner.getUUID());
            var data = mixer.saveWithoutMetadata(level.registryAccess());
            data.put("Memory", link.save());
            mixer.loadWithComponents(data, level.registryAccess());

            var blend = CollectorExtractCatalog.BLENDS.stream().filter(candidate -> candidate.solid().equals("ferroseed"))
                    .findFirst().orElseThrow();
            var trunk = center.east(4);
            for (var pipe : java.util.List.of(trunk.west(), trunk, trunk.north(), trunk.south(), trunk.south(2)))
                level.setBlockAndUpdate(pipe, CollectorEssenceIndustry.PIPE.get().defaultBlockState());
            var first = tank(game, trunk.north(3));
            var second = tank(game, trunk.south(3));
            require(add(first, blend.first(), 250) && add(second, blend.second(), 100), "Distinct tanks hold the inputs");
            var waiting = mixer.craftSolidForMemoryResult(core, blend.liquid().id(), true);
            require(waiting.status() == CollectorExtractor.AutoSolidStatus.LIQUIDS && waiting.firstMissing() == 0
                    && waiting.secondMissing() == 150 && first.amount() == 250 && second.amount() == 100 && core.types() == 0,
                    "An incomplete dose reports the exact deficit without removing stock or creating an output");
            require(add(second, blend.second(), 200), "Replenished second tank");
            require(mixer.craftSolidForMemoryResult(core, blend.liquid().id(), true).status() == CollectorExtractor.AutoSolidStatus.CRAFTED
                    && core.types() == 1 && core.view(0).is(Items.IRON_INGOT) && core.countAt(0) == 1
                    && first.amount() == 0 && second.amount() == 50, "Exactly two 250 mB inputs yield one iron in the bound memory");
            require(mixer.craftSolidForMemoryResult(core, blend.liquid().id(), true).status() == CollectorExtractor.AutoSolidStatus.BUSY,
                    "Mixer cooldown returns BUSY before reading the route");
            var shared = (CollectorEssencePipe) level.getBlockEntity(trunk);
            require(shared.color() == CollectorExtractCatalog.get(blend.first()).color() && shared.input() == Direction.NORTH,
                    "The first liquid animates the shared span from the north");
            game.runAfterDelay(51, () -> {
                require(shared.color() == CollectorExtractCatalog.get(blend.second()).color() && shared.input() == Direction.SOUTH,
                        "The reserved shared span then shows the second liquid from the south");
                game.succeed();
            });
        });
    }

    static CollectorLiquidProcessor press(GameTestHelper game, BlockPos core, boolean wood) {
        var level = game.getLevel();
        var casing = wood ? CollectorEssenceIndustry.WOOD_PRESS_CASING.get() : CollectorEssenceIndustry.PLANT_PRESS_CASING.get();
        for (int y = 0; y <= 2; y++) for (int z = 0; z <= (wood ? 3 : 2); z++) for (int x = -1; x <= 1; x++) {
            if (CollectorLiquidProcessor.shell(x, y, z, wood)) level.setBlockAndUpdate(core.offset(x, y, z), casing.defaultBlockState());
        }
        level.setBlockAndUpdate(core, (wood ? CollectorEssenceIndustry.WOOD_PRESS : CollectorEssenceIndustry.PLANT_PRESS).get().defaultBlockState());
        level.setBlockAndUpdate(core.east(2), CollectorEssenceIndustry.PIPE.get().defaultBlockState());
        return (CollectorLiquidProcessor) level.getBlockEntity(core);
    }

    private static long amount(net.minecraft.server.level.ServerLevel level, BlockPos pos) {
        var entity = level.getBlockEntity(pos);
        return entity instanceof CollectorEssenceTank tank ? tank.amount() : 0;
    }

    private static CollectorEssenceTank tank(GameTestHelper game, BlockPos corner) {
        var level = game.getLevel();
        for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) {
            var pos = corner.offset(x, 0, z);
            level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos, CollectorEssenceIndustry.TANK.get().defaultBlockState());
        }
        var tank = (CollectorEssenceTank) internal("at", new Class<?>[]{net.minecraft.server.level.ServerLevel.class, BlockPos.class},
                null, level, corner);
        require(tank != null, "Six frames assemble a vessel");
        return tank;
    }
    private static boolean add(CollectorEssenceTank tank, String id, long volume) {
        return (boolean) internal("add", new Class<?>[]{String.class, long.class}, tank, id, volume);
    }
    private static Object internal(String name, Class<?>[] types, Object target, Object... values) {
        try {
            var method = CollectorEssenceTank.class.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(target, values);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
