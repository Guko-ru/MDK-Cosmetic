package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import java.lang.reflect.Field;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

/** Real isolated ship work areas and registered projectile entities, including a 1,500+ block target. */
@GameTestHolder("mdkcosmetic_combat_validation")
@PrefixGameTestTemplate(false)
public final class CollectorHarpoonCombatTests {
    private CollectorHarpoonCombatTests(){}

    @GameTest(template="automation_empty",timeoutTicks=400)
    public static void manualHarpoonAttachesReelsAndDetachesTheOriginalHook(GameTestHelper helper){
        var level=helper.getLevel();var actor=CombatPlayerFactory.create(level);var origin=helper.absolutePos(new BlockPos(4,170,4));
        Fixture source=null,target=null;
        try{
            source=new Fixture(level,origin,actor,0);target=new Fixture(level,origin.east(26),actor,0);
            var gun=source.gun();actor.setPos(origin.getX()+1,origin.getY()+.5,origin.getZ()+1);
            CollectorShipCannon.open(actor,gun);
            check(CollectorShipCannon.isBusy(gun) && actor.getVehicle() instanceof CollectorCannonOperatorSeat,"The harpoon acquires the shared exclusive manual seat");
            check(gun.seatedOperator() && gun.tryFire(true,actor),"A real seated harpoon fires through the manual server path");
            check(source.soul().getStress()==CollectorGameSettings.cannonCost(level,true),"Harpoon launch pays the same real manual stress cost");
            var hook=hook(level,gun);advanceUntilAttached(hook);
            check(gun.attached() && target.id.equals(gun.linkedShip()) && target.id.equals(hook.targetShip()),"The swept hook attaches to the other ship, never its own hull");
            check(target.soul().getStress()==0,"A grappling attachment itself does not apply cannon stress damage");
            double before=gun.ropeLength();gun.command(1);gun.serverTick();
            check(gun.ropeLength()<before,"Arrow-down reel shortens the physical tether");
            double shortLength=gun.ropeLength();gun.command(-1);gun.serverTick();
            check(gun.ropeLength()>shortLength,"Arrow-up slack lengthens the same tether");
            check(gun.tryFire(true,actor) && !gun.inFlight() && hook.isRemoved(),"Second Enter releases the hook even while the launcher is reloading");
            check(source.soul().getStress()==CollectorGameSettings.cannonCost(level,true),"Detaching never charges a second shot");
        }finally{CollectorShipCannon.closeAllOnHelm(actor);if(source!=null)source.close();if(target!=null)target.close();level.getServer().getPlayerList().remove(actor);actor.discard();}
        helper.succeed();
    }

    @GameTest(template="automation_empty",timeoutTicks=400)
    public static void hookHasTenHeartsAndDisabledLauncherReleasesItsChain(GameTestHelper helper){
        var level=helper.getLevel();var actor=FakePlayerFactory.getMinecraft(level);var origin=helper.absolutePos(new BlockPos(4,170,4));
        Fixture source=null,target=null;
        try{
            source=new Fixture(level,origin,actor,0);target=new Fixture(level,origin.east(26),actor,0);
            var gun=source.gun();field(source.flight,"pilot",actor);
            check(gun.tryFire(false,actor),"The helm can launch an unoccupied harpoon");
            var hook=hook(level,gun);advanceUntilAttached(hook);
            check(hook.health()==20 && hook.isPickable(),"An attached hook has ten hearts and is an attackable entity");
            hook.hurt(level.damageSources().generic(),19);
            check(!hook.isRemoved() && hook.health()==1 && gun.attached(),"Damage reduces hook health without prematurely severing the chain");
            hook.hurt(level.damageSources().generic(),1);
            check(hook.isRemoved() && !gun.inFlight(),"Destroying the hook releases the authoritative launcher link");
            var tag=gun.saveWithFullMetadata(level.registryAccess());tag.putInt("Cooldown",0);gun.loadWithComponents(tag,level.registryAccess());
            check(gun.tryFire(false,actor),"The same launcher can create a new hook after reloading");
            var second=hook(level,gun);advanceUntilAttached(second);
            CollectorShipMechanismDamage.disable(gun);gun.serverTick();
            check(second.isRemoved() && !gun.inFlight() && !gun.tryFire(false,actor),"Disabling the original launcher severs its chain and prevents firing");
        }finally{if(source!=null)source.close();if(target!=null)target.close();}
        helper.succeed();
    }

