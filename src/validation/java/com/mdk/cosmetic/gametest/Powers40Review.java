package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.CollectorCombatWheel.Choice;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mdk.cosmetic.client.*;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.network.PacketDistributor;

final class Powers40Review {
    private static final BlockPos AT=new BlockPos(248,175,245);
    private static final double X=AT.getX()+.5,Y=AT.getY(),Z=AT.getZ()+.5;
    private static final Choice[] CHOICES={Choice.LUNGE_MAIN,Choice.FROST_CUT_OFF,Choice.SIPHON_MAIN,Choice.PARRY_OFF,
            Choice.RIFT_STEP_OFF,Choice.GRAVITY_MAIN,Choice.EXECUTION_OFF,Choice.ARMOR_LIGHTNING,Choice.INFERNO,
            Choice.AEGIS,Choice.REPRIEVE,Choice.STONE_STANCE,Choice.SECOND_WIND,Choice.WIND_STEP,Choice.TAUNT,Choice.AFTERIMAGE};
    private static ServerPlayer peer(MinecraftServer game,LanClientFixture f){
        return game.getPlayerList().getPlayers().stream().filter(p->!p.getScoreboardName().equals(f.read("host"))).findFirst().orElseThrow();
    }
    private static void ensure(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    private static void checkFearBeforeTaunt(ServerPlayer player,Husk mob) {
        player.hurt(player.damageSources().mobAttack(mob),4);
        var data=mob.getPersistentData();
        ensure(data.hasUUID("MDKFrightened") && data.getUUID("MDKFrightened").equals(player.getUUID())
                && data.getLong("MDKFrightenedUntil")>player.level().getGameTime() && mob.getTarget()==null,
                "passive fear reacts to a real attacker before casting taunt");
    }
    static void host(LegacyClientContext ctx,LegacyClientContext.Server server,LanClientFixture f){
        Husk[] target={null};
        server.runOnServer(s->{
            var w=s.overworld();var p=peer(s,f);var observer=s.getPlayerList().getPlayerByName(f.read("host"));
            p.closeContainer();p.setGameMode(GameType.SURVIVAL);
            observer.setGameMode(GameType.CREATIVE);observer.teleportTo(w,X+6,Y,Z+4,110,0);
            p.teleportTo(w,X,Y,Z,0,0);
            for(var at:BlockPos.betweenClosed(AT.offset(-9,-1,-8),AT.offset(9,-1,16)))w.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
            for(var slot:List.of(EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND,EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET)){
                var stack=slot.getType()==EquipmentSlot.Type.HAND?CollectorSwordProgress.create(4):new ItemStack(CollectorArmorTiers.piece(4,slot));
                for(var skill:PedestalSkills.branches(stack)) PedestalSkills.setLevel(stack,skill,100);
                p.setItemSlot(slot,stack);
            }
        });
        f.signal("p40-start");
        f.await(ctx,"repeated holds are stable on guest",m->f.has("p40-input"));
        for(var choice:CHOICES){
            server.runOnServer(s->{
                var p=peer(s,f);var w=s.overworld();
                if(target[0]!=null)target[0].discard();
                p.teleportTo(w,X,Y,Z,0,0);p.setDeltaMovement(0,0,0);p.removeAllEffects();p.clearFire();
                p.setHealth(Math.min(10,p.getMaxHealth()));p.getFoodData().setFoodLevel(8);
                var mob=EntityType.HUSK.create(w);
                mob.setNoAi(true);mob.setPersistenceRequired();mob.moveTo(X,Y,Z+3,180,0);w.addFreshEntity(mob);
                mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(120);
                mob.setHealth(choice==Choice.EXECUTION_OFF?32:120);
                mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
                if(choice==Choice.RIFT_STEP_OFF)mob.teleportTo(X+5,Y,Z);
                if(choice==Choice.REPRIEVE)p.addEffect(new MobEffectInstance(MobEffects.POISON,100,0));
                if(choice==Choice.TAUNT) {
                    p.invulnerableTime=0;p.setAbsorptionAmount(0);
                    mob.setTarget(p);
                    checkFearBeforeTaunt(p,mob);
                }
                target[0]=mob;
            });
            f.signal("p40-ready"+choice.name());
            f.await(ctx,choice.name()+" reached server",m->f.has("p40-cast"+choice.name()));
            server.runOnServer(s->{
                var p=peer(s,f);var mob=target[0];
                ensure(choice==Choice.TAUNT ? CollectorArmorFear.remaining(p)>0
                        : p.getPersistentData().getLong("PedestalCooldown_"+choice.skill.key())>s.overworld().getGameTime(),"cooldown "+choice.name());
                boolean effect=switch(choice){
                    case LUNGE_MAIN -> p.getZ()>Z+.6 && mob.getHealth()<120;
                    case FROST_CUT_OFF -> mob.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)&&mob.getHealth()<120;
                    case SIPHON_MAIN -> p.getHealth()>10 && mob.getHealth()<120;
                    case PARRY_OFF -> {
                        float before=p.getHealth();p.invulnerableTime=0;
                        p.hurt(p.damageSources().mobAttack(mob),8);
                        yield p.getHealth()==before && mob.getHealth()<120;
                    }
                    case RIFT_STEP_OFF -> p.getZ()>Z+6;
                    case GRAVITY_MAIN -> mob.getZ()<Z+2.9 || mob.getDeltaMovement().z<-.05;
                    case EXECUTION_OFF -> mob.getHealth()<1;
                    case ARMOR_LIGHTNING -> mob.getHealth()<120;
                    case INFERNO -> mob.isOnFire();
                    case AEGIS -> p.getAbsorptionAmount()>0;
                    case REPRIEVE -> !p.hasEffect(MobEffects.POISON)&&p.getHealth()>10;
                    case STONE_STANCE -> p.hasEffect(MobEffects.DAMAGE_RESISTANCE)&&p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    case SECOND_WIND -> p.getFoodData().getFoodLevel()>8&&p.getHealth()>10;
                    case WIND_STEP -> p.hasEffect(MobEffects.MOVEMENT_SPEED)&&p.hasEffect(MobEffects.JUMP);
                    case TAUNT -> mob.getTarget()==p && !mob.getPersistentData().contains("MDKFrightened")
                            && mob.getPersistentData().getUUID("MDKTaunted").equals(p.getUUID());
                    case AFTERIMAGE -> p.isInvisible()&&p.hasEffect(MobEffects.SLOW_FALLING);
                    default -> false;
                };
                ensure(effect,"actual server outcome "+choice.name()+" health="+p.getHealth()+" target HP="+mob.getHealth()+" z="+p.getZ()+" targetZ="+mob.getZ());
            });
        }
        f.await(ctx,"remote invisibility tracking",mc->mc.level.players().stream().anyMatch(p->p!=mc.player && p.isInvisible()));
        server.runOnServer(s->{peer(s,f).removeAllEffects();target[0].discard();});
        f.signal("p40-finished");
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_POWERS40_OK 15 new active casts + learned fear and taunt via second client, both hands and all four armor slots, radial repeat regression");
    }
    private static void keyboard(Minecraft client,KeyMapping binding,int action) {
        boolean old=LegacyClientContext.DISPATCHING_INPUT;
        LegacyClientContext.DISPATCHING_INPUT=true;
        try { client.keyboardHandler.keyPress(client.getWindow().getWindow(),binding.getKey().getValue(),0,action,0); }
        finally { LegacyClientContext.DISPATCHING_INPUT=old; }
    }
    static void guest(LegacyClientContext ctx,LanClientFixture f){
        f.await(ctx,"power arena ready",m->f.has("p40-start") && Choice.AFTERIMAGE.rank(m.player)==100);
        ctx.runOnClient(m->{m.setScreen(null);m.setWindowActive(true);m.options.keyShift.setDown(false);});
        for(var binding:List.of(CollectorEquipmentKeys.SWORD_WHEEL,CollectorRadial.companionBinding(),CollectorEquipmentKeys.SWORD_WHEEL)){
            ctx.runOnClient(m->keyboard(m,binding,GLFW.GLFW_PRESS));
            f.await(ctx,"hold opens radial",m->CollectorRadial.isOpen());
            for(int tick=0;tick<6;tick++){
                ctx.runOnClient(m->{
                    ensure(CollectorRadial.isOpen(),"wheel flickered on "+binding.getName()+" screen="+m.screen+" held="+binding.isDown()+" active="+m.isWindowActive());
                    for(int i=0;i<20;i++) keyboard(m,binding,GLFW.GLFW_REPEAT);
                });
                ctx.waitTick();
            }
            ctx.runOnClient(m->keyboard(m,binding,GLFW.GLFW_RELEASE));
            f.await(ctx,"release closes",m->!CollectorRadial.isOpen());
            for(int tick=0;tick<8;tick++){ctx.waitTick();ctx.runOnClient(m->ensure(!CollectorRadial.isOpen(),"wheel reopened after release"));}
        }
        f.signal("p40-input");
        for(var choice:CHOICES){
            f.await(ctx,"target prepared for "+choice,m->f.has("p40-ready"+choice.name()));
            ctx.runOnClient(m->PacketDistributor.sendToServer(new CollectorStyleNetwork.Action(CollectorCombatWheel.ASSIGN,CollectorCombatWheel.encode(7,choice))));
            f.await(ctx,"favorite sync "+choice,m->CollectorStyleClient.favorite(7)==choice);
            ctx.runOnClient(m->PacketDistributor.sendToServer(new CollectorStyleNetwork.Action(CollectorCombatWheel.CAST,7)));
            f.await(ctx,"cast acknowledged "+choice,m->CollectorStyleClient.cooldown(choice.ability)>0);
            f.signal("p40-cast"+choice.name());
        }
        f.await(ctx,"all outcomes verified",m->f.has("p40-finished"));
    }
}
