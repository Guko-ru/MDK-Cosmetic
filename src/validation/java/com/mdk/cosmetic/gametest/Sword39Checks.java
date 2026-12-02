package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.PedestalSkills.Skill;
import com.mdk.cosmetic.client.eyes.DualSlashEffects;
import com.mdk.cosmetic.combat.DualCombat;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.slf4j.LoggerFactory;

final class Sword39Checks {
    private static final BlockPos BASE = new BlockPos(300,170,300);
    private static final double X = 300.5, Y = 170, Z = 300.5;
    private static final AABB ARENA = new AABB(BASE).inflate(28,8,28);

    private static void check(boolean value,String what) { if (!value) throw new AssertionError(what); }
    private static ServerPlayer owner(MinecraftServer server,LanClientFixture f) {
        return server.getPlayerList().getPlayerByName(f.read("host"));
    }
    private static IronGolem dummy(ServerLevel world,double x,double z) {
        var mob = EntityType.IRON_GOLEM.create(world);
        mob.setNoAi(true);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        mob.setHealth(500);
        mob.moveTo(X+x,Y,Z+z,0,0);
        check(world.addFreshEntity(mob),"training target spawn");
        return mob;
    }
    private static void clear(ServerLevel world) {
        for (var mob : world.getEntitiesOfClass(IronGolem.class,ARENA)) mob.discard();
        for (var echo : world.getEntitiesOfClass(CollectorEchoEntity.class,ARENA)) echo.discard();
    }

    private static void waitServerTicks(LegacyClientContext ctx,LegacyClientContext.Server fixture,int count) {
        long[] clock=new long[1];
        fixture.runOnServer(server->clock[0]=server.overworld().getGameTime());
        long end=clock[0]+count,deadline=System.nanoTime()+120_000_000_000L;
        while(clock[0]<end) {
            check(System.nanoTime()<deadline,"server tick deadline "+clock[0]+" / "+end);
            ctx.waitTick();
            fixture.runOnServer(server->clock[0]=server.overworld().getGameTime());
        }
    }