    @GameTest(template="automation_empty",timeoutTicks=600)
    public static void tetherPullsOnlyTheLighterClassAndSplitsEqualMassPull(GameTestHelper helper){
        var level=helper.getLevel();var actor=FakePlayerFactory.getMinecraft(level);var origin=helper.absolutePos(new BlockPos(4,170,4));
        Fixture source=null,target=null;
        try{
            source=new Fixture(level,origin,actor,0);target=new Fixture(level,origin.east(26),actor,1536);
            var gun=source.gun();field(source.flight,"pilot",actor);
            check(gun.tryFire(false,actor),"The light source launches toward the heavy hull");
            var hook=hook(level,gun);advanceUntilAttached(hook);
            check(CollectorShip.weight(level,source.parts)<CollectorShip.weight(level,target.parts),"Fixture masses are in distinct weight classes");
            gun.command(1);for(int n=0;n<30;n++)gun.serverTick();
            invokeStatic("pullHarpoons",new Class<?>[]{MinecraftServer.class},level.getServer());
            var sourceVelocity=(Vec3)field(source.flight,"tetherVelocity");var targetVelocity=(Vec3)field(target.flight,"tetherVelocity");
            check(sourceVelocity.x>0 && targetVelocity.lengthSqr()==0,"Reeling moves the light ship toward its target and leaves the heavy ship stationary");
            target.close();target=new Fixture(level,origin.east(26),actor,0);
            gun.release();var tag=gun.saveWithFullMetadata(level.registryAccess());tag.putInt("Cooldown",0);gun.loadWithComponents(tag,level.registryAccess());
            field(source.flight,"tetherVelocity",Vec3.ZERO);
            check(gun.tryFire(false,actor),"A replacement equal-weight target can be grappled");
            advanceUntilAttached(hook(level,gun));gun.command(1);for(int n=0;n<30;n++)gun.serverTick();
            invokeStatic("pullHarpoons",new Class<?>[]{MinecraftServer.class},level.getServer());
            sourceVelocity=(Vec3)field(source.flight,"tetherVelocity");targetVelocity=(Vec3)field(target.flight,"tetherVelocity");
            check(sourceVelocity.x>0 && targetVelocity.x<0 && sourceVelocity.add(targetVelocity).lengthSqr()<1E-12,
                    "Two ships of the same class share equal and opposite tether motion");
        }finally{if(source!=null)source.close();if(target!=null)target.close();}
        helper.succeed();
    }

