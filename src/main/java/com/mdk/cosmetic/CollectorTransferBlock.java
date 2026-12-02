package com.mdk.cosmetic;

import net.minecraft.core.*;

import net.minecraft.core.component.DataComponents;

import net.minecraft.world.*;

import net.minecraft.world.entity.*;

import net.minecraft.world.entity.player.Player;

import net.minecraft.world.item.*;

import net.minecraft.world.item.component.CustomData;

import net.minecraft.world.level.*;

import net.minecraft.world.level.block.*;

import net.minecraft.world.level.block.entity.*;

import net.minecraft.world.level.block.state.*;

import net.minecraft.world.level.block.state.properties.*;

import net.minecraft.world.phys.BlockHitResult;

import net.minecraft.world.phys.shapes.*;

import net.minecraft.world.level.storage.loot.*;

import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.*;

public final class CollectorTransferBlock extends Block implements EntityBlock, com.mdk.cosmetic.platform.LegacyBlockRemoval {

    public static final EnumProperty<Direction> FACING=BlockStateProperties.FACING;public static final BooleanProperty ACTIVE=BlockStateProperties.LIT;

    // FACING points into the attached container. The face marked + or − points away from it.

    private static final Map<Direction,VoxelShape> SHAPES=new EnumMap<>(Direction.class);

    static {

        for(var face:Direction.values()){

            var base=plate(face,3,0,3);

            var indicator=plate(face,4,3,4);

            SHAPES.put(face,Shapes.or(base,indicator));

        }

    }

    private static VoxelShape plate(Direction face,int inset,int near,int far){

        int min=face.getAxisDirection()==Direction.AxisDirection.POSITIVE?16-far:near;

        int max=face.getAxisDirection()==Direction.AxisDirection.POSITIVE?16-near:far;

        int edge=16-inset;

        return switch(face.getAxis()){

            case X -> box(min,inset,inset,max,edge,edge);

            case Y -> box(inset,min,inset,edge,max,edge);

            case Z -> box(inset,inset,min,edge,edge,max);

        };

    }

    public final boolean importer;

    public CollectorTransferBlock(boolean importer,Properties p){super(p);this.importer=importer;registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(ACTIVE,false));}

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(FACING,ACTIVE);}

    @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getClickedFace().getOpposite());}

    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new CollectorTransferBlockEntity(p,s);}

    @Override public <T extends BlockEntity>BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){return l.isClientSide()||t!=CollectorAutomationRegistry.PORT_BE.get()?null:(w,p,state,be)->CollectorTransferBlockEntity.tick((CollectorTransferBlockEntity)be);}

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){

        return SHAPES.get(state.getValue(FACING));

    }

    @Override protected BlockState rotate(BlockState state,Rotation rotation){

        return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));

    }

    @Override protected BlockState mirror(BlockState state,Mirror mirror){

        return state.rotate(mirror.getRotation(state.getValue(FACING)));

    }

    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){if(!l.isClientSide()&&l.getBlockEntity(p) instanceof CollectorTransferBlockEntity be){if(!be.link.canConfigure(player)){CollectorMemoryAccess.denied(player);return InteractionResult.FAIL;}player.openMenu(be);}return (l.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);}

    @Override protected InteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit){if(player.isShiftKeyDown())return InteractionResult.TRY_WITH_EMPTY_HAND;useWithoutItem(s,l,p,player,hit);return (l.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);}

    @Override public List<ItemStack> getDrops(BlockState state,LootParams.Builder p){var stack=new ItemStack(this);if(p.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof CollectorTransferBlockEntity be&&be.getLevel()!=null){var tag=new net.minecraft.nbt.CompoundTag();tag.put("CollectorTransfer",be.config(be.getLevel().registryAccess()));stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));}return List.of(stack);}

    @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity owner,ItemStack stack){if(l.getBlockEntity(p) instanceof CollectorTransferBlockEntity be){be.readConfig(CollectorTransferItem.read(stack),l.registryAccess());be.link.placedBy(owner);be.setChanged();}}

    @Override public void mdk$onBlockRemoved(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock())&&l.getBlockEntity(p) instanceof CollectorTransferBlockEntity be)Containers.dropContents(l,p,be);}

}

