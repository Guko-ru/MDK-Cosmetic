package com.mdk.cosmetic;

import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
public final class CollectorWeaponPedestal extends Block implements EntityBlock, com.mdk.cosmetic.platform.NativeRemoval {
    public static final String ID = "collector_weapon_pedestal";
    private static final int ORIGIN = 1;
    public static final IntegerProperty TILE = IntegerProperty.create("tile", 0, 5);
    private static final DeferredRegister<Block> BLOCKS = com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.BLOCK, MDKCosmetic.MOD_ID);
    private static final DeferredRegister<Item> ITEMS = com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.ITEM, MDKCosmetic.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.BLOCK_ENTITY_TYPE, MDKCosmetic.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.MENU, MDKCosmetic.MOD_ID);
    public static final java.util.function.Supplier<Block> BLOCK = BLOCKS.register(ID, CollectorWeaponPedestal::new);
    public static final DeferredHolder<Item,BlockItem> ITEM = ITEMS.register(ID, () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Stand>> ENTITY = ENTITIES.register(ID,
            () -> new BlockEntityType<>(Stand::new, java.util.Set.of(BLOCK.get())));
    public static final DeferredHolder<MenuType<?>,MenuType<CollectorPedestalMenu>> MENU = MENUS.register(ID,
            () -> new MenuType<>(CollectorPedestalMenu::new, FeatureFlags.DEFAULT_FLAGS));
    private CollectorWeaponPedestal() {
        super(Properties.of().strength(4, 12).sound(SoundType.DEEPSLATE).noOcclusion()
                .pushReaction(PushReaction.BLOCK).lightLevel(s -> 5));
        registerDefaultState(defaultBlockState().setValue(TILE, ORIGIN).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }
    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TILE, BlockStateProperties.HORIZONTAL_FACING);
    }
    // Looking into the stand, tile 1 is the front-center cell.
    static BlockPos cell(BlockPos origin, Direction forward, int tile) {
        return origin.relative(forward.getClockWise(), tile % 3 - 1).relative(forward, tile / 3);
    }
    private static BlockPos origin(BlockPos cell, BlockState state) {
        var forward = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        int tile = state.getValue(TILE);
        return cell.relative(forward.getClockWise(), 1 - tile % 3).relative(forward, -tile / 3);
    }
    private static boolean fits(Level level, BlockPos origin, Direction forward) {
        for (int i = 0; i < 6; i++) {
            BlockPos p = cell(origin, forward, i);
            if (level.isOutsideBuildHeight(p) || !level.getWorldBorder().isWithinBounds(p) || !level.hasChunkAt(p)
                    || !level.getBlockState(p).canBeReplaced() || !level.getFluidState(p).isEmpty()) return false;
        }
        return true;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var facing = ctx.getHorizontalDirection();
        if (!fits(ctx.getLevel(), ctx.getClickedPos(), facing)) return null;
        for (int i = 0; i < 6; i++) {
            var cell = cell(ctx.getClickedPos(), facing, i);
            if (ctx.getPlayer() != null && (!ctx.getLevel().mayInteract(ctx.getPlayer(), cell) ||
                    !ctx.getPlayer().mayUseItemAt(cell, ctx.getClickedFace(), ctx.getItemInHand()))) return null;
            if (!ctx.getLevel().isUnobstructed(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing).setValue(TILE, i), cell,
                    CollisionContext.empty())) return null;
        }
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity who, ItemStack stack) {
        if (!level.isClientSide()) fill(level, pos, state);
    }
    private static void fill(Level level, BlockPos pos, BlockState state) {
        var facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        for (int i = 0; i < 6; i++) if (i != ORIGIN)
            level.setBlock(cell(pos, facing, i), state.setValue(TILE, i), Block.UPDATE_ALL);
    }
    public static boolean place(ServerLevel level, BlockPos anchor, Direction forward) {
        if (!forward.getAxis().isHorizontal() || !fits(level, anchor, forward)) return false;
        BlockState state = BLOCK.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, forward);
        if (!level.setBlock(anchor, state, Block.UPDATE_ALL)) return false;
        fill(level, anchor, state);
        return true;
    }
    @Override public void mdk$onRemoval(BlockState old, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!old.is(next.getBlock()) && !level.isClientSide() && !CollectorShip.moving()) {
            var anchor = origin(pos, old);
            var facing = old.getValue(BlockStateProperties.HORIZONTAL_FACING);
            if (old.getValue(TILE) == ORIGIN) {
                if (level.getBlockEntity(pos) instanceof Stand stand) Containers.dropContents(level, pos, stand.weapon);
                for (int i = 0; i < 6; i++) if (i != ORIGIN) {
                    var p = cell(anchor, facing, i);
                    if (level.getBlockState(p).equals(old.setValue(TILE, i))) level.removeBlock(p, false);
                }
            } else if (level.getBlockState(anchor).equals(old.setValue(TILE, ORIGIN))) level.removeBlock(anchor, false);
        }
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(origin(pos, state)) instanceof Stand stand) server.openMenu(stand);
        return InteractionResult.SUCCESS;
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(TILE) == ORIGIN ? new Stand(pos, state) : null;
    }
    private static final VoxelShape[][] SHAPES = createShapes();
    private static VoxelShape[][] createShapes() {
        // Width and depth of each tier match the stepped basalt silhouette.
        int[][] layers = {{0,0,2}, {1,2,3}, {2,3,4}, {3,4,5}, {5,5,13},
                {4,13,14}, {3,14,15}, {2,15,16}};
        var shapes = new VoxelShape[4][6];
        for (int tile=0; tile<6; tile++) {
            int x = 16*(tile%3), z = 16*(1-tile/3);
            for (int turn=0; turn<4; turn++) {
                VoxelShape shape = Shapes.empty();
                for (int[] layer : layers) {
                    int inset=layer[0];
                    shape = Shapes.or(shape, cellBox(x,z,turn,inset,layer[1],inset,48-inset,layer[2],32-inset));
                }
                for (int a : new int[]{4,39}) for (int b : new int[]{4,23}) {
                    shape = Shapes.or(shape,cellBox(x,z,turn,a,5,b,a+5,13,b+5));
                }
                shapes[turn][tile] = shape.optimize();
            }
        }
        return shapes;
    }
    private static VoxelShape cellBox(int tileX,int tileZ,int turn,int x,int y,int z,int X,int Y,int Z) {
        int a=Math.max(0,x-tileX), b=Math.max(0,z-tileZ), c=Math.min(16,X-tileX), d=Math.min(16,Z-tileZ);
        if (c<=a || d<=b) return Shapes.empty();
        return switch(turn) {
            case 1 -> box(16-d,y,a,16-b,Y,c);
            case 2 -> box(16-c,y,16-d,16-a,Y,16-b);
            case 3 -> box(b,y,16-c,d,Y,16-a);
            default -> box(a,y,b,c,Y,d);
        };
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        int turn = (state.getValue(BlockStateProperties.HORIZONTAL_FACING).get2DDataValue()+2)%4;
        return SHAPES[turn][state.getValue(TILE)];
    }
    public static final class Stand extends BlockEntity implements MenuProvider {
        final SimpleContainer weapon = new SimpleContainer(1) {
            @Override public void setChanged() {
                Stand.this.setChanged();
                if (level instanceof ServerLevel server) {
                    server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), UPDATE_CLIENTS);
                }
            }
        };
        Stand(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
        }
        public ItemStack weapon() { return weapon.getItem(0); }
        public Direction facing() { return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING); }
        @Override public Component getDisplayName() { return BLOCK.get().getName(); }
        @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
            return new CollectorPedestalMenu(id, inventory, this);
        }
        boolean usable(Player player) {
            return level != null && level.getBlockEntity(worldPosition) == this && player.isWithinBlockInteractionRange(worldPosition, 4);
        }
        @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        HolderLookup.Provider regs = getLevel() == null ? net.minecraft.core.RegistryAccess.EMPTY : getLevel().registryAccess();
            super.saveAdditional(output);
            if (!weapon().isEmpty()) tag.put("Weapon", com.mdk.cosmetic.platform.StackNbt.save(weapon(), regs));
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
        @Override protected void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
        HolderLookup.Provider regs = input.lookup();
            super.loadAdditional(input);
            weapon.setItem(0, com.mdk.cosmetic.platform.StackNbt.parse(regs, tag.getCompoundOrEmpty("Weapon")));
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider regs) { return saveWithoutMetadata(regs); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    }
}
