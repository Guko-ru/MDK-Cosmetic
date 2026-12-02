package com.mdk.cosmetic;

import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;




/** Fast over the first fifty blocks, then drag and gravity progressively take over. */

public final class CollectorCannonball extends Entity {

    private UUID sourceShip,owner;

    private double travelled;

    public CollectorCannonball(EntityType<?> type,Level level){super(type,level);setNoGravity(true);}

    public void launch(UUID source,UUID actor,Vec3 at,Vec3 direction){sourceShip=source;owner=actor;setPos(at);setDeltaMovement(direction.normalize().scale(2.4));}

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){}

    @Override public void tick(){

        super.tick();

        var motion=getDeltaMovement();var start=position();var end=start.add(motion);

        if(level() instanceof ServerLevel server){

            if(tickCount>200 || !server.hasChunkAt(blockPosition()) || !server.getWorldBorder().isWithinBounds(blockPosition())){discard();return;}

            var terrain=server.clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));

            var shipHit=CollectorShip.projectileHit(server,start,end,sourceShip,owner);

            Vec3 hit=shipHit!=null ? shipHit : terrain.getType()!=HitResult.Type.MISS ? terrain.getLocation() : null;

            if(hit!=null){

                setPos(hit);server.sendParticles(ParticleTypes.EXPLOSION,hit.x,hit.y,hit.z,1,0,0,0,0);

                server.sendParticles(ParticleTypes.SMOKE,hit.x,hit.y,hit.z,18,.3,.3,.3,.045);

                server.playSound(null,hit.x,hit.y,hit.z,net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE,net.minecraft.sounds.SoundSource.BLOCKS,.8F,1.2F);discard();return;

            }

            server.sendParticles(ParticleTypes.SMOKE,end.x,end.y,end.z,2,.03,.03,.03,.005);

        }

        travelled+=motion.length();setPos(end);

        if(travelled>50){double excess=Math.min(1,(travelled-50)/24D);setDeltaMovement(motion.scale(.965-excess*.035).add(0,-(.018+excess*.04),0));}

        setYRot((float)Math.toDegrees(Math.atan2(-motion.x,motion.z)));

        setXRot((float)-Math.toDegrees(Math.atan2(motion.y,motion.horizontalDistance())));

    }

    @Override protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag tag = new CompoundTag();
if(sourceShip!=null)tag.store("Ship", net.minecraft.core.UUIDUtil.CODEC,sourceShip);if(owner!=null)tag.store("Owner", net.minecraft.core.UUIDUtil.CODEC,owner);tag.putDouble("Travelled",travelled);tag.putInt("Age",tickCount);
        com.mdk.cosmetic.platform.LegacyValues.write(output, tag);
    }

    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag tag = com.mdk.cosmetic.platform.LegacyValues.read(input);
sourceShip=tag.read("Ship", net.minecraft.core.UUIDUtil.CODEC).isPresent()?tag.read("Ship", net.minecraft.core.UUIDUtil.CODEC).orElse(null):null;owner=tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).isPresent()?tag.read("Owner", net.minecraft.core.UUIDUtil.CODEC).orElse(null):null;travelled=Math.max(0,tag.getDoubleOr("Travelled", 0D));tickCount=Math.max(0,tag.getIntOr("Age", 0));}

    @Override public boolean isPickable(){return false;}

    @Override

    public boolean hurtServer(net.minecraft.server.level.ServerLevel world, net.minecraft.world.damagesource.DamageSource source, float damage) {

        return false;

    }

}

