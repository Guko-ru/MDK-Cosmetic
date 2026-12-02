package com.mdk.cosmetic;

import java.util.*;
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
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;


public final class CollectorRecyclerBlock extends Block implements EntityBlock, com.mdk.cosmetic.platform.LegacyBlockRemoval {

    public static final BooleanProperty ACTIVE=BlockStateProperties.LIT;

    public static final EnumProperty<Direction> FACING=BlockStateProperties.HORIZONTAL_FACING;

    public CollectorRecyclerBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(ACTIVE,false).setValue(FACING,Direction.NORTH));}

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(ACTIVE,FACING);}

    @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}

    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new CollectorRecyclerBlockEntity(p,s);}

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){return l.isClientSide()||t!=CollectorAutomationRegistry.RECYCLER_BE.get()?null:(w,p,state,be)->CollectorRecyclerBlockEntity.tick((CollectorRecyclerBlockEntity)be);}

    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){if(!l.isClientSide()&&l.getBlockEntity(p) instanceof CollectorRecyclerBlockEntity be)player.openMenu(be);return (l.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);}

    @Override protected InteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit){if(player.isShiftKeyDown())return InteractionResult.TRY_WITH_EMPTY_HAND;useWithoutItem(s,l,p,player,hit);return (l.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);}

    @Override public List<ItemStack> getDrops(BlockState s,LootParams.Builder params){var item=new ItemStack(CollectorAutomationRegistry.RECYCLER_ITEM.get());if(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof CollectorRecyclerBlockEntity be)item.set(DataComponents.CUSTOM_DATA,CustomData.of(be.stats()));return List.of(item);}

    @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack){if(l.getBlockEntity(p) instanceof CollectorRecyclerBlockEntity be){be.readStats(stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag());be.setChanged();}}

    @Override public void mdk$onBlockRemoved(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock())&&l.getBlockEntity(p) instanceof CollectorRecyclerBlockEntity be)Containers.dropContents(l,p,be);}

}

