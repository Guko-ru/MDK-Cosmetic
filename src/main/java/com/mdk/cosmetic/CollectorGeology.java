package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.items.wrapper.SidedInvWrapper;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CollectorGeology {
    public static final String GENERATOR_ID = "collector_geology_generator";
    public static final String COMPRESSOR_ID = "collector_ore_compressor";
    public static final String CRUSHER_ID = "collector_ore_crusher";
    public static final String CASING_ID = "collector_geology_casing";
    private static final DeferredRegister<Block> BLOCKS = com.mdk.cosmetic.platform.ContextualRegistrations.create(Registries.BLOCK, MDKCosmetic.MOD_ID);
    private static final DeferredRegister<Item> ITEMS = com.mdk.cosmetic.platform.ContextualRegistrations.create(Registries.ITEM, MDKCosmetic.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MDKCosmetic.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MDKCosmetic.MOD_ID);

    public enum Ore {
        MALACHITE("malachite", 1, 5, "overworld", 0, 96, 7),
        SPHALERITE("sphalerite", 1, 6, "overworld", 8, 72, 5),
        CASSITERITE("cassiterite", 2, 6, "overworld", -28, 46, 4),
        CINNABAR("cinnabar", 2, 7, "overworld", -32, 24, 4),
        WOLFRAMITE("wolframite", 3, 8, "overworld", -60, -12, -2),
        NETHER_PYRITE("nether_pyrite", 4, 9, "nether", 18, 92, -2),
        ASTRAL_BERYL("astral_beryl", 5, 10, "overworld", -62, -35, -5),
        VOID_OPAL("void_opal", 5, 10, "end", 28, 76, -4);

        public final String id, dimension;
        public final int tier, generatorLevel, minY, maxY, attempts;

        Ore(String id, int tier, int generatorLevel, String dimension, int minY, int maxY, int attempts) {
            this.id = id;
            this.tier = tier;
            this.generatorLevel = generatorLevel;
            this.dimension = dimension;
            this.minY = minY;
            this.maxY = maxY;
            this.attempts = attempts;
        }

        public String liquid() { return "mineral_" + id; }
        public Block block() { return ORES.get(this).get(); }
        public Item raw() { return RAW.get(this).get(); }
    }

    /** Entries are appended: existing worlds store the selected recipe by its ordinal. */
    public enum Stone {
        COBBLESTONE(1, Items.AIR, () -> Blocks.COBBLESTONE), STONE(1, Blocks.STONE),
        DIORITE(2, Blocks.DIORITE), GRANITE(2, Blocks.GRANITE), ANDESITE(2, Blocks.ANDESITE),
        GRAVEL(3, Blocks.GRAVEL), DEEPSLATE(3, Blocks.DEEPSLATE), TUFF(4, Blocks.TUFF), CALCITE(5, Blocks.CALCITE),
        IRON_ORE(5, Items.CALCITE, () -> Blocks.IRON_ORE),
        MALACHITE(Ore.MALACHITE), SPHALERITE(Ore.SPHALERITE), CASSITERITE(Ore.CASSITERITE),
        CINNABAR(Ore.CINNABAR), WOLFRAMITE(Ore.WOLFRAMITE), NETHER_PYRITE(Ore.NETHER_PYRITE),
        VOID_OPAL(Ore.VOID_OPAL), ASTRAL_BERYL(Ore.ASTRAL_BERYL);

        public final int tier;
        public final Item input;
        private final Supplier<Block> output;
        private static final Stone[] RECIPES = values();
        private static final java.util.Set<Item> FEEDSTOCK = java.util.Arrays.stream(RECIPES)
                .filter(Stone::needsInput).map(recipe -> recipe.input).collect(java.util.stream.Collectors.toUnmodifiableSet());

        static Stone at(int selection) { return RECIPES[selection]; }
        static int count() { return RECIPES.length; }

        Stone(int tier, Item input, Supplier<Block> output) {
            this.tier = tier;
            this.input = input;
            this.output = output;
        }
        Stone(int tier, Block output) { this(tier, Items.COBBLESTONE, () -> output); }
        Stone(Ore ore) { this(ore.generatorLevel, Items.IRON_ORE, ore::block); }

        public Block output() { return output.get(); }
        public boolean needsInput() { return input != Items.AIR; }
        public static boolean accepts(ItemStack stack) {
            return !stack.isEmpty() && FEEDSTOCK.contains(stack.getItem());
        }
        public Item bonus() {
            return switch (this) {
                case GRAVEL -> Items.FLINT;
                case DEEPSLATE -> SLATE_FLAKE.get();
                case TUFF -> Items.COAL;
                case CALCITE -> SULFUR_NODULE.get();
                default -> Items.AIR;
            };
        }
        public int bonusChance() {
            return switch (this) {
                case GRAVEL -> 12;
                case DEEPSLATE -> 8;
                case TUFF -> 6;
                case CALCITE -> 5;
                default -> 0;
            };
        }
    }

    private static final Map<Ore, DeferredHolder<Block, Block>> ORES = new EnumMap<>(Ore.class);
    private static final Map<Ore, DeferredHolder<Item, Item>> RAW = new EnumMap<>(Ore.class);
    private static final List<DeferredHolder<Item, BlockItem>> ORE_ITEMS = new ArrayList<>();
    public static final DeferredHolder<Item, Item> SLATE_FLAKE = ITEMS.register("slate_flake", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> SULFUR_NODULE = ITEMS.register("sulfur_nodule", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Block, Block> CASING = BLOCKS.register(CASING_ID, Casing::new);
    public static final DeferredHolder<Block, Block> GENERATOR = BLOCKS.register(GENERATOR_ID, Controller::new);
    public static final DeferredHolder<Block, Block> COMPRESSOR = BLOCKS.register(COMPRESSOR_ID, Controller::new);
    public static final DeferredHolder<Block, Block> CRUSHER = BLOCKS.register(CRUSHER_ID, Controller::new);
    public static final DeferredHolder<Item, BlockItem> CRUSHER_ITEM = blockItem(CRUSHER_ID, CRUSHER);
    public static final DeferredHolder<Item, BlockItem> CASING_ITEM = blockItem(CASING_ID, CASING);
    public static final DeferredHolder<Item, BlockItem> GENERATOR_ITEM = blockItem(GENERATOR_ID, GENERATOR);
    public static final DeferredHolder<Item, BlockItem> COMPRESSOR_ITEM = blockItem(COMPRESSOR_ID, COMPRESSOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CollectorGeologyBlockEntity>> ENTITY = ENTITIES.register(
            "collector_geology", () -> new BlockEntityType<>(CollectorGeologyBlockEntity::new, GENERATOR.get(), COMPRESSOR.get(), CRUSHER.get()));
    public static final DeferredHolder<MenuType<?>, MenuType<CollectorGeologyMenu>> MENU = MENUS.register("collector_geology",
            () -> new MenuType<>(CollectorGeologyMenu::new, FeatureFlags.DEFAULT_FLAGS));

    static {
        for (var ore : Ore.values()) {
            String id = ore.id + "_ore";
            var block = BLOCKS.<Block>register(id, () -> new OreBlock(ore));
            ORES.put(ore, block);
            ORE_ITEMS.add(blockItem(id, block));
            RAW.put(ore, ITEMS.register("raw_" + ore.id, () -> new Item(new Item.Properties())));
        }
    }

    private CollectorGeology() {}

    private static DeferredHolder<Item, BlockItem> blockItem(String id, DeferredHolder<Block, Block> block) {
        return ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        bus.addListener(CollectorGeology::capabilities);
    }

    static void creativeMachines(java.util.function.Consumer<net.minecraft.world.level.ItemLike> output) {
        output.accept(GENERATOR_ITEM.get());
        output.accept(COMPRESSOR_ITEM.get());
        output.accept(CRUSHER_ITEM.get());
        output.accept(CASING_ITEM.get());
    }

    static void creativeMinerals(java.util.function.Consumer<net.minecraft.world.level.ItemLike> output) {
        output.accept(SLATE_FLAKE.get());
        output.accept(SULFUR_NODULE.get());
        RAW.values().forEach(item -> output.accept(item.get()));
    }

    static void creativeOres(java.util.function.Consumer<net.minecraft.world.level.ItemLike> output) {
        ORE_ITEMS.forEach(item -> output.accept(item.get()));
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ENTITY.get(),
                (machine, side) -> side == null ? new InvWrapper(machine) : new SidedInvWrapper(machine, side));
    }

    public static Component label(String key, Object... args) {
        return Component.translatable("geology.mdkcosmetic." + key, args);
    }

    static List<ItemStack> findTemplates() { return CompressorInputs.FINDS; }

    public static String liquidFor(ItemStack input) {
        return input.isEmpty() ? null : CompressorInputs.BY_ITEM.get(input.getItem());
    }

    public static Map<Item, String> compressorInputs() { return CompressorInputs.BY_ITEM; }

    private static final class CompressorInputs {
        private static final List<ItemStack> FINDS = List.of(new ItemStack(Items.FLINT), new ItemStack(Items.COAL),
                new ItemStack(SLATE_FLAKE.get()), new ItemStack(SULFUR_NODULE.get()));
        private static final Map<Item, String> BY_ITEM = create();
        private static Map<Item, String> create() {
            Map<Item, String> inputs = new HashMap<>();
            for (var ore : Ore.values()) {
                inputs.put(ore.raw(), ore.liquid());
                inputs.put(ore.block().asItem(), ore.liquid());
            }
            inputs.put(SLATE_FLAKE.get(), "mineral_silicate");
            inputs.put(Items.FLINT, "mineral_silicate");
            inputs.put(Items.COAL, "mineral_carbonic");
            inputs.put(Items.COAL_ORE, "mineral_carbonic");
            inputs.put(Items.DEEPSLATE_COAL_ORE, "mineral_carbonic");
            inputs.put(SULFUR_NODULE.get(), Ore.CINNABAR.liquid());
            return Map.copyOf(inputs);
        }
    }

    private static BlockBehaviour.Properties properties(SoundType sound) {
        return BlockBehaviour.Properties.of().strength(3.5F, 12F).sound(sound).requiresCorrectToolForDrops();
    }

    static CollectorGeologyBlockEntity at(ServerLevel level, BlockPos part) {
        if (!level.hasChunkAt(part)) return null;
        if (level.getBlockEntity(part) instanceof CollectorGeologyBlockEntity machine) return machine;
        if (!level.getBlockState(part).is(CASING.get())) return null;
        for (var cursor : BlockPos.betweenClosed(part.offset(-2, -1, -2), part.offset(2, 1, 2))) {
            if (level.hasChunkAt(cursor) && level.getBlockEntity(cursor) instanceof CollectorGeologyBlockEntity machine
                    && machine.contains(part) && machine.formed(level)) return machine;
        }
        return null;
    }

    private static void open(Level level, BlockPos pos, Player player) {
        if (level instanceof ServerLevel server && player instanceof ServerPlayer actor && actor.mayInteract(server, pos)) {
            var machine = at(server, pos);
            if (machine == null) actor.displayClientMessage(label("status.2"), true);
            else if (machine.canConfigure(actor)) {
                machine.claim(actor);
                actor.openMenu(machine);
            } else CollectorMemoryAccess.denied(actor);
        }
    }

    private static final class Casing extends CollectorMachineAssembly.CasingBlock {
        Casing() { super(CollectorGeology.properties(SoundType.METAL)); }

        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            open(level, pos, player);
            return (level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);
        }
    }

    private static final class Controller extends Block implements EntityBlock {
        Controller() {
            super(CollectorGeology.properties(SoundType.METAL).noOcclusion().dynamicShape()
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 9 : 0));
            registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                    .setValue(BlockStateProperties.LIT, false).setValue(CollectorMachineAssembly.ASSEMBLED, false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> states) {
            states.add(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.LIT, CollectorMachineAssembly.ASSEMBLED);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING, rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return CollectorMachineAssembly.shape(state);
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new CollectorGeologyBlockEntity(pos, state); }

        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return level.isClientSide || type != ENTITY.get() ? null
                    : (world, pos, current, entity) -> ((CollectorGeologyBlockEntity) entity).tick((ServerLevel) world);
        }

        @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
            if (placer instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof CollectorGeologyBlockEntity machine)
                machine.claim(player);
        }

        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            open(level, pos, player);
            return (level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);
        }

        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
            if (!next.is(this) && level instanceof ServerLevel server && !CollectorShipWorld.moving()) {
                CollectorMachineAssembly.clearCasings(server, pos, state, CollectorMachineAssembly.controller(state));
                if (level.getBlockEntity(pos) instanceof CollectorGeologyBlockEntity machine) {
                    Containers.dropContents(level, pos, machine);
                    machine.dropQueued(server, pos);
                }
            }
            super.onRemove(state, level, pos, next, moved);
        }
    }

    private static final class OreBlock extends Block {
        private final Ore ore;
        OreBlock(Ore ore) {
            super(CollectorGeology.properties(ore.dimension.equals("nether") ? SoundType.NETHERRACK : SoundType.STONE));
            this.ore = ore;
        }

        @Override public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            if (ore.tier == 5 && !player.getAbilities().instabuild
                    && !player.getMainHandItem().is(MDKCosmetic.COLLECTOR_PICKAXE.get())) return 0;
            return super.getDestroyProgress(state, player, level, pos);
        }
    }
}
