package com.mdk.cosmetic;

import net.minecraft.world.entity.LivingEntity;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import org.joml.Vector3f;




/** A hit becomes a visible, damageable anchor attached to the target's local hull coordinates. */

public final class CollectorHarpoonProjectile extends Entity {

    private static final EntityDataAccessor<Optional<net.minecraft.world.entity.EntityReference<LivingEntity>>> SOURCE=SynchedEntityData.defineId(CollectorHarpoonProjectile.class,EntityDataSerializers.OPTIONAL_LIVING_ENTITY_REFERENCE),

            TARGET=SynchedEntityData.defineId(CollectorHarpoonProjectile.class,EntityDataSerializers.OPTIONAL_LIVING_ENTITY_REFERENCE);

    private static final EntityDataAccessor<org.joml.Vector3fc> MUZZLE=SynchedEntityData.defineId(CollectorHarpoonProjectile.class,EntityDataSerializers.VECTOR3),

            ANCHOR=SynchedEntityData.defineId(CollectorHarpoonProjectile.class,EntityDataSerializers.VECTOR3);

    private static final EntityDataAccessor<Float> HEALTH=SynchedEntityData.defineId(CollectorHarpoonProjectile.class,EntityDataSerializers.FLOAT);

    private static final EntityDataAccessor<Integer> COLOR=SynchedEntityData.defineId(CollectorHarpoonProjectile.class,EntityDataSerializers.INT);

    private UUID owner,gun;

    private ResourceKey<Level> backing;

    private BlockPos gunPosition=BlockPos.ZERO;

    private double travelled;

