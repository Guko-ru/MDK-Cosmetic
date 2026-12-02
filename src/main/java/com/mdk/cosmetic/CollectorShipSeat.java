package com.mdk.cosmetic;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.registries.DeferredHolder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;




/** A server-driven mount keeps steering and its camera attached to the same moving deck. */

public final class CollectorShipSeat extends Entity {

    private static final EntityDataAccessor<Optional<net.minecraft.world.entity.EntityReference<LivingEntity>>> SHIP=SynchedEntityData.defineId(CollectorShipSeat.class,EntityDataSerializers.OPTIONAL_LIVING_ENTITY_REFERENCE);

    private static final EntityDataAccessor<Vector3f> LOCAL=SynchedEntityData.defineId(CollectorShipSeat.class,EntityDataSerializers.VECTOR3);

    private static final EntityDataAccessor<Float> PILOT_YAW=SynchedEntityData.defineId(CollectorShipSeat.class,EntityDataSerializers.FLOAT);

    private static final EntityDataAccessor<Float> STEERING=SynchedEntityData.defineId(CollectorShipSeat.class,EntityDataSerializers.FLOAT);

    public static final DeferredHolder<EntityType<?>, EntityType<CollectorShipSeat>> TYPE =

            MDKCosmetic.ENTITY_TYPES.register("ship_seat", () -> EntityType.Builder.of(CollectorShipSeat::new, MobCategory.MISC)

                    .sized(.05F, .05F).noSave().noSummon().clientTrackingRange(12).updateInterval(1)

                    .build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:ship_seat"))));



    private double wheelChangedAt=-1;

    private float wheelFrom,wheelTarget;



    private CollectorShipSeat(EntityType<?> type, Level level) {

        super(type, level);

        noPhysics = true;

        setNoGravity(true);

    }



    static void register() {}

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {

        builder.define(SHIP,Optional.empty());builder.define(LOCAL,new Vector3f());

        builder.define(PILOT_YAW,0F);builder.define(STEERING,0F);

    }

    void attach(UUID ship,Vec3 local){entityData.set(SHIP,(Optional.of(ship)).map(net.minecraft.world.entity.EntityReference<LivingEntity>::new));entityData.set(LOCAL,local.toVector3f());}

    public UUID ship(){return entityData.get(SHIP).map(net.minecraft.world.entity.EntityReference::getUUID).orElse(null);}

    public Vec3 local(){var at=entityData.get(LOCAL);return new Vec3(at.x,at.y,at.z);}

    /** Presentation only: the mount still supplies the single authoritative pilot position. */

    public void pilotPose(float localYaw,float steering){

        entityData.set(PILOT_YAW,net.minecraft.util.Mth.wrapDegrees(localYaw));

        entityData.set(STEERING,Float.isFinite(steering) ? Math.clamp(steering,-1F,1F) : 0);

    }

    public float localYaw(){return entityData.get(PILOT_YAW);}

    public float steering(float partial){return wheelAngle(partial)/48F;}

    /** The same 48-degree travel and eight-tick easing as the visible helm wheel. */

    public float wheelAngle(float partial){

        if(wheelChangedAt<0)return wheelTarget;

        double progress=Math.clamp((level().getGameTime()+partial-wheelChangedAt)/8.0,0,1);

        progress=progress*progress*(3-2*progress);

        return wheelFrom+(wheelTarget-wheelFrom)*(float)progress;

    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){

        super.onSyncedDataUpdated(key);

        if(STEERING.equals(key)){

            float target=entityData.get(STEERING)*48;

            if(target!=wheelTarget){wheelFrom=wheelAngle(0);wheelTarget=target;wheelChangedAt=level().getGameTime();}

        }

    }

    @Override public boolean shouldRiderSit(){return false;}

    @Override protected void positionRider(Entity rider,Entity.MoveFunction movement) {

        movement.accept(rider,getX(),getY(),getZ());

    }

    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag data = com.mdk.cosmetic.platform.LegacyValues.read(input);
}

    @Override protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag data = new CompoundTag();

        com.mdk.cosmetic.platform.LegacyValues.write(output, data);
    }



    private final net.minecraft.world.entity.InterpolationHandler mdk$motion = new net.minecraft.world.entity.InterpolationHandler(this, 2);
    @Override public net.minecraft.world.entity.InterpolationHandler getInterpolation() { return mdk$motion; }



    @Override public void tick() {

        super.tick();

        if(level().isClientSide() && ship()!=null){

            var pose=com.mdk.cosmetic.client.CollectorShipRenderer.physicsPose(ship());

            if(pose!=null){setPos(pose.toWorld(local()));return;}

        }

        if (level().isClientSide()) {
            mdk$motion.interpolate();
        } else if (!level().isClientSide() && !isVehicle() && tickCount > 2) {

            discard();

        }

    }

    @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel world, net.minecraft.world.damagesource.DamageSource source, float damage) { return false; }

}

