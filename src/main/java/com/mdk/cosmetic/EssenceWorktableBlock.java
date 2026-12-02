package com.mdk.cosmetic;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;




/** Both halves share the lower half's persistent extraction inventory. */

public final class EssenceWorktableBlock extends HorizontalDirectionalBlock implements EntityBlock, com.mdk.cosmetic.platform.ForgeLegacyRemoval {

    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);

    public static final MapCodec<EssenceWorktableBlock> CODEC = simpleCodec(EssenceWorktableBlock::new);

    private static final VoxelShape LOWER = Shapes.or(box(0, 0, 0, 16, 8, 16), box(2, 8, 2, 14, 16, 14));

    private static final VoxelShape UPPER = box(2, 0, 2, 14, 16, 14);

    private static final DustParticleOptions ESSENCE_SPARK =

            new DustParticleOptions(net.minecraft.util.ARGB.colorFromFloat(1, 0.66F, 0.28F, 0.95F), 0.65F);



    public enum Part implements StringRepresentable {

        LEGACY("legacy"), LOWER("lower"), UPPER("upper");



        private final String id;

        Part(String id) { this.id = id; }

        @Override public String getSerializedName() { return id; }

    }



    @Override

    protected MapCodec<EssenceWorktableBlock> codec() {

        return CODEC;

    }



    public EssenceWorktableBlock(Properties properties) {

        super(properties);

        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(PART, Part.LEGACY));

    }



    @Override

    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {

        builder.add(FACING, PART);

    }



    @Override

    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {

        BlockPos top = context.getClickedPos().above();

        Level level = context.getLevel();

        if (!canAddTop(level, top) || !level.getBlockState(top).canBeReplaced()) return null;

        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()).setValue(PART, Part.LOWER);

    }



    @Override

    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {

        if (!level.isClientSide() && state.getValue(PART) == Part.LOWER) {

            level.setBlock(pos.above(), state.setValue(PART, Part.UPPER), Block.UPDATE_ALL);

        }

    }



    static void upgradeLegacy(Level level, BlockPos pos, BlockState state) {

        if (state.getValue(PART) != Part.LEGACY) return;

        BlockPos top = pos.above();

        if (!canAddTop(level, top) || !level.isEmptyBlock(top)) return;

        if (level.setBlock(top, state.setValue(PART, Part.UPPER), Block.UPDATE_ALL)) {

            level.setBlock(pos, state.setValue(PART, Part.LOWER), Block.UPDATE_ALL);

        }

    }



    private static boolean canAddTop(Level level, BlockPos top) {

        return !level.isOutsideBuildHeight(top) && level.getWorldBorder().isWithinBounds(top)

                && level.isUnobstructed(null, UPPER.move(top.getX(), top.getY(), top.getZ()));

    }



    @Override

    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {

        return state.getValue(PART) == Part.UPPER ? UPPER : LOWER;

    }



    @Override

    protected BlockState rotate(BlockState state, Rotation rotation) {

        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));

    }



    @Override

    protected BlockState mirror(BlockState state, Mirror mirror) {

        return state.rotate(mirror.getRotation(state.getValue(FACING)));

    }



    @Override

    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level,

            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {

        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.TRY_WITH_EMPTY_HAND;

        open(state, level, pos, player);

        return InteractionResult.SUCCESS;

    }



    @Override

    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,

            Player player, BlockHitResult hit) {

        open(state, level, pos, player);

        return InteractionResult.SUCCESS;

    }



    @Override

    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {

        return state.getValue(PART) == Part.UPPER ? null : new EssenceWorktableBlockEntity(pos, state);

    }



    @Nullable

    @Override

    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,

            BlockEntityType<T> type) {

        if (level.isClientSide() || state.getValue(PART) == Part.UPPER || type != MDKCosmetic.ESSENCE_WORKTABLE_BE.get()) return null;

        return (currentLevel, blockPos, blockState, blockEntity) -> {

            if (blockEntity instanceof EssenceWorktableBlockEntity table)

                EssenceWorktableBlockEntity.serverTick(currentLevel, blockPos, blockState, table);

        };

    }



    @Override

    public void mdk$onRemoval(BlockState previous, Level level, BlockPos pos, BlockState next, boolean moving) {

        if (!level.isClientSide() && !previous.is(next.getBlock()) && !CollectorShip.moving()) {

            Part part = previous.getValue(PART);

            if (part == Part.UPPER) {

                if (isPart(level, pos.below(), Part.LOWER)) level.removeBlock(pos.below(), false);

            } else {

                if (level.getBlockEntity(pos) instanceof EssenceWorktableBlockEntity table) {

                    Containers.dropContents(level, pos, table);

                    table.dropLegacyRefunds(level, pos);

                    level.updateNeighbourForOutputSignal(pos, this);

                }

                if (part == Part.LOWER && isPart(level, pos.above(), Part.UPPER)) level.removeBlock(pos.above(), false);

            }

        }

        

    }



    private boolean isPart(Level level, BlockPos pos, Part part) {

        var state = level.getBlockState(pos);

        return state.is(this) && state.getValue(PART) == part;

    }



    private void open(BlockState state, Level level, BlockPos pos, Player player) {

        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) return;

        if (state.getValue(PART) == Part.UPPER) pos = pos.below();

        if (level.getBlockEntity(pos) instanceof EssenceWorktableBlockEntity table) {

            serverPlayer.openMenu(table);

        }

    }



    @Override

    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {

        // Purely visual client-side particles; actual progress is persisted in the block entity.

        if (state.getValue(PART) == Part.LOWER || random.nextInt(5) != 0) return;

        double x = pos.getX() + 0.18 + random.nextDouble() * 0.64;

        double y = pos.getY() + 0.25 + random.nextDouble() * 0.50;

        double z = pos.getZ() + 0.18 + random.nextDouble() * 0.64;

        level.addParticle(ESSENCE_SPARK, x, y, z,

                (random.nextDouble()-0.5)*0.008, 0.012 + random.nextDouble()*0.012,

                (random.nextDouble()-0.5)*0.008);

    }

}

