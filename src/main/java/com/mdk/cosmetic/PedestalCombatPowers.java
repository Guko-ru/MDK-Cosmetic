package com.mdk.cosmetic;

import com.mdk.cosmetic.PedestalSkills.Skill;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;




/** Server actions for the equipped source chosen in the combat wheel. */

@EventBusSubscriber(modid=MDKCosmetic.MOD_ID)

public final class PedestalCombatPowers {

    private static final String PARRY_END = "PedestalParryUntil", PARRY_SLOT="PedestalParryHand";

    private PedestalCombatPowers() {}



    public static boolean handles(Skill s) { return baseCooldown(s)>0; }

    private static int baseCooldown(Skill s) {

        return switch(s) {

            case LUNGE -> 8; case FROST_CUT -> 13; case SIPHON, STONE_STANCE, WIND_STEP -> 18;

            case PARRY -> 12; case RIFT_STEP, ARMOR_LIGHTNING -> 16; case GRAVITY, REPRIEVE -> 25;

            case EXECUTION, SECOND_WIND -> 32; case INFERNO -> 20; case AEGIS -> 30; case AFTERIMAGE -> 23;

            default -> 0;

        };

    }

    private static double progress(int rank) { return (Math.clamp(rank,1,100)-1)/99.0; }

    public static int scaled(int rank,int low,int high) { return low+(int)Math.round(progress(rank)*(high-low)); }

    private static int cooldown(int rank,Skill s) {

        double extra=Math.max(0d,(double)rank-100);

        return (int)Math.round(baseCooldown(s)*20*(1-.2*progress(rank)-.1*(extra/(extra+100))));

    }

    public static Component preview(Skill skill,int rank) {

        var value=switch(skill) {

            case LUNGE -> scaled(rank,2,7); case FROST_CUT -> scaled(rank,2,8); case SIPHON -> scaled(rank,3,18);

            case PARRY -> scaled(rank,4,24); case RIFT_STEP -> scaled(rank,3,12); case GRAVITY -> scaled(rank,4,11);

            case EXECUTION -> scaled(rank,10,60); case ARMOR_LIGHTNING -> scaled(rank,8,48); case INFERNO -> scaled(rank,3,12);

            case AEGIS -> scaled(rank,4,20); case REPRIEVE -> scaled(rank,2,12); case STONE_STANCE -> scaled(rank,3,10);

            case SECOND_WIND -> scaled(rank,4,18); case WIND_STEP -> scaled(rank,3,9); case AFTERIMAGE -> scaled(rank,2,8);

            default -> 0;

        };

        return Component.translatable("skill.mdkcosmetic."+skill.key()+".value",value,(cooldown(rank,skill)+19)/20);

    }

    private static long clock(ServerPlayer p) { return p.level().getServer().overworld().getGameTime(); }

    private static String timer(Skill s) { return "PedestalCooldown_"+s.key(); }

    static void writeCooldowns(ServerPlayer p,CompoundTag data) {

        long now=clock(p);

        for (var skill:Skill.values()) if(handles(skill)) data.putInt("Cooldown"+(5+skill.ordinal()),

                (int)Math.clamp(p.getPersistentData().getLongOr(timer(skill), 0L)-now,0,baseCooldown(skill)*20L));

    }



