package com.mdk.cosmetic;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import com.mdk.cosmetic.platform.FabricLifecycle;
import com.mdk.cosmetic.platform.RegistryEntry;
import com.mdk.cosmetic.platform.RegistryBatch;

public final class CollectorEssenceIndustry {
    private static final RegistryBatch<Block> BLOCKS = RegistryBatch.create(Registries.BLOCK, MDKCosmetic.MOD_ID);
    private static final RegistryBatch<Item> ITEMS = RegistryBatch.create(Registries.ITEM, MDKCosmetic.MOD_ID);
    private static final RegistryBatch<BlockEntityType<?>> ENTITIES = RegistryBatch.create(Registries.BLOCK_ENTITY_TYPE, MDKCosmetic.MOD_ID);
    private static final RegistryBatch<MenuType<?>> MENUS = RegistryBatch.create(Registries.MENU, MDKCosmetic.MOD_ID);
    public static final String TANK_ID = "collector_essence_tank";
    private static final String TANK_GLASS_ID = "collector_essence_tank_glass";
    public static final String PIPE_ID = "collector_essence_pipe";
    public static final String CASING_ID = "collector_extract_casing";
    public static final String EXTRACTOR_ID = "collector_extractor";
    public static final String VESSEL_ID = "collector_sealed_essence";
    public static final String PLANT_PRESS_ID = "collector_plant_press", WOOD_PRESS_ID = "collector_wood_press";
    public static final String PLANT_CASING_ID = "collector_plant_press_casing", WOOD_CASING_ID = "collector_wood_press_casing";
    public static final BooleanProperty PRESS_ACTIVE = BooleanProperty.create("active");
    public static final RegistryEntry<Block, Block> PLANT_PRESS = BLOCKS.register(PLANT_PRESS_ID, () -> new PressBlock(CollectorMachineAssembly.Kind.PLANT));
    public static final RegistryEntry<Block, Block> WOOD_PRESS = BLOCKS.register(WOOD_PRESS_ID, () -> new PressBlock(CollectorMachineAssembly.Kind.TIMBER));
    public static final RegistryEntry<Block, Block> PLANT_PRESS_CASING = BLOCKS.register(PLANT_CASING_ID, () -> new PressCasing(CollectorMachineAssembly.Kind.PLANT));
    public static final RegistryEntry<Block, Block> WOOD_PRESS_CASING = BLOCKS.register(WOOD_CASING_ID, () -> new PressCasing(CollectorMachineAssembly.Kind.TIMBER));
    public static final RegistryEntry<Item, BlockItem> PLANT_PRESS_ITEM = blockItem(PLANT_PRESS_ID, PLANT_PRESS);
    public static final RegistryEntry<Item, BlockItem> WOOD_PRESS_ITEM = blockItem(WOOD_PRESS_ID, WOOD_PRESS);
    public static final RegistryEntry<Item, BlockItem> PLANT_PRESS_CASING_ITEM = blockItem(PLANT_CASING_ID, PLANT_PRESS_CASING);
    public static final RegistryEntry<Item, BlockItem> WOOD_PRESS_CASING_ITEM = blockItem(WOOD_CASING_ID, WOOD_PRESS_CASING);
    public static final RegistryEntry<BlockEntityType<?>, BlockEntityType<CollectorLiquidProcessor>> PROCESSOR_BE = ENTITIES.register(
            "collector_liquid_press", () -> net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.create(CollectorLiquidProcessor::new, PLANT_PRESS.get(), WOOD_PRESS.get()).build());
    public static final RegistryEntry<MenuType<?>, MenuType<CollectorLiquidProcessorMenu>> PROCESSOR_MENU = MENUS.register(
            "collector_liquid_press", () -> new MenuType<>(CollectorLiquidProcessorMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final RegistryEntry<Block, Block> TANK = BLOCKS.register(TANK_ID, TankBlock::new);
    static final RegistryEntry<Block, Block> TANK_GLASS = BLOCKS.register(TANK_GLASS_ID, TankGlassBlock::new);
    static final BooleanProperty TANK_FORMED = BooleanProperty.create("formed");
    static final BooleanProperty ROOF_CORE = BooleanProperty.create("roof_core");
    static final BooleanProperty EXTRACTOR_FORMED = BooleanProperty.create("formed");
    public static final RegistryEntry<Block, Block> PIPE = BLOCKS.register(PIPE_ID, PipeBlock::new);
    public static final RegistryEntry<Block, Block> CASING = BLOCKS.register(CASING_ID, CasingBlock::new);
    public static final IntegerProperty CHAMBER_CELL = IntegerProperty.create("chamber_cell", 0, 125);
    public static final RegistryEntry<Block, Block> EXTRACTOR = BLOCKS.register(EXTRACTOR_ID, ExtractorBlock::new);
    public static final RegistryEntry<Item, BlockItem> TANK_ITEM = blockItem(TANK_ID, TANK);
    public static final RegistryEntry<Item, BlockItem> PIPE_ITEM = blockItem(PIPE_ID, PIPE);
    public static final RegistryEntry<Item, BlockItem> CASING_ITEM = blockItem(CASING_ID, CASING);
    public static final RegistryEntry<Item, BlockItem> EXTRACTOR_ITEM = blockItem(EXTRACTOR_ID, EXTRACTOR);
    public static final RegistryEntry<Item, Item> VESSEL = ITEMS.register(VESSEL_ID, () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryEntry<BlockEntityType<?>, BlockEntityType<CollectorEssenceTank>> TANK_BE =
            ENTITIES.register(TANK_ID, () -> net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.create(CollectorEssenceTank::new, TANK.get()).build());
    public static final RegistryEntry<BlockEntityType<?>, BlockEntityType<CollectorEssencePipe>> PIPE_BE =
            ENTITIES.register(PIPE_ID, () -> net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.create(CollectorEssencePipe::new, PIPE.get()).build());
    public static final RegistryEntry<BlockEntityType<?>, BlockEntityType<CollectorExtractor>> EXTRACTOR_BE =
            ENTITIES.register(EXTRACTOR_ID, () -> net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.create(CollectorExtractor::new, EXTRACTOR.get()).build());
    public static final RegistryEntry<MenuType<?>, MenuType<CollectorExtractorMenu>> MENU =
            MENUS.register(EXTRACTOR_ID, () -> new MenuType<>(CollectorExtractorMenu::new, FeatureFlags.DEFAULT_FLAGS));
    private static final Map<String, RegistryEntry<Item, Item>> BUCKETS = new LinkedHashMap<>();
    private static final Map<String, RegistryEntry<Item, Item>> SOLIDS = new LinkedHashMap<>();

    static {
        for (var liquid : CollectorExtractCatalog.LIQUIDS) {
            BUCKETS.put(liquid.id(), ITEMS.register("essence_bucket_" + liquid.id(), () -> new EssenceBucket(liquid)));
        }
        for (var blend : CollectorExtractCatalog.BLENDS) {
            SOLIDS.put(blend.solid(), ITEMS.register("element_" + blend.solid(), () -> new Item(new Item.Properties())));
        }
    }

    static void register(FabricLifecycle bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        bus.addListener((com.mdk.cosmetic.platform.LifecycleEvents.FMLCommonSetupEvent event) -> registerStorage());
    }
    private static void registerStorage() {
        net.fabricmc.fabric.api.transfer.v1.item.ItemStorage.SIDED.registerForBlockEntity(
                (entity, side) -> net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage.of(entity,
                        side == null ? Direction.NORTH : side), EXTRACTOR_BE.get());
        net.fabricmc.fabric.api.transfer.v1.item.ItemStorage.SIDED.registerForBlockEntity(
                (entity, side) -> net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage.of(entity,
                        side == null ? Direction.NORTH : side), PROCESSOR_BE.get());
    }

    static void creativeMachines(Consumer<ItemLike> output) {
        for (var item : java.util.List.of(EXTRACTOR_ITEM, CASING_ITEM, TANK_ITEM, PIPE_ITEM)) output.accept(item.get());
        for (var item : java.util.List.of(PLANT_PRESS_ITEM, PLANT_PRESS_CASING_ITEM, WOOD_PRESS_ITEM, WOOD_PRESS_CASING_ITEM)) output.accept(item.get());
    }
    static void creativeElements(Consumer<ItemLike> output) {
        SOLIDS.values().forEach(item -> output.accept(item.get()));
    }
    static void creativeBuckets(Consumer<ItemLike> output) {
        BUCKETS.values().forEach(item -> output.accept(item.get()));
    }

    public static Item bucket(String id) { return BUCKETS.get(id).get(); }
    public static Item element(String id) { return SOLIDS.get(id).get(); }
    public static boolean connects(BlockState state) {
        return isTankPart(state) || state.is(PIPE.get()) || state.is(CASING.get()) || state.is(EXTRACTOR.get())
                || state.is(PLANT_PRESS.get()) || state.is(WOOD_PRESS.get())
                || state.is(PLANT_PRESS_CASING.get()) || state.is(WOOD_PRESS_CASING.get())
                || state.is(CollectorGeology.CASING.get()) || state.is(CollectorGeology.GENERATOR.get())
                || state.is(CollectorGeology.COMPRESSOR.get()) || state.is(CollectorGeology.CRUSHER.get());
    }
    public static boolean isTankPart(BlockState state) { return state.is(TANK.get()) || state.is(TANK_GLASS.get()); }
    public static boolean insetTankWall(BlockState state, Direction approach) {
        return state.is(TANK_GLASS.get()) || approach.getAxis().isHorizontal()
                && state.is(TANK.get()) && state.getValue(TANK_FORMED);
    }
    static BlockPos casingOwner(BlockState casing, BlockPos pos) {
        int value = casing.getValue(CHAMBER_CELL) - 1;
        if (value < 0) return null;
        return pos.offset(2 - value % 5, -value / 25, 2 - value / 5 % 5);
    }
    static BlockState casingAt(BlockState casing, int x, int y, int z) {
        return casing.setValue(CHAMBER_CELL, 1 + y * 25 + (z + 2) * 5 + x + 2);
    }
    static Component message(String key, Object... args) {
        return Component.translatable("industry.mdkcosmetic." + key, args);
    }
    private static RegistryEntry<Item, BlockItem> blockItem(String id, RegistryEntry<Block, Block> block) {
        return ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties()));
    }
    private static net.minecraft.world.level.block.state.BlockBehaviour.Properties industrialProperties() {
        return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                .strength(4.5F, 10F).sound(SoundType.COPPER).requiresCorrectToolForDrops().noOcclusion();
    }

    private static final class EssenceBucket extends Item {
        final CollectorExtractCatalog.Liquid liquid;
        EssenceBucket(CollectorExtractCatalog.Liquid liquid) {
            super(new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET));
            this.liquid = liquid;
        }
        @Override public Component getName(ItemStack stack) { return message("bucket", liquid.name()); }
    }

