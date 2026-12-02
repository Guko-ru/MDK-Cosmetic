package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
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
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** One persistent winch, with a real climb volume instead of fake solid ladder/floor blocks. */
public final class CollectorShipLadder {
    public static final EnumProperty<Direction> FACING=HorizontalDirectionalBlock.FACING;
    public static final double ANCHOR_OUT=.8;
    public static final double HALF_WIDTH=4.75/16D;
    public static DeferredHolder<Block,Block> BLOCK;
    public static DeferredHolder<Item,BlockItem> ITEM;
    public static DeferredHolder<BlockEntityType<?>,BlockEntityType<CollectorShipLadderBlockEntity>> ENTITY;
    private static final Map<Level,Set<CollectorShipLadderBlockEntity>> LOADED=Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private CollectorShipLadder(){}

    public static void register(DeferredRegister<Block> blocks,DeferredRegister<Item> items,
            DeferredRegister<BlockEntityType<?>> entities){
        BLOCK=blocks.register("collector_ship_ladder",Drum::new);
        ITEM=items.register("collector_ship_ladder",()->new BlockItem(BLOCK.get(),new Item.Properties()));
        ENTITY=entities.register("collector_ship_ladder",()->new BlockEntityType<>(CollectorShipLadderBlockEntity::new,BLOCK.get()));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.event.level.LevelEvent.Unload event)->{
                    synchronized(LOADED){if(event.getLevel() instanceof Level level)LOADED.remove(level);}
                });
    }

    /** Across is a unit vector along a rung. All five values use the same authoritative/rendered ship frame. */
    public record Segment(UUID ship,UUID identity,Vec3 start,Vec3 end,Vec3 across){
        public double length(){return start.distanceTo(end);}
        public Vec3 down(){var axis=end.subtract(start);return axis.lengthSqr()<1E-12 ? new Vec3(0,-1,0) : axis.normalize();}
        public Vec3 inward(){return down().cross(across).normalize();}
        public Vec3 point(Vec3 near){
            var down=down();
            return start.add(down.scale(Math.clamp(near.subtract(start).dot(down),0,length())));
        }
        public AABB bounds(){
            var first=new AABB(start.add(across.scale(HALF_WIDTH)),end.add(across.scale(HALF_WIDTH)));
            var second=new AABB(start.subtract(across.scale(HALF_WIDTH)),end.subtract(across.scale(HALF_WIDTH)));
            return first.minmax(second).inflate(.12);
        }
        public boolean touches(AABB box,double padding){
            if(length()<.025)return false;
            var center=box.getCenter().subtract(start);
            var down=down();
            var right=across.normalize();
            var normal=down.cross(right).normalize();
            double extentDown=radius(box,down)+padding, along=center.dot(down);
            return along>=-extentDown-.18 && along<=length()+extentDown+.08
                    && Math.abs(center.dot(right))<=HALF_WIDTH+radius(box,right)+padding
                    && Math.abs(center.dot(normal))<=.09+radius(box,normal)+padding;
        }
        private static double radius(AABB box,Vec3 axis){
            return (Math.abs(axis.x)*box.getXsize()+Math.abs(axis.y)*box.getYsize()+Math.abs(axis.z)*box.getZsize())*.5;
        }
    }

    public static boolean near(Segment segment,AABB box,double padding){return segment!=null && segment.touches(box,padding);}
    public static boolean near(Segment segment,AABB box){return near(segment,box,.03);}

    /** Used by the native onClimbable/motion hooks and by the carrier's rider acquisition. */
    public static Segment contact(Entity entity){
        if(entity==null || entity.isRemoved() || entity.isPassenger() || entity.isSpectator() || entity.noPhysics)return null;
        if(entity instanceof Player player && (player.getAbilities().flying || player.isFallFlying()))return null;
        var box=entity.getBoundingBox();
        var segments=new ArrayList<>(CollectorShip.ladderSegments(entity.level(),box.inflate(.35)));
        segments.addAll(stationarySegments(entity.level(),box.inflate(.35)));
        Segment nearest=null;
        double distance=Double.MAX_VALUE;
        for(var segment:segments)if(near(segment,box,.03)){
            double next=segment.point(box.getCenter()).distanceToSqr(box.getCenter());
            if(next<distance){nearest=segment;distance=next;}
        }
        if (nearest != null && nearest.ship() != null) {
            // A rope crossing the edge of a deck must not take over a player supported by that deck.
            for (var frame : CollectorShip.collisionFrames(entity.level(),box.inflate(.12))) {
                var support = frame.support(entity.position(), box, .07);
                if (support != null && Math.abs(support.clearance()) <= .07) return null;
            }
        }
        return nearest;
    }

    /** Native ladders require a wall for W-ascent; the hanging rope intentionally has no solid collision. */
    public static Vec3 climbMotion(LivingEntity actor,Vec3 nativeMotion,boolean jumping){
        var segment=contact(actor);
        if(segment==null)return nativeMotion;
        actor.resetFallDistance();
        var up=segment.down().scale(-1);
        double vertical=nativeMotion.dot(up);
        if(actor.isShiftKeyDown())vertical=0;
        else if(jumping || actor.zza>.02F)vertical=jumping ? .2 : .18;
        else if(actor.zza<-.02F)vertical=-.15;
        else vertical=Math.max(-.12,vertical);
        return nativeMotion.add(up.scale(vertical-nativeMotion.dot(up)));
    }

    static void loaded(CollectorShipLadderBlockEntity ladder){
        if(ladder.getLevel()==null)return;
        synchronized(LOADED){LOADED.computeIfAbsent(ladder.getLevel(),unused->Collections.newSetFromMap(new IdentityHashMap<>())).add(ladder);}
    }
    static void unloaded(CollectorShipLadderBlockEntity ladder){
        synchronized(LOADED){var entries=LOADED.get(ladder.getLevel());if(entries!=null){entries.remove(ladder);if(entries.isEmpty())LOADED.remove(ladder.getLevel());}}
    }
    public static List<Segment> stationarySegments(Level level,AABB area){
        var result=new ArrayList<Segment>();
        synchronized(LOADED){
            var entries=LOADED.get(level);
            if(entries==null)return result;
            for(var ladder:entries)if(!ladder.isRemoved() && ladder.extension()>.025F){
                var segment=ladder.stationarySegment();
                if(segment.bounds().intersects(area))result.add(segment);
            }
        }
        return result;
    }

    private static final class Drum extends HorizontalDirectionalBlock implements EntityBlock {
        Drum(){
            super(BlockBehaviour.Properties.of().strength(3F,8F).noOcclusion());
            registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));
        }
        @Override protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec(){return com.mojang.serialization.MapCodec.unit(this);}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(FACING);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext context){return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());}
        @Override protected BlockState rotate(BlockState state,Rotation rotation){return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));}
        @Override protected BlockState mirror(BlockState state,Mirror mirror){return state.rotate(mirror.getRotation(state.getValue(FACING)));}
        @Override protected VoxelShape getShape(BlockState state,BlockGetter world,BlockPos at,CollisionContext context){
            return switch(state.getValue(FACING)){
                case SOUTH -> Block.box(-3,0,1,19,15,16);
                case WEST -> Block.box(0,0,-3,15,15,19);
                case EAST -> Block.box(1,0,-3,16,15,19);
                default -> Block.box(-3,0,0,19,15,15);
            };
        }
        @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter world,BlockPos at,CollisionContext context){
            return switch(state.getValue(FACING)){
                case SOUTH -> Block.box(1,0,1,15,12,13);
                case WEST -> Block.box(3,0,1,15,12,15);
                case EAST -> Block.box(1,0,1,13,12,15);
                default -> Block.box(1,0,3,15,12,15);
            };
        }
        @Override public BlockEntity newBlockEntity(BlockPos at,BlockState state){return new CollectorShipLadderBlockEntity(at,state);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
            return type==ENTITY.get() ? (world,pos,current,tile)->{
                if(tile instanceof CollectorShipLadderBlockEntity ladder){if(world.isClientSide())ladder.clientTick();else ladder.serverTick();}
            } : null;
        }
        @Override public void setPlacedBy(Level level,BlockPos at,BlockState state,LivingEntity placer,ItemStack item){
            if(!level.isClientSide() && level.getBlockEntity(at) instanceof CollectorShipLadderBlockEntity ladder && placer instanceof Player player)ladder.setOwner(player.getUUID());
        }
        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos at,Player player,BlockHitResult hit){
            if(player instanceof ServerPlayer server && level.getBlockEntity(at) instanceof CollectorShipLadderBlockEntity ladder && ladder.mayUse(server)
                    && !CollectorShipMechanismDamage.useRepair(server,ladder))ladder.command(ladder.direction()!=0 ? 0 : ladder.extension()>.025F ? -1 : 1);
            return (level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME);
        }
    }
}
