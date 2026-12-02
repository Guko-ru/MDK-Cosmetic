package com.mdk.cosmetic.progression;

import net.minecraft.world.entity.EntityTypes;



import java.util.List;

import java.util.UUID;

import net.minecraft.core.BlockPos;

import net.minecraft.core.particles.ParticleTypes;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.network.chat.Component;

import net.minecraft.network.syncher.*;

import net.minecraft.server.level.*;

import net.minecraft.sounds.*;

import net.minecraft.util.Mth;

import net.minecraft.world.BossEvent;

import net.minecraft.world.damagesource.DamageSource;

import net.minecraft.world.entity.*;

import net.minecraft.world.entity.ai.attributes.*;

import net.minecraft.world.level.Level;

import net.minecraft.world.phys.Vec3;



public final class ArenaMimic extends PathfinderMob implements ArenaOpponent {

    public static final List<EntityType<? extends Mob>> FORMS=List.of(EntityTypes.PIG,EntityTypes.COW,EntityTypes.SHEEP,

            EntityTypes.WOLF,EntityTypes.FOX,EntityTypes.GOAT);

    private static final EntityDataAccessor<Integer> FORM=SynchedEntityData.defineId(ArenaMimic.class,EntityDataSerializers.INT);

    private final ServerBossEvent bar=new ServerBossEvent(java.util.UUID.randomUUID(), Component.translatable("entity.mdkcosmetic.arena_mimic"),

            BossEvent.BossBarColor.PURPLE,BossEvent.BossBarOverlay.NOTCHED_10);

    private UUID challenger;

    private BlockPos center;

    private int cycle;

    private boolean struck;

    private Vec3 dash=Vec3.ZERO;



    public ArenaMimic(EntityType<? extends PathfinderMob> type,Level world) {

        super(type,world);setNoGravity(true);setPersistenceRequired(); xpReward=0;

    }

    static AttributeSupplier.Builder attributes() {

        return createMobAttributes().add(Attributes.MAX_HEALTH,10000).add(Attributes.ATTACK_DAMAGE,200)

                .add(Attributes.MOVEMENT_SPEED,.8).add(Attributes.FLYING_SPEED,1.0).add(Attributes.KNOCKBACK_RESISTANCE,.8);

    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { super.defineSynchedData(b); b.define(FORM,0); }

    public int form() { return entityData.get(FORM); }

    public UUID challenger() { return challenger; }

    public BlockPos center() { return center; }

    void prepare(ServerPlayer p,BlockPos c) {

        challenger=p.getUUID();center=c.immutable(); entityData.set(FORM,random.nextInt(FORMS.size()));

        setHealth(getMaxHealth()); updateBar();

    }

    private void updateBar() {

        bar.setName(Component.translatable("arena.mdkcosmetic.champion",FORMS.get(form()).getDescription(),

                Mth.ceil(getHealth()),Mth.ceil(getMaxHealth())));

        bar.setProgress(getHealth()/getMaxHealth());

    }

    @Override public void startSeenByPlayer(ServerPlayer p) {super.startSeenByPlayer(p);bar.addPlayer(p);}

    @Override public void stopSeenByPlayer(ServerPlayer p) {super.stopSeenByPlayer(p);bar.removePlayer(p);}

    private ServerPlayer fighter(DamageSource source) {

        if (!(level() instanceof ServerLevel world) || challenger==null) return null;

        var p=world.getServer().getPlayerList().getPlayer(challenger);

        if (p==null || p.level()!=world || !p.isAlive() || p.isSpectator()) return null;

        var sourceEntity=source.getEntity();

        if (sourceEntity==p) return p;

        if (sourceEntity instanceof com.mdk.cosmetic.CollectorEchoEntity echo && echo.owner().filter(challenger::equals).isPresent()) return p;

        if (sourceEntity instanceof OwnableEntity pet && challenger.equals(pet.getOwnerReference() == null ? null : pet.getOwnerReference().getUUID())) return p;

        return null;

    }

    @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel serverWorld, DamageSource source,float amount) {

        if (fighter(source)==null) return false;

        return super.hurtServer(serverWorld, source,amount);

    }

    @Override public void die(DamageSource source) {

        if(dead) return;

        super.die(source);

        ServerPlayer winner=fighter(source);

        if(dead && winner!=null) ArenaMatches.victory(winner.level(),winner,this);

    }

    @Override protected void customServerAiStep(net.minecraft.server.level.ServerLevel serverWorld) {

        super.customServerAiStep(serverWorld);

        if(!(level() instanceof ServerLevel world) || !isAlive())return;

        if(center==null || challenger==null || !(world.getPlayerByUUID(challenger) instanceof ServerPlayer p)

                || !ArenaMatches.active(world,this)) { discard();return; }

        if(!p.isAlive() || p.isSpectator())return;

        if(tickCount%5==0) updateBar();

        Vec3 target=p.position().add(0,p.getBbHeight()*.53,0);

        var heading=target.subtract(position());

        setYRot((float)(Mth.atan2(heading.z,heading.x)*180/Math.PI)-90);setYBodyRot(getYRot());setYHeadRot(getYRot());

        cycle=(cycle+1)%52;

        if(cycle<26) {

            double t=(tickCount+getId())*.09;

            var orbit=target.add(4.5*Math.cos(t),2.0+Math.sin(t*.7),4.5*Math.sin(t));

            setDeltaMovement(getDeltaMovement().scale(.42).add(orbit.subtract(position()).normalize().scale(.57)));

        } else if(cycle<34) {

            setDeltaMovement(getDeltaMovement().scale(.34));

            if(cycle==26) world.playSound(null,blockPosition(),ActorSounds.CAST.get(),SoundSource.HOSTILE,1.2f,.62f);

            world.sendParticles(ParticleTypes.REVERSE_PORTAL,getX(),getY()+.7,getZ(),4,.45,.45,.45,.05);

        } else {

            if(cycle==34) {dash=heading.normalize().scale(1.42);struck=false;}

            setDeltaMovement(cycle<44?dash:getDeltaMovement().scale(.55));

            if(!struck && getBoundingBox().inflate(.85).intersects(p.getBoundingBox()) && hasLineOfSight(p)) {

                struck=true;

                p.hurtOrSimulate(damageSources().mobAttack(this),(float)getAttributeValue(Attributes.ATTACK_DAMAGE));

                world.playSound(null,blockPosition(),ActorSounds.IMPACT.get(),SoundSource.HOSTILE,1.4f,.8f);

            }

        }

    }

    @Override protected SoundEvent getHurtSound(DamageSource s) { return ActorSounds.WOUND.get(); }

    @Override protected SoundEvent getDeathSound() { return ActorSounds.FADE.get(); }

    @Override public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag t = new CompoundTag();


        super.addAdditionalSaveData(output);

        if(center!=null)t.putLong("Arena",center.asLong());if(challenger!=null)t.store("Challenger",net.minecraft.core.UUIDUtil.CODEC,challenger);

        t.putInt("Mask",form());

    
        com.mdk.cosmetic.platform.LegacyValues.write(output, t);
    }

    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag t = com.mdk.cosmetic.platform.LegacyValues.read(input);


        super.readAdditionalSaveData(input); if(t.contains("Arena"))center=BlockPos.of(t.getLongOr("Arena",0L));

        if(t.read("Challenger",net.minecraft.core.UUIDUtil.CODEC).isPresent())challenger=t.read("Challenger",net.minecraft.core.UUIDUtil.CODEC).orElseThrow();

        entityData.set(FORM,Math.clamp(t.getIntOr("Mask",0),0,FORMS.size()-1));updateBar();

    }

}