    private static final class PressBlock extends HorizontalDirectionalBlock implements EntityBlock, CollectorMachineAssembly.ControllerBlock {
        private final CollectorMachineAssembly.Kind kind;

        PressBlock(CollectorMachineAssembly.Kind kind) {
            super(industrialProperties().dynamicShape().lightLevel(state -> state.getValue(PRESS_ACTIVE) ? 8 : 0));
            this.kind = kind;
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PRESS_ACTIVE, false)
                    .setValue(CollectorMachineAssembly.ASSEMBLED, false));
        }
        @Override protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec() {
            return com.mojang.serialization.MapCodec.unit(this);
        }
        @Override public CollectorMachineAssembly.Kind kind() { return kind; }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, PRESS_ACTIVE, CollectorMachineAssembly.ASSEMBLED);
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }
        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return CollectorMachineAssembly.shape(state);
        }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new CollectorLiquidProcessor(pos, state); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state, BlockEntityType<T> type) {
            return world.isClientSide || type != PROCESSOR_BE.get() ? null
                    : (level, pos, current, entity) -> ((CollectorLiquidProcessor) entity).tick((ServerLevel) level);
        }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
            if (world instanceof ServerLevel server && player instanceof ServerPlayer actor && actor.mayInteract(server,pos)
                    && world.getBlockEntity(pos) instanceof CollectorLiquidProcessor machine) actor.openMenu(machine);
            return InteractionResult.SUCCESS;
        }
        @Override protected void onRemove(BlockState state, Level world, BlockPos pos, BlockState next, boolean moved) {
            if (!next.is(this) && !CollectorShipWorld.moving() && world instanceof ServerLevel server) {
                CollectorMachineAssembly.clearCasings(server, pos, state, CollectorMachineAssembly.controller(state));
                if (world.getBlockEntity(pos) instanceof CollectorLiquidProcessor machine)
                    net.minecraft.world.Containers.dropContents(world, pos, machine);
            }
            super.onRemove(state, world, pos, next, moved);
        }
    }

    private static final class PressCasing extends CollectorMachineAssembly.CasingBlock {
        PressCasing(CollectorMachineAssembly.Kind kind) { super(industrialProperties(), kind); }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
            if (world instanceof ServerLevel server && player instanceof ServerPlayer actor && actor.mayInteract(server,pos)) {
                var press = CollectorLiquidProcessor.at(server, pos);
                if (press != null) actor.openMenu(press);
                else actor.displayClientMessage(message("press.structure"), true);
            }
            return InteractionResult.SUCCESS;
        }
    }

    private static final class TankBlock extends Block implements EntityBlock {
        TankBlock() {
            super(industrialProperties().pushReaction(PushReaction.BLOCK));
            registerDefaultState(stateDefinition.any().setValue(TANK_FORMED, false)
                    .setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(TANK_FORMED, HorizontalDirectionalBlock.FACING);
        }
        @Override protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(HorizontalDirectionalBlock.FACING, rotation.rotate(state.getValue(HorizontalDirectionalBlock.FACING)));
        }
        @Override protected boolean skipRendering(BlockState state, BlockState adjacent, Direction side) {
            return side.getAxis().isHorizontal() && adjacent.is(this)
                    && state.getValue(TANK_FORMED).equals(adjacent.getValue(TANK_FORMED))
                    || super.skipRendering(state, adjacent, side);
        }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new CollectorEssenceTank(p, s); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return level.isClientSide || type != TANK_BE.get() ? null
                    : (world, pos, current, entity) -> ((CollectorEssenceTank) entity).tick((ServerLevel) world);
        }
        @Override protected net.minecraft.world.InteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            return useTankItem(stack, world, pos, player, hand);
        }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos,
                Player player, BlockHitResult hit) {
            return describeTank(world, pos, player);
        }
        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
            if (!next.is(this) && level instanceof ServerLevel server && !CollectorShipWorld.moving()) {
                CollectorEssenceTank.baseRemoved(server, pos);
            }
            super.onRemove(state, level, pos, next, moved);
        }
    }

    private static final class TankGlassBlock extends Block {
        TankGlassBlock() { super(industrialProperties().noLootTable().pushReaction(PushReaction.BLOCK).overrideDescription("block.mdkcosmetic.collector_essence_tank")); }
    
        @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }
        @Override public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
            return new ItemStack(TANK_ITEM.get());
        }
        @Override protected void onPlace(BlockState state, Level world, BlockPos pos, BlockState before, boolean moved) {
            if (world instanceof ServerLevel server) server.scheduleTick(pos, this, 2);
        }
        @Override protected void neighborChanged(BlockState state, Level world, BlockPos pos, Block block,
                net.minecraft.world.level.redstone.Orientation orientation, boolean moved) {
            if (world instanceof ServerLevel server && !world.getBlockState(pos.below()).is(TANK.get())) server.scheduleTick(pos, this, 2);
        }
        @Override protected void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
            var base = world.getBlockState(pos.below());
            if (!base.is(TANK.get()) || !base.getValue(TANK_FORMED)) world.removeBlock(pos, false);
        }
        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
            if (!next.is(this) && level instanceof ServerLevel server && !CollectorShipWorld.moving()) {
                CollectorEssenceTank.glassRemoved(server, pos);
            }
            super.onRemove(state, level, pos, next, moved);
        }
        @Override protected net.minecraft.world.InteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            return useTankItem(stack, world, pos, player, hand);
        }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos,
                Player player, BlockHitResult hit) {
            return describeTank(world, pos, player);
        }
    }

    private static net.minecraft.world.InteractionResult useTankItem(ItemStack stack, Level world, BlockPos pos,
            Player player, InteractionHand hand) {
        if (!stack.is(Items.BUCKET) && !(stack.getItem() instanceof EssenceBucket) && !stack.is(VESSEL.get()))
            return net.minecraft.world.InteractionResult.TRY_WITH_EMPTY_HAND;
        if (world instanceof ServerLevel server && player.mayInteract(server, pos)) {
            var tank = CollectorEssenceTank.at(server, pos);
            if (tank == null) player.displayClientMessage(message("tank.incomplete"), true);
            else if (stack.getItem() instanceof EssenceBucket bucket) {
                if (tank.add(bucket.liquid.id(), CollectorExtractCatalog.BUCKET)) {
                    player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.BUCKET)));
                    playBucket(server, pos, false);
                    animateTankInteraction(player);
                } else player.displayClientMessage(message("tank.incompatible"), true);
            } else if (stack.is(VESSEL.get())) {
                String id = CollectorEssenceTank.vesselId(stack);
                long amount = CollectorEssenceTank.vesselAmount(stack);
                if (tank.add(id, amount)) {
                    stack.shrink(1);
                    animateTankInteraction(player);
                } else player.displayClientMessage(message("tank.incompatible"), true);
            } else if (tank.amount() < CollectorExtractCatalog.BUCKET) {
                player.displayClientMessage(message("tank.insufficient"), true);
            } else {
                ItemStack filled = new ItemStack(bucket(tank.liquid()));
                tank.drain(CollectorExtractCatalog.BUCKET);
                player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, filled));
                playBucket(server, pos, true);
                animateTankInteraction(player);
            }
        }
        return InteractionResult.SUCCESS;
    }
    private static InteractionResult describeTank(Level world, BlockPos pos, Player player) {
        if (world instanceof ServerLevel server && player.mayInteract(server, pos)) {
            var tank = CollectorEssenceTank.at(server, pos);
            var liquid = tank == null ? null : CollectorExtractCatalog.get(tank.liquid());
            player.displayClientMessage(tank == null ? message("tank.incomplete") : liquid == null
                    ? message("tank.empty") : message("tank.info", liquid.name(), Long.toString(tank.amount())), true);
            if (tank != null) animateTankInteraction(player);
        }
        return InteractionResult.SUCCESS;
    }
    private static void animateTankInteraction(Player player) {
        if (player instanceof net.minecraft.server.level.ServerPlayer actor) {
            CollectorInteractionMotion.confirmedPanel(actor, CollectorInteractionMotion.Motion.COLLECTOR_PIPE);
        }
    }
    private static void playBucket(ServerLevel world, BlockPos pos, boolean fill) {
        world.playSound(null, pos, fill ? net.minecraft.sounds.SoundEvents.BUCKET_FILL
                : net.minecraft.sounds.SoundEvents.BUCKET_EMPTY, net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
    }

    private static final class PipeBlock extends Block implements EntityBlock {
        private static final VoxelShape CENTER = box(5, 5, 5, 11, 11, 11);
        PipeBlock() { super(industrialProperties()); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return CENTER; }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new CollectorEssencePipe(p, s); }
    }

    private static final class CasingBlock extends Block {
        CasingBlock() {
            super(industrialProperties());
            registerDefaultState(stateDefinition.any().setValue(CHAMBER_CELL, 0));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> states) {
            states.add(CHAMBER_CELL);
        }
        @Override protected BlockState rotate(BlockState state, Rotation rotation) {
            int cell = state.getValue(CHAMBER_CELL);
            if (cell == 0) return state;
            int x = (cell - 1) % 5 - 2, y = (cell - 1) / 25, z = (cell - 1) / 5 % 5 - 2;
            return switch (rotation) {
                case CLOCKWISE_90 -> casingAt(state, -z, y, x);
                case CLOCKWISE_180 -> casingAt(state, -x, y, -z);
                case COUNTERCLOCKWISE_90 -> casingAt(state, z, y, -x);
                default -> state;
            };
        }
        @Override protected void onPlace(BlockState state, Level world, BlockPos pos, BlockState old, boolean moved) {
            if (world instanceof ServerLevel server && state.getValue(CHAMBER_CELL) != 0)
                server.scheduleTick(pos, this, 60);
        }
        @Override protected void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
            var owner = casingOwner(state, pos);
            if (owner == null) return;
            if (world.hasChunkAt(owner) && CollectorExtractor.atBase(world, owner) == null) {
                world.setBlock(pos, state.setValue(CHAMBER_CELL, 0), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                return;
            }
            world.scheduleTick(pos, this, 100);
        }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos,
                Player player, BlockHitResult hit) {
            if (world instanceof ServerLevel server && player instanceof ServerPlayer actor && actor.mayInteract(server, pos)) {
                var machine = CollectorExtractor.at(server, pos);
                if (machine != null && machine.canUse(actor)) actor.openMenu(machine);
                else if (machine != null) CollectorMemoryAccess.denied(actor);
                else actor.displayClientMessage(message("status.structure"), true);
            }
            return InteractionResult.SUCCESS;
        }
    }

    private static final class ExtractorBlock extends Block implements EntityBlock {
        ExtractorBlock() {
            super(industrialProperties());
            registerDefaultState(defaultBlockState().setValue(EXTRACTOR_FORMED, false).setValue(ROOF_CORE, true));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> states) {
            states.add(EXTRACTOR_FORMED, ROOF_CORE);
        }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new CollectorExtractor(p, s); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            return level.isClientSide || type != EXTRACTOR_BE.get() ? null
                    : (world, pos, current, entity) -> ((CollectorExtractor) entity).tick((ServerLevel) world);
        }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos,
                Player player, BlockHitResult hit) {
            if (world instanceof ServerLevel server && player instanceof ServerPlayer actor && actor.mayInteract(server, pos)
                    && world.getBlockEntity(pos) instanceof CollectorExtractor machine) {
                if (machine.canUse(actor)) actor.openMenu(machine);
                else CollectorMemoryAccess.denied(actor);
            }
            return InteractionResult.SUCCESS;
        }
        @Override protected net.minecraft.world.InteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (!stack.is(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()))
                return net.minecraft.world.InteractionResult.TRY_WITH_EMPTY_HAND;
            if (world instanceof ServerLevel server && player instanceof ServerPlayer actor && actor.mayInteract(server, pos)
                    && world.getBlockEntity(pos) instanceof CollectorExtractor machine) machine.bind(actor, stack);
            return InteractionResult.SUCCESS;
        }
        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
            if (!next.is(this) && level instanceof ServerLevel server && !CollectorShipWorld.moving()
                    && level.getBlockEntity(pos) instanceof CollectorExtractor machine) {
                machine.dismantle(server);
                net.minecraft.world.Containers.dropContents(level, pos, machine);
            }
            super.onRemove(state, level, pos, next, moved);
        }
    }
    private CollectorEssenceIndustry() {}
}
