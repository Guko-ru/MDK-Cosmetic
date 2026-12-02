package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorAutocraftSpire;
import com.mdk.cosmetic.CollectorWayfinderBlock;
import com.mdk.cosmetic.EssenceWorktableBlock;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Exercises creative place and break packets for every registered player-placeable block and item. */
final class RegistryBlockClientTest {
    static final BlockPos TARGET = new BlockPos(0, 84, 0);
    private static final Set<BlockPos> CLEANUP = Set.of(TARGET, TARGET.above(), TARGET.above(2), TARGET.east(),
            TARGET.below(), TARGET.above(3));

    private RegistryBlockClientTest() {}

    static boolean runIfRequested(LegacyClientContext context) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_BLOCK_REGISTRY"))) return false;
        try (var world = context.worldBuilder().create()) {
            test(context, world.getServer());
        }
        return true;
    }

    record Catalogue(List<Item> items, List<Placement> cases, List<ResourceLocation> internal, int blocks, int blockItems) {}

    static Catalogue catalogue() {
        var cases = new ArrayList<Placement>();
        var items = BuiltInRegistries.ITEM.entrySet().stream().filter(entry -> own(entry.getKey().location()))
                .sorted(Comparator.comparing(entry -> entry.getKey().location())).toList();
        var blocks = BuiltInRegistries.BLOCK.entrySet().stream().filter(entry -> own(entry.getKey().location()))
                .sorted(Comparator.comparing(entry -> entry.getKey().location())).toList();
        var primary = new HashSet<Block>();
        for (var entry : items) {
            if (entry.getValue() instanceof BlockItem item) {
                var block = item.getBlock();
                var setup = item instanceof PlaceOnWaterBlockItem ? Setup.WATER : Setup.forBlock(block);
                cases.add(new Placement(item, block, setup));
                primary.add(block);
            }
        }
        int blockItems = cases.size();
        var internal = new ArrayList<ResourceLocation>();
        for (var entry : blocks) {
            Block block = entry.getValue();
            if (primary.contains(block)) continue;
            Item source = block.asItem();
            if ((block instanceof WallSignBlock || block instanceof WallHangingSignBlock) && source instanceof BlockItem item) {
                cases.add(new Placement(item, block, Setup.WALL));
            } else {
                internal.add(entry.getKey().location());
            }
        }
        return new Catalogue(items.stream().map(java.util.Map.Entry::getValue).toList(), List.copyOf(cases),
                List.copyOf(internal), blocks.size(), blockItems);
    }

    private static void test(LegacyClientContext context, LegacyClientContext.Server server) {
        var catalogue = catalogue();
        var cases = catalogue.cases();
        var record = new ArrayList<String>();
        record.add("item\tblock\tsetup\tresult");
        for (var item : catalogue.items()) if (!(item instanceof BlockItem))
            record.add(BuiltInRegistries.ITEM.getKey(item) + "\t-\tnon_block_item\tout of placement scope");
        for (var block : catalogue.internal()) record.add("-\t" + block + "\tno independent placeable item\tinternal or assembled block");

        server.runOnServer(mc -> {
            var world = mc.overworld();
            world.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, mc);
            world.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, mc);
            world.setDayTime(6000);
            var player = mc.getPlayerList().getPlayers().getFirst();
            IndustryClientTest.set(world, TARGET.offset(0, -1, -3), Blocks.STONE);
            player.setGameMode(GameType.CREATIVE);
            player.connection.teleport(.5, TARGET.getY(), -2.5, 0, 3);
        });
        context.waitTicks(10);
        var failures = new ArrayList<String>();
        Setup installed = null;
        int signScreens = 0;
        for (int index = 0; index < cases.size(); index++) {
            int slot = index % 9;
            if (slot == 0) {
                var group = cases.subList(index, Math.min(index + 9, cases.size()));
                server.runOnServer(mc -> {
                    var player = mc.getPlayerList().getPlayers().getFirst();
                    for (int i = 0; i < group.size(); i++) player.getInventory().setItem(i, new ItemStack(group.get(i).item()));
                    player.inventoryMenu.broadcastFullState();
                });
            }
            var placement = cases.get(index);
            if (installed != placement.setup()) {
                configure(server, placement.setup());
                installed = placement.setup();
            }
            String identity = BuiltInRegistries.ITEM.getKey(placement.item()) + "\t" + BuiltInRegistries.BLOCK.getKey(placement.block())
                    + "\t" + placement.setup().name().toLowerCase(java.util.Locale.ROOT);
            try {
                if (exercise(context, server, placement, slot)) signScreens++;
                record.add(identity + "\tplaced and broken");
            } catch (AssertionError failure) {
                record.add(identity + "\t" + failure.getMessage());
                failures.add(identity + " " + failure.getMessage());
                configure(server, placement.setup());
            }
            if ((index + 1) % 50 == 0)
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BLOCK_REGISTRY_PROGRESS {}/{} placements, {} failures",
                        index + 1, cases.size(), failures.size());
        }
        String summary = "items=" + catalogue.items().size() + ", blocks=" + catalogue.blocks() + ", blockItems=" + catalogue.blockItems()
                + ", placeAndBreakCases=" + cases.size() + ", internalOrAssembledBlocks=" + catalogue.internal().size()
                + ", signScreens=" + signScreens + ", failures=" + failures.size();
        record.addFirst("# " + summary);
        var report = context.computeOnClient(mc -> mc.gameDirectory.toPath().toAbsolutePath().resolve("registry-block-placement.tsv"));
        try {
            Files.write(report, record);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        require(failures.isEmpty(), summary + ". Report " + report + ". First failures: " + failures.stream().limit(8).toList());
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BLOCK_REGISTRY_OK {}. Report {}", summary, report);
    }

    private static boolean exercise(LegacyClientContext context, LegacyClientContext.Server server, Placement placement, int slot) {
        waitFor(context, "fixture input did not sync", mc -> mc.player.getInventory().getItem(slot).is(placement.item())
                && placement.setup().ready(mc.level) && mc.level.getBlockState(TARGET).isAir());
        var result = context.computeOnClient(mc -> {
            mc.player.getInventory().selected = slot;
            return placeNative(mc, placement);
        });
        require(result.consumesAction(), "placement interaction returned " + result);
        waitFor(context, "client did not receive the placed block and parts", mc -> placement.present(mc.level));
        awaitServer(context, server, "server lacks the placed block or a required part", placement::present);
        boolean sign = placement.block() instanceof SignBlock;
        if (sign) editSign(context, server, placement.block());
        context.runOnClient(mc -> require(mc.gameMode.startDestroyBlock(TARGET, Direction.NORTH),
                "block did not accept native break interaction"));
        waitFor(context, "client retains placed material after break", mc -> placement.removed(mc.level));
        awaitServer(context, server, "server retains block or a block entity after break", placement::removed);
        return sign;
    }

    static InteractionResult placeNative(Minecraft mc, Placement placement) {
        if (placement.setup() != Setup.WATER) {
            return mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, placement.setup().hit());
        }
        // Floating plants use the free-hand interaction, which raycasts to the water source.
        var aim = Vec3.atCenterOf(TARGET.below()).add(0, .25, 0).subtract(mc.player.getEyePosition());
        mc.player.setYRot((float) Math.toDegrees(Math.atan2(-aim.x, aim.z)));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(aim.y, Math.hypot(aim.x, aim.z))));
        return mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
    }

    static void editSign(LegacyClientContext context, LegacyClientContext.Server server, Block block) {
        waitFor(context, "placing a sign must open its native editor", mc -> mc.screen instanceof AbstractSignEditScreen);
        var id = BuiltInRegistries.BLOCK.getKey(block);
        if (block instanceof CeilingHangingSignBlock || block instanceof WallHangingSignBlock) {
            String species = id.getPath().replaceFirst("_(?:wall_)?hanging_sign$", "");
            var texture = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "textures/gui/hanging_signs/" + species + ".png");
            context.runOnClient(mc -> require(mc.getResourceManager().getResource(texture).isPresent(), "missing hanging-sign editor texture: " + texture));
        }
        context.getInput().type("MDK");
        if (id.getPath().equals("jacaranda_hanging_sign") || id.getPath().equals("silver_fir_sign"))
            IndustryClientTest.shot(context, "registry-" + id.getPath() + "-editor");
        context.runOnClient(mc -> ((AbstractSignEditScreen) mc.screen).onClose());
        awaitServer(context, server, "native sign edit did not save to the block entity", level ->
                level.getBlockEntity(TARGET) instanceof SignBlockEntity sign
                        && (sign.getFrontText().getMessage(0, false).getString().equals("MDK")
                        || sign.getBackText().getMessage(0, false).getString().equals("MDK")));
    }

    static void configure(LegacyClientContext.Server server, Setup setup) {
        server.runOnServer(mc -> {
            var world = mc.overworld();
            for (BlockPos at : CLEANUP) IndustryClientTest.set(world, at, Blocks.AIR);
            IndustryClientTest.set(world, TARGET.below(), setup.floor);
            if (!setup.clicked.equals(TARGET.below())) IndustryClientTest.set(world, setup.clicked, Blocks.STONE);
        });
    }

    private static void waitFor(LegacyClientContext context, String phase, Predicate<Minecraft> condition) {
        for (int i = 0; i < 24; i++) {
            if (context.computeOnClient(condition::test)) return;
            context.waitTick();
        }
        throw new AssertionError(phase);
    }

    static void awaitServer(LegacyClientContext context, LegacyClientContext.Server server, String phase,
                            Predicate<Level> condition) {
        for (int i = 0; i < 24; i++) {
            boolean[] accepted = {false};
            server.runOnServer(mc -> accepted[0] = condition.test(mc.overworld()));
            if (accepted[0]) return;
            context.waitTick();
        }
        throw new AssertionError(phase);
    }

    private static boolean own(ResourceLocation id) { return id.getNamespace().equals(MDKCosmetic.MOD_ID); }

    private static void require(boolean valid, String why) {
        if (!valid) throw new AssertionError(why);
    }

    record Placement(BlockItem item, Block block, Setup setup) {
        boolean present(Level world) {
            var state = world.getBlockState(TARGET);
            if (!state.is(block) || !state.canSurvive(world, TARGET)
                    || state.hasBlockEntity() && world.getBlockEntity(TARGET) == null || !setup.ready(world)) return false;
            if (block instanceof CollectorWayfinderBlock) return wayfinderPartsMatch(world, true);
            if (block instanceof DoorBlock)
                return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                        && world.getBlockState(TARGET.above()).is(block)
                        && world.getBlockState(TARGET.above()).getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
            if (block instanceof EssenceWorktableBlock)
                return world.getBlockState(TARGET.above()).is(block) && world.getBlockEntity(TARGET.above()) == null;
            if (block instanceof CollectorAutocraftSpire)
                return world.getBlockState(TARGET.above()).is(block) && world.getBlockState(TARGET.above(2)).is(block)
                        && world.getBlockEntity(TARGET.above()) == null && world.getBlockEntity(TARGET.above(2)) == null;
            return true;
        }

        boolean removed(Level world) {
            if (!world.getBlockState(TARGET).isAir() || world.getBlockEntity(TARGET) != null || !setup.ready(world))
                return false;
            if (block instanceof CollectorWayfinderBlock) return wayfinderPartsMatch(world, false);
            if (block instanceof DoorBlock || block instanceof EssenceWorktableBlock || block instanceof CollectorAutocraftSpire)
                return world.getBlockState(TARGET.above()).isAir() && world.getBlockState(TARGET.above(2)).isAir()
                        && world.getBlockEntity(TARGET.above()) == null && world.getBlockEntity(TARGET.above(2)) == null;
            return true;
        }

        private boolean wayfinderPartsMatch(Level world, boolean placed) {
            for (int part = 0; part < CollectorWayfinderBlock.COMPACT; part++) {
                var state = world.getBlockState(TARGET.offset(part % 2, part / 4, part / 2 % 2));
                if (placed ? !state.is(block) || state.getValue(CollectorWayfinderBlock.PART) != part
                        : !state.isAir()) return false;
            }
            return true;
        }
    }

    enum Setup {
        FLOOR(TARGET.below(), Direction.UP, Blocks.DIRT),
        FARM(TARGET.below(), Direction.UP, Blocks.FARMLAND),
        WALL(TARGET.east(), Direction.WEST, Blocks.DIRT),
        CEILING(TARGET.above(), Direction.DOWN, Blocks.DIRT),
        WATER(TARGET.east(), Direction.WEST, Blocks.WATER);

        final BlockPos clicked;
        final Direction face;
        final Block floor;

        Setup(BlockPos clicked, Direction face, Block floor) {
            this.clicked = clicked;
            this.face = face;
            this.floor = floor;
        }

        static Setup forBlock(Block block) {
            if (block instanceof CropBlock) return FARM;
            if (block instanceof CeilingHangingSignBlock) return CEILING;
            return FLOOR;
        }

        boolean ready(Level world) {
            return world.getBlockState(TARGET.below()).is(floor)
                    && (clicked.equals(TARGET.below()) || world.getBlockState(clicked).is(Blocks.STONE));
        }

        BlockHitResult hit() {
            return new BlockHitResult(Vec3.atCenterOf(clicked).relative(face, .5), face, clicked, false);
        }
    }
}