    static boolean cast(ServerPlayer p,Skill skill,EquipmentSlot slot) {

        var item=p.getItemBySlot(slot);

        int rank=PedestalSkills.level(item,skill);

        if (rank<1 || !p.isAlive() || p.isSpectator() || !handles(skill)) return false;

        long now=clock(p);

        var data=p.getPersistentData();

        if (data.getLongOr(timer(skill), 0L)>now) return false;

        boolean used=switch(skill) {

            case LUNGE -> {

                int distance=scaled(rank,2,7);

                var ahead=aim(p,distance+2);

                if(ahead!=null)distance=Math.max(0,Math.min(distance,(int)Math.floor(p.distanceTo(ahead)-1)));

                boolean moved=step(p,distance,ParticleTypes.SWEEP_ATTACK);

                var foes=foes(p,3,true);

                if (!foes.isEmpty()) hurt(p,foes.getFirst(),scaled(rank,4,22));

                yield moved || !foes.isEmpty();

            }

            case FROST_CUT -> {

                var foes=foes(p,6,true);

                for(var foe:foes) {

                    hurt(p,foe,scaled(rank,3,18));

                    foe.addEffect(new MobEffectInstance(MobEffects.SLOWNESS,scaled(rank,2,8)*20,2));

                    flare(p,foe,ParticleTypes.SNOWFLAKE);

                }

                yield !foes.isEmpty();

            }

            case SIPHON -> {

                var foe=aim(p,8);

                if (foe==null) yield false;

                float was=foe.getHealth();

                hurt(p,foe,scaled(rank,3,18));

                p.heal(Math.max(0,was-foe.getHealth())*.5f);

                flare(p,foe,ParticleTypes.CRIMSON_SPORE); yield true;

            }

            case PARRY -> {

                data.putLong(PARRY_END,now+scaled(rank,10,30));

                data.putString(PARRY_SLOT,slot.getName());

                flare(p,p,ParticleTypes.ENCHANTED_HIT); yield true;

            }

            case RIFT_STEP -> step(p,scaled(rank,3,12),ParticleTypes.REVERSE_PORTAL);

            case GRAVITY -> {

                var foes=foes(p,scaled(rank,4,11),false);

                for(var foe:foes){

                    var pull=p.position().subtract(foe.position()).normalize().scale(.6+progress(rank)*.8);

                    foe.push(pull.x,.22,pull.z);foe.hurtMarked=true;

                    flare(p,foe,ParticleTypes.PORTAL);

                }

                yield !foes.isEmpty();

            }

            case EXECUTION -> {

                var foe=aim(p,6);

                if(foe==null)yield false;

                float damage=scaled(rank,10,60);

                if(foe.getHealth()>foe.getMaxHealth()*.30f)damage*=.35f;

                hurt(p,foe,damage);flare(p,foe,ParticleTypes.CRIT);yield true;

            }

            case ARMOR_LIGHTNING -> {

                int count=0;

                for(var foe:foes(p,scaled(rank,5,20),false)) {

                    float damage=ArchonEffects.rayDamage(p,foe);

                    if(damage<=0) continue;

                    hurt(p,foe,damage);

                    PacketDistributor.sendToPlayersTrackingEntityAndSelf(p,new ArchonRayPayload(foe.getX(),foe.getY()+22,foe.getZ(),foe.getX(),foe.getY()+.1,foe.getZ()));

                    if(++count>=8)break;

                }

                yield count>0;

            }

            case INFERNO -> CinderEffects.ignite(p,scaled(rank,4,10),scaled(rank,3,12))>0;

            case AEGIS -> {

                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION,scaled(rank,4,20)*20,scaled(rank,0,3)));

                flare(p,p,ParticleTypes.END_ROD);yield true;

            }

            case REPRIEVE -> {

                p.removeEffect(MobEffects.BLINDNESS);p.removeEffect(MobEffects.POISON);p.removeEffect(MobEffects.WITHER);

                p.removeEffect(MobEffects.DARKNESS);p.heal(scaled(rank,2,12));flare(p,p,ParticleTypes.HAPPY_VILLAGER);yield true;

            }