    private static CollectorHarpoonProjectile hook(ServerLevel level,CollectorShipHarpoonBlockEntity gun){
        check(gun.projectile()!=null && level.getEntity(gun.projectile()) instanceof CollectorHarpoonProjectile,"The live launcher owns one actual registered projectile");
        return (CollectorHarpoonProjectile)level.getEntity(gun.projectile());
    }
    private static void advanceUntilAttached(CollectorHarpoonProjectile hook){
        for(int tick=0;tick<35 && !hook.attached() && !hook.isRemoved();tick++)hook.tick();
        check(hook.attached() && !hook.isRemoved(),"The actual swept projectile reaches and attaches to the target hull");
    }
    private static final class Fixture {
        static final BlockPos GUN=new BlockPos(3,0,0);
        final ServerLevel level;final UUID id;final Object flight,workshop;final int parts;
        Fixture(ServerLevel level,BlockPos core,ServerPlayer owner,int ballast){
            this.level=level;level.getChunkAt(core);level.getChunkAt(core.east(7));
            var blocks=new LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
            blocks.put(BlockPos.ZERO,MDKCosmetic.COLLECTOR_MEMORY_CORE.get().defaultBlockState());
            blocks.put(new BlockPos(0,2,0),MDKCosmetic.COLLECTOR_SOUL_STORAGE.get().defaultBlockState());
            blocks.put(GUN,CollectorShipHarpoon.BLOCK.get().defaultBlockState().setValue(CollectorShipHarpoon.FACING,Direction.EAST));
            for(int x=1;x<=5;x++)for(int z=-2;z<=2;z++)blocks.put(new BlockPos(x,-1,z),Blocks.STONE.defaultBlockState());
            for(int n=0;n<ballast;n++)blocks.put(new BlockPos(n%8,-3-n/64,n/8%8),Blocks.STONE.defaultBlockState());
            for(var entry:blocks.entrySet())level.setBlockAndUpdate(core.offset(entry.getKey()),entry.getValue());
            var memory=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(core);memory.access().placedBy(owner);id=memory.identity();parts=blocks.size();
            var pose=new CollectorShipPose(Vec3.atCenterOf(core),0,0,0,0);
            try(var ignored=workshopAlias(level)){
                var snapshotType=Class.forName("com.mdk.cosmetic.CollectorShipWorld$Snapshot");
                var snapshot=snapshotType.getDeclaredConstructor(net.minecraft.world.level.block.state.BlockState.class,CompoundTag.class);snapshot.setAccessible(true);
                var snapshotParts=new HashMap<BlockPos,Object>();
                for(var entry:blocks.entrySet()){
                    var at=core.offset(entry.getKey());var tile=level.getBlockEntity(at);
                    snapshotParts.put(at,snapshot.newInstance(entry.getValue(),tile==null?null:tile.saveWithFullMetadata(level.registryAccess())));
                }
                var assemblyType=Class.forName("com.mdk.cosmetic.CollectorAirshipData$Assembly");var assemblyConstructor=assemblyType.getDeclaredConstructors()[0];assemblyConstructor.setAccessible(true);
                var assembly=assemblyConstructor.newInstance(id,owner.getUUID(),level.dimension(),core,Direction.NORTH,snapshotParts,Set.of(),3,pose);
                var flightType=Class.forName("com.mdk.cosmetic.CollectorAirships$Flight");var constructor=flightType.getDeclaredConstructor(ServerLevel.class,assemblyType);constructor.setAccessible(true);
                flight=constructor.newInstance(level,assembly);workshop=field(flight,"workshop");flights(level.getServer()).put(id,flight);field(flight,"powered",true);
                for(var at:snapshotParts.keySet())level.removeBlock(at,false);
                gun().setOwner(owner.getUUID());gun().setVisual(true,0x44DDFF,0x99FFFF);
            }catch(Exception error){throw new AssertionError(error);}
        }
        private BlockPos at(BlockPos relative){return (BlockPos)invoke(workshop,"pos",new Class<?>[]{BlockPos.class},relative);}
        private ServerLevel backing(){return (ServerLevel)invoke(workshop,"level",new Class<?>[0]);}
        CollectorShipHarpoonBlockEntity gun(){return (CollectorShipHarpoonBlockEntity)backing().getBlockEntity(at(GUN));}
        CollectorSoulStorageBlockEntity soul(){return (CollectorSoulStorageBlockEntity)backing().getBlockEntity(at(new BlockPos(0,2,0)));}
        void close(){
            var gun=gun();if(gun!=null)gun.release();flights(level.getServer()).remove(id);invoke(workshop,"clearAndClose",new Class<?>[0]);
            try{var type=Class.forName("com.mdk.cosmetic.CollectorAirshipData");var method=type.getDeclaredMethod("get",MinecraftServer.class);method.setAccessible(true);invoke(method.invoke(null,level.getServer()),"remove",new Class<?>[]{UUID.class},id);}
            catch(ReflectiveOperationException error){throw new AssertionError(error);}
        }
    }
    private record DimensionAlias(MinecraftServer server,Field field,Object previous) implements AutoCloseable {
        @Override public void close() throws IllegalAccessException{if(field!=null)field.set(server,previous);}
    }
    @SuppressWarnings({"rawtypes","unchecked"}) private static DimensionAlias workshopAlias(ServerLevel level) throws ReflectiveOperationException{
        var server=level.getServer();var key=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mdkcosmetic","ship_workshop"));
        if(server.getLevel(key)!=null)return new DimensionAlias(null,null,null);
        var field=MinecraftServer.class.getDeclaredField("levels");field.setAccessible(true);var before=(Map)field.get(server);var map=new LinkedHashMap(before);map.put(key,level);field.set(server,map);return new DimensionAlias(server,field,before);
    }
    @SuppressWarnings("unchecked") private static Map<UUID,Object> flights(MinecraftServer server){return (Map<UUID,Object>)invokeStatic("flights",new Class<?>[]{MinecraftServer.class},server);}
    private static Object invokeStatic(String name,Class<?>[] types,Object...args){try{var method=Class.forName("com.mdk.cosmetic.CollectorAirships").getDeclaredMethod(name,types);method.setAccessible(true);return method.invoke(null,args);}catch(ReflectiveOperationException error){throw new AssertionError(error);}}
    private static Object invoke(Object object,String name,Class<?>[] types,Object...args){try{var method=object.getClass().getDeclaredMethod(name,types);method.setAccessible(true);return method.invoke(object,args);}catch(ReflectiveOperationException error){throw new AssertionError(error);}}
    private static Object field(Object object,String name){try{var field=object.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(object);}catch(ReflectiveOperationException error){throw new AssertionError(error);}}
    private static void field(Object object,String name,Object value){try{var field=object.getClass().getDeclaredField(name);field.setAccessible(true);field.set(object,value);}catch(ReflectiveOperationException error){throw new AssertionError(error);}}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
