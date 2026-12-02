package com.mdk.cosmetic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.HangingSignItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.levelgen.feature.Feature;
import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.levelgen.feature.stateproviders.RuleBasedStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.CopyPropertiesProvider;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.item.component.BlockTransformers;
import net.minecraft.world.InteractionResult;
import net.minecraft.util.RandomSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import com.mdk.cosmetic.platform.ForgeSignBlocks;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import com.mdk.cosmetic.platform.RegistryEntry;
import com.mdk.cosmetic.platform.RegistryBatch;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class CollectorBotany {
    private static final String MOD_ID = "mdkcosmetic";
    private static final RegistryBatch<Block> BLOCKS = RegistryBatch.create(Registries.BLOCK, MOD_ID);
    private static final RegistryBatch<Item> ITEMS = RegistryBatch.create(Registries.ITEM, MOD_ID);
    private static final RegistryBatch<MapCodec<? extends Feature>> FEATURES = RegistryBatch.create(Registries.FEATURE_TYPE, MOD_ID);

    public static final List<String> FLOWER_IDS = List.of(
            "edelweiss", "moss_campion", "glacier_lily", "arctic_poppy", "fireweed", "blue_lupine",
            "purple_coneflower", "black_eyed_susan", "wild_bergamot", "blue_flax", "marsh_marigold",
            "cardinal_flower", "bog_rosemary", "water_lotus", "ghost_orchid", "jade_vine",
            "desert_globemallow", "desert_marigold", "evening_primrose", "fire_lily");
    private static final List<String> OVERWORLD_FLOWERS = FLOWER_IDS.stream().filter(id -> !id.equals("fire_lily")).toList();
    private static final net.minecraft.tags.TagKey<Block> SEED_GRASSES = seedSource("seed_grasses");
    private static final net.minecraft.tags.TagKey<Block> NETHER_SEED_PLANTS = seedSource("nether_seed_plants");

    private static net.minecraft.tags.TagKey<Block> seedSource(String id) {
        return net.minecraft.tags.TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(MOD_ID, id));
    }

    public static void wildSeedDrops(com.mdk.cosmetic.platform.ForgeGameplayEvents.BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof net.minecraft.server.level.ServerPlayer player) || player.isCreative()
                || event.getTool().canPerformAction(ToolActions.SHEARS_DIG)) return;
        var world = event.getLevel();
        boolean nether = world.dimension() == net.minecraft.world.level.Level.NETHER;
        if ((!nether && world.dimension() != net.minecraft.world.level.Level.OVERWORLD)
                || !event.getState().is(nether ? NETHER_SEED_PLANTS : SEED_GRASSES)
                || !world.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.BLOCK_DROPS)
                || world.getRandom().nextInt(100) != 0) return;
        String species = nether ? "fire_lily" : OVERWORLD_FLOWERS.get(world.getRandom().nextInt(OVERWORLD_FLOWERS.size()));
        var pos = event.getPos();
        var seed = new net.minecraft.world.entity.item.ItemEntity(world, pos.getX() + .5, pos.getY() + .5,
                pos.getZ() + .5, FLOWERS.get(species).seeds().get().getDefaultInstance());
        seed.setDefaultPickUpDelay();
        event.getDrops().add(seed);
        CollectorAdvancementEvents.award(player, "botany/wild_seed");
    }

    public static final List<String> WOOD_IDS = List.of(
            "silver_fir", "redwood", "black_mangrove", "baobab", "jacaranda", "ghaf", "tamarack",
            "stone_pine", "hornbeam", "paperbark");
    public static final int EDELWEISS_MIN_Y = 125;

    private static final Map<String, FlowerFamily> FLOWERS = new LinkedHashMap<>();
    private static final Map<String, WoodFamily> WOODS = new LinkedHashMap<>();

    static {
        FEATURES.register("wild_flower", () -> WildFlowerFeature.CODEC);
        FLOWER_IDS.forEach(CollectorBotany::registerFlower);
        WOOD_IDS.forEach(CollectorBotany::registerWood);
    }

    private CollectorBotany() {}

    public static void register(BusGroup bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        FEATURES.register(bus);
        net.minecraftforge.event.BuildCreativeModeTabContentsEvent.BUS.addListener(CollectorBotany::creativeTabs);
        net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent.getBus(bus).addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(CollectorBotany::registerSignBlocks));
    }

    public static void addFlowers(Consumer<ItemLike> output) {
        FLOWERS.values().forEach(flower -> {
            output.accept(flower.flowerItem().get());
            output.accept(flower.seeds().get());
        });
    }
    public static void addWoods(Consumer<ItemLike> output) {
        WOODS.values().forEach(wood -> wood.items().forEach(item -> output.accept(item.get())));
    }

    public static Map<String, Item> extractionSources() {
        Map<String, Item> sources = new LinkedHashMap<>();
        FLOWERS.forEach((id, flower) -> sources.put(id, flower.flowerItem().get()));
        WOODS.forEach((id, wood) -> sources.put(id, wood.items().getFirst().get()));
        return sources;
    }

    public static Optional<Item> seedsFor(Block block) {
        if (block instanceof WildFlower flower) {
            return Optional.of(FLOWERS.get(flower.species).seeds().get());
        }
        return Optional.empty();
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CreativeModeTabs.BUILDING_BLOCKS)) {
            WOODS.values().forEach(wood -> wood.items().subList(0, 13).forEach(item -> event.accept(item.get())));
        } else if (event.getTabKey().equals(CreativeModeTabs.NATURAL_BLOCKS)) {
            FLOWERS.values().forEach(flower -> {
                event.accept(flower.flowerItem().get());
                event.accept(flower.seeds().get());
            });
            WOODS.values().forEach(wood -> {
                event.accept(wood.items().get(0).get());
                event.accept(wood.items().get(13).get());
                event.accept(wood.items().get(14).get());
            });
        } else if (event.getTabKey().equals(CreativeModeTabs.FUNCTIONAL_BLOCKS)) {
            WOODS.values().forEach(wood -> wood.items().subList(15, 17).forEach(item -> event.accept(item.get())));
        }
    }

    private static void registerSignBlocks() {
        for (WoodFamily wood : WOODS.values()) {
            ForgeSignBlocks.allow(net.minecraft.world.level.block.entity.BlockEntityTypes.SIGN, wood.sign().get(), wood.wallSign().get());
            ForgeSignBlocks.allow(net.minecraft.world.level.block.entity.BlockEntityTypes.HANGING_SIGN, wood.hangingSign().get(), wood.wallHangingSign().get());
        }
        var strippedState = RuleBasedStateProvider.builder();
        for (WoodFamily wood : WOODS.values()) {
            strippedState.ifTrueThenProvide(BlockPredicate.matchesBlocks(wood.log().get()),
                    new CopyPropertiesProvider(wood.strippedLog().get()));
            strippedState.ifTrueThenProvide(BlockPredicate.matchesBlocks(wood.bark().get()),
                    new CopyPropertiesProvider(wood.strippedWood().get()));
        }
        var strip = new BlockTransformer(List.of(BlockTransformer.BlockTransformData
                .builder(strippedState.build()).sound(SoundEvents.AXE_STRIP).build()));
        net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock.BUS.addListener(
                (java.util.function.Predicate<net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock>) event -> {
                    var player = event.getEntity();
                    var hand = event.getHand();
                    var axe = player.getItemInHand(hand).get(DataComponents.BLOCK_TRANSFORMER);
                    if (player.isSpectator() || axe == null || !axe.is(BlockTransformers.AXE)) return false;
                    var result = strip.transformBlock(new UseOnContext(player, hand, event.getHitVec()));
                    if (!result.consumesAction()) return false;
                    event.setCancellationResult(result);
                    return true;
                });
    }

    private static void registerFlower(String species) {
        String flowerId = species + "_flower";
        var crop = BLOCKS.register(species + "_crop", () -> new FlowerCrop(species));
        var flower = BLOCKS.register(flowerId, () -> new WildFlower(species));
        var flowerItem = ITEMS.register(flowerId, () -> species.equals("water_lotus")
                ? new net.minecraft.world.item.PlaceOnWaterBlockItem(flower.get(), new Item.Properties())
                : new BlockItem(flower.get(), new Item.Properties()));
        var seeds = ITEMS.register(species + "_seeds", () -> new BlockItem(crop.get(), new Item.Properties()));
        FLOWERS.put(species, new FlowerFamily(flowerItem, seeds));
    }

    private static void registerWood(String species) {
        List<Supplier<? extends Item>> items = new ArrayList<>();
        var strippedLog = BLOCKS.register("stripped_" + species + "_log",
                () -> new RotatedPillarBlock(Properties.ofLegacyCopy(Blocks.STRIPPED_OAK_LOG)));
        var strippedWood = BLOCKS.register("stripped_" + species + "_wood",
                () -> new RotatedPillarBlock(Properties.ofLegacyCopy(Blocks.STRIPPED_OAK_WOOD)));
        var log = woodBlock(items, species + "_log", () -> new RotatedPillarBlock(Properties.ofLegacyCopy(Blocks.OAK_LOG)));
        var bark = woodBlock(items, species + "_wood", () -> new RotatedPillarBlock(Properties.ofLegacyCopy(Blocks.OAK_WOOD)));
        items.add(blockItem("stripped_" + species + "_log", strippedLog));
        items.add(blockItem("stripped_" + species + "_wood", strippedWood));
        var planks = woodBlock(items, species + "_planks", () -> new Block(Properties.ofLegacyCopy(Blocks.OAK_PLANKS)));
        woodBlock(items, species + "_stairs", () -> new StairBlock(planks.get().defaultBlockState(), Properties.ofLegacyCopy(Blocks.OAK_STAIRS)));
        woodBlock(items, species + "_slab", () -> new SlabBlock(Properties.ofLegacyCopy(Blocks.OAK_SLAB)));
        woodBlock(items, species + "_fence", () -> new FenceBlock(Properties.ofLegacyCopy(Blocks.OAK_FENCE)));
        WoodType type = WoodType.register(new WoodType(MOD_ID + ":" + species, BlockSetType.OAK));
        woodBlock(items, species + "_fence_gate", () -> new FenceGateBlock(type, Properties.ofLegacyCopy(Blocks.OAK_FENCE_GATE)));
        woodBlock(items, species + "_door", () -> new DoorBlock(type.setType(), Properties.ofLegacyCopy(Blocks.OAK_DOOR)));
        woodBlock(items, species + "_trapdoor", () -> new TrapDoorBlock(type.setType(), Properties.ofLegacyCopy(Blocks.OAK_TRAPDOOR)));
        woodBlock(items, species + "_button", () -> new ButtonBlock(type.setType(), 30, Properties.ofLegacyCopy(Blocks.OAK_BUTTON)));
        woodBlock(items, species + "_pressure_plate", () -> new PressurePlateBlock(type.setType(), Properties.ofLegacyCopy(Blocks.OAK_PRESSURE_PLATE)));
        woodBlock(items, species + "_leaves", () -> new net.minecraft.world.level.block.TintedParticleLeavesBlock(0.01f, Properties.ofLegacyCopy(Blocks.OAK_LEAVES)));
        ResourceKey<Feature> tree = ResourceKey.create(Registries.FEATURE, id(species + "_tree"));
        WeightedList<ResourceKey<Feature>> giant = species.equals("redwood") || species.equals("baobab")
                ? WeightedList.of(ResourceKey.create(Registries.FEATURE, id(species + "_giant_tree")))
                : WeightedList.of();
        woodBlock(items, species + "_sapling", () -> new SaplingBlock(new TreeGrower(MOD_ID + ":" + species,
                WeightedList.of(tree), giant, WeightedList.of(), tree), Properties.ofLegacyCopy(Blocks.OAK_SAPLING)));

        // Wall variants share the standing item and are exported separately for block states.
        var sign = BLOCKS.register(species + "_sign", () -> new StandingSignBlock(type, Properties.ofLegacyCopy(Blocks.OAK_SIGN)));
        var wallSign = BLOCKS.register(species + "_wall_sign", () -> new WallSignBlock(type, Properties.ofLegacyCopy(Blocks.OAK_WALL_SIGN)));
        var hangingSign = BLOCKS.register(species + "_hanging_sign", () -> new CeilingHangingSignBlock(type, Properties.ofLegacyCopy(Blocks.OAK_HANGING_SIGN)));
        var wallHanging = BLOCKS.register(species + "_wall_hanging_sign", () -> new WallHangingSignBlock(type, Properties.ofLegacyCopy(Blocks.OAK_WALL_HANGING_SIGN)));
        items.add(ITEMS.register(species + "_sign", () -> new StandingAndWallBlockItem(sign.get(), wallSign.get(), Direction.DOWN, new Item.Properties().stacksTo(16))));
        items.add(ITEMS.register(species + "_hanging_sign", () -> new HangingSignItem(hangingSign.get(), wallHanging.get(), new Item.Properties().stacksTo(16))));
        WOODS.put(species, new WoodFamily(List.copyOf(items), sign, wallSign, hangingSign, wallHanging, log, strippedLog, bark, strippedWood));
    }

    private static <T extends Block> RegistryEntry<Block, T> woodBlock(List<Supplier<? extends Item>> items,
                                                                        String path, Supplier<T> factory) {
        var block = BLOCKS.register(path, factory);
        items.add(blockItem(path, block));
        return block;
    }

    private static Supplier<? extends Item> blockItem(String path, Supplier<? extends Block> block) {
        return ITEMS.register(path, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    private record FlowerFamily(Supplier<? extends Item> flowerItem, Supplier<? extends Item> seeds) {}

    private record WoodFamily(List<Supplier<? extends Item>> items, Supplier<? extends Block> sign,
                              Supplier<? extends Block> wallSign, Supplier<? extends Block> hangingSign,
                              Supplier<? extends Block> wallHangingSign, Supplier<? extends Block> log,
                              Supplier<? extends Block> strippedLog, Supplier<? extends Block> bark,
                              Supplier<? extends Block> strippedWood) {}

    private static final class FlowerCrop extends CropBlock {
        private final String species;

        private FlowerCrop(String species) {
            super(Properties.ofLegacyCopy(Blocks.WHEAT));
            this.species = species;
        }

        @Override
        protected ItemLike getBaseSeedId() {
            return FLOWERS.get(species).seeds().get();
        }
    }

    private static final class WildFlower extends FlowerBlock {
        private final String species;

        private WildFlower(String species) {
            super(SuspiciousStewEffects.EMPTY, Properties.ofLegacyCopy(species.equals("water_lotus") ? Blocks.LILY_PAD : Blocks.POPPY).noCollision());
            this.species = species;
        }

        @Override
        protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
                net.minecraft.world.phys.shapes.CollisionContext context) {
            if (species.equals("water_lotus")) return LOTUS_OUTLINE;
            return super.getShape(state, level, pos, context);
        }
        private static final net.minecraft.world.phys.shapes.VoxelShape LOTUS_OUTLINE = Block.box(1, 0, 1, 15, 4, 15);

        @Override
        protected boolean mayPlaceOn(BlockState ground, BlockGetter level, BlockPos pos) {
            if (species.equals("water_lotus")) return ground.is(Blocks.WATER) && ground.getFluidState().isSource();
            return super.mayPlaceOn(ground, level, pos) || switch (species) {
                case "edelweiss", "moss_campion", "glacier_lily", "arctic_poppy" ->
                        ground.is(Blocks.SNOW_BLOCK) || ground.is(Blocks.STONE) || ground.is(Blocks.GRAVEL);
                case "bog_rosemary", "marsh_marigold", "cardinal_flower", "ghost_orchid" ->
                        ground.is(Blocks.MUD) || ground.is(Blocks.CLAY) || ground.is(Blocks.SAND);
                case "desert_globemallow", "desert_marigold", "evening_primrose" ->
                        ground.is(Blocks.SAND) || ground.is(Blocks.RED_SAND) || ground.is(Blocks.TERRACOTTA);
                case "fire_lily" -> ground.is(Blocks.BLACKSTONE) || ground.is(Blocks.POLISHED_BLACKSTONE)
                        || ground.is(Blocks.POLISHED_BLACKSTONE_BRICKS) || ground.is(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS)
                        || ground.is(Blocks.GILDED_BLACKSTONE);
                default -> false;
            };
        }
    }

    private record WildFlowerFeature(BlockState state) implements Feature {
        private static final MapCodec<WildFlowerFeature> CODEC = BlockState.CODEC.fieldOf("state")
                .xmap(WildFlowerFeature::new, WildFlowerFeature::state);

        @Override
        public MapCodec<WildFlowerFeature> codec() {
            return CODEC;
        }

        @Override
        public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
            if (!(state.getBlock() instanceof WildFlower flower)) {
                return false;
            }
            return flower.species.equals("fire_lily")
                    ? placeInBastion(level, origin, random)
                    : placePatch(level, origin, random, flower.species);
        }

        private boolean placePatch(WorldGenLevel level, BlockPos origin, RandomSource random, String species) {
            if (species.equals("edelweiss") && origin.getY() < EDELWEISS_MIN_Y) {
                return false;
            }
            boolean placed = false;
            for (int i = 0; i < 28; i++) {
                BlockPos candidate = origin.offset(random.nextInt(9) - 4,
                        random.nextInt(5) - 2, random.nextInt(9) - 4);
                int searchBelow = species.equals("ghost_orchid") ? 12 : 1;
                for (int depth = 0; depth < searchBelow; depth++) {
                    BlockPos position = candidate.below(depth);
                    if (level.ensureCanWrite(position) && level.isEmptyBlock(position)
                            && state.canSurvive(level, position) && suitableHabitat(level, position, species)) {
                        setBlock(level, position, state);
                        placed = true;
                        break;
                    }
                }
            }
            return placed;
        }

        private boolean suitableHabitat(WorldGenLevel level, BlockPos candidate, String species) {
            if (species.equals("edelweiss")) {
                return candidate.getY() >= EDELWEISS_MIN_Y;
            }
            if (species.equals("water_lotus")) {
                return level.getFluidState(candidate.below()).is(FluidTags.WATER);
            }
            if (species.equals("marsh_marigold") || species.equals("cardinal_flower")) {
                for (var direction : Direction.Plane.HORIZONTAL) {
                    if (level.getFluidState(candidate.relative(direction).below()).is(FluidTags.WATER)) {
                        return true;
                    }
                }
                return false;
            }
            if (species.equals("ghost_orchid")) {
                for (int height = 2; height <= 10; height++) {
                    if (level.getBlockState(candidate.above(height)).is(BlockTags.LEAVES)) {
                        return true;
                    }
                }
                return false;
            }
            return true;
        }

        private boolean placeInBastion(WorldGenLevel level, BlockPos origin, RandomSource random) {
            if (!(level instanceof WorldGenRegion region)) {
                return false;
            }
            var structures = region.getLevel().structureManager().forWorldGenRegion(region);
            var bastion = region.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(BuiltinStructures.BASTION_REMNANT).map(net.minecraft.core.Holder.Reference::value).orElse(null);
            if (bastion == null) {
                return false;
            }
            var starts = structures.startsForStructure(SectionPos.blockToSectionCoord(origin.getX()), SectionPos.blockToSectionCoord(origin.getZ()), bastion);
            int flowers = 0;
            for (var start : starts) {
                for (var piece : start.getPieces()) {
                    var bounds = piece.getBoundingBox();
                    int minX = Math.max(bounds.minX(), region.getCenter().getMinBlockX());
                    int maxX = Math.min(bounds.maxX(), region.getCenter().getMaxBlockX());
                    int minZ = Math.max(bounds.minZ(), region.getCenter().getMinBlockZ());
                    int maxZ = Math.min(bounds.maxZ(), region.getCenter().getMaxBlockZ());
                    if (minX > maxX || minZ > maxZ) {
                        continue;
                    }
                    for (int sample = 0; sample < 8; sample++) {
                        int x = minX + random.nextInt(maxX - minX + 1);
                        int z = minZ + random.nextInt(maxZ - minZ + 1);
                        for (int y = bounds.maxY(); y > bounds.minY(); y--) {
                            BlockPos pos = new BlockPos(x, y, z);
                            if (region.isEmptyBlock(pos) && state.canSurvive(region, pos)) {
                                setBlock(region, pos, state);
                                if (++flowers >= 2) {
                                    return true;
                                }
                                break;
                            }
                        }
                    }
                }
            }
            return flowers > 0;
        }
    }
}
