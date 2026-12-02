package com.mdk.cosmetic;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;




final class HelperMimics {

    private static final String TAG="MDKMimicDecoy";

    private static final Map<UUID,Decoy> ACTIVE=new HashMap<>();

    private record Decoy(Mob mob,long expires) {}

    private HelperMimics() {}



    static void register(){

        MinecraftForge.EVENT_BUS.addListener((EntityJoinLevelEvent e)->{

            if(!e.getLevel().isClientSide && e.loadedFromDisk() && isDecoy(e.getEntity()))e.setCanceled(true);

        });

        MinecraftForge.EVENT_BUS.addListener((LivingDropsEvent e)->{if(isDecoy(e.getEntity()))e.setCanceled(true);});

        MinecraftForge.EVENT_BUS.addListener((LivingExperienceDropEvent e)->{if(isDecoy(e.getEntity()))e.setDroppedExperience(0);});

        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.entity.living.LivingConversionEvent.Pre e)->{if(isDecoy(e.getEntity()))e.setCanceled(true);});

        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract e)->{if(isDecoy(e.getTarget()))e.setCanceled(true);});

        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.entity.living.LivingChangeTargetEvent e)->{

            if(isDecoy(e.getEntity()) && e.getNewTarget()!=null && !hostile(e.getNewTarget())) e.setCanceled(true);

        });

        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.entity.living.LivingHurtEvent e)->{

            if(e.getSource().getEntity() instanceof Mob mob && isDecoy(mob)

                    && (!hostile(e.getEntity()) || e.getSource().getDirectEntity()==mob && e.getSource().is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)))e.setCanceled(true);

        });

        MinecraftForge.EVENT_BUS.addListener((AttackEntityEvent e)->{

            if(isDecoy(e.getTarget()) && e.getTarget().getPersistentData().read(TAG, net.minecraft.core.UUIDUtil.CODEC).orElse(null).equals(e.getEntity().getUUID()))e.setCanceled(true);

        });

    }

    static boolean isDecoy(net.minecraft.world.entity.Entity mob){return mob.getPersistentData().read(TAG, net.minecraft.core.UUIDUtil.CODEC).isPresent();}

    static void summon(ServerPlayer owner,int form){

        var level=owner.serverLevel();

        int reach=4+CollectorHelpers.rank(owner,1,3);

        var start=CollectorHelpers.aim(owner, reach);

        var pos=net.minecraft.core.BlockPos.containing(start.subtract(owner.getLookAngle().scale(.15)));

        if(!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos) || !owner.mayInteract(level,pos))return;

        if(!(HelperSkills.FORMS.get(form).mob().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED) instanceof Mob mob))return;

        mob.snapTo(Vec3.atBottomCenterOf(pos).x, pos.getY(), Vec3.atBottomCenterOf(pos).z,owner.getYRot(),0);

        if(!level.noCollision(mob))return;

        mob.targetSelector.removeAllGoals(goal->true);

        if(mob instanceof net.minecraft.world.entity.monster.Vindicator)

            mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_AXE));

        mob.setPersistenceRequired();

        mob.getPersistentData().store(TAG, net.minecraft.core.UUIDUtil.CODEC,owner.getUUID());

        mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(20);

        mob.setHealth(20);

        if(mob instanceof Warden warden)preventDigging(warden);

        recall(owner);

        if(!level.addFreshEntity(mob))return;

        ACTIVE.put(owner.getUUID(),new Decoy(mob,level.getGameTime()+400+CollectorHelpers.rank(owner,1,2)*60+CollectorHelpers.rank(owner,1,0)*20));

        CollectorHelpers.data(owner).putBoolean("Away1",true);

        level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,mob.getX(),mob.getY()+mob.getBbHeight()*.5,mob.getZ(),16,.24,.36,.24,.045);

        CollectorHelpers.signal(owner,1);

    }

    static void tick(ServerPlayer owner){

        var active=ACTIVE.get(owner.getUUID());

        if(active==null)return;

        var mob=active.mob;

        var level=owner.serverLevel();

        if(!owner.isAlive() || !CollectorHelpers.enabled(owner,1) || !mob.isAlive() || mob.level()!=level

                || level.getGameTime()>=active.expires || !level.isPositionEntityTicking(mob.blockPosition())){recall(owner);return;}

        if(mob.tickCount%10!=0)return;

        if(mob instanceof Warden warden)preventDigging(warden);

        double reach=16;

        var target=mob.getTarget();

        if(!hostile(target) || target.distanceToSqr(mob)>reach*reach){

            target=level.getEntitiesOfClass(Mob.class,mob.getBoundingBox().inflate(reach),

                        e->hostile(e) && e.distanceToSqr(mob)<=reach*reach && mob.hasLineOfSight(e)).stream()

                    .min(java.util.Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);

            if(mob instanceof Warden warden){

                if(target!=null){

                    warden.increaseAngerAt(target,120,false);

                    warden.setAttackTarget(target);

                }else warden.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);

            }else mob.setTarget(target);

        }

        for(var hostile:level.getEntitiesOfClass(Mob.class,mob.getBoundingBox().inflate(5),enemy->enemy instanceof Enemy

                && !(enemy instanceof Creeper || enemy instanceof Warden) && !isDecoy(enemy) && enemy.getTarget()==owner && enemy.hasLineOfSight(mob))) {

            // Wolves retain the skeleton's native avoidance behavior.

            if(mob instanceof net.minecraft.world.entity.animal.wolf.Wolf && hostile instanceof net.minecraft.world.entity.monster.AbstractSkeleton)continue;

            hostile.setTarget(mob);

        }

    }

    private static void preventDigging(Warden warden) {

        // The mimic bypasses normal spawn initialization, so the dig memory may be missing.

        warden.getBrain().setMemoryWithExpiry(MemoryModuleType.DIG_COOLDOWN, Unit.INSTANCE, 1_200);

    }

    private static boolean hostile(LivingEntity entity){

        return entity instanceof Enemy && entity.isAlive() && !isDecoy(entity)

                && !(entity instanceof CollectorHelperEntities.Guard);

    }

    static void recall(ServerPlayer owner){

        discard(owner.getUUID());

        CollectorHelpers.data(owner).remove("Away1");

        if(!owner.hasDisconnected())CollectorHelpers.sync(owner);

    }

    static void discard(UUID id){var decoy=ACTIVE.remove(id);if(decoy!=null)decoy.mob.discard();}

}

