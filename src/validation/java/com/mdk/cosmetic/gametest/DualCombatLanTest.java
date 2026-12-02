package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorSwordAbilities;
import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.PedestalSkills;
import com.mdk.cosmetic.combat.DualCombat;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.LoggerFactory;

final class DualCombatLanTest {
    private static final String PEER="DualGuest";
    private static final String[] FINALS={"wheel","scissors","vault","hook","pass","reverse","hammer","windmill"};

    static boolean run(LegacyClientContext context) {
        return LanClientFixture.runIfRequested(context,"MDK_DUAL_LAN","expressionsClient","dual-lan",PEER,s->{},
                DualCombatLanTest::host,DualCombatLanTest::guest);
    }

    static boolean rebind(LegacyClientContext ctx) {
        ctx.runOnClient(mc -> {
            var mapping=com.mdk.cosmetic.client.CollectorEquipmentKeys.SWORD_WHEEL;
            var original=mapping.getKey();
            var assigned=com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(org.lwjgl.glfw.GLFW.GLFW_KEY_F9);
            try {
                mapping.setKey(assigned);
                net.minecraft.client.KeyMapping.resetMapping();
                net.minecraft.client.KeyMapping.click(original);
                check(!mapping.consumeClick(),"old binding still active");
                net.minecraft.client.KeyMapping.click(assigned);
                check(mapping.consumeClick(),"assigned key press missing");
                net.minecraft.client.KeyMapping.set(assigned,true);
                check(mapping.isDown(),"assigned key hold missing");
                net.minecraft.client.KeyMapping.set(assigned,false);
                check(!mapping.isDown(),"assigned key release missing");
                var label=net.minecraft.network.chat.Component.keybind("key.mdkcosmetic.sword_wheel").getString();
                var info=net.minecraft.network.chat.Component.translatable("provenance.mdkcosmetic.sword_keys",
                        net.minecraft.network.chat.Component.keybind(mapping.getName())).getString();
                check(label.equals(mapping.getTranslatedKeyMessage().getString()) && info.contains(label),"dynamic tooltip: "+info);
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_DUAL_REBIND_OK original={} assigned={} click=true hold=true release=true tooltip={}",original.getName(),assigned.getName(),info);
            } finally {
                mapping.setKey(original);
                net.minecraft.client.KeyMapping.resetMapping();
            }
        });
        return true;
    }

