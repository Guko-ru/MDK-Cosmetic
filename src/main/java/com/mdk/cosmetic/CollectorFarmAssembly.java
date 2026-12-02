package com.mdk.cosmetic;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;




final class CollectorFarmAssembly {

    static final BooleanProperty FORMED = BooleanProperty.create("formed");

    static final IntegerProperty PART = IntegerProperty.create("farm_part", 0, 54);

    static final int CONTROL = 11, EMPTY = 14;

    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static final Map<String, Map<Integer, Map<Direction, VoxelShape>>> SHAPES =

            CollectorAssemblyShapes.load("/assets/mdkcosmetic/farm_assembly_shapes.json");



    private CollectorFarmAssembly() {}



    private static int localRole(int role) { return (role - 1) % 27 + 1; }

    static VoxelShape shape(boolean trees, int role, Direction facing) {

        var byRole = SHAPES.get(trees ? CollectorFarm.TREE_ID : CollectorFarm.CROP_ID);

        var rotations = byRole.get(role);

        return rotations == null ? Shapes.block() : rotations.get(facing);

    }



    private static BlockPos offset(BlockPos pos, Direction facing, int role, int sign) {

        int n = role-1;

        return pos.relative(facing.getClockWise(), sign * (n % 3 - 1))

                .relative(facing.getOpposite(), sign * (n / 3 % 3))

                .above(sign * (n / 9 - 1));

    }



    static BlockPos owner(BlockState state, BlockPos pos) {

        int role = state.getValue(PART);

        return role == 0 ? null : offset(pos, state.getValue(BlockStateProperties.HORIZONTAL_FACING), localRole(role), -1);

    }



    private static boolean crossChunk(BlockPos origin, BlockPos pos) {

        return (origin.getX() >> 4) != (pos.getX() >> 4) || (origin.getZ() >> 4) != (pos.getZ() >> 4);

    }



    static boolean fits(ServerLevel level, BlockPos core, Direction facing) {

        for (int role = 1; role <= 27; role++) {

            if (role == CONTROL) continue;

            var pos = offset(core, facing, role, 1);

            if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) return false;

            var state = level.getBlockState(pos);

            if (role == EMPTY) {

                if (!state.isAir()) return false;

            } else {

                if (!state.is(CollectorFarm.CASING.get())) return false;

                var assigned = owner(state, pos);

                if (assigned != null && !assigned.equals(core)) return false;

            }

        }

        return true;

    }



    static void apply(ServerLevel level, BlockPos core, Direction facing, boolean trees, boolean assembled) {

        for (int role = 1; role <= 27; role++) {

            if (role == EMPTY || role == CONTROL) continue;

            var pos = offset(core, facing, role, 1);

            if (!level.hasChunkAt(pos)) continue;

            var state = level.getBlockState(pos);

            if (!state.is(CollectorFarm.CASING.get())) continue;

            int before = state.getValue(PART);

            if (before != 0 && !core.equals(owner(state,pos))) continue;

            int after = assembled ? role + (trees ? 27 : 0) : 0;

            if (before == after && (!assembled || state.getValue(BlockStateProperties.HORIZONTAL_FACING) == facing)) continue;

            level.setBlock(pos, state.setValue(PART, after)

                    .setValue(BlockStateProperties.HORIZONTAL_FACING, assembled ? facing : Direction.NORTH), FLAGS);

            if (assembled && crossChunk(core,pos)) level.scheduleTick(pos,state.getBlock(),600 + role);

        }

        var state = level.getBlockState(core);

        if (state.getBlock() instanceof CollectorFarm.ControllerBlock && state.getValue(FORMED) != assembled)

            level.setBlock(core,state.setValue(FORMED,assembled),FLAGS);

    }



    static final class CasingBlock extends Block implements com.mdk.cosmetic.platform.ForgeLegacyRemoval {

        CasingBlock(BlockBehaviour.Properties properties) {

            super(properties.noOcclusion());

            registerDefaultState(defaultBlockState().setValue(PART,0).setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH));

        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {

            builder.add(PART,BlockStateProperties.HORIZONTAL_FACING);

        }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {

            int role = state.getValue(PART);

            return role == 0 ? Shapes.block() : shape(role>27,localRole(role),state.getValue(BlockStateProperties.HORIZONTAL_FACING));

        }

        @Override protected BlockState rotate(BlockState state, Rotation rotation) {

            return state.setValue(BlockStateProperties.HORIZONTAL_FACING,rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));

        }

        @Override protected BlockState mirror(BlockState state, Mirror mirror) {

            return rotate(state,mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));

        }

        @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {

            var core = owner(state,pos);

            if (core == null || !crossChunk(core,pos)) return;

            if (level.hasChunkAt(core)) {

                var master = level.getBlockState(core);

                if (!(master.getBlock() instanceof CollectorFarm.ControllerBlock) || !master.getValue(FORMED)) {

                    level.setBlock(pos,defaultBlockState(),FLAGS);

                    return;

                }

            }

            level.scheduleTick(pos,this,600 + localRole(state.getValue(PART)));

        }

        @Override public void mdk$onRemoval(BlockState state, Level world, BlockPos pos, BlockState next, boolean moving) {

            if (!state.is(next.getBlock()) && world instanceof ServerLevel level && !CollectorShipWorld.moving()) {

                var core = owner(state,pos);

                if (core != null && level.hasChunkAt(core) && level.getBlockEntity(core) instanceof CollectorFarmBlockEntity farm)

                    farm.invalidateAssembly(level);

            }

            

        }

        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {

            var core = owner(state,pos);

            if (core != null && level.hasChunkAt(core) && level.getBlockState(core).getBlock() instanceof CollectorFarm.ControllerBlock controller)

                return controller.useWithoutItem(level.getBlockState(core),level,core,player,hit);

            return InteractionResult.PASS;

        }

        @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,

                Player player, InteractionHand hand, BlockHitResult hit) {

            var core = owner(state,pos);

            if (core != null && level.hasChunkAt(core) && level.getBlockState(core).getBlock() instanceof CollectorFarm.ControllerBlock controller)

                return controller.useItemOn(stack,level.getBlockState(core),level,core,player,hand,hit);

            return InteractionResult.TRY_WITH_EMPTY_HAND;

        }

    }

}



