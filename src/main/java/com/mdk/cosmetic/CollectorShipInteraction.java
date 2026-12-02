package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A scoped coordinate view, never a teleport or a second player/inventory. */
public final class CollectorShipInteraction {
    private record Actor(Entity entity,Level level,Vec3 position,AABB bounds){}
    private static final ThreadLocal<Actor> ACTOR=new ThreadLocal<>();
    private CollectorShipInteraction(){}

    static <T> T call(CollectorShipWorkshop ship,Entity entity,Supplier<T> action){
        if(ship==null)return action.get();
        var previous=ACTOR.get();
        var actor=previous!=null && previous.entity()==entity ? previous
                : new Actor(entity,ship.level(),ship.backingPosition(entity.position()),ship.backingBounds(entity.getBoundingBox()));
        ACTOR.set(actor);
        try{return action.get();}
        finally{if(previous==null)ACTOR.remove();else ACTOR.set(previous);}
    }
    static void run(CollectorShipWorkshop ship,Entity entity,Runnable action){call(ship,entity,()->{action.run();return null;});}
    static <T> T outside(Supplier<T> action){
        var previous=ACTOR.get();ACTOR.remove();
        try{return action.get();}finally{if(previous!=null)ACTOR.set(previous);}
    }
    public static Level level(Entity entity){var actor=ACTOR.get();return actor!=null && actor.entity()==entity ? actor.level() : null;}
    public static Vec3 position(Entity entity){var actor=ACTOR.get();return actor!=null && actor.entity()==entity ? actor.position() : null;}
    public static AABB bounds(Entity entity){var actor=ACTOR.get();return actor!=null && actor.entity()==entity ? actor.bounds() : null;}

    /** Also used by scheduled pressure plate/tripwire ticks after the contact callback has returned. */
    public static List<Entity> entities(Level level,Entity except,AABB area,Predicate<? super Entity> filter,List<Entity> nativeEntities){
        if(!CollectorShipWorkshop.DIMENSION.equals(level.dimension()))return nativeEntities;
        var result=new ArrayList<>(nativeEntities);
        for(var contact:CollectorShipWorkshop.contacts(level,area))
            if(contact.entity()!=except && !result.contains(contact.entity()) && filter.test(contact.entity()))result.add(contact.entity());
        return result;
    }
    public static <T extends Entity> List<T> entities(Level level,EntityTypeTest<Entity,T> type,AABB area,
            Predicate<? super T> filter,List<T> nativeEntities){
        if(!CollectorShipWorkshop.DIMENSION.equals(level.dimension()))return nativeEntities;
        var result=new ArrayList<>(nativeEntities);
        for(var contact:CollectorShipWorkshop.contacts(level,area)){
            var entity=type.tryCast(contact.entity());
            if(entity!=null && !result.contains(entity) && filter.test(entity))result.add(entity);
        }
        return result;
    }
    public static Boolean nearby(Level level,double x,double y,double z,double range){
        var ship=CollectorShipWorkshop.around(level,new Vec3(x,y,z));
        if(ship==null)return null;
        var point=ship.worldPosition(new Vec3(x,y,z));
        return ship.world().hasNearbyAlivePlayer(point.x,point.y,point.z,range);
    }
    public static Boolean validMenu(net.minecraft.world.inventory.ContainerLevelAccess access,Player player){
        return CollectorShipAccess.valid(access,player);
    }
    public static Boolean validContainer(net.minecraft.world.level.block.entity.BlockEntity container,Player player){
        return CollectorShipAccess.valid(container,player);
    }
    public static net.minecraft.server.level.ServerLevel spawnWorld(Entity entity){
        var ship=CollectorShipWorkshop.around(entity.level(),entity.position());
        return ship==null ? null : ship.world();
    }
    public static void moveSpawn(Entity entity){
        var ship=CollectorShipWorkshop.around(entity.level(),entity.position());
        if(ship==null)return;
        var position=ship.worldPosition(entity.position());
        var velocity=ship.worldPosition(entity.position().add(entity.getDeltaMovement())).subtract(position);
        float yaw=entity.getYRot();
        var forward=ship.worldPosition(entity.position().add(new Vec3(-Math.sin(Math.toRadians(yaw)),0,Math.cos(Math.toRadians(yaw))))).subtract(position);
        ((com.mdk.cosmetic.mixin.CollectorShipEntityLevelAccess)entity).collectorShipSetLevel(ship.world());
        entity.moveTo(position.x,position.y,position.z,(float)Math.toDegrees(Math.atan2(-forward.x,forward.z)),entity.getXRot());
        entity.setDeltaMovement(velocity);
    }
    public static boolean sound(net.minecraft.server.level.ServerLevel level,Player except,double x,double y,double z,
            net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> sound,net.minecraft.sounds.SoundSource source,float volume,float pitch,long seed){
        var ship=CollectorShipWorkshop.around(level,new Vec3(x,y,z));
        if(ship==null)return false;
        var point=ship.worldPosition(new Vec3(x,y,z));
        ship.world().playSeededSound(null,point.x,point.y,point.z,sound,source,volume,pitch,seed);
        return true;
    }
}
