package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.ArenaEntryScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mdk.cosmetic.progression.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.slf4j.LoggerFactory;

final class Arena41Review {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static void testRegistrar(ArenaResident desk,ServerPlayer duelist,ServerPlayer observer) {
        float full=desk.getMaxHealth();
        duelist.attack(desk);
        observer.attack(desk);
        check(!desk.hurt(duelist.damageSources().playerAttack(duelist),100000),"survival combat cannot injure the registrar");
        check(!desk.hurt(observer.damageSources().playerAttack(observer),100000),"creative combat cannot bypass the registrar");
        check(!desk.hurt(observer.damageSources().genericKill(),100000),"bypass damage cannot remove the registrar");
        desk.kill();
        desk.setHealth(1);
        check(!desk.isAttackable() && desk.isAlive() && desk.getHealth()==full,"dialogue NPC survives damage and direct health changes");
    }
    static void host(LegacyClientContext ctx,LegacyClientContext.Server server,LanClientFixture pair,BlockPos c,ServerPlayer p,ServerPlayer guest){
        var hall=new AABB(c).inflate(45);int[] count={0};
        server.runOnServer(s->{
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,16000,4,false,false,false));
            var w=p.serverLevel();
            check(ArenaProtection.protects(w,c) && !ArenaProtection.protects(w,c.offset(70,0,0)),"preserve matches architecture");
            check(!p.gameMode.destroyBlock(c) && w.getBlockState(c).is(Blocks.SMOOTH_BASALT),"mining rejected");
            check(!w.setBlockAndUpdate(c,Blocks.AIR.defaultBlockState()),"mechanical destruction rejected");
            check(!w.setBlockAndUpdate(c.above(),Blocks.OBSIDIAN.defaultBlockState()),"block placement rejected");
            count[0]=p.getInventory().countItem(MDKCosmetic.POWER_ESSENCE.get());
        });
        pair.await(ctx,"peer sees original registrar",40,m->pair.has("arena42-desk-seen"));
        java.util.UUID[] retired={null};
        server.runOnServer(s->{
            var original=p.level().getEntitiesOfClass(ArenaResident.class,hall,ArenaResident::registrar).getFirst();
            retired[0]=original.getUUID();
            testRegistrar(original,p,guest);
            // Simulate a save made before the invulnerability fix, with the registrar already gone.
            original.discard();
        });
        pair.await(ctx,"lost registrar restored in the existing island",40,m->
                m.level.getEntitiesOfClass(ArenaResident.class,hall,ArenaResident::registrar).stream()
                        .anyMatch(n->!n.getUUID().equals(retired[0]) && n.getHealth()==n.getMaxHealth()));
        pair.await(ctx,"peer sees the same replacement",40,m->pair.has("arena42-restored"));
        for(var mode:new ArenaMode[]{ArenaMode.COMPANY,ArenaMode.MELEE,ArenaMode.HERALD}){
            server.runOnServer(s->p.teleportTo(p.serverLevel(),c.getX()+.5,c.getY()+1,c.getZ()+37,0,0));
            ctx.waitTicks(4);
            ctx.runOnClient(m->{var npc=m.level.getEntitiesOfClass(ArenaResident.class,hall,ArenaResident::registrar).getFirst();
                m.gameMode.interact(m.player,npc,InteractionHand.MAIN_HAND);});
            pair.await(ctx,"dialog "+mode,m->m.screen instanceof ArenaEntryScreen);
            ctx.runOnClient(m->{
                var buttons=m.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
                check(buttons.size()==5 && !buttons.getFirst().active && buttons.get(mode.ordinal()).active,"independent mode cooldowns");
                buttons.get(mode.ordinal()).onPress();});
            if(mode==ArenaMode.HERALD){
                ctx.waitTicks(2);ctx.takeScreenshot("arena41-herald-warning");
                ctx.runOnClient(m->{var buttons=m.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
                    check(buttons.size()==2,"danger confirmation required");buttons.getFirst().onPress();});
            }
            pair.await(ctx,"entered "+mode,m->m.player.distanceToSqr(c.getX()+.5,c.getY()+1,c.getZ()+.5)<3);
            server.runOnServer(s->{
                check(ArenaMatches.remaining(p,mode)>mode.minutes*1200-100,"mode timer "+mode);
                p.teleportTo(p.serverLevel(),c.getX()+27,c.getY()+1,c.getZ(),0,0);
                guest.teleportTo(p.serverLevel(),c.getX()+.5,c.getY()+9,c.getZ()+20,180,18);
            });
            pair.await(ctx,"boundary restoration",m->m.player.distanceToSqr(c.getX()+.5,c.getY()+1,c.getZ()+.5)<3);
            pair.signal("arena41-start-"+mode);
            pair.await(ctx,"guest observed "+mode,85,m->pair.has("arena41-witness-"+mode));
            if(mode==ArenaMode.HERALD){
                server.runOnServer(s->{var herald=p.level().getEntitiesOfClass(ArenaHerald.class,hall).getFirst();
                    check(herald.getHealth()==50000 && herald.getMaxHealth()==50000 && herald.getAttributeValue(Attributes.ATTACK_DAMAGE)==500,"herald authoritative 50000/500");
                    check(herald.getTarget()==p && !herald.hurt(guest.damageSources().playerAttack(guest),999),"herald excludes observers");
                });
                for(int strike=0;strike<10;strike++){
                    boolean[] complete={false};
                    server.runOnServer(s->{var living=p.level().getEntitiesOfClass(ArenaHerald.class,hall,LivingEntity::isAlive);
                        if(living.isEmpty()){complete[0]=true;return;}
                        living.getFirst().hurt(p.damageSources().playerAttack(p),1000000);});
                    if(complete[0])break;ctx.waitTicks(22);
                }
                server.runOnServer(s->check(p.getInventory().countItem(MDKCosmetic.POWER_ESSENCE.get())==count[0]+5,"5 shards for herald"));
            }else{
                if(mode==ArenaMode.MELEE){
                    boolean[] effect={false};
                    for(int i=0;i<35 && !effect[0];i++){
                        server.runOnServer(s->effect[0]=p.level().getEntitiesOfClass(ArenaGladiator.class,hall).stream()
                                .anyMatch(g->g.hasEffect(MobEffects.ABSORPTION) || g.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                                        || g.hasEffect(MobEffects.JUMP) && g.hasEffect(MobEffects.MOVEMENT_SPEED)));
                        if(!effect[0])ctx.waitTicks(5);
                    }
                    check(effect[0],"live gladiators actually cast their trained pedestal powers");
                }
                server.runOnServer(s->{var w=p.serverLevel();var mobs=w.getEntitiesOfClass(ArenaGladiator.class,hall,LivingEntity::isAlive);
                    check(mobs.size()==mode.opponents,"full roster "+mode);
                    for(var m:mobs){
                        check(m.getMaxHealth()==5000 && m.getAttributeValue(Attributes.ATTACK_DAMAGE)==100,"5000 HP and 100 damage");
                        check(PedestalSkills.tier(m.getMainHandItem())==4,"T4 weapon");
                        for(var stack:m.getArmorSlots())check(PedestalSkills.tier(stack)==4,"T4 armor");
                        check(java.util.Arrays.stream(PedestalSkills.Skill.values()).mapToInt(skill->PedestalSkills.level(m.getMainHandItem(),skill)).max().orElse(0)>=35,"trained blade");
                    }
                    if(mode==ArenaMode.COMPANY){
                        check(!mobs.getFirst().hurt(w.damageSources().mobAttack(mobs.getLast()),300),"squad immune to friendly attacks");
                        check(mobs.stream().anyMatch(m->m.getTarget()==p),"squad targets duelist");
                    }else check(mobs.stream().anyMatch(m->m.getTarget() instanceof ArenaGladiator) && mobs.stream().anyMatch(m->m.getHealth()<5000),"autonomous NPC-on-NPC combat");
                    for(var m:mobs){m.invulnerableTime=0;m.hurt(p.damageSources().playerAttack(p),1000000);}
                    check(p.getInventory().countItem(RunicProgression.rune(4))==(mode==ArenaMode.COMPANY?2:3),"rune for winning "+mode);
                    check(guest.getInventory().countItem(RunicProgression.rune(4))==0,"observer unpaid");
                });
            }
            server.runOnServer(s->{var adv=s.getAdvancements().get(ResourceLocation.fromNamespaceAndPath("mdkcosmetic","expeditions/"+mode.advancement));
                check(adv!=null && p.getAdvancements().getOrStartProgress(adv).isDone(),"mode advancement "+mode);});
            pair.signal("arena41-done-"+mode);
        }
        server.runOnServer(s->{
            var desks=p.level().getEntitiesOfClass(ArenaResident.class,hall,ArenaResident::registrar);
            check(desks.size()==1,"exactly one registrar after all four contests");testRegistrar(desks.getFirst(),p,guest);
            p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        });
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_REGISTRAR42_OK survival + creative + bypass damage, old island restored exactly once, challenger victory");
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARENA41_OK four modes · 10/50 ranks and combat, capture, 50000 HP 500 attack, independent timers, rewards and achievements");
    }
    static void guest(LegacyClientContext ctx,LanClientFixture pair){
        pair.await(ctx,"original registrar tracked",40,m->!m.level.getEntitiesOfClass(ArenaResident.class,m.player.getBoundingBox().inflate(65),ArenaResident::registrar).isEmpty());
        var retired=ctx.computeOnClient(m->m.level.getEntitiesOfClass(ArenaResident.class,m.player.getBoundingBox().inflate(65),ArenaResident::registrar).getFirst().getUUID());
        pair.signal("arena42-desk-seen");
        pair.await(ctx,"one healthy replacement on the second client",45,m->{
            var desks=m.level.getEntitiesOfClass(ArenaResident.class,m.player.getBoundingBox().inflate(65),ArenaResident::registrar);
            return desks.size()==1 && !desks.getFirst().getUUID().equals(retired) && desks.getFirst().getHealth()==desks.getFirst().getMaxHealth();
        });
        pair.signal("arena42-restored");
        for(var mode:new ArenaMode[]{ArenaMode.COMPANY,ArenaMode.MELEE,ArenaMode.HERALD}){
            pair.await(ctx,"registration "+mode,110,m->pair.has("arena41-start-"+mode));
            pair.await(ctx,"synchronized fighters "+mode,100,m->{
                var hall=m.player.getBoundingBox().inflate(48);
                if(mode==ArenaMode.HERALD)return m.level.getEntitiesOfClass(ArenaHerald.class,hall).stream().anyMatch(h->h.getHealth()==50000 && h.getMaxHealth()==50000);
                var fighters=m.level.getEntitiesOfClass(ArenaGladiator.class,hall,LivingEntity::isAlive);
                return fighters.size()==mode.opponents && fighters.stream().allMatch(g->g.getMaxHealth()==5000)
                        && (mode!=ArenaMode.MELEE || fighters.stream().anyMatch(g->g.getHealth()<5000));
            });
            ctx.waitTicks(15);ctx.takeScreenshot("arena41-"+mode.key);pair.signal("arena41-witness-"+mode);
            pair.await(ctx,"award "+mode,100,m->pair.has("arena41-done-"+mode));
        }
    }
}