    private static void host(LegacyClientContext ctx, LegacyClientContext.Server server, LanClientFixture f) {
        rebind(ctx);
        server.runOnServer(s -> {
            var owner=s.getPlayerList().getPlayers().stream().filter(p->!PEER.equals(p.getScoreboardName())).findFirst().orElseThrow();
            var guest=s.getPlayerList().getPlayerByName(PEER);
            var level=s.overworld();
            for(int x=-7;x<=7;x++) for(int z=-7;z<=7;z++) level.setBlockAndUpdate(new BlockPos(x,159,z),Blocks.STONE.defaultBlockState());
            owner.setGameMode(GameType.SURVIVAL);
            owner.teleportTo(level,.5,160,.5,0,0);
            level.setBlockAndUpdate(new BlockPos(5,160,3),Blocks.STONE.defaultBlockState());
            guest.teleportTo(level,5.7,161,3.6,118,10);
            owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_SWORD));
            owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.DIAMOND_AXE));
        });
        f.await(ctx,"actor and weapons ready",m->m.player.getY()>159 && DualCombat.equipped(m.player));
        ctx.runOnClient(m->{m.player.setYRot(0);m.player.setXRot(0);});
        f.signal("armed");
        f.await(ctx,"camera ready at peer",m->f.has("view"));
        for(int i=0;i<8;i++){
            ctx.waitTicks(29);
            for(int shift=2;shift>=0;shift--){
                boolean off=(i & 1<<shift)!=0;
                click(ctx,off);
                ctx.waitTicks(2);
                server.runOnServer(s->{
                    try{
                        var f2=DualCombat.class.getDeclaredField("CHAINS");f2.setAccessible(true);
                        var chain=((java.util.Map<?,?>)f2.get(null)).get(owner(s));
                        String detail="none";
                        if (chain!=null) {
                            var count=chain.getClass().getDeclaredField("count");count.setAccessible(true);
                            var last=chain.getClass().getDeclaredField("last");last.setAccessible(true);
                            detail=count.get(chain)+"/"+last.get(chain);
                        }
                        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_DUAL_SERVER tick={} pose={} chain={}",s.getTickCount(),owner(s).position(),detail);
                    }catch(ReflectiveOperationException e){throw new AssertionError(e);}
                });
                ctx.runOnClient(mc->LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_DUAL_LOCAL clip={} hit={} pos={} yaw={} pitch={} flags={}",BodyContextLanTest.action(mc.player,.5f),mc.hitResult,mc.player.position(),mc.player.getYRot(),mc.player.getXRot(),com.mdk.cosmetic.client.eyes.BodyClient.flags(mc.player)));
                ctx.waitTicks(6);
            }
            int n=i;
            f.await(ctx,"remote rendered "+FINALS[i],m->f.has("seen-"+n));
        }
        int[] id={0};
        server.runOnServer(s->{
            var level=s.overworld(); var husk=EntityType.HUSK.create(level);
            husk.setNoAi(true);husk.setInvulnerable(false);
            husk.moveTo(.5,160,2.5,180,0);level.addFreshEntity(husk);id[0]=husk.getId();
        });
        ctx.waitTicks(32);
        ctx.runOnClient(m->{m.player.setYRot(0);m.player.setXRot(4);m.gameRenderer.pick(1f);});
        f.await(ctx,"crosshair on enemy",m->m.crosshairPickEntity!=null && m.crosshairPickEntity.getId()==id[0]);
        click(ctx,true);
        ctx.waitTicks(14);
        server.runOnServer(s->{
            var owner=s.getPlayerList().getPlayers().stream().filter(p->!PEER.equals(p.getScoreboardName())).findFirst().orElseThrow();
            var husk=(Husk)s.overworld().getEntity(id[0]);
            check(husk!=null && husk.getHealth()<15,"strong offhand diamond axe hit "+(husk==null?"missing":husk.getHealth()));
            check(owner.getMainHandItem().is(Items.IRON_SWORD) && owner.getMainHandItem().getDamageValue()==0 &&
                    owner.getOffhandItem().is(Items.DIAMOND_AXE) && owner.getOffhandItem().getDamageValue()>0,"only offhand wore");
            husk.teleportTo(12,160,12);
            check(DualCombat.attack(owner,new DualCombat.Input(true,id[0]))==null,"server rejects distant target");
            var trained=CollectorSwordProgress.create(2);
            PedestalSkills.setLevel(trained,PedestalSkills.Skill.PUSH,1);
            owner.setItemInHand(InteractionHand.MAIN_HAND,trained);
            owner.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        });
        f.await(ctx,"T2 in hand",m->!DualCombat.equipped(m.player) && m.player.getMainHandItem().is(com.mdk.cosmetic.MDKCosmetic.COLLECTOR_SWORD.get()));
        click(ctx,true);ctx.waitTicks(4);
        server.runOnServer(s->check(CollectorSwordAbilities.remaining(owner(s),2)==0,"right click activated ability"));
        wheelSlot(ctx,0);
        ctx.waitTicks(12);
        server.runOnServer(s->check(CollectorSwordAbilities.remaining(owner(s),2)>0,"sword ability binding never activated"));
        for(int tier : new int[]{1,3,4}) {
            server.runOnServer(s->{
                var p=owner(s);
                p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                var off=CollectorSwordProgress.create(tier);
                if(tier==1) PedestalSkills.setLevel(off,PedestalSkills.Skill.ECHO,1);
                if(tier==3) PedestalSkills.setLevel(off,PedestalSkills.Skill.STORM,1);
                p.setItemInHand(InteractionHand.OFF_HAND,off);
                if (tier==1) {
                    var husk=EntityType.HUSK.create(s.overworld());
                    husk.setNoAi(true);husk.moveTo(.5,160,2.5,180,0);s.overworld().addFreshEntity(husk);
                }
            });
            f.await(ctx,"mod sword "+tier+" in off hand",m->m.player.getMainHandItem().isEmpty()
                    && m.player.getOffhandItem().is(com.mdk.cosmetic.MDKCosmetic.COLLECTOR_SWORD.get())
                    && CollectorSwordProgress.tier(m.player.getOffhandItem())==tier);
            if (tier==4) {
                click(ctx,true);
                check(!ctx.computeOnClient(m->com.mdk.cosmetic.client.CollectorRadial.isOpen()),"right click opened T4 wheel");
                ctx.runOnClient(m->{m.setWindowActive(true);com.mdk.cosmetic.client.CollectorEquipmentKeys.SWORD_WHEEL.setDown(true);});
                f.await(ctx,"native T4 wheel",m->com.mdk.cosmetic.client.CollectorRadial.isOpen());
                ctx.runOnClient(m->com.mdk.cosmetic.client.CollectorEquipmentKeys.SWORD_WHEEL.setDown(false));
                f.await(ctx,"wheel released",m->!com.mdk.cosmetic.client.CollectorRadial.isOpen());
            } else {
                click(ctx,true);
                ctx.waitTicks(4);
                server.runOnServer(s->check(CollectorSwordAbilities.remaining(owner(s),tier)==0,"right click triggered tier "+tier));
                if (tier==1) {
                    wheelSlot(ctx,2);
                    server.runOnServer(s->check(CollectorSwordAbilities.remaining(owner(s),1)==0,"passive echo cannot be activated from a wheel slot"));
                    continue;
                }
                wheelSlot(ctx,3);
                ctx.waitTicks(8);
                long[] expiry={0};
                server.runOnServer(s->{
                    check(CollectorSwordAbilities.remaining(owner(s),tier)>0,"learned offhand ability "+tier);
                    expiry[0]=owner(s).getPersistentData().getLong("MDKSwordCooldown"+tier);
                });
                wheelSlot(ctx,3);
                ctx.waitTicks(4);
                server.runOnServer(s->check(owner(s).getPersistentData().getLong("MDKSwordCooldown"+tier)==expiry[0],"cooldown was reset"));
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_DUAL_KEY tier={} hand=OFF_HAND rightClick=inactive repeat=cooldown",tier);
            }
        }
        server.runOnServer(s->{
            var p=owner(s);
            p.setItemInHand(InteractionHand.MAIN_HAND,CollectorSwordProgress.create(3));
            p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.IRON_AXE));
            p.teleportTo(s.overworld(),.5,160,-2.5,180,0);
        });
        f.await(ctx,"paired collector sword and axe",m->DualCombat.equipped(m.player));
        ctx.waitTicks(28);
        server.runOnServer(s->{
            var p=owner(s); p.setSprinting(true);
            check(p.onGround() && DualCombat.attack(p,new DualCombat.Input(false,-1))==DualCombat.Move.DASH,"sprint move");
            p.setSprinting(false);
        });
        f.await(ctx,"second client renders sprint attack",m->f.has("dash"));
        ctx.waitTicks(29);
        ctx.runOnClient(m->m.player.jumpFromGround());
        ctx.waitTicks(3);
        click(ctx,true);
        f.await(ctx,"second client renders airborne attack",m->f.has("air"));
        burst(ctx,server);
        DualImpactLanTest.run(ctx,server,f);
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_DUAL_LAN_OK all eight input sequences at remote renderer, offhand vanilla damage, durability, reach, T2 right click and remappable ability key");
        f.signal("done");
    }
    private static void burst(LegacyClientContext ctx, LegacyClientContext.Server server) {
        ctx.waitTicks(36);
        long[] start={0}, last={0};
        int[] seq={0};
        server.runOnServer(s->{
            var p=owner(s);
            start[0]=p.serverLevel().getGameTime();
            try {
                var submit=DualCombat.class.getDeclaredMethod("submit",ServerPlayer.class,DualCombat.Input.class);
                submit.setAccessible(true);
                for (boolean secondary:new boolean[]{false,true,false})
                    submit.invoke(null,p,new DualCombat.Input(secondary,-1));
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
        });
        for(int i=0;i<30 && seq[0]!=10;i++) {
            ctx.waitTicks(1);
            server.runOnServer(s->{
                try{
                    var map=DualCombat.class.getDeclaredField("CHAINS");map.setAccessible(true);
                    var chain=((java.util.Map<?,?>)map.get(null)).get(owner(s));
                    if(chain==null)return;
                    var sequence=chain.getClass().getDeclaredField("sequence");sequence.setAccessible(true);
                    var when=chain.getClass().getDeclaredField("last");when.setAccessible(true);
                    seq[0]=sequence.getInt(chain);last[0]=when.getLong(chain);
                }catch(ReflectiveOperationException error){throw new AssertionError(error);}
            });
        }
        check(seq[0]==10 && last[0]-start[0]==10,"three same-tick inputs lost or damage accelerated: "+seq[0]+"/"+(last[0]-start[0]));
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_DUAL_BURST_OK LRL queued at {} and finished at {}",start[0],last[0]);
    }
    private static void wheelSlot(LegacyClientContext ctx,int slot) {
        var key=com.mdk.cosmetic.client.CollectorEquipmentKeys.SWORD_WHEEL;
        ctx.runOnClient(mc->{mc.setWindowActive(true);key.setDown(true);net.minecraft.client.KeyMapping.click(key.getKey());});
        ctx.waitFor(mc->com.mdk.cosmetic.client.CollectorRadial.isOpen());
        double angle=slot*Math.PI/4-Math.PI/2;
        ctx.runOnClient(mc->com.mdk.cosmetic.client.CollectorRadial.move(160*Math.cos(angle),160*Math.sin(angle)));
        ctx.waitTicks(2);
        ctx.runOnClient(mc->key.setDown(false));
        ctx.waitFor(mc->!com.mdk.cosmetic.client.CollectorRadial.isOpen());
    }
    private static ServerPlayer owner(net.minecraft.server.MinecraftServer s) {
        return s.getPlayerList().getPlayers().stream().filter(p->!PEER.equals(p.getScoreboardName())).findFirst().orElseThrow();
    }

    static void click(LegacyClientContext ctx,boolean off){
        ctx.runOnClient(m->{
            try {
                m.gameRenderer.pick(1);
                var method=Minecraft.class.getDeclaredMethod(off?"startUseItem":"startAttack");
                method.setAccessible(true);
                method.invoke(m);
            } catch(ReflectiveOperationException e){throw new AssertionError(e);}
        });
    }
    private static void guest(LegacyClientContext ctx,LanClientFixture f){
        f.await(ctx,"visible owner",mc -> f.has("armed") && actor(mc)!=null && DualCombat.equipped(actor(mc)));
        var seen=new LinkedHashSet<String>();
        String ownerName=f.read("host");
        Consumer<RenderPlayerEvent.Post> frame=e->{
            if(!(e.getEntity() instanceof AbstractClientPlayer observed) || !observed.getScoreboardName().equals(ownerName))return;
            var pose=BodyContextLanTest.action(observed,e.getPartialTick());
            if(pose!=null && pose.id().startsWith("combat/dual/") && seen.add(pose.id()))
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_DUAL_REMOTE render {}",pose.id());
        };
        boolean initialHudHidden=ctx.computeOnClient(mc->mc.options.hideGui);
        ctx.runOnClient(mc->{mc.options.hideGui=true;frameDuel(mc);NeoForge.EVENT_BUS.addListener(frame);});
        try {
            ctx.waitTicks(14);
            f.signal("view");
            for(int i=0;i<8;i++){
                String name="combat/dual/"+FINALS[i];
                f.await(ctx,"observed "+name+" on second client",mc->{frameDuel(mc);return seen.contains(name);});
                ctx.waitTicks(5);
                ctx.takeScreenshot("dual31-"+FINALS[i]);
                f.signal("seen-"+i);
            }
            for(String extra : java.util.List.of("dash","air")) {
                f.await(ctx,extra,mc->{BodyLanClientTest.aimAt(mc,actor(mc));return seen.contains("combat/dual/"+extra);});
                f.signal(extra);
            }
            f.await(ctx,"native secondary and ability checks",m->f.has("done"));
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_DUAL_SEEN_OK {}",seen);
        } finally{ctx.runOnClient(mc->{mc.options.hideGui=initialHudHidden;NeoForge.EVENT_BUS.unregister(frame);});}
    }
    private static AbstractClientPlayer actor(Minecraft mc){
        return mc.level.players().stream().filter(p->p!=mc.player).findFirst().orElse(null);
    }
    private static void frameDuel(Minecraft mc) {
        var fighter=actor(mc);
        if (fighter==null) return;
        BodyLanClientTest.aimAt(mc,fighter);
        var center=fighter.getBoundingBox().getCenter().add(fighter.getLookAngle().scale(1.7));
        var delta=center.subtract(mc.player.getEyePosition());
        mc.player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        mc.player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance())));
    }
    private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
}