    static void host(LegacyClientContext ctx,LegacyClientContext.Server fixture,LanClientFixture f) {
        int[] ids = new int[3];
        float[] hp = new float[1];
        var right = new AtomicReference<ItemStack>();
        fixture.runOnServer(s -> {
            var p=owner(s,f);
            var world=s.overworld();
            var peer=s.getPlayerList().getPlayers().stream().filter(it -> it!=p).findFirst().orElseThrow();
            peer.setGameMode(GameType.CREATIVE);
            peer.getAbilities().flying=true;
            peer.onUpdateAbilities();
            peer.teleportTo(world,X+4,Y+3.8,Z+8,155,18);
            p.teleportTo(world,X,Y,Z,0,0);
            p.setGameMode(GameType.SURVIVAL);
            if (p.containerMenu!=p.inventoryMenu) p.closeContainer();
            p.getInventory().clearContent();
            for(var pos:BlockPos.betweenClosed(BASE.offset(-6,-1,-6),BASE.offset(22,-1,9)))
                world.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            clear(world);
            var blade=CollectorSwordProgress.create(4);
            var untrained=CollectorSwordProgress.create(4);
            for(var skill:List.of(Skill.ECHO,Skill.PUSH,Skill.STORM,Skill.WAVE_COUNT,Skill.WAVE_RADIUS)) {
                PedestalSkills.setLevel(untrained,skill,0);
                PedestalSkills.setLevel(blade,skill,100);
            }
            p.setItemInHand(InteractionHand.MAIN_HAND,untrained);
            p.setItemInHand(InteractionHand.OFF_HAND,blade);
            right.set(blade);
            for(int i=1;i<=3;i++) p.getPersistentData().remove("MDKSwordCooldown"+i);
            CollectorSwordAbilities.activate(p,1,InteractionHand.OFF_HAND);
            CollectorSwordAbilities.activate(p,2,InteractionHand.MAIN_HAND);
            CollectorSwordAbilities.activate(p,3,InteractionHand.MAIN_HAND);
            check(CollectorSwordAbilities.remaining(p,1)==0 && CollectorSwordAbilities.remaining(p,2)==0
                    && CollectorSwordAbilities.remaining(p,3)==0,"untrained hand and manual echo rejected");
            check(SwordSkillValues.rollWaves(0,0)==1 && SwordSkillValues.rollWaves(1,1)==2 && SwordSkillValues.rollWaves(1,2)==1
                    && SwordSkillValues.rollWaves(50,0)==2 && SwordSkillValues.rollWaves(75,49)==3 && SwordSkillValues.rollWaves(75,50)==2
                    && SwordSkillValues.rollWaves(100,99)==3,"extra-wave roll boundaries");
            var victim=dummy(world,0,2);
            ids[0]=victim.getId();
        });
        f.signal("sword39-start");
        f.await(ctx,"remote sword observer ready",m -> f.has("sword39-observing"));
        fixture.runOnServer(s -> {
            var p=owner(s,f);
            var victim=(IronGolem)s.overworld().getEntity(ids[0]);
            victim.hurt(p.damageSources().playerAttack(p),1);
            check(s.overworld().getEntitiesOfClass(CollectorEchoEntity.class,ARENA).isEmpty(),"untrained primary does not proc");
            victim.invulnerableTime=0;
            p.setYRot(0);p.setXRot(0);
            check(DualCombat.attack(p,new DualCombat.Input(true,victim.getId()))!=null,"trained offhand attack");
            var clones=s.overworld().getEntitiesOfClass(CollectorEchoEntity.class,ARENA);
            check(clones.size()==2 && clones.stream().allMatch(e->e.getMaxHealth()==30 && e.owner().orElseThrow().equals(p.getUUID())),
                    "two rank 100 projections and owner");
            check(CollectorSwordAbilities.remaining(p,1)>0,"passive recovery started");
            hp[0]=victim.getHealth();
        });
        f.await(ctx,"peer received both echoes",m -> f.has("sword39-echoes"));
        // Chunk streaming after the long-distance teleport can delay server simulation relative to rendered client ticks.
        for (int attempt=0;attempt<40;attempt++) {
            boolean[] sawDamage={false};
            fixture.runOnServer(s -> sawDamage[0]=((IronGolem)s.overworld().getEntity(ids[0])).getHealth()<hp[0]);
            if(sawDamage[0]) break;
            ctx.waitTicks(2);
        }
        fixture.runOnServer(s -> {
            var p=owner(s,f);
            var victim=(IronGolem)s.overworld().getEntity(ids[0]);
            var details=s.overworld().getEntitiesOfClass(CollectorEchoEntity.class,ARENA).stream()
                    .map(e->e.position()+"/age="+e.tickCount+"/los="+e.hasLineOfSight(victim)+"/distance="+e.distanceTo(victim)).toList();
            check(victim.getHealth()<hp[0],"echo attack damages target: "+victim.position()+" hp "+hp[0]+" -> "+victim.getHealth()+" clones "+details);
            var clone=s.overworld().getEntitiesOfClass(CollectorEchoEntity.class,ARENA).getFirst();
            check(clone.hurt(p.damageSources().generic(),2) && clone.getHealth()<30,"projection can take damage");
            clear(s.overworld());
            ids[0]=dummy(s.overworld(),4.65,0).getId();
            ids[1]=dummy(s.overworld(),-8,0).getId();
            ids[2]=dummy(s.overworld(),7,0).getId();
            p.setItemInHand(InteractionHand.OFF_HAND,right.get().copy());
        });
        // The attack chain uses server game time. A slow guest or renderer must not change attack timing.
        var done=new java.util.concurrent.CompletableFuture<Void>();
        var swings=new java.util.ArrayList<DualCombat.Move>();
        var timing=new java.util.function.Consumer<net.neoforged.neoforge.event.tick.ServerTickEvent.Post>() {
            private int ticks;
            @Override public void accept(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
                if(done.isDone() || ++ticks<28 || (ticks-28)%7!=0) return;
                try {
                    var server=event.getServer(); var p=owner(server,f); var w=server.overworld();
                    swings.add(DualCombat.attack(p,new DualCombat.Input(true,-1)));
                    if(swings.size()<3) return;
                    check(swings.get(2)==DualCombat.Move.WINDMILL,"circular finisher after three timed offhand attacks: "+swings);
                    hp[0]=((IronGolem)w.getEntity(ids[0])).getHealth();
                    check(hp[0]<500,"rank 100 hits at 4.65 blocks");
                    ((IronGolem)w.getEntity(ids[1])).teleportTo(X-4.65,Y,Z);
                    done.complete(null);
                } catch(Throwable cause) {done.completeExceptionally(cause);}
            }
        };
        fixture.runOnServer(s->net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(timing));
        try {done.orTimeout(35,java.util.concurrent.TimeUnit.SECONDS).join();}
        finally {fixture.runOnServer(s->net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(timing));}
        f.await(ctx,"three angled wave ribbons seen by peer",m -> f.has("sword39-ribbons"));
        waitServerTicks(ctx,fixture,4);
        fixture.runOnServer(s -> {
            var p=owner(s,f); var w=s.overworld();
            check(((IronGolem)w.getEntity(ids[0])).getHealth()==hp[0],"one wound to same victim per finisher");
            check(((IronGolem)w.getEntity(ids[1])).getHealth()<500 && ((IronGolem)w.getEntity(ids[2])).getHealth()==500,
                    "following wave catches late entrant, distant target unharmed");
            clear(w);
            ids[0]=dummy(w,1,0).getId();
            CollectorSwordAbilities.activate(p,2,InteractionHand.OFF_HAND);
            check(CollectorSwordAbilities.remaining(p,2)>0,"learned push activation");
        });
        waitServerTicks(ctx,fixture,65);
        var pulses=new java.util.ArrayList<Long>();
        long[] castTick={0};
        var observe=new java.util.function.Consumer<net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post>() {
            @Override public void accept(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post hit) {
                if(!hit.getEntity().level().isClientSide && hit.getEntity().getId()==ids[0])
                    pulses.add(hit.getEntity().level().getGameTime()-castTick[0]);
            }
        };
        fixture.runOnServer(s -> {
            var p=owner(s,f); var w=s.overworld();
            var pushed=(IronGolem)w.getEntity(ids[0]);
            check(Math.abs(pushed.getX()-(X+21))<.18,"rank 100 push covers 20 blocks once, got "+pushed.getX());
            clear(w);
            ids[0]=dummy(w,1.4,0).getId();
            p.setXRot(89);p.setYRot(0);
            castTick[0]=w.getGameTime();
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(observe);
            CollectorSwordAbilities.activate(p,3,InteractionHand.OFF_HAND);
            check(CollectorSwordAbilities.remaining(p,3)>0,"learned storm activation");
        });
        waitServerTicks(ctx,fixture,218);
        fixture.runOnServer(s -> {
            var victim=(IronGolem)s.overworld().getEntity(ids[0]);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(observe);
            long elapsed=s.overworld().getGameTime()-castTick[0];
            check(Math.abs(victim.getHealth()-400)<.05 && pulses.size()==20,"storm deals 100 in 20 pulses before server tick 208; HP="+victim.getHealth()+" after "+elapsed+" server ticks; pulse ticks="+pulses);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_STORM40_OK 100 damage after {} server ticks; pulse ticks {}",elapsed,pulses);
            clear(s.overworld());
        });
        Slash41Review.host(ctx,fixture,f,BASE);
        f.signal("sword39-complete");
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SWORD39_OK echo, per-hand unlocks, roll thresholds, three arc slash coverage, capped push and full lightning damage");
    }

