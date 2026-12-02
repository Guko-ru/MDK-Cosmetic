package com.mdk.cosmetic.gametest;
import com.mdk.cosmetic.*;
import com.mdk.cosmetic.city.*;
import com.mdk.cosmetic.progression.*;
import com.mdk.cosmetic.endcity.*;
import com.mdk.cosmetic.client.ArchonDialogueScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

final class Cities40Review {
    static final BlockPos COURT=new BlockPos(568,174,568);
    static final BlockPos YARD=new BlockPos(48,178,48);
    static final BlockPos SQUARE=new BlockPos(-72,176,40);
    private static void check(boolean pass,String msg){if(!pass)throw new AssertionError(msg);}
    private static ServerPlayer host(MinecraftServer s,LanClientFixture f){return s.getPlayerList().getPlayerByName(f.read("host"));}
    private static ServerPlayer guest(MinecraftServer s,LanClientFixture f){return s.getPlayerList().getPlayers().stream().filter(p->p!=host(s,f)).findFirst().orElseThrow();}
    private static void floor(ServerLevel w,BlockPos p){for(var at:BlockPos.betweenClosed(p.offset(-6,-1,-6),p.offset(7,5,7)))w.setBlockAndUpdate(at,at.getY()==p.getY()-1?Blocks.END_STONE.defaultBlockState():Blocks.AIR.defaultBlockState());}
    private static void move(ServerPlayer p,ServerLevel w,BlockPos at){p.closeContainer();p.setGameMode(GameType.CREATIVE);p.teleportTo(w,at.getX()+.5,at.getY(),at.getZ()+.5,180,0);}
    private static long loot(ServerLevel l,BlockPos at,int tier){return l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(9)).stream().map(ItemEntity::getItem).filter(s->s.is(RunicProgression.rune(tier))).mapToInt(ItemStack::getCount).sum();}
    private static void ashen(ServerLevel w,ServerPlayer p){
        int ticks=p.tickCount;
        try {
            var method=Class.forName("com.mdk.cosmetic.progression.AshLabyrinthEncounters").getDeclaredMethod("visit",ServerLevel.class,BlockPos.class,ServerPlayer.class);
            method.setAccessible(true); p.tickCount=100;
            method.invoke(null,w,YARD,p);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        finally {p.tickCount=ticks;}
    }
    private static EncounterBoss ruler(ServerLevel w){return w.getEntitiesOfClass(EncounterBoss.class,new AABB(COURT).inflate(18)).stream().filter(EncounterBoss::isArchon).findFirst().orElseThrow();}
    private static void click(LegacyClientContext ctx,LanClientFixture f,int id) {
        f.await(ctx,"city dialogue action "+id,mc->mc.screen instanceof ArchonDialogueScreen s && s.view().rows().stream().anyMatch(r->r.action()==id && r.enabled()));
        ctx.runOnClient(mc->{var screen=(ArchonDialogueScreen)mc.screen;PacketDistributor.sendToServer(new ArchonDialogue.Choice(screen.view().ticket(),id));});
    }
    static void host(LegacyClientContext ctx,LegacyClientContext.Server fixture,LanClientFixture f){
        fixture.runOnServer(s->{
            var p=host(s,f);var level=s.overworld();move(p,level,SQUARE.south(4));move(guest(s,f),level,SQUARE.south(5));
            floor(level,SQUARE);CityTestWorld.createCity(level,SQUARE);
        });
        f.await(ctx,"T1 city defender loaded",m->m.level.entitiesForRendering().iterator().hasNext() && java.util.stream.StreamSupport.stream(m.level.entitiesForRendering().spliterator(),false).anyMatch(e->e instanceof CityHumanoid c&&c.isCityBoss()));
        f.await(ctx,"second client saw city colossus",120,m->f.has("city40-peer-t1"));
        fixture.runOnServer(s->{
            var level=s.overworld();var boss=level.getEntitiesOfClass(CityHumanoid.class,new AABB(SQUARE).inflate(15),CityHumanoid::isCityBoss).getFirst();
            boss.kill();check(loot(level,SQUARE,1)==5,"T1 rune victory");
            var nether=s.getLevel(Level.NETHER);var p=host(s,f);floor(nether,YARD);move(p,nether,YARD.south(5));move(guest(s,f),nether,YARD.south(6));
            p.setGameMode(GameType.SURVIVAL);
        });
        f.await(ctx,"host has loaded the Nether arena",180,m->m.level!=null && m.level.dimension()==Level.NETHER && m.level.hasChunkAt(YARD));
        fixture.runOnServer(s->{
            var p=host(s,f); var nether=s.getLevel(Level.NETHER); ashen(nether,p);p.setGameMode(GameType.CREATIVE);
        });
        f.await(ctx,"2000 HP colossus tracked over LAN",120,m->m.level!=null && java.util.stream.StreamSupport.stream(m.level.entitiesForRendering().spliterator(),false).anyMatch(e->e instanceof EncounterBoss b && !b.isArchon()&&b.getMaxHealth()==2000));
        f.await(ctx,"second client saw 2000 HP colossus",120,m->f.has("city40-peer-t2"));
        fixture.runOnServer(s->{
            var nether=s.getLevel(Level.NETHER);var p=host(s,f);
            var colossus=nether.getEntitiesOfClass(EncounterBoss.class,new AABB(YARD).inflate(12)).getFirst();
            check(colossus.getMaxHealth()==2000 && colossus.getHealth()==2000,"T2 unclamped health");
            colossus.setNoAi(true);colossus.hurt(nether.damageSources().generic(),20);check(colossus.getHealth()<2000&&colossus.getHealth()>1024,"T2 damage above vanilla ceiling");
            colossus.kill();check(loot(nether,YARD,2)==5,"T2 rune victory");p.setGameMode(GameType.SURVIVAL);ashen(nether,p);
            check(nether.getEntitiesOfClass(EncounterBoss.class,new AABB(YARD).inflate(12),e->e.isAlive()).isEmpty(),"T2 remains defeated");
            var end=s.getLevel(Level.END);EndCityRegistry.registerAdminCity(end,COURT);floor(end,COURT);move(p,end,COURT.south(3));move(guest(s,f),end,COURT.south(4));
            for(var who:List.of(p,guest(s,f)))who.getInventory().clearContent();
        });
        f.await(ctx,"resident Archon at 7000 HP",180,m->java.util.stream.StreamSupport.stream(m.level.entitiesForRendering().spliterator(),false).anyMatch(e->e instanceof EncounterBoss b && b.isArchon() && b.getHealth()==7000 && b.getMaxHealth()==7000));
        fixture.runOnServer(s->{
            var w=s.getLevel(Level.END);var b=ruler(w);b.setNoAi(true);
            var p=guest(s,f);p.teleportTo(w,b.getX(),b.getY(),b.getZ()+2.5,180,0);
            check(EndCityRegistry.peaceful(b,w),"peaceful on arrival");
        });
        f.signal("city40-court");
        f.await(ctx,"peer accepted the assignment",m->f.has("city40-accepted"));
        fixture.runOnServer(s->{
            var p=guest(s,f); var w=p.serverLevel(); var row=cityRow(w).getCompound("Visitors").getCompound(p.getStringUUID());
            int id=row.getInt("Quest");check(row.contains("Quest")&&row.getInt("Issuer")==-1,"quest journal was saved");
            var material=(net.minecraft.world.item.Item)invoke(ArchonDialogue.class,"sample",new Class[]{int.class},null,id);
            int amount=(int)invoke(ArchonDialogue.class,"amount",new Class[]{int.class,boolean.class},null,id,true);
            p.getInventory().add(new ItemStack(material,amount));p.containerMenu.broadcastChanges();
            ArchonDialogue.open(p,ruler(w));
        });
        f.signal("city40-supplied");
        f.await(ctx,"guest completed the boss quest",m->f.has("city40-finished-quest"));
        fixture.runOnServer(s->{
            var p=guest(s,f);var w=p.serverLevel();var row=cityRow(w);
            var our=row.getCompound("Visitors").getCompound(p.getStringUUID());
            check(our.getInt("Rep")==15 && !our.contains("Quest") && our.getLong("BossQuest")>w.getGameTime()+35500,"reputation and 30 minute cooldown");
            check(row.getCompound("Visitors").getCompound(host(s,f).getStringUUID()).getInt("Rep")==0,"independent player reputation");
            var data=invoke(classOfData(),"get",new Class[]{ServerLevel.class},null,w);
            var city=invoke(classOfData(),"city",new Class[]{BlockPos.class},data,COURT);
            var active=(CompoundTag)invoke(city.getClass(),"visitor",new Class[]{java.util.UUID.class},city,p.getUUID());
            active.putInt("Rep",100);p.getInventory().add(new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),24));p.containerMenu.broadcastChanges();
            ArchonDialogue.open(p,ruler(w));
        });
        f.signal("city40-stock");
        f.await(ctx,"guest bought one T3 rune",m->f.has("city40-bought"));
        fixture.runOnServer(s->{
            var p=guest(s,f);var w=p.serverLevel();int issuer=-1,letter=-1;
            for(int post=0;post<23;post++){
                var candidate=EndCityRegistry.CITIZEN.get().create(w);
                invoke(ArchonCitizen.class,"assign",new Class[]{BlockPos.class,int.class},candidate,COURT,post);
                int job=(int)invoke(ArchonDialogue.class,"job",new Class[]{Mob.class,int.class},null,candidate,1);
                if(job%5==4){issuer=post;letter=job;break;}
            }
            check(issuer>=0,"a named courier job exists in the city");
            int target=(int)invoke(ArchonDialogue.class,"recipient",new Class[]{int.class,int.class},null,letter,issuer);
            for(int n=0;n<2;n++) {
                var resident=EndCityRegistry.CITIZEN.get().create(w);
                invoke(ArchonCitizen.class,"assign",new Class[]{BlockPos.class,int.class},resident,COURT,n==0?issuer:target);
                var at=COURT.offset(n==0?4:-4,0,4);
                // The courier receiver has a fixed meeting point. The first resident exercises normal pathfinding with both clients.
                if(n==1) resident.setNoAi(true);
                resident.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,180,0);
                resident.setUUID(residentId(n));check(w.addFreshEntity(resident),"resident joined the world");
            }
            move(p,w,COURT.offset(4,0,6));move(host(s,f),w,COURT.offset(5,0,6));
        });
        f.signal("city40-letter");
        f.await(ctx,"guest started talking to walking resident",120,m->f.has("city40-peer-reading"));
        speak(ctx,f,0);
        var start=new net.minecraft.world.phys.Vec3[1];
        fixture.runOnServer(s->{var c=(ArchonCitizen)s.getLevel(Level.END).getEntity(residentId(0));start[0]=c.position();
            check(!c.isNoAi()&&audienceCount(c)==2,"two visitors are speaking to the same ordinary AI resident");});
        ctx.waitTicks(30);
        ctx.runOnClient(m->m.screen.onClose());
        ctx.waitTicks(8);
        fixture.runOnServer(s->{var c=(ArchonCitizen)s.getLevel(Level.END).getEntity(residentId(0));
            check(audienceCount(c)==1&&c.getNavigation().isDone()&&c.position().distanceToSqr(start[0])<.04,"other visitor keeps the speaker in place when host closes");
        });
        f.signal("city40-host-left-talk");
        f.await(ctx,"guest accepted courier contract",120,m->f.has("city40-letter-accepted"));
        fixture.runOnServer(s->{var p=guest(s,f);move(p,p.serverLevel(),COURT.offset(-4,0,6));});
        f.signal("city40-deliver");
        f.await(ctx,"named delivery completed",120,m->f.has("city40-delivered"));
        fixture.runOnServer(s->{
            var p=guest(s,f);var w=p.serverLevel();var b=ruler(w);var citizen=EndCityRegistry.CITIZEN.get().create(w);
            invoke(ArchonCitizen.class,"assign",new Class[]{BlockPos.class,int.class},citizen,COURT,5);
            citizen.moveTo(COURT.getX()+3.5,COURT.getY(),COURT.getZ(),0,0);w.addFreshEntity(citizen);
            check(citizen.getMaxHealth()==1000,"citizen health");
            var journal=cityRow(w).getCompound("Visitors").getCompound(p.getStringUUID());
            check(journal.getInt("Rep")==104 && !journal.contains("Quest"),"delivered letter to its named recipient");
            p.setGameMode(GameType.SURVIVAL);citizen.hurt(w.damageSources().playerAttack(p),4);
            check(citizen.isAlive()&&citizen.getTarget()==p&&b.getTarget()==p,"citizens and ruler defend together");
            check(!ArchonDialogue.conversing((Mob)w.getEntity(residentId(1))),"defense interrupted the open audience");
            check(p.getInventory().countItem(RunicProgression.rune(3))==1 && p.getInventory().countItem(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get())==12,"one paid purchase");
            var second=host(s,f);second.setGameMode(GameType.SURVIVAL);
            citizen.invulnerableTime=0;citizen.hurt(w.damageSources().playerAttack(second),4);
            citizen.invulnerableTime=0;citizen.hurt(w.damageSources().playerAttack(p),4);
            citizen.invulnerableTime=0;citizen.hurt(w.damageSources().playerAttack(second),4);
            var hostility=cityRow(w);
            check(hostility.getList("Attackers",net.minecraft.nbt.Tag.TAG_INT_ARRAY).size()==2,"two aggressors tracked persistently");
            var legacy=hostility.copy();legacy.remove("Attackers");legacy.putUUID("Attacker",p.getUUID());
            Class<?> cityType=java.util.Arrays.stream(classOfData().getDeclaredClasses()).filter(c->c.getSimpleName().equals("City")).findFirst().orElseThrow();
            var restored=invoke(cityType,"read",new Class[]{CompoundTag.class},null,legacy);
            var migrated=(CompoundTag)invoke(cityType,"write",new Class[]{BlockPos.class},restored,COURT);
            var oldTargets=migrated.getList("Attackers",net.minecraft.nbt.Tag.TAG_INT_ARRAY);
            check(oldTargets.size()==1 && p.getUUID().equals(net.minecraft.nbt.NbtUtils.loadUUID(oldTargets.getFirst())),"legacy single attacker survives save migration");
            check(hostility.getCompound("Visitors").getCompound(p.getStringUUID()).getInt("Rep")==92,"12 reputation lost only once for the first aggressor");
            move(second,s.overworld(),SQUARE);
            invoke(EndCityRegistry.class,"appease",new Class[]{ServerLevel.class,BlockPos.class},null,w,COURT);
            check(!EndCityRegistry.peaceful(b,w) && cityRow(w).getList("Attackers",net.minecraft.nbt.Tag.TAG_INT_ARRAY).size()==1,
                    "remaining aggressor keeps the city hostile after the last hitter leaves");
            move(p,s.overworld(),SQUARE);
            invoke(EndCityRegistry.class,"appease",new Class[]{ServerLevel.class,BlockPos.class},null,w,COURT);
            check(EndCityRegistry.peaceful(b,w),"peace returns after both have left");
            move(p,w,COURT.south(4));p.setGameMode(GameType.SURVIVAL);
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_CITY_HOSTILITY42_OK two attackers, one reputation debit per visitor, independent exits, peace restored");
            b.hurt(w.damageSources().generic(),25);check(b.getHealth()>1024&&b.getHealth()<7000,"T3 takes damage above ceiling");
            b.kill();check(loot(w,COURT,3)==5 && cityRow(w).getBoolean("Defeated"),"ruler death ends settlement");
            var away=s.overworld();move(p,away,SQUARE);move(host(s,f),away,SQUARE);
        });
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_CITIES40_OK two clients T1/T2/T3 victories, HP, quest, rep, shop cooldown, city shared defense");
        f.signal("city40-done");
    }
    static void guest(LegacyClientContext ctx,LanClientFixture f){
        f.await(ctx,"peer sees T1 ruler",180,m->m.level!=null&&java.util.stream.StreamSupport.stream(m.level.entitiesForRendering().spliterator(),false).anyMatch(e->e instanceof CityHumanoid c&&c.isCityBoss()));
        f.signal("city40-peer-t1");
        f.await(ctx,"peer sees full T2 health",180,m->m.level!=null&&java.util.stream.StreamSupport.stream(m.level.entitiesForRendering().spliterator(),false).anyMatch(e->e instanceof EncounterBoss b&&!b.isArchon()&&b.getHealth()==2000&&b.getMaxHealth()==2000));
        f.signal("city40-peer-t2");
        f.await(ctx,"guest can speak to living T3 ruler",180,m->f.has("city40-court")&&m.level!=null&&java.util.stream.StreamSupport.stream(m.level.entitiesForRendering().spliterator(),false).anyMatch(e->e instanceof EncounterBoss b&&b.isArchon()&&b.getHealth()==7000&&m.player.distanceToSqr(b)<16));
        ctx.runOnClient(m->{var b=m.level.getEntitiesOfClass(EncounterBoss.class,m.player.getBoundingBox().inflate(4),EncounterBoss::isArchon).getFirst();m.gameMode.interact(m.player,b,net.minecraft.world.InteractionHand.MAIN_HAND);});
        f.await(ctx,"court opened through player interaction",120,m->m.screen instanceof ArchonDialogueScreen);
        ctx.runOnClient(m->{m.getToasts().clear();m.gui.getChat().clearMessages(true);});
        ctx.waitTicks(4);ctx.takeScreenshot("cities40-audience");
        click(ctx,f,1);
        f.await(ctx,"commission is visible",m->m.screen instanceof ArchonDialogueScreen a&&a.view().rows().stream().anyMatch(r->r.action()==3&&r.enabled()));
        ctx.waitTicks(4);ctx.takeScreenshot("cities40-commission");
        click(ctx,f,3);
        f.await(ctx,"accepted journal",m->m.screen instanceof ArchonDialogueScreen a && a.view().rows().stream().anyMatch(r->r.action()==5));f.signal("city40-accepted");
        f.await(ctx,"quest materials",m->f.has("city40-supplied"));click(ctx,f,1);click(ctx,f,4);
        f.await(ctx,"personal reward",m->m.screen instanceof ArchonDialogueScreen a && a.view().reputation()==15);f.signal("city40-finished-quest");
        f.await(ctx,"friendly reputation",m->f.has("city40-stock")&&m.screen instanceof ArchonDialogueScreen a&&a.view().reputation()==100);click(ctx,f,2);
        ctx.runOnClient(m->{m.getToasts().clear();m.gui.getChat().clearMessages(true);});ctx.waitTicks(4);ctx.takeScreenshot("cities40-court");
        click(ctx,f,10);
        f.await(ctx,"shop locks bought stock",m->m.screen instanceof ArchonDialogueScreen a && a.view().rows().stream().anyMatch(r->r.action()==10&&!r.enabled()));
        ctx.runOnClient(m->m.setScreen(null));f.signal("city40-bought");
        f.await(ctx,"courier assigned",120,m->f.has("city40-letter"));
        speak(ctx,f,0);f.signal("city40-peer-reading");
        f.await(ctx,"host closed own dialogue only",120,m->f.has("city40-host-left-talk")&&m.screen instanceof ArchonDialogueScreen);
        click(ctx,f,1);click(ctx,f,3);
        f.await(ctx,"letter added",m->m.screen instanceof ArchonDialogueScreen a&&a.view().rows().stream().anyMatch(r->r.action()==5));
        ctx.runOnClient(m->m.setScreen(null));f.signal("city40-letter-accepted");
        f.await(ctx,"destination ready",120,m->f.has("city40-deliver"));
        speak(ctx,f,1);click(ctx,f,1);click(ctx,f,4);
        f.await(ctx,"recipient granted reputation",m->m.screen instanceof ArchonDialogueScreen a&&a.view().reputation()==104);
        f.signal("city40-delivered");
        f.await(ctx,"cities finished",120,m->f.has("city40-done"));
    }
    private static int audienceCount(Mob m){
        try{
            var field=ArchonDialogue.class.getDeclaredField("AUDIENCES");field.setAccessible(true);
            var audience=(java.util.Set<?>)((java.util.Map<?,?>)field.get(null)).get(m);
            return audience==null?0:audience.size();
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static java.util.UUID residentId(int index){return java.util.UUID.nameUUIDFromBytes(("city40-person-"+index).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    private static void speak(LegacyClientContext ctx,LanClientFixture f,int index){
        var uuid=residentId(index);
        f.await(ctx,"named resident in reach",120,m->m.level.getEntitiesOfClass(ArchonCitizen.class,m.player.getBoundingBox().inflate(3.7),c->c.getUUID().equals(uuid)).size()==1);
        ctx.runOnClient(m->{var c=m.level.getEntitiesOfClass(ArchonCitizen.class,m.player.getBoundingBox().inflate(4),e->e.getUUID().equals(uuid)).getFirst();
            m.gameMode.interact(m.player,c,net.minecraft.world.InteractionHand.MAIN_HAND);});
        f.await(ctx,"citizen opened own dialogue",m->m.screen instanceof ArchonDialogueScreen);
    }
    private static Class<?> classOfData(){try{return Class.forName("com.mdk.cosmetic.endcity.EndCityData");}catch(Exception e){throw new AssertionError(e);}}
    private static CompoundTag cityRow(ServerLevel w){
        var data=(net.minecraft.world.level.saveddata.SavedData)invoke(classOfData(),"get",new Class[]{ServerLevel.class},null,w);
        return data.save(new CompoundTag(),w.registryAccess()).getList("Cities",10).stream().map(CompoundTag.class::cast).filter(t->t.getLong("Center")==COURT.asLong()).findFirst().orElseThrow();
    }
    private static Object invoke(Class<?> c,String n,Class<?>[] args,Object o,Object...p){try{var m=c.getDeclaredMethod(n,args);m.setAccessible(true);return m.invoke(o,p);}catch(Exception e){throw new AssertionError(e);}}
}
