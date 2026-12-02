package com.mdk.cosmetic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;




public final class CollectorMonitorBlock extends Block implements EntityBlock, com.mdk.cosmetic.platform.ForgeLegacyRemoval {

    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;



    CollectorMonitorBlock(Properties settings) {

        super(settings);

        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));

    }



    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {

        builder.add(FACING);

    }



    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {

        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());

    }



    @Override protected BlockState rotate(BlockState state, Rotation rotation) {

        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));

    }



    @Override protected BlockState mirror(BlockState state, Mirror mirror) {

        return state.rotate(mirror.getRotation(state.getValue(FACING)));

    }



    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {

        return new CollectorMonitorBlockEntity(pos, state);

    }



    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {

        if (level.isClientSide() || type != CollectorMonitorRegistry.ENTITY.get()) return null;

        return (world, pos, current, entity) -> ((CollectorMonitorBlockEntity) entity).serverTick((ServerLevel) world);

    }



    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {

        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof CollectorMonitorBlockEntity tile) {

            if (placer instanceof Player player) tile.setOwner(player.getUUID());

            CollectorMonitorBlockEntity.invalidateAround(level, pos, state.getValue(FACING));

        }

    }



    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moving) {

        super.onPlace(state,level,pos,previous,moving);

        if (!level.isClientSide() && (!previous.is(this) || previous.getValue(FACING) != state.getValue(FACING))) {

            CollectorMonitorBlockEntity.invalidateAround(level,pos,state.getValue(FACING));

            if (previous.is(this)) CollectorMonitorBlockEntity.invalidateAround(level,pos,previous.getValue(FACING));

        }

    }



    @Override public void mdk$onRemoval(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {

        if (!level.isClientSide() && !replacement.is(this)) {

            CollectorMonitorBlockEntity.invalidateAround(level, pos, state.getValue(FACING));

        }

        

    }



    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {

        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof CollectorMonitorBlockEntity tile) {

            CollectorMonitor.open(server, tile.resolvedAnchor());

        }

        return (level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);

    }



    @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,

            Player player, InteractionHand hand, BlockHitResult hit) {

        return InteractionResult.TRY_WITH_EMPTY_HAND;

    }

}