    static void guest(LegacyClientContext ctx,LanClientFixture f) {
        f.await(ctx,"sword skill arena",180,mc -> f.has("sword39-start") && mc.player!=null && mc.player.position().distanceToSqr(X,Y,Z)<130);
        ctx.runOnClient(mc->{
            var remote=mc.level.players().stream().filter(p->p!=mc.player).findFirst().orElseThrow();
            BodyLanClientTest.aimAt(mc,remote);
        });
        f.signal("sword39-observing");
        f.await(ctx,"two networked clone entities",mc -> mc.level.getEntitiesOfClass(CollectorEchoEntity.class,ARENA).size()==2);
        f.signal("sword39-echoes");
        f.await(ctx,"three distinct expanding ribbons at ticks +0,+1,+2",mc -> threeRibbons());
        boolean hidden=ctx.computeOnClient(mc->mc.options.hideGui);
        try {
            ctx.runOnClient(mc->{mc.options.hideGui=true;mc.getToasts().clear();mc.gui.getChat().clearMessages(false);});
            ctx.waitTicks(2);
            ctx.takeScreenshot("skills39-peer-cutting-waves");
        } finally { ctx.runOnClient(mc->mc.options.hideGui=hidden); }
        f.signal("sword39-ribbons");
        Slash41Review.guest(ctx,f);
        f.await(ctx,"completed sword checks",120,m -> f.has("sword39-complete"));
    }

    private static boolean threeRibbons() {
        try {
            var field=DualSlashEffects.class.getDeclaredField("ACTIVE");
            field.setAccessible(true);
            var slashes=(List<?>)field.get(null);
            if(slashes.size()<3)return false;
            var last=slashes.subList(slashes.size()-3,slashes.size());
            var type=last.getFirst().getClass();
            var time=type.getDeclaredMethod("start");time.setAccessible(true);
            var radius=type.getDeclaredMethod("radius");radius.setAccessible(true);
            var points=type.getDeclaredMethod("points");points.setAccessible(true);
            long first=(long)time.invoke(last.getFirst());
            double[] angles=new double[3];
            for(int i=0;i<3;i++) {
                if((long)time.invoke(last.get(i))!=first+i || (double)radius.invoke(last.get(i))!=5)return false;
                angles[i]=((net.minecraft.world.phys.Vec3[])points.invoke(last.get(i)))[0].y;
            }
            return angles[0]!=angles[1] && angles[1]!=angles[2];
        } catch(ReflectiveOperationException ex) {throw new AssertionError(ex);}
    }
}
