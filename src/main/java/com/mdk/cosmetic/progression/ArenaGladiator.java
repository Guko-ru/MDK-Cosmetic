package com.mdk.cosmetic.progression;



import com.mdk.cosmetic.CollectorArmorTiers;

import com.mdk.cosmetic.CollectorSwordProgress;

import com.mdk.cosmetic.PedestalCombatPowers;

import com.mdk.cosmetic.PedestalSkills;

import com.mdk.cosmetic.PedestalSkills.Skill;

import net.minecraft.core.BlockPos;

import net.minecraft.core.component.DataComponents;

import net.minecraft.core.particles.ParticleTypes;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.sounds.SoundEvent;

import net.minecraft.world.InteractionHand;

import net.minecraft.world.damagesource.DamageSource;

import net.minecraft.world.effect.*;

import net.minecraft.world.entity.*;

import net.minecraft.world.entity.ai.attributes.*;

import net.minecraft.world.entity.ai.goal.*;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.component.ItemAttributeModifiers;

import net.minecraft.world.level.Level;



public final class ArenaGladiator extends PathfinderMob implements ArenaOpponent {

    private static final Skill[] BLADES={Skill.FROST_CUT,Skill.SIPHON,Skill.GRAVITY,Skill.EXECUTION,Skill.LUNGE};

    private static final Skill[] WARDS={Skill.AEGIS,Skill.WIND_STEP,Skill.SECOND_WIND,Skill.ARMOR_LIGHTNING,Skill.INFERNO};

    private int style,castDelay;

    private BlockPos arena;

    public ArenaGladiator(EntityType<? extends PathfinderMob> type,Level level) {

        super(type,level);setPersistenceRequired();setCanPickUpLoot(false);xpReward=0;

    }

    static AttributeSupplier.Builder attributes() {

        return createMobAttributes().add(Attributes.MAX_HEALTH,5000).add(Attributes.ATTACK_DAMAGE,100)

                .add(Attributes.MOVEMENT_SPEED,.34).add(Attributes.KNOCKBACK_RESISTANCE,.5).add(Attributes.FOLLOW_RANGE,48);

    }

