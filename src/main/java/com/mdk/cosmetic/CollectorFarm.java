package com.mdk.cosmetic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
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
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class CollectorFarm {
    public static final String CASING_ID = "collector_farm_casing";
    public static final String CROP_ID = "collector_crop_farm";
    public static final String TREE_ID = "collector_tree_farm";

    public static final DeferredHolder<Block, Block> CASING =
            CollectorAutomationRegistry.BLOCKS.register(CASING_ID, () -> new CollectorFarmAssembly.CasingBlock(casingProperties()));
    public static final DeferredHolder<Block, ControllerBlock> CROP =
            CollectorAutomationRegistry.BLOCKS.register(CROP_ID, () -> new ControllerBlock(false));
    public static final DeferredHolder<Block, ControllerBlock> TREE =
            CollectorAutomationRegistry.BLOCKS.register(TREE_ID, () -> new ControllerBlock(true));
    public static final DeferredHolder<Item, BlockItem> CASING_ITEM =
            CollectorAutomationRegistry.ITEMS.register(CASING_ID, () -> new BlockItem(CASING.get(), new Item.Properties()));
    public static final DeferredHolder<Item, BlockItem> CROP_ITEM =
            CollectorAutomationRegistry.ITEMS.register(CROP_ID, () -> new BlockItem(CROP.get(), new Item.Properties().rarity(Rarity.RARE)));
    public static final DeferredHolder<Item, BlockItem> TREE_ITEM =
            CollectorAutomationRegistry.ITEMS.register(TREE_ID, () -> new BlockItem(TREE.get(), new Item.Properties().rarity(Rarity.RARE)));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CollectorFarmBlockEntity>> BE =
            CollectorAutomationRegistry.ENTITIES.register("collector_farm",
                    () -> BlockEntityType.Builder.of(CollectorFarmBlockEntity::new, CROP.get(), TREE.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<CollectorFarmMenu>> MENU =
            CollectorAutomationRegistry.MENUS.register("collector_farm",
                    () -> new MenuType<>(CollectorFarmMenu::new, FeatureFlags.DEFAULT_FLAGS));

    private CollectorFarm() {}

    /** Set up the deferred holders before the automation registries fire. */
    static void register(IEventBus bus) {}

    static Component message(String suffix, Object... arguments) {
        return Component.translatable("farm.mdkcosmetic." + suffix, arguments);
    }

    private static BlockBehaviour.Properties casingProperties() {
        return BlockBehaviour.Properties.of().strength(3.5F, 12F).sound(SoundType.METAL).requiresCorrectToolForDrops();
    }

    public static boolean coreCell(int x, int y, int z) { return x == 0 && y == 0 && z == -1; }
    public static boolean casingCell(int x, int y, int z) {
        return (x != 0 || y != 0 || z != 0) && !coreCell(x, y, z);
    }

    static boolean assembled(ServerLevel level, BlockPos core, Direction forward) {
        return CollectorFarmAssembly.fits(level,core,forward);
    }

    public static final class ControllerBlock extends Block implements EntityBlock {
        private final boolean trees;

        ControllerBlock(boolean trees) {
            super(casingProperties().noOcclusion().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 7 : 0));
            this.trees = trees;
            registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                    .setValue(BlockStateProperties.LIT, false).setValue(CollectorFarmAssembly.FORMED, false));
        }

        public boolean trees() { return trees; }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.LIT, CollectorFarmAssembly.FORMED);
        }
        @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state,
                net.minecraft.world.level.BlockGetter world, BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
            return state.getValue(CollectorFarmAssembly.FORMED)
                    ? CollectorFarmAssembly.shape(trees, CollectorFarmAssembly.CONTROL, state.getValue(BlockStateProperties.HORIZONTAL_FACING))
                    : net.minecraft.world.phys.shapes.Shapes.block();
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,
                    context.getHorizontalDirection().getOpposite());
        }
        @Override protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING,
                    rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }
        @Override protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new CollectorFarmBlockEntity(pos, state);
        }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            if (level.isClientSide() || type != BE.get()) return null;
            return (world, pos, block, entity) -> ((CollectorFarmBlockEntity) entity).tick((ServerLevel) world);
        }
        @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity actor, ItemStack stack) {
            if (actor instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof CollectorFarmBlockEntity farm) {
                farm.claim(player);
            }
        }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player actor, BlockHitResult hit) {
            if (level instanceof ServerLevel && actor instanceof ServerPlayer player
                    && level.getBlockEntity(pos) instanceof CollectorFarmBlockEntity farm) {
                if (!farm.canConfigure(player)) {
                    CollectorMemoryAccess.denied(player);
                    return InteractionResult.FAIL;
                }
                farm.claim(player);
                player.openMenu(farm);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player actor, InteractionHand hand, BlockHitResult hit) {
            if (!stack.is(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get())) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (level instanceof ServerLevel server && actor instanceof ServerPlayer player
                    && level.getBlockEntity(pos) instanceof CollectorFarmBlockEntity farm) {
                if (!farm.canConfigure(player)) {
                    CollectorMemoryAccess.denied(player);
                    return ItemInteractionResult.FAIL;
                }
                farm.claim(player);
                var selected = CollectorSacrificialFrame.selectedMemory(stack);
                var source = selected.followingShip(server.getServer());
                if (!selected.linked()) player.displayClientMessage(message("select_memory"), true);
                else if (source == null || !source.access().permits(player, CollectorMemoryAccess.STORAGE))
                    player.displayClientMessage(message("memory_unavailable"), true);
                else {
                    farm.bind(source, player);
                    player.displayClientMessage(message("memory_bound"), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        @Override protected void onRemove(BlockState old, Level level, BlockPos pos, BlockState next, boolean moving) {
            if (!old.is(next.getBlock()) && level instanceof ServerLevel server && !CollectorShipWorld.moving()
                    && level.getBlockEntity(pos) instanceof CollectorFarmBlockEntity farm) {
                if (old.getValue(CollectorFarmAssembly.FORMED))
                    CollectorFarmAssembly.apply(server, pos, old.getValue(BlockStateProperties.HORIZONTAL_FACING), trees, false);
                farm.dropBuffer(server);
            }
            super.onRemove(old, level, pos, next, moving);
        }
    }

    static void particles(ServerLevel level, BlockPos pos, boolean trees) {
        level.sendParticles(trees ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.SPORE_BLOSSOM_AIR,
                pos.getX() + 0.5D, pos.getY() + 0.55D, pos.getZ() + 0.5D, 4, 0.21D, 0.23D, 0.21D, 0.01D);
    }
}
