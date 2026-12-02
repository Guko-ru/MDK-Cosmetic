package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.PedestalSkills;
import com.mdk.cosmetic.SwordSkillValues;
import com.mdk.cosmetic.client.eyes.DualSlashEffects;
import com.mdk.cosmetic.combat.DualCombat;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.LoggerFactory;

final class Slash41Review {
    private static final int[] INPUTS={4,1,2,3,5,6};
    private static void check(boolean condition,String text){if(!condition)throw new AssertionError(text);}
    private static IronGolem dummy(ServerLevel world,BlockPos base,double ahead,double side) {
        var mob=EntityType.IRON_GOLEM.create(world);mob.setNoAi(true);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);mob.setHealth(500);
        mob.moveTo(base.getX()+.5+ahead,base.getY(),base.getZ()+.5+side,0,0);
        check(world.addFreshEntity(mob),"training dummy");return mob;
    }
    static void host(LegacyClientContext ctx,LegacyClientContext.Server fixture,LanClientFixture pair,BlockPos base) {
        check(SwordSkillValues.reach(0)==3 && SwordSkillValues.reach(1)==3 && SwordSkillValues.reach(100)==20
                && SwordSkillValues.reach(Integer.MAX_VALUE)==20,"training bounds");
        String hostName=pair.read("host");
        fixture.runOnServer(s->{
            var observer=s.getPlayerList().getPlayers().stream().filter(p->!p.getScoreboardName().equals(hostName)).findFirst().orElseThrow();
            observer.teleportTo(s.overworld(),base.getX()+10.5,base.getY()+4.5,base.getZ()+14,180,16);
        });
        pair.signal("slash41-start");
        pair.await(ctx,"observer ready for directional waves",60,m->pair.has("slash41-peer"));
        var done=new CompletableFuture<Void>();
        var targets=new ArrayList<IronGolem>();
        var moments=new ArrayList<Long>();
        long[] launch={0};
        Consumer<LivingDamageEvent.Post> tracker=new Consumer<>() {
            public void accept(LivingDamageEvent.Post hit) {
                if(targets.size()==5 && hit.getEntity()==targets.get(1)) moments.add(hit.getEntity().level().getGameTime()-launch[0]);
            }
        };
        Consumer<ServerTickEvent.Post> drive=new Consumer<>() {
            int scenario=0,tick=0;
            public void accept(ServerTickEvent.Post event) {
                if(done.isDone())return;
                try{
                    var s=event.getServer();var w=s.overworld();
                    ServerPlayer owner=s.getPlayerList().getPlayerByName(hostName);
                    if(tick==0){
                        targets.forEach(IronGolem::discard);targets.clear();moments.clear();
                        w.setBlockAndUpdate(base.offset(8,1,0),scenario==2?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());
                        owner.teleportTo(w,base.getX()+.5,base.getY(),base.getZ()+.5,-90,0);
                        for(var hand:InteractionHand.values()){
                            var sword=CollectorSwordProgress.create(4);
                            PedestalSkills.setLevel(sword,PedestalSkills.Skill.WAVE_REACH,scenario==0&&hand==InteractionHand.MAIN_HAND?1:100);
                            PedestalSkills.setLevel(sword,PedestalSkills.Skill.WAVE_COUNT,100);
                            owner.setItemInHand(hand,sword);
                        }
                        targets.add(dummy(w,base,2.5,0));targets.add(dummy(w,base,19.8,0));targets.add(dummy(w,base,4.5,0));
                        targets.add(dummy(w,base,21.6,0));targets.add(dummy(w,base,14,3.5));
                    }
                    if(tick==4 || tick==11 || tick==18){
                        int bit=2-(tick-4)/7;
                        var move=DualCombat.attack(owner,new DualCombat.Input((INPUTS[scenario]&(1<<bit))!=0,-1));
                        check(move!=null,"accepted swing "+scenario+"/"+tick);
                        if(tick==18){
                            check(move.finisher()&&!move.circular(),"mixed inputs produce a directed slash");
                            launch[0]=w.getGameTime();
                            check(targets.get(1).getHealth()==500,"no immediate damage at 20 blocks");
                        }
                    }
                    if(tick==23)check(targets.get(1).getHealth()==500,"wave cannot arrive early");
                    if(tick==32){
                        boolean open=scenario!=0 && scenario!=2;
                        check(targets.get(0).getHealth()<500,"near target was reached");
                        check((targets.get(2).getHealth()<500)==(scenario!=0),"rank-one 3-block boundary");
                        check(targets.get(3).getHealth()==500 && targets.get(4).getHealth()==500,"range and width clipped");
                        check(open?moments.size()==1 && moments.getFirst()>=8 && moments.getFirst()<=10:moments.isEmpty(),"travel, walls and shared hits; scenario="+scenario+" moments="+moments);
                        scenario++;
                        if(scenario==INPUTS.length){done.complete(null);return;}
                    }
                    tick=(tick+1)%40;
                }catch(Throwable t){done.completeExceptionally(t);}
            }
        };
        fixture.runOnServer(s->{NeoForge.EVENT_BUS.addListener(tracker);NeoForge.EVENT_BUS.addListener(drive);});
        try {done.orTimeout(90,TimeUnit.SECONDS).join();}
        finally {fixture.runOnServer(s->{NeoForge.EVENT_BUS.unregister(drive);NeoForge.EVENT_BUS.unregister(tracker);
            targets.forEach(IronGolem::discard);s.overworld().setBlockAndUpdate(base.offset(8,1,0),Blocks.AIR.defaultBlockState());});}
        pair.signal("slash41-done");pair.await(ctx,"remote geometry",45,m->pair.has("slash41-visuals"));
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SLASH41_OK six mixed finishers, both hands, rank 1 and 100, delayed damage to 20, solid wall and shared hit per volley");
    }

    static void guest(LegacyClientContext ctx,LanClientFixture pair) {
        pair.await(ctx,"host readied directional lane",90,m->pair.has("slash41-start"));
        boolean[] seen=new boolean[3],shot={false};
        boolean hidden=ctx.computeOnClient(c->c.options.hideGui);
        Consumer<ClientTickEvent.Post> capture=new Consumer<>() {
            public void accept(ClientTickEvent.Post ignored) {
                try {
                    var active=DualSlashEffects.class.getDeclaredField("ACTIVE");active.setAccessible(true);
                    for(Object slash:(List<?>)active.get(null)) {
                        var accessor=slash.getClass().getDeclaredMethod("travel");accessor.setAccessible(true);
                        Vec3 travel=(Vec3)accessor.invoke(slash);
                        if(Math.abs(travel.z)>.02 || Math.abs(travel.y)>.02 || travel.x<1)continue;
                        if(Math.abs(travel.x-2.2)<.03)seen[0]=true;
                        if(Math.abs(travel.x-19.2)<.03){
                            seen[1]=true;
                            if(!shot[0]){
                                var start=slash.getClass().getDeclaredMethod("start");start.setAccessible(true);
                                var mc=net.minecraft.client.Minecraft.getInstance();long age=mc.level.getGameTime()-(long)start.invoke(slash);
                                if(age>=4 && age<=7){
                                    try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){
                                        var folder=mc.gameDirectory.toPath().resolve("screenshots");
                                        java.nio.file.Files.createDirectories(folder);
                                        image.writeToFile(folder.resolve("skills41-vertical-wave-peer.png"));shot[0]=true;
                                    }catch(java.io.IOException error){throw new java.io.UncheckedIOException(error);}
                                }
                            }
                        }
                        if(Math.abs(travel.x-6.7)<.03)seen[2]=true;
                    }
                }catch(ReflectiveOperationException error){throw new AssertionError(error);}
            }
        };
        ctx.runOnClient(m->{m.options.hideGui=true;NeoForge.EVENT_BUS.addListener(capture);});
        try {
            pair.signal("slash41-peer");
            pair.await(ctx,"all actual directed waves finished",100,m->pair.has("slash41-done"));
            ctx.runOnClient(m->check(seen[0]&&seen[1]&&seen[2],"observer saw synchronized base, 20-block and wall-clipped ribbons "+java.util.Arrays.toString(seen)));
        }finally{ctx.runOnClient(m->{NeoForge.EVENT_BUS.unregister(capture);m.options.hideGui=hidden;});}
        pair.signal("slash41-visuals");
    }
}
