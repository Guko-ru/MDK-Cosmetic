package com.mdk.cosmetic;

import com.mdk.cosmetic.platform.Events.PlayerInteractEvent;
import com.mdk.cosmetic.platform.RegistryBatch;
import com.mdk.cosmetic.platform.RegistryEntry;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;




public final class CollectorSacrificialFrame extends Block implements EntityBlock, com.mdk.cosmetic.platform.LegacyBlockRemoval {

    static final String ID = "collector_sacrificial_frame";

    private static final String KEY_LINK = "SacrificialMemory";

    private static final VoxelShape FRAME_SHAPE = box(0, 0, 0, 16, 13, 16);

    public static RegistryEntry<Block, CollectorSacrificialFrame> BLOCK;

    public static RegistryEntry<Item, BlockItem> ITEM;

    public static RegistryEntry<BlockEntityType<?>, BlockEntityType<CollectorSacrificialFrameBlockEntity>> ENTITY;



    static void register(RegistryBatch<Block> blocks, RegistryBatch<Item> items, RegistryBatch<BlockEntityType<?>> entities) {

        BLOCK = blocks.register(ID, CollectorSacrificialFrame::new);

        ITEM = items.register(ID, () -> new BlockItem(BLOCK.get(), new Item.Properties().rarity(Rarity.EPIC)));

        ENTITY = entities.register(ID, () -> net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.create(CollectorSacrificialFrameBlockEntity::new, BLOCK.get()).build());

    }