    public void prepare(BlockPos center,int number) {

        arena=center.immutable();style=number%BLADES.length;castDelay=20+random.nextInt(50);

        var blade=CollectorSwordProgress.create(4);

        // The weapon supplies its appearance and trained skill. The arena defines the melee damage.

        blade.set(DataComponents.ATTRIBUTE_MODIFIERS,ItemAttributeModifiers.EMPTY);

        PedestalSkills.setLevel(blade,BLADES[style],35+random.nextInt(66));

        equip(EquipmentSlot.MAINHAND,blade);

        for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}) {

            var stack=new ItemStack(CollectorArmorTiers.piece(4,slot));

            if(WARDS[style].applies(stack))PedestalSkills.setLevel(stack,WARDS[style],35+random.nextInt(66));

            equip(slot,stack);

        }

        setHealth(getMaxHealth());

        setCustomName(ArenaMatches.label("house."+style,number+1));

    }

    private void equip(EquipmentSlot slot,ItemStack stack){setItemSlot(slot,stack);setDropChance(slot,0);}

    @Override public BlockPos center(){return arena;}

    @Override protected void registerGoals(){

        goalSelector.addGoal(1,new FloatGoal(this));

        goalSelector.addGoal(2,new MeleeAttackGoal(this,1.17,true));

    }

    @Override protected void customServerAiStep(net.minecraft.server.level.ServerLevel serverWorld){

        if(!(level() instanceof ServerLevel w) || arena==null || !ArenaMatches.active(w,arena,getUUID())){discard();return;}

        if (getTarget()==null || !getTarget().isAlive() || (tickCount+getId())%32==0)

            setTarget(ArenaMatches.target(w,arena,this));

        var target=getTarget();

        if(target!=null && --castDelay<=0 && distanceToSqr(target)<144 && hasLineOfSight(target)) {

            if(random.nextBoolean())blade(w,target); else ward(w,target);

            castDelay=65+random.nextInt(55);

        }

        super.customServerAiStep(serverWorld);

    }

    private void blade(ServerLevel w,LivingEntity target){

        var skill=BLADES[style];int rank=PedestalSkills.level(getMainHandItem(),skill);if(rank<1)return;

        float damage=PedestalCombatPowers.scaled(rank,3,18);

        var source=damageSources().mobAttack(this);

        switch(skill) {

            case FROST_CUT -> {target.hurtOrSimulate(source,damage);target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS,20*PedestalCombatPowers.scaled(rank,2,8),2),this);}

            case SIPHON -> {float old=target.getHealth();if(target.hurtOrSimulate(source,damage))heal(Math.max(0,old-target.getHealth())*.5f);}

            case GRAVITY -> {var pull=position().subtract(target.position()).normalize().scale(.6+rank*.008);target.push(pull.x,.22,pull.z);target.syncVelocity=true;}

            case EXECUTION -> {float hit=PedestalCombatPowers.scaled(rank,10,60);target.hurtOrSimulate(source,target.getHealth()<=target.getMaxHealth()*.30f?hit:hit*.35f);}

            case LUNGE -> {var dir=target.position().subtract(position()).normalize();setDeltaMovement(dir.scale(.5+rank*.01).add(0,.18,0));syncVelocity=true;if(distanceToSqr(target)<16)target.hurtOrSimulate(source,damage);}

        }

        swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);

        w.sendParticles(style==0?ParticleTypes.SNOWFLAKE:style==2?ParticleTypes.PORTAL:ParticleTypes.CRIT,target.getX(),target.getY()+1,target.getZ(),5,.3,.4,.3,.03);

    }

    private void ward(ServerLevel w,LivingEntity target){

        var skill=WARDS[style];int rank=0;

        for(var item:com.mdk.cosmetic.platform.ArmorSlots.of(this)) if(skill.applies(item))rank=PedestalSkills.level(item,skill);

        if(rank<1)return;

        switch(skill) {

            case AEGIS -> addEffect(new MobEffectInstance(MobEffects.ABSORPTION,20*PedestalCombatPowers.scaled(rank,4,20),PedestalCombatPowers.scaled(rank,0,3)));

            case WIND_STEP -> {int ticks=20*PedestalCombatPowers.scaled(rank,3,9);addEffect(new MobEffectInstance(MobEffects.SPEED,ticks,PedestalCombatPowers.scaled(rank,0,2)));addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST,ticks,0));}

            case SECOND_WIND -> heal(PedestalCombatPowers.scaled(rank,4,18));

            case ARMOR_LIGHTNING -> target.hurtOrSimulate(damageSources().mobAttack(this),PedestalCombatPowers.scaled(rank,8,48));

            case INFERNO -> target.igniteForSeconds(PedestalCombatPowers.scaled(rank,3,12));

        }

        w.sendParticles(skill==Skill.INFERNO?ParticleTypes.FLAME:ParticleTypes.ELECTRIC_SPARK,getX(),getY()+1,getZ(),6,.45,.65,.45,.03);

    }

    @Override public boolean hurtServer(net.minecraft.server.level.ServerLevel serverWorld, DamageSource source,float damage) {

        return ArenaOpponent.allowed(source.getEntity(),this) && super.hurtServer(serverWorld, source,damage);

    }

    @Override public void die(DamageSource source) {

        if(dead)return;super.die(source);

        if(dead && level() instanceof ServerLevel w)ArenaMatches.defeated(w,arena,getUUID());

    }

    @Override protected SoundEvent getHurtSound(DamageSource s){return ActorSounds.WOUND.get();}

    @Override protected SoundEvent getDeathSound(){return ActorSounds.FADE.get();}

    @Override public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        CompoundTag t = new CompoundTag();
super.addAdditionalSaveData(output);if(arena!=null)t.putLong("Arena",arena.asLong());t.putInt("Style",style);t.putInt("Spell",castDelay);
        com.mdk.cosmetic.platform.LegacyValues.write(output, t);
    }

    @Override public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        CompoundTag t = com.mdk.cosmetic.platform.LegacyValues.read(input);
super.readAdditionalSaveData(input);arena=t.contains("Arena")?BlockPos.of(t.getLongOr("Arena",0L)):null;style=Math.clamp(t.getIntOr("Style",0),0,BLADES.length-1);castDelay=t.getIntOr("Spell",0);}

}