            case STONE_STANCE -> {

                int ticks=scaled(rank,3,10)*20;

                p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE,ticks,scaled(rank,0,2)));

                p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS,ticks,0));

                flare(p,p,ParticleTypes.ASH);yield true;

            }

            case SECOND_WIND -> {

                p.heal(scaled(rank,4,18));p.getFoodData().eat(scaled(rank,1,5),.3f);

                flare(p,p,ParticleTypes.HEART);yield true;

            }

            case WIND_STEP -> {

                int ticks=scaled(rank,3,9)*20;

                p.addEffect(new MobEffectInstance(MobEffects.SPEED,ticks,scaled(rank,0,2)));

                p.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST,ticks,0));

                flare(p,p,ParticleTypes.CLOUD);yield true;

            }

            case AFTERIMAGE -> {

                int ticks=scaled(rank,2,8)*20;

                p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,ticks,0));

                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,ticks,0));flare(p,p,ParticleTypes.REVERSE_PORTAL);yield true;

            }

            default -> false;

        };

        if(used){

            data.putLong(timer(skill),now+cooldown(rank,skill));

            CollectorStyleNetwork.syncWheel(p);

        }

        return used;

    }



    @SubscribeEvent public static void handleParry(LivingIncomingDamageEvent event) {
        if (parry(event)) event.setCanceled(true);
    }

    public static boolean parry(LivingIncomingDamageEvent event) {
        boolean canceled = false;
        listener: {
            if(!(event.getEntity() instanceof ServerPlayer p) || p.getPersistentData().getLongOr(PARRY_END, 0L)<=clock(p)
    
                    || !(event.getSource().getDirectEntity() instanceof LivingEntity attacker)
    
                    || !(event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK) || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK) || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK_NO_AGGRO))
    
                    || event.getSource().getEntity()!=attacker || !CollectorSwordAbilities.canHit(p,attacker))break listener;
    
            var data=p.getPersistentData();
    
            var slot=EquipmentSlot.OFFHAND.getName().equals(data.getString(PARRY_SLOT))?EquipmentSlot.OFFHAND:EquipmentSlot.MAINHAND;
    
            int rank=PedestalSkills.level(p.getItemBySlot(slot),Skill.PARRY);
    
            data.remove(PARRY_END);
    
            if(rank==0)break listener;
    
            canceled = true;
    
            hurt(p,attacker,scaled(rank,4,24));
    
            flare(p,attacker,ParticleTypes.ENCHANTED_HIT);
    
        
        }
        return canceled;
    }

    private static boolean step(ServerPlayer player,int distance,SimpleParticleType particles) {

        if(player.isPassenger() || player.isSleeping())return false;

        var start=player.position();

        var direction=Vec3.directionFromRotation(0,player.getYRot());

        var level=player.level();

        var landing=start;

        for(int i=1;i<=distance*4;i++){

            var offset=direction.scale(i*.25);

            var bounds=player.getBoundingBox().move(offset);

            if(!level.hasChunksAt(net.minecraft.core.BlockPos.containing(bounds.minX,bounds.minY,bounds.minZ),

                    net.minecraft.core.BlockPos.containing(bounds.maxX,bounds.maxY,bounds.maxZ)) || !level.getWorldBorder().isWithinBounds(bounds)

                    || !level.noCollision(player,bounds)) break;

            landing=start.add(offset);

        }

        if(landing.distanceToSqr(start)<.25)return false;

        flare(player,player,particles);

        player.teleportTo(landing.x,landing.y,landing.z);

        flare(player,player,particles);return true;

    }

    private static List<LivingEntity> foes(ServerPlayer player,int range,boolean cone) {

        var look=player.getLookAngle();

        return player.level().getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(range),

                target->CollectorSwordAbilities.canHit(player,target) && !(target instanceof Player other&&other.isCreative())

                && !CollectorHelperEntities.isDecoy(target) && player.distanceToSqr(target)<=range*range && player.hasLineOfSight(target)

                && (!cone || target.getEyePosition().subtract(player.getEyePosition()).normalize().dot(look)>.42))

                .stream().sorted(Comparator.comparingDouble(player::distanceToSqr)).limit(16).toList();

    }

    private static LivingEntity aim(ServerPlayer player,int range) {

        var eye=player.getEyePosition();var end=eye.add(player.getLookAngle().scale(range));

        var block=player.level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));

        var hit=net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(player,eye,block.getLocation(),

                player.getBoundingBox().expandTowards(player.getLookAngle().scale(range)).inflate(1),

                e->e instanceof LivingEntity target&&CollectorSwordAbilities.canHit(player,target)

                        && !CollectorHelperEntities.isDecoy(target) && !(target instanceof Player other&&other.isCreative()),range*range);

        return hit==null?null:(LivingEntity)hit.getEntity();

    }

    private static void hurt(ServerPlayer player,LivingEntity target,float damage) {

        target.hurtOrSimulate(player.damageSources().indirectMagic(player,player),damage);

    }

    private static void flare(ServerPlayer p,LivingEntity target,SimpleParticleType type){

        p.level().sendParticles(type,target.getX(),target.getY()+target.getBbHeight()*.55,target.getZ(),16,.4,.35,.4,.06);

    }

}