    public CollectorHarpoonProjectile(EntityType<?> type,Level level){super(type,level);setNoGravity(true);}

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){

        builder.define(SOURCE,Optional.empty());builder.define(TARGET,Optional.empty());builder.define(MUZZLE,new Vector3f());builder.define(ANCHOR,new Vector3f());builder.define(HEALTH,20F);builder.define(COLOR,0xAD63ED);

    }

    public UUID sourceShip(){return entityData.get(SOURCE).map(net.minecraft.world.entity.EntityReference::getUUID).orElse(null);}

    public UUID targetShip(){return entityData.get(TARGET).map(net.minecraft.world.entity.EntityReference::getUUID).orElse(null);}

    public Vec3 muzzleLocal(){return vector(entityData.get(MUZZLE));}

    public Vec3 anchorLocal(){return vector(entityData.get(ANCHOR));}

    public boolean attached(){return targetShip()!=null;}

    public float health(){return entityData.get(HEALTH);}

    public int color(){return entityData.get(COLOR);}

    private static Vec3 vector(org.joml.Vector3fc value){return new Vec3(value.x(),value.y(),value.z());}

    public void launch(UUID source,UUID actor,Vec3 muzzle,Vec3 direction,CollectorShipHarpoonBlockEntity cannon){

        entityData.set(SOURCE,(Optional.of(source)).map(net.minecraft.world.entity.EntityReference::<LivingEntity>of));owner=actor;gun=cannon.identity();backing=cannon.getLevel().dimension();gunPosition=cannon.getBlockPos().immutable();

        entityData.set(COLOR,CollectorResonanceData.mix(cannon.primary(),cannon.secondary(),.5));

        var pose=CollectorShip.shipPose(level(),source);entityData.set(MUZZLE,(pose==null?Vec3.ZERO:pose.toLocal(muzzle)).toVector3f());

        setPos(muzzle);setDeltaMovement(direction.normalize().scale(2.1));

    }

    private CollectorShipHarpoonBlockEntity gun(){

        if(!(level() instanceof ServerLevel server) || backing==null)return null;

        var storage=server.getServer().getLevel(backing);

        if(storage==null || !storage.hasChunkAt(gunPosition))return null;

        return storage.getBlockEntity(gunPosition) instanceof CollectorShipHarpoonBlockEntity cannon && cannon.identity().equals(gun)?cannon:null;

    }

    public Vec3 sourcePoint(){

        var pose=CollectorShip.shipPose(level(),sourceShip());return pose==null?null:pose.toWorld(muzzleLocal());

    }

    @Override public void tick(){

        super.tick();

        if(level() instanceof ServerLevel server){

            var cannon=gun();

            if(cannon==null || !getUUID().equals(cannon.projectile()) || !CollectorShip.shipActive(server,sourceShip()) || CollectorShipMechanismDamage.disabled(cannon)){

                breakLink();return;

            }

            var sourcePose=CollectorShip.shipPose(server,sourceShip());

            var workshop=CollectorShipWorkshop.at(cannon.getLevel(),cannon.getBlockPos());

            if(workshop==null || sourcePose==null){breakLink();return;}

            var relative=cannon.getBlockPos().subtract(workshop.core());

            entityData.set(MUZZLE,cannon.localMuzzle(relative).toVector3f());

            if(attached()){

                var targetPose=CollectorShip.shipPose(server,targetShip());

                if(targetPose==null || !CollectorShip.shipActive(server,targetShip())){breakLink();return;}

                var at=targetPose.toWorld(anchorLocal());

                if(sourcePose.toWorld(muzzleLocal()).distanceToSqr(at)>CollectorShipHarpoon.MAX_CHAIN*CollectorShipHarpoon.MAX_CHAIN){breakLink();return;}

                setPos(at);setDeltaMovement(Vec3.ZERO);resetFallDistance();return;

            }

            var start=position();var motion=getDeltaMovement();var end=start.add(motion);

            if(tickCount>100 || travelled>CollectorShipHarpoon.MAX_CHAIN || !server.hasChunkAt(blockPosition())){breakLink();return;}

            var terrain=server.clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));

            var hit=CollectorShip.harpoonHit(server,start,end,sourceShip());

            if(hit!=null && (terrain.getType()==HitResult.Type.MISS || start.distanceToSqr(hit.worldPoint())<start.distanceToSqr(terrain.getLocation()))){

                entityData.set(TARGET,(Optional.of(hit.ship())).map(net.minecraft.world.entity.EntityReference::<LivingEntity>of));entityData.set(ANCHOR,hit.localPoint().toVector3f());

                setPos(hit.worldPoint());setDeltaMovement(Vec3.ZERO);noPhysics=true;

                cannon.attach(getUUID(),hit.ship(),hit.localPoint(),sourcePose.toWorld(muzzleLocal()).distanceTo(hit.worldPoint()));

                server.playSound(null,getX(),getY(),getZ(),net.minecraft.sounds.SoundEvents.CHAIN_HIT,net.minecraft.sounds.SoundSource.BLOCKS,1.5F,.6F);

                return;

            }

            if(terrain.getType()!=HitResult.Type.MISS){breakLink();return;}

            travelled+=motion.length();setPos(end);

        }else if(attached()){

            var pose=CollectorShip.shipPose(level(),targetShip());if(pose!=null)setPos(pose.toWorld(anchorLocal()));

        }else setPos(position().add(getDeltaMovement()));

        var motion=getDeltaMovement();

        if(motion.lengthSqr()>.00001){setYRot((float)Math.toDegrees(Math.atan2(-motion.x,motion.z)));setXRot((float)-Math.toDegrees(Math.atan2(motion.y,motion.horizontalDistance())));}

    }

    private void breakLink(){var cannon=gun();if(cannon!=null)cannon.lost(getUUID());discard();}

    @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel serverWorld, DamageSource source,float amount){

        if(level().isClientSide() || !attached() || amount<=0 || isInvulnerableToBase(source))return false;

        float remaining=health()-amount;entityData.set(HEALTH,Math.max(0,remaining));

        markHurt();

        if(remaining<=0){

            ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,getX(),getY(),getZ(),18,.25,.25,.25,.12);breakLink();

        }

        return true;

    }

    @Override public boolean isPickable(){return attached();}

    @Override public boolean canBeCollidedWith(Entity other){return false;}

    @Override public float getPickRadius(){return .22F;}

    @Override protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();


        if(sourceShip()!=null)tag.store("Source", net.minecraft.core.UUIDUtil.CODEC,sourceShip());if(targetShip()!=null)tag.store("Target", net.minecraft.core.UUIDUtil.CODEC,targetShip());if(owner!=null)tag.store("Owner", net.minecraft.core.UUIDUtil.CODEC,owner);if(gun!=null)tag.store("Gun", net.minecraft.core.UUIDUtil.CODEC,gun);

        if(backing!=null)tag.putString("Backing",backing.identifier().toString());tag.putLong("GunPosition",gunPosition.asLong());tag.putFloat("Health",health());tag.putInt("Color",color());

        var m=muzzleLocal();tag.putDouble("Mx",m.x);tag.putDouble("My",m.y);tag.putDouble("Mz",m.z);var a=anchorLocal();tag.putDouble("Ax",a.x);tag.putDouble("Ay",a.y);tag.putDouble("Az",a.z);tag.putDouble("Travelled",travelled);

    
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }

    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);


        entityData.set(SOURCE,tag.read("Source", net.minecraft.core.UUIDUtil.CODEC).map(net.minecraft.world.entity.EntityReference::<LivingEntity>of));entityData.set(TARGET,tag.read("Target", net.minecraft.core.UUIDUtil.CODEC).map(net.minecraft.world.entity.EntityReference::<LivingEntity>of));

        owner=tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent()?tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null):null;gun=tag.read("Gun", net.minecraft.core.UUIDUtil.CODEC).isPresent()?tag.read("Gun", net.minecraft.core.UUIDUtil.CODEC).orElse(null):null;

        var dimension=Identifier.tryParse(tag.getStringOr("Backing", ""));backing=dimension==null?null:ResourceKey.create(Registries.DIMENSION,dimension);gunPosition=BlockPos.of(tag.getLongOr("GunPosition", 0L));

        entityData.set(HEALTH,Math.clamp(tag.getFloatOr("Health", 0F),0,20));entityData.set(MUZZLE,finite(tag,"Mx","My","Mz"));entityData.set(ANCHOR,finite(tag,"Ax","Ay","Az"));

        entityData.set(COLOR,tag.contains("Color")?tag.getIntOr("Color", 0)&0xFFFFFF:0xAD63ED);

        travelled=Math.max(0,tag.getDoubleOr("Travelled", 0D));noPhysics=attached();

    }

    private static Vector3f finite(CompoundTag tag,String x,String y,String z){

        double a=tag.getDoubleOr(x, 0D),b=tag.getDoubleOr(y, 0D),c=tag.getDoubleOr(z, 0D);return Double.isFinite(a)&&Double.isFinite(b)&&Double.isFinite(c)?new Vector3f((float)a,(float)b,(float)c):new Vector3f();

    }

}

