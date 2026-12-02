package com.mdk.cosmetic;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A physical one-block observer; camera transforms never move or replace the player. */
public final class CollectorShipView {
    public static final EnumProperty<Direction> FACING=HorizontalDirectionalBlock.FACING;
    public static DeferredHolder<Block,Block> BLOCK;
    public static DeferredHolder<Item,BlockItem> ITEM;
    public static DeferredHolder<BlockEntityType<?>,BlockEntityType<CollectorShipViewBlockEntity>> ENTITY;
    private CollectorShipView(){}
    public record CameraPoint(UUID identity,BlockPos relative,Vec3 position,float yaw,boolean active){}

    public static void register(DeferredRegister<Block> blocks,DeferredRegister<Item> items,DeferredRegister<BlockEntityType<?>> entities){
        BLOCK=blocks.register("collector_ship_view",Observer::new);
        ITEM=items.register("collector_ship_view",()->new BlockItem(BLOCK.get(),new Item.Properties()));
        ENTITY=entities.register("collector_ship_view",()->new BlockEntityType<>(CollectorShipViewBlockEntity::new,BLOCK.get()));
    }
    private static final class Observer extends HorizontalDirectionalBlock implements EntityBlock {
        Observer(){super(BlockBehaviour.Properties.of().strength(3F,8F));registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));}
        @Override protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec(){return com.mojang.serialization.MapCodec.unit(this);}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(FACING);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext context){return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());}
        @Override protected BlockState rotate(BlockState state,Rotation rotation){return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));}
        @Override protected BlockState mirror(BlockState state,Mirror mirror){return state.rotate(mirror.getRotation(state.getValue(FACING)));}
        @Override public BlockEntity newBlockEntity(BlockPos at,BlockState state){return new CollectorShipViewBlockEntity(at,state);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
            return type==ENTITY.get() ? (world,pos,current,tile)->{if(tile instanceof CollectorShipViewBlockEntity view){if(world.isClientSide())view.clientTick();else view.serverTick();}} : null;
        }
        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos at,Player actor,BlockHitResult hit){
            if(actor instanceof ServerPlayer player && level.getBlockEntity(at) instanceof CollectorShipViewBlockEntity view){
                if(!CollectorShipMechanismDamage.useRepair(player,view))player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.ship.view_hint"),true);
            }
            return (level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);
        }
    }
}
