package com.mdk.cosmetic;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;




public final class ShardGuardEffects {

    public static final Identifier HEALTH=Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"shard_guard_set_health");

    public static final TagKey<EntityType<?>> IMMUNE=TagKey.create(Registries.ENTITY_TYPE,Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"immune_to_shard_guard_freeze"));

    private static final String ANCHOR="MDKShardFreeze";

    private ShardGuardEffects(){}

    public static final class WaterWalking extends MobEffect {

        public WaterWalking(){super(MobEffectCategory.BENEFICIAL,0x6CE8FF);}

    }

    public static final class Frozen extends MobEffect {

        public Frozen(){super(MobEffectCategory.HARMFUL,0x91DFFF,ParticleTypes.SNOWFLAKE);

            addAttributeModifier(Attributes.MOVEMENT_SPEED,Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"ice_root"),-1,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);}

        @Override public boolean shouldApplyEffectTickThisTick(int duration,int amplifier){return true;}

        @Override public void onEffectStarted(LivingEntity e,int amplifier){

            super.onEffectStarted(e,amplifier);

            var tag=new net.minecraft.nbt.CompoundTag();tag.putDouble("X",e.getX());tag.putDouble("Y",e.getY());tag.putDouble("Z",e.getZ());

            e.getPersistentData().put(ANCHOR,tag);

        }

        @Override public boolean applyEffectTick(net.minecraft.server.level.ServerLevel world, LivingEntity e,int amplifier){

            e.setDeltaMovement(Vec3.ZERO);e.fallDistance=0;

            if(e instanceof Mob mob)mob.getNavigation().stop();

            if(!e.level().isClientSide()&&e.getPersistentData().contains(ANCHOR)){

                var t=e.getPersistentData().getCompoundOrEmpty(ANCHOR);double x=t.getDoubleOr("X", 0D),y=t.getDoubleOr("Y", 0D),z=t.getDoubleOr("Z", 0D);

                if(e.distanceToSqr(x,y,z)>1e-8){

                    if(e instanceof ServerPlayer p)p.connection.teleport(x,y,z,p.getYRot(),p.getXRot());else e.setPos(x,y,z);

                }

            }

            return true;

        }

    }

    public static int bonusHearts(int tier){return switch(tier){case 1->5;case 2->10;case 3->20;case 4->30;default->0;};}

    public static void update(ServerPlayer p){

        int bonus=0;

        for(int tier=1;tier<=4;tier++)if(CollectorArmorTiers.fullSet(p,tier))bonus=bonusHearts(tier)*2;

        var health=p.getAttribute(Attributes.MAX_HEALTH);

        if(health!=null){

            var old=health.getModifier(HEALTH);

            if(old==null && bonus>0 || old!=null && old.amount()!=bonus){

                health.removeModifier(HEALTH);

                if(bonus>0)health.addTransientModifier(new AttributeModifier(HEALTH,bonus,AttributeModifier.Operation.ADD_VALUE));

                if(p.getHealth()>p.getMaxHealth())p.setHealth(p.getMaxHealth());

            }

        }

        int boots=CollectorArmorTiers.tier(p,EquipmentSlot.FEET);

        boolean water=CollectorArmorFuel.powered(p,boots)&&(boots==1&&CollectorEquipmentData.t1Flag(p,"WaterWalking")

                || boots==4&&CinderEffects.enabled(p,"WaterWalk"));

        if(water){if(!p.hasEffect(MDKCosmetic.SHARD_WATER_WALKING.holder())||p.getEffect(MDKCosmetic.SHARD_WATER_WALKING.holder()).getDuration()<30)

            p.addEffect(new MobEffectInstance(MDKCosmetic.SHARD_WATER_WALKING.holder(),80,0,false,false,true));}

        else p.removeEffect(MDKCosmetic.SHARD_WATER_WALKING.holder());

        boolean breath=CollectorArmorFuel.powered(p,EquipmentSlot.HEAD)

                &&(CollectorArmorTiers.tier(p,EquipmentSlot.HEAD)==1&&CollectorEquipmentData.t1Flag(p,"WaterBreathing")

                ||ArchonEffects.wears(p,EquipmentSlot.HEAD)&&ArchonEffects.enabled(p,"WaterBreathing"));

        if(breath){

            var old=p.getEffect(MobEffects.WATER_BREATHING);

            if(old==null||old.getDuration()<220&&CollectorEquipmentEffects.armorPotion(old)){p.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING,240,0,false,false,false));CollectorEquipmentData.flag(p,"T1BreathApplied",true);}

        }else if(CollectorEquipmentData.flag(p,"T1BreathApplied")){

            if(CollectorEquipmentEffects.armorPotion(p.getEffect(MobEffects.WATER_BREATHING)))p.removeEffect(MobEffects.WATER_BREATHING);

            CollectorEquipmentData.flag(p,"T1BreathApplied",false);

        }

    }

    public static boolean canFreeze(LivingEntity e){return (e instanceof Player||e instanceof Mob)&&e.isAlive()&&!e.getType().builtInRegistryHolder().is(IMMUNE);}

    public static void onHit(Pre event){

        if(!(event.getEntity() instanceof ServerPlayer p)||event.getNewDamage()<=0

                ||!CollectorArmorFuel.powered(p,EquipmentSlot.CHEST)

                ||!(CollectorArmorTiers.tier(p,EquipmentSlot.CHEST)==1&&CollectorEquipmentData.t1Flag(p,"IceSpikes")||ArchonEffects.wears(p,EquipmentSlot.CHEST)&&ArchonEffects.enabled(p,"IceSpikes")))return;

        if(event.getSource().getEntity() instanceof LivingEntity attacker&&attacker!=p&&canFreeze(attacker)){

            attacker.removeEffect(MDKCosmetic.SHARD_FROZEN.holder());

            attacker.addEffect(new MobEffectInstance(MDKCosmetic.SHARD_FROZEN.holder(),40,0,false,true,true));

            p.level().sendParticles(ParticleTypes.SNOWFLAKE,attacker.getX(),attacker.getY()+1,attacker.getZ(),16,.35,.65,.35,.02);

        }

    }

    public static boolean onKnockback(LivingKnockBackEvent e){
        boolean canceled = false;
        listener: {
    if(e.getEntity().hasEffect(MDKCosmetic.SHARD_FROZEN.holder()))canceled = true;
        }
        return canceled;
    }

}