    private CollectorSacrificialFrame() {

        super(Properties.of().strength(25, 1200).requiresCorrectToolForDrops().sound(SoundType.NETHERITE_BLOCK));

        registerDefaultState(stateDefinition.any().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));

    }



    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> states) {

        states.add(HorizontalDirectionalBlock.FACING);

    }



    @Override protected BlockState rotate(BlockState state, Rotation rotation) {

        return state.setValue(HorizontalDirectionalBlock.FACING, rotation.rotate(state.getValue(HorizontalDirectionalBlock.FACING)));

    }



    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {

        return FRAME_SHAPE;

    }



    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {

        return new CollectorSacrificialFrameBlockEntity(pos, state);

    }



    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {

        if (level.isClientSide() || type != ENTITY.get()) return null;

        return (world, pos, current, entity) -> ((CollectorSacrificialFrameBlockEntity) entity).tick((ServerLevel) world);

    }



    @Override public void mdk$onBlockRemoved(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {

        if (!state.is(next.getBlock()) && level instanceof ServerLevel server && !CollectorShipWorld.moving()

                && level.getBlockEntity(pos) instanceof CollectorSacrificialFrameBlockEntity frame) frame.dropBuffer(server);

    }



    static void selectMemory(ItemStack stack, CollectorMemoryCoreBlockEntity core, ServerPlayer player) {

        var link = new CollectorTransferLink();

        link.bind(core, player.getUUID());

        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(KEY_LINK, link.save()));

    }



    @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,

            Player actor, InteractionHand hand, BlockHitResult hit) {

        if (!stack.is(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get())) return InteractionResult.TRY_WITH_EMPTY_HAND;

        if (level instanceof ServerLevel server && actor instanceof ServerPlayer player) {

            var source = selectedMemory(stack);

            if (!source.linked()) message(player, "select_first");

            else {

                var core = source.followingShip(server.getServer());

                if (core == null || !core.access().permits(player, CollectorMemoryAccess.STORAGE)) message(player, "unavailable");

                else {

                    var ring = findAt(server, pos);

                    if (ring == null) message(player, "incomplete");

                    else {

                        var controller = controller(server, ring);

                        if (!controller.mayConfigure(player)) CollectorMemoryAccess.denied(player);

                        else {

                            controller.bind(core, player);

                            message(player, "linked");

                        }

                    }

                }

            }

        }

        return (level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

    }



    static CollectorTransferLink selectedMemory(ItemStack key) {

        var link=new CollectorTransferLink();

        link.load(key.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompoundOrEmpty(KEY_LINK));

        return link;

    }



    private static void message(Player player, String key) {

        player.displayClientMessage(Component.translatable("message.mdkcosmetic.sacrificial_frame." + key), true);

    }



    public record Ring(BlockPos corner, Direction forward, int size) {

        BlockPos at(int x, int z) { return corner.relative(forward, x).relative(forward.getClockWise(), z); }

        public AABB interior() {

            return new AABB(at(1, 1)).minmax(new AABB(at(size - 2, size - 2)));

        }

        void perimeter(Consumer<BlockPos> visitor) {

            int edge = size - 1;

            for (int x = 0; x < size; x++) {

                visitor.accept(at(x, 0));

                visitor.accept(at(x, edge));

            }

            for (int z = 1; z < edge; z++) {

                visitor.accept(at(0, z));

                visitor.accept(at(edge, z));

            }

        }

        boolean valid(ServerLevel level) {

            int edge = size - 1;

            for (int x = 0; x <= edge; x++) {

                if (!frame(level, at(x, 0)) || !frame(level, at(x, edge))) return false;

            }

            for (int z = 1; z < edge; z++) {

                if (!frame(level, at(0, z)) || !frame(level, at(edge, z))) return false;

            }

            for (int z = 1; z < edge; z++) for (int x = 1; x < edge; x++) {

                if (!level.getBlockState(at(x, z)).isAir()) return false;

            }

            return true;

        }

    }



    private static boolean frame(ServerLevel level, BlockPos at) {

        return level.hasChunkAt(at) && level.getBlockState(at).is(BLOCK.get());

    }



    static Ring findFromCorner(ServerLevel level, BlockPos corner) {

        if (!frame(level, corner.east()) || !frame(level, corner.south())) return null;

        for (int size = 3; size <= 12; size++) {

            var ring = new Ring(corner, Direction.EAST, size);

            if (ring.valid(level)) return ring;

        }

        return null;

    }



    private static Ring findAt(ServerLevel level, BlockPos tile) {

        for (int x = 0; x < 12; x++) for (int z = 0; z < 12; z++) {

            int edge = Math.max(x, z);

            var corner = tile.offset(-x, 0, -z);

            if (!frame(level, corner)) continue;

            if (x == 0 || z == 0) {

                var ring = findFromCorner(level, corner);

                if (ring != null && edge < ring.size()) return ring;

            } else if (edge >= 2) {

                var ring = new Ring(corner, Direction.EAST, edge + 1);

                if (ring.valid(level)) return ring;

            }

        }

        return null;

    }



    static boolean controlled(ServerLevel level, Ring ring) {

        return existingController(level, ring) != null;

    }



    private static CollectorSacrificialFrameBlockEntity existingController(ServerLevel level, Ring ring) {

        int edge = ring.size() - 1;

        for (var corner : new BlockPos[]{ring.corner(), ring.at(edge, 0), ring.at(0, edge), ring.at(edge, edge)}) {

            if (level.getBlockEntity(corner) instanceof CollectorSacrificialFrameBlockEntity frame

                    && frame.ring() != null && frame.ring().interior().equals(ring.interior())) return frame;

        }

        return null;

    }



    private static CollectorSacrificialFrameBlockEntity controller(ServerLevel level, Ring ring) {

        var existing = existingController(level, ring);

        if (existing != null) return existing;

        var frame = (CollectorSacrificialFrameBlockEntity) level.getBlockEntity(ring.corner());

        frame.activate(level, ring);

        return frame;

    }



    static void includeCompleteRings(ServerLevel level, Set<BlockPos> hull) {

        var inspected = new java.util.HashSet<BlockPos>();

        for (var pos : java.util.List.copyOf(hull)) {

            if (!level.getBlockState(pos).is(BLOCK.get()) || !inspected.add(pos)) continue;

            var ring = findAt(level, pos);

            if (ring == null) continue;

            ring.perimeter(at -> { hull.add(at); inspected.add(at); });

        }

    }

}

