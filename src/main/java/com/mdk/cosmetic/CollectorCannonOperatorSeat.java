package com.mdk.cosmetic;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;
/** A relative operator anchor moves around the breech; it never teleports the player's connection. */
public final class CollectorCannonOperatorSeat extends Entity {
    private static final EntityDataAccessor<Optional<net.minecraft.world.entity.EntityReference<LivingEntity>>> SHIP=SynchedEntityData.defineId(CollectorCannonOperatorSeat.class,EntityDataSerializers.OPTIONAL_LIVING_ENTITY_REFERENCE);
    private static final EntityDataAccessor<org.joml.Vector3fc> FEET=SynchedEntityData.defineId(CollectorCannonOperatorSeat.class,EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Boolean> SITTING=SynchedEntityData.defineId(CollectorCannonOperatorSeat.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> WALK=SynchedEntityData.defineId(CollectorCannonOperatorSeat.class,EntityDataSerializers.FLOAT);
    public static final DeferredHolder<EntityType<?>,EntityType<CollectorCannonOperatorSeat>> TYPE=MDKCosmetic.ENTITY_TYPES.register("cannon_operator",()->EntityType.Builder.of(CollectorCannonOperatorSeat::new,MobCategory.MISC)
            .sized(.05F,.05F).noSave().noSummon().clientTrackingRange(12).updateInterval(1).build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.Identifier.parse("mdkcosmetic:cannon_operator"))));
    private CollectorShipCannonBlockEntity gun;
    private Vec3 from=Vec3.ZERO,target=Vec3.ZERO;
    private Vec3 serverFeet;
    private Vec3 entryFeet;
    private long changedAt=-1;
    private CollectorCannonOperatorSeat(EntityType<?> type,Level level){super(type,level);noPhysics=true;setNoGravity(true);}
    static void register(){}
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){builder.define(SHIP,Optional.empty());builder.define(FEET,new Vector3f());builder.define(SITTING,false);builder.define(WALK,0F);}
    public UUID ship(){return entityData.get(SHIP).map(net.minecraft.world.entity.EntityReference::getUUID).orElse(null);}
    public Vec3 local(float partial){
        var vector=entityData.get(FEET);var destination=new Vec3(vector.x(),vector.y(),vector.z());
        if(!level().isClientSide())return serverFeet==null?destination:serverFeet;
        if(changedAt<0)return destination;
        return from.lerp(target,Math.clamp((level().getGameTime()+partial-changedAt)/2D,0,1));
    }
    public float walkAmount(){return entityData.get(WALK);}
    @Override public boolean shouldRiderSit(){return entityData.get(SITTING);}
    static CollectorCannonOperatorSeat mount(ServerPlayer actor,CollectorShipCannonBlockEntity cannon){
        var workshop=CollectorShipWorkshop.at(cannon.getLevel(),cannon.getBlockPos());
        var world=workshop==null?cannon.getLevel():workshop.world();if(world==null || actor.level()!=world || actor.isPassenger())return null;
        var seat=TYPE.get().create(world, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);if(seat==null)return null;seat.gun=cannon;
        seat.entryFeet=workshop==null?actor.position():workshop.shipPose().toLocal(actor.position());
        seat.entityData.set(SITTING,cannon.seatedOperator());seat.entityData.set(SHIP,(Optional.ofNullable(workshop==null?null:workshop.identity())).map(net.minecraft.world.entity.EntityReference::<LivingEntity>of));
        var feet=seat.desired();if(feet==null)return null;
        if(!cannon.seatedOperator() && !seat.safeStanding(actor,seat.worldFeet(feet))){actor.displayClientMessage(net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.cannon.operator_space"),true);return null;}
        seat.serverFeet=feet;seat.entityData.set(FEET,feet.toVector3f());seat.setPos(seat.worldFeet(feet));
        CollectorShip.worldMovement(actor);
        if(!world.addFreshEntity(seat))return null;
        if(!actor.startRiding(seat, true, true)){seat.discard();return null;}
        seat.positionRider(actor);actor.connection.resetPosition();return seat;
    }
    private Vec3 desired(){
        if(gun==null || gun.getLevel()==null || gun.isRemoved())return null;
        var workshop=CollectorShipWorkshop.at(gun.getLevel(),gun.getBlockPos());
        var relative=workshop==null?gun.getBlockPos():gun.getBlockPos().subtract(workshop.core());
        return gun.operatorFeet(relative).add(workshop==null?new Vec3(.5,.5,.5):Vec3.ZERO);
    }
    private Vec3 worldFeet(Vec3 local){
        if(gun!=null){var workshop=CollectorShipWorkshop.at(gun.getLevel(),gun.getBlockPos());if(workshop!=null && workshop.shipPose()!=null)return workshop.shipPose().toWorld(local);}
        if(ship()!=null && level().isClientSide()){var pose=com.mdk.cosmetic.client.CollectorShipRenderer.physicsPose(ship());if(pose!=null)return pose.toWorld(local);}
        return local;
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        if(FEET.equals(key) && level().isClientSide()){var v=entityData.get(FEET);var next=new Vec3(v.x(),v.y(),v.z());from=changedAt<0?next:local(0);target=next;changedAt=level().getGameTime();}
        super.onSyncedDataUpdated(key);
    }
    private final net.minecraft.world.entity.InterpolationHandler mdk$motion = new net.minecraft.world.entity.InterpolationHandler(this, 3);
    @Override public net.minecraft.world.entity.InterpolationHandler getInterpolation() { return mdk$motion; }
    @Override public void tick(){
        super.tick();
        if(level().isClientSide()){
            if(ship()!=null)setPos(worldFeet(local(1)));
            else mdk$motion.interpolate();
            return;
        }
        if(gun==null || gun.isRemoved() || !isVehicle() || CollectorShipMechanismDamage.disabled(gun)){if(tickCount>1)discard();return;}
        var next=desired();if(next==null){discard();return;}
        var previous=local(0);double distance=previous.distanceTo(next);
        var world=worldFeet(next);var rider=getFirstPassenger();
        boolean safe=gun.seatedOperator() || safeStanding(rider,world);
        if(!safe){next=previous;world=worldFeet(previous);distance=0;}
        serverFeet=next;entityData.set(FEET,next.toVector3f());entityData.set(WALK,(float)Math.min(1,distance*5));
        setPos(world);if(rider!=null){positionRider(rider);rider.resetFallDistance();if(rider instanceof ServerPlayer actor)actor.connection.resetPosition();}
    }
    private boolean safeStanding(Entity actor,Vec3 feet){
        if(actor==null)return false;
        var box=actor.getBoundingBox().move(feet.subtract(actor.position())).deflate(.015);
        if(!level().noCollision(actor,box))return false;
        for(var frame:CollectorShip.collisionFrames(level(),box.inflate(.3,1,.3)))if(frame.support(feet,box,.7)!=null)return true;
        var below=net.minecraft.core.BlockPos.containing(feet.add(0,-.1,0));return !level().getBlockState(below).getCollisionShape(level(),below).isEmpty();
    }
    public void release(ServerPlayer actor){
        var feet=exitFeet(actor);actor.stopRiding();actor.setPos(feet);actor.setDeltaMovement(Vec3.ZERO);actor.resetFallDistance();CollectorShip.teleported(actor);actor.connection.resetPosition();discard();
    }
    private Vec3 exitFeet(ServerPlayer actor){
        if(!shouldRiderSit() || gun==null || gun.getLevel()==null)return position();
        var workshop=CollectorShipWorkshop.at(gun.getLevel(),gun.getBlockPos());var relative=workshop==null?gun.getBlockPos():gun.getBlockPos().subtract(workshop.core());
        var forward=gun.localDirection().multiply(1,0,1).normalize();var right=new Vec3(-forward.z,0,forward.x);
        for(double distance:new double[]{1.0,1.45,1.95,2.3,2.7})for(double side:new double[]{0,.65,-.65}){
            var local=new Vec3(relative.getX(),relative.getY()-.5,relative.getZ()).subtract(forward.scale(distance)).add(right.scale(side));
            if(workshop==null)local=local.add(.5,.5,.5);
            var world=worldFeet(local);if(safeStanding(actor,world))return world;
        }
        if(entryFeet!=null){var world=worldFeet(entryFeet);if(safeStanding(actor,world))return world;}
        return position();
    }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger){return position();}
    @Override protected void positionRider(Entity rider,Entity.MoveFunction move){move.accept(rider,getX(),getY(),getZ());}
    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
}
    @Override protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }
    @Override
    public boolean hurtServer(net.minecraft.server.level.ServerLevel world, net.minecraft.world.damagesource.DamageSource source, float damage) {
        return false;
    }
}
