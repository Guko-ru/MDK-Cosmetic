package com.mdk.cosmetic;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** One installation owns one projectile/anchor. The chain is a constraint, never a duplicate hull. */
public final class CollectorShipHarpoon {
    public static final EnumProperty<Direction> FACING=HorizontalDirectionalBlock.FACING;
    public static DeferredHolder<Block,Block> BLOCK;
    public static DeferredHolder<Item,BlockItem> ITEM;
    public static DeferredHolder<BlockEntityType<?>,BlockEntityType<CollectorShipHarpoonBlockEntity>> ENTITY;
    public static DeferredHolder<EntityType<?>,EntityType<CollectorHarpoonProjectile>> PROJECTILE;
    public static final double MAX_CHAIN=96;
    private CollectorShipHarpoon(){}
    public static void register(DeferredRegister<Block> blocks,DeferredRegister<Item> items,DeferredRegister<BlockEntityType<?>> entities){
        BLOCK=blocks.register("collector_ship_harpoon",HarpoonBlock::new);
        ITEM=items.register("collector_ship_harpoon",()->new BlockItem(BLOCK.get(),new Item.Properties()));
        ENTITY=entities.register("collector_ship_harpoon",()->new BlockEntityType<>(CollectorShipHarpoonBlockEntity::new,BLOCK.get()));
        PROJECTILE=MDKCosmetic.ENTITY_TYPES.register("collector_harpoon",()->EntityType.Builder.<CollectorHarpoonProjectile>of(CollectorHarpoonProjectile::new,MobCategory.MISC)
                .sized(.75F,.65F).clientTrackingRange(16).updateInterval(1).build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:collector_harpoon"))));
    }
    public static void registerNetwork(RegisterPayloadHandlersEvent event){} // Cannon's authenticated manual session is shared.
    public static boolean spawnShot(ServerLevel world,UUID ship,UUID owner,Vec3 muzzle,Vec3 direction,CollectorShipHarpoonBlockEntity gun){
        if(gun.attached() || gun.inFlight())return false;
        var projectile=PROJECTILE.get().create(world, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);if(projectile==null)return false;
        projectile.launch(ship,owner,muzzle,direction,gun);
        if(!world.addFreshEntity(projectile))return false;
        gun.launched(projectile.getUUID());
        world.playSound(null,muzzle.x,muzzle.y,muzzle.z,net.minecraft.sounds.SoundEvents.CROSSBOW_SHOOT,net.minecraft.sounds.SoundSource.BLOCKS,1.7F,.65F);
        return true;
    }
    /** Called after the caller has found its nearest terrain/hull impact, so a hook behind it is not hurt. */
    public static Vec3 hitAnchor(ServerLevel level,Vec3 from,Vec3 to,UUID attacker,double maximumDistanceSqr){
        CollectorHarpoonProjectile target=null;Vec3 point=null;double closest=maximumDistanceSqr;
        for(var hook:level.getEntitiesOfClass(CollectorHarpoonProjectile.class,new AABB(from,to).inflate(.55),h->h.attached() && h.isAlive())){
            var hit=hook.getBoundingBox().inflate(.12).clip(from,to);if(hit.isEmpty())continue;
            double distance=from.distanceToSqr(hit.get());if(distance<closest){closest=distance;target=hook;point=hit.get();}
        }
        if(target!=null)target.hurtOrSimulate(level.damageSources().generic(),20);
        return point;
    }
    private static final class HarpoonBlock extends HorizontalDirectionalBlock implements EntityBlock {
        HarpoonBlock(){super(BlockBehaviour.Properties.of().strength(5,12).noOcclusion());registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));}
        @Override protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec(){return com.mojang.serialization.MapCodec.unit(this);}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(FACING);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext context){return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());}
        @Override protected BlockState rotate(BlockState state,Rotation rotation){return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));}
        @Override protected BlockState mirror(BlockState state,Mirror mirror){return state.rotate(mirror.getRotation(state.getValue(FACING)));}
        private static final VoxelShape FRAME = Shapes.or(Block.box(0,0,0,16,4,16),Block.box(3,4,3,13,13,13));
        @Override protected VoxelShape getShape(BlockState state,net.minecraft.world.level.BlockGetter level,BlockPos pos,CollisionContext context){return FRAME;}
        @Override public BlockEntity newBlockEntity(BlockPos at,BlockState state){return new CollectorShipHarpoonBlockEntity(at,state);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){return type==ENTITY.get()?(l,p,s,be)->{
            if(be instanceof CollectorShipHarpoonBlockEntity gun){if(l.isClientSide())gun.clientTick();else gun.serverTick();}}:null;}
        @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity actor,ItemStack stack){if(actor instanceof Player player && level.getBlockEntity(pos) instanceof CollectorShipHarpoonBlockEntity gun)gun.setOwner(player.getUUID());}
        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos at,Player actor,BlockHitResult hit){
            if(actor instanceof ServerPlayer player && level.getBlockEntity(at) instanceof CollectorShipHarpoonBlockEntity gun){
                if(gun.mayUse(player) && !CollectorShipMechanismDamage.useRepair(player,gun))CollectorShipCannon.open(player,gun);
            }
            return (level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);
        }
    }
}
