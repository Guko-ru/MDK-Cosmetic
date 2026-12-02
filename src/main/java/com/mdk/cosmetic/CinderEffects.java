package com.mdk.cosmetic;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
public final class CinderEffects {
    private static final Identifier REACH=Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_reach"),SWIM=Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_swim");
    private CinderEffects(){}
    public static boolean wears(LivingEntity p,EquipmentSlot slot){return CollectorArmorTiers.tier(p,slot)==4;}
    private static boolean powered(ServerPlayer p,EquipmentSlot slot){return wears(p,slot)&&CollectorArmorFuel.powered(p,4);}
    public static boolean enabled(Player p,String key){return key.equals("WaterWalk")&&!CollectorEquipmentData.tag(p).contains("T4WaterWalk") || CollectorEquipmentData.flag(p,"T4"+key);}
    public static int reach(Player p){int n=CollectorEquipmentData.get(p,"T4Reach");return n==0?45:Math.clamp(n,10,100);}
    public static int swim(Player p){return Math.clamp(CollectorEquipmentData.get(p,"T4SwimSpeed"),0,40);}
    private static void modifier(AttributeInstance a,Identifier id,boolean use,double amount,AttributeModifier.Operation operation){
        if(a==null)return;var old=a.getModifier(id);if(old!=null&&(!use||Math.abs(old.amount()-amount)>1e-8))a.removeModifier(id);if(use&&!a.hasModifier(id))a.addTransientModifier(new AttributeModifier(id,amount,operation));
    }
    private static void marker(ServerPlayer p,net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect,boolean enabled){
        if(enabled){if(!p.hasEffect(effect)||p.getEffect(effect).getDuration()<30)p.addEffect(new MobEffectInstance(effect,80,0,false,false,false));}else p.removeEffect(effect);
    }
    public static void update(ServerPlayer p){
        modifier(p.getAttribute(Attributes.BLOCK_INTERACTION_RANGE),REACH,powered(p,EquipmentSlot.HEAD),reach(p)/10D-4.5,AttributeModifier.Operation.ADD_VALUE);
        modifier(p.getAttribute(net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.wrapAsHolder(net.minecraftforge.common.ForgeMod.SWIM_SPEED.get())),SWIM,powered(p,EquipmentSlot.LEGS)&&enabled(p,"SwimBoost"),swim(p)/10D,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        marker(p,CinderRegistry.LAVA_VISION.holder(),powered(p,EquipmentSlot.HEAD)&&enabled(p,"LavaVision"));
        marker(p,CinderRegistry.LAVA_WALK.holder(),powered(p,EquipmentSlot.FEET)&&enabled(p,"LavaWalk"));
        if(powered(p,EquipmentSlot.LEGS)&&enabled(p,"FireImmunity"))p.clearFire();

    }
    public static boolean onDamage(LivingHurtEvent event){
        boolean canceled = false;
        listener: {
    if(event.getEntity() instanceof ServerPlayer p&&powered(p,EquipmentSlot.LEGS)&&enabled(p,"FireImmunity")&&event.getSource().is(DamageTypeTags.IS_FIRE)){canceled = true;p.clearFire();}
        }
        return canceled;
    }
    public static int ignite(ServerPlayer p){
        int rank=PedestalSkills.level(p.getItemBySlot(EquipmentSlot.CHEST),PedestalSkills.Skill.INFERNO);
        return rank<=0?0:ignite(p,PedestalCombatPowers.scaled(rank,4,10),PedestalCombatPowers.scaled(rank,3,12));
    }
    static int ignite(ServerPlayer p,int radius,int seconds){
        int count=0;var l=p.level();
        for(var victim:l.getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(radius),LivingEntity::isAlive)){
            if(!CollectorSwordAbilities.canHit(p,victim)||CollectorHelperEntities.isDecoy(victim)||victim.distanceToSqr(p)>radius*radius)continue;
            if(victim instanceof ServerPlayer other&&(!enabled(p,"InfernoPlayers")||!p.level().getGameRules().get(net.minecraft.world.level.gamerules.GameRules.PVP)||other.isCreative()||other.isSpectator()||!p.canHarmPlayer(other)))continue;
            victim.igniteForSeconds(seconds);count++;
        }
        if(!p.mayBuild())return count;int fires=0;var center=p.blockPosition();
        for(var at:BlockPos.betweenClosed(center.offset(-radius,-radius,-radius),center.offset(radius,radius,radius))){
            if(at.distSqr(center)>radius*radius||!l.hasChunkAt(at)||!l.isEmptyBlock(at)||!l.mayInteract(p,at)||!p.mayInteract(l,at))continue;boolean flammable=false;
            for(var d:Direction.values()){var neighbor=at.relative(d);if(l.getBlockState(neighbor).isFlammable(l,neighbor,d.getOpposite())){flammable=true;break;}}
            if(flammable){var fire=BaseFireBlock.getState(l,at);if(fire.canSurvive(l,at)){l.setBlock(at,fire,3);if(++fires>=32)break;}}
        }return count+fires;
    }
}
