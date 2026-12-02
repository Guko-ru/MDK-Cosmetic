package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.ArenaEntryScreen;
import com.mdk.cosmetic.progression.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.slf4j.LoggerFactory;

final class Arena40Review {
    private static void check(boolean yes,String name){if(!yes)throw new AssertionError(name);}
    private static void armor(ServerPlayer p) {
        for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET})
            p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(4,slot)));
    }
    static void host(LegacyClientContext ctx,LegacyClientContext.Server server,LanClientFixture pair) {
        BlockPos[] origin={null};ServerPlayer[] participants=new ServerPlayer[2];
        long[] start={0};float[] hp={0};
        int[] originalDistance={0};
        server.runOnServer(s->{
            originalDistance[0]=s.getPlayerList().getViewDistance();
            if(originalDistance[0]<10)s.getPlayerList().setViewDistance(10);
            var w=s.getLevel(CollectorVoidPortalController.VOID);
            var key=ResourceKey.create(Registries.STRUCTURE,ResourceLocation.fromNamespaceAndPath("mdkcosmetic","void_arena"));
            var registered=w.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolderOrThrow(key);
            var found=w.getChunkSource().getGenerator().findNearestMapStructure(w,HolderSet.direct(registered),BlockPos.ZERO,40,false);
            check(found!=null,"/locate natural arena");
            var box=w.getChunkAt(found.getFirst()).getStartForStructure(registered.value()).getBoundingBox();
            var c=new BlockPos((box.minX()+box.maxX())/2,box.minY()+26,(box.minZ()+box.maxZ())/2);
            origin[0]=c;
            for (var p:BlockPos.betweenClosed(c.offset(-3,0,-3),c.offset(3,0,3)))
                w.getChunkAt(c.offset((p.getX()-c.getX())*16,0,(p.getZ()-c.getZ())*16));
            check(w.getBlockState(c).is(Blocks.SMOOTH_BASALT) && w.isEmptyBlock(c.above()),"natural center ring");
            check(w.getBlockState(c.below(8)).blocksMotion() && w.isEmptyBlock(c.below(28)),"tapered floating island");
            check(w.getBlockState(c.offset(3,13,34)).blocksMotion(),"gate pylon");
            var p=s.getPlayerList().getPlayerByName(pair.read("host"));
            var g=s.getPlayerList().getPlayers().stream().filter(other->other!=p).findFirst().orElseThrow();
            participants[0]=p;participants[1]=g;
            p.closeContainer();g.closeContainer();
            p.getInventory().clearContent();g.getInventory().clearContent();armor(p);armor(g);
            p.setGameMode(GameType.SURVIVAL);g.setGameMode(GameType.CREATIVE);
            g.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.INVISIBILITY,
                    4800,0,false,false,false));
            p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(900);p.setHealth(900);hp[0]=900;
            p.teleportTo(w,c.getX()+.5,c.getY()+1,c.getZ()+37,0,0);
            g.getAbilities().flying=true;g.onUpdateAbilities();
            g.teleportTo(w,c.getX()+.5,c.getY()+78,c.getZ()+35.5,180,66);
        });
        pair.signal("arena40-map");
        pair.await(ctx,"peer photographed generated settlement",90,m->pair.has("arena40-map-seen"));
        server.runOnServer(s->{
            var c=origin[0];
            participants[1].teleportTo(s.getLevel(CollectorVoidPortalController.VOID),c.getX()+2,c.getY()+1,c.getZ()+38,100,0);
        });
        var c=origin[0];
        var hall=new AABB(c).inflate(55);
        pair.await(ctx,"registrar loaded",90,m->m.level!=null && m.level.dimension().equals(CollectorVoidPortalController.VOID)
                && !m.level.getEntitiesOfClass(ArenaResident.class,hall,ArenaResident::registrar).isEmpty());
        ctx.runOnClient(m->{var npc=m.level.getEntitiesOfClass(ArenaResident.class,hall,ArenaResident::registrar).getFirst();
            m.gameMode.interact(m.player,npc,InteractionHand.MAIN_HAND);});
        pair.await(ctx,"native registrar dialog",m->m.screen instanceof ArenaEntryScreen);
        ctx.runOnClient(m->{m.getToasts().clear();m.gui.getChat().clearMessages(false);});
        ctx.waitTicks(3);ctx.takeScreenshot("arena40-register");
        ctx.runOnClient(m->{var buttons=m.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast).toList();
            check(buttons.getFirst().active,"new account may enter");buttons.getFirst().onPress();});
        pair.await(ctx,"teleported to ring",m->m.player.distanceToSqr(c.getX()+.5,c.getY()+1,c.getZ()+.5)<4);
        server.runOnServer(s->{
            var w=s.getLevel(CollectorVoidPortalController.VOID);var p=participants[0];var g=participants[1];
            var all=w.getEntitiesOfClass(ArenaResident.class,hall);
            check(all.size()==5,"four trained residents and one herald: "+all.size());
            var desk=all.stream().filter(ArenaResident::registrar).findFirst().orElseThrow();
            check(!ArenaMatches.enroll(g,desk) && ArenaMatches.remaining(g)==0,"simultaneous registration denied without cooldown");
            check(ArenaMatches.remaining(p)>35880,"30 min cooldown");
            start[0]=s.overworld().getGameTime()-(36000-ArenaMatches.remaining(p));
            g.getAbilities().flying=true;g.onUpdateAbilities();
            g.teleportTo(w,c.getX()+.5,c.getY()+8,c.getZ()+15,180,20);
        });
        pair.signal("arena40-counting");
        pair.await(ctx,"challenger spawned",55,m->!m.level.getEntitiesOfClass(ArenaMimic.class,hall).isEmpty());
        server.runOnServer(s->{
            var w=s.getLevel(CollectorVoidPortalController.VOID);var p=participants[0];var g=participants[1];
            var rival=w.getEntitiesOfClass(ArenaMimic.class,hall).getFirst();
            check(s.overworld().getGameTime()>=start[0]+300 && rival.tickCount<35,"full preparation period");
            check(rival.getHealth()==10000 && rival.getMaxHealth()==10000 && rival.getAttributeValue(Attributes.ATTACK_DAMAGE)==200,"actual mimic values");
            check(!rival.hurt(g.damageSources().playerAttack(g),100) && rival.getHealth()==10000,"observer cannot steal fight");
            check(rival.challenger().equals(p.getUUID()),"registered combatant");
        });
        pair.await(ctx,"guest observed the airborne disguise",m->pair.has("arena40-witness"));
        pair.await(ctx,"mimic landed a real aerial hit",25,m->m.player.getHealth()<hp[0]);
        server.runOnServer(s->{
            var p=participants[0];var w=p.serverLevel();
            var rival=w.getEntitiesOfClass(ArenaMimic.class,hall).getFirst();
            check(rival.hurt(p.damageSources().playerAttack(p),11000),"challenger defeats mimic");
            check(p.getInventory().countItem(RunicProgression.rune(4))==1,"one rune on victory");
            check(participants[1].getInventory().countItem(RunicProgression.rune(4))==0,"no rune to observer");
            p.teleportTo(w,c.getX()+.5,c.getY()+1,c.getZ()+37,0,0);
            var desk=w.getEntitiesOfClass(ArenaResident.class,hall,ArenaResident::registrar).getFirst();
            check(!ArenaMatches.enroll(p,desk),"player cooldown survives victory");
        });
        if("arena41".equals(System.getenv("MDK_CREATE_PAIR")))Arena41Review.host(ctx,server,pair,c,participants[0],participants[1]);
        server.runOnServer(s->{
            var p=participants[0];var w=p.serverLevel();
            var desk=w.getEntitiesOfClass(ArenaResident.class,hall,ArenaResident::registrar).getFirst();
            var g=participants[1];g.removeEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY);g.teleportTo(w,c.getX()+2,c.getY()+1,c.getZ()+38,100,0);
            check(ArenaMatches.enroll(g,desk),"arena freed for second challenger");
            g.setGameMode(GameType.SPECTATOR);
        });
        ctx.waitTicks(4);
        server.runOnServer(s->{
            var g=participants[1];var p=participants[0];
            g.teleportTo(s.overworld(),0,165,0,0,0);g.setGameMode(GameType.CREATIVE);
            p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);p.setHealth(20);
            p.teleportTo(s.overworld(),0,165,0,0,0);
            if(originalDistance[0]<10)s.getPlayerList().setViewDistance(originalDistance[0]);
        });
        pair.signal("arena40-done");
        ctx.waitTicks(50);
        server.runOnServer(s->s.saveEverything(true,true,false));
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARENA40_OK natural island={} 5 residents countdown 10000 HP 200 damage flight guest rune cooldown",c);
    }
    static void guest(LegacyClientContext ctx,LanClientFixture pair) {
        pair.await(ctx,"natural arena loaded for observer",150,m->pair.has("arena40-map")
                && m.level!=null && m.level.dimension().equals(CollectorVoidPortalController.VOID) && m.player.getY()>200);
        boolean hidden=ctx.computeOnClient(m->m.options.hideGui);
        ctx.runOnClient(m->{m.getToasts().clear();m.gui.getChat().clearMessages(false);m.options.hideGui=true;});
        pair.await(ctx,"observer received the full natural island",85,m->{
            BlockPos center=m.player.blockPosition().offset(0,-78,-35);
            for(int dx:new int[]{-29,29}) for(int dz:new int[]{-29,29})
                if (!m.level.getBlockState(center.offset(dx,7,dz)).is(Blocks.WARPED_PLANKS))return false;
            return m.level.getBlockState(center).is(Blocks.SMOOTH_BASALT);
        });
        ctx.waitTicks(120);ctx.takeScreenshot("arena40-natural-island");
        ctx.runOnClient(m->m.options.hideGui=hidden);
        pair.signal("arena40-map-seen");
        pair.await(ctx,"turn at natural arena",150,m->pair.has("arena40-counting"));
        pair.await(ctx,"peer sees synchronized 10000 HP mimic and its mask",55,m->
                m.level.getEntitiesOfClass(ArenaMimic.class,m.player.getBoundingBox().inflate(48))
                        .stream().anyMatch(e->e.getMaxHealth()==10000 && e.getHealth()==10000 && e.isNoGravity()));
        ctx.runOnClient(m->{m.getToasts().clear();m.gui.getChat().clearMessages(false);});
        ctx.waitTicks(6);ctx.takeScreenshot("arena40-guest");
        pair.signal("arena40-witness");
        if("arena41".equals(System.getenv("MDK_CREATE_PAIR")))Arena41Review.guest(ctx,pair);
        pair.await(ctx,"victory and cleanup",50,m->pair.has("arena40-done"));
    }
}
