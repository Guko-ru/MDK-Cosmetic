package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_combat_validation")
@PrefixGameTestTemplate(false)
public final class CollectorCannonCombatTests {
    private CollectorCannonCombatTests(){}

    @GameTest(template="automation_empty",timeoutTicks=200)
    public static void cannonPersistsAimIdentityAndIndependentReload(GameTestHelper helper){
        var level=helper.getLevel();var at=helper.absolutePos(new BlockPos(4,4,4));
        level.setBlockAndUpdate(at,CollectorShipCannon.BLOCK.get().defaultBlockState());
        var gun=(CollectorShipCannonBlockEntity)level.getBlockEntity(at);
        gun.assignSlot(3);gun.aim(900,-900);
        for(int tick=0;tick<30;tick++)gun.serverTick();
        check(gun.yaw()==90 && gun.pitch()==-15,"Real BE aiming stops at the mechanical limits");
        gun.markFired();int expected=CollectorGameSettings.cannonCooldown(level);
        var saved=gun.saveWithFullMetadata(level.registryAccess());
        var copy=new CollectorShipCannonBlockEntity(at,gun.getBlockState());copy.setLevel(level);copy.loadWithComponents(saved,level.registryAccess());
        check(copy.identity().equals(gun.identity()) && copy.slot()==3 && copy.yaw()==90 && copy.pitch()==-15,"Identity, channel and final aim persist");
        check(copy.cooldownRemaining()==expected && !copy.ready(),"Reload cannot be bypassed by loading the same saved cannon");
        for(int tick=0;tick<expected-1;tick++)copy.serverTick();
        check(copy.cooldownRemaining()==1,"The server preserves the entire thirty-second timer");
        copy.serverTick();copy.setVisual(true,0x44DDFF,0x88FFFF);
        check(copy.ready(),"The same cannon becomes ready after its actual timer expires");helper.succeed();
    }

    @GameTest(template="automation_empty",timeoutTicks=200)
    public static void registeredProjectileFliesStraightThenLosesEnergy(GameTestHelper helper){
        var level=helper.getLevel();var start=Vec3.atCenterOf(helper.absolutePos(new BlockPos(4,92,4)));
        for(int offset=0;offset<=112;offset+=16)level.getChunkAt(BlockPos.containing(start.add(offset,0,0)));
        var ball=CollectorShipCannon.PROJECTILE.get().create(level);
        check(ball!=null,"Registered cannon projectile is constructible");
        ball.launch(UUID.randomUUID(),UUID.randomUUID(),start,new Vec3(1,0,0));check(level.addFreshEntity(ball),"Projectile is added to the real server world");
        try{
            for(int tick=0;tick<20;tick++)ball.tick();
            check(!ball.isRemoved() && Math.abs(ball.getX()-start.x-48)<.001 && Math.abs(ball.getY()-start.y)<.00001,
                    "Before fifty blocks the actual entity travels straight at its launch velocity");
            for(int tick=0;tick<20;tick++)ball.tick();
            check(!ball.isRemoved() && ball.getX()>start.x+50 && ball.getY()<start.y-1 && ball.getDeltaMovement().x<2,
                    "Beyond fifty blocks the actual entity slows down and falls");
        }finally{ball.discard();}
        helper.succeed();
    }

    @GameTest(template="automation_empty",timeoutTicks=200)
    public static void cannonballSweepsNativeSolidWallWithoutTunnelling(GameTestHelper helper){
        var level=helper.getLevel();var at=helper.absolutePos(new BlockPos(4,125,4));var start=Vec3.atCenterOf(at);
        var wall=at.east(6);level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
        var ball=CollectorShipCannon.PROJECTILE.get().create(level);check(ball!=null,"Projectile exists");
        ball.launch(UUID.randomUUID(),UUID.randomUUID(),start,new Vec3(1,0,0));level.addFreshEntity(ball);
        try{
            for(int tick=0;tick<4 && !ball.isRemoved();tick++)ball.tick();
            check(ball.isRemoved() && ball.getX()<=wall.getX()+.001 && ball.getX()>=wall.getX()-.01,
                    "Swept ray collision hits the first stone face at high speed");
            check(level.getBlockState(wall).is(Blocks.STONE),"Ship stress ammunition does not destroy ordinary terrain");
        }finally{ball.discard();level.removeBlock(wall,false);}
        helper.succeed();
    }

    @GameTest(template="automation_empty",timeoutTicks=400)
    public static void liveShipCannonDebitsStressAndHitsRotatedHull(GameTestHelper helper){
        var level=helper.getLevel();var actor=CombatPlayerFactory.create(level);
        var sourceAt=helper.absolutePos(new BlockPos(4,175,4));var targetAt=sourceAt.east(30);
        Fixture source=null,target=null;
        try{
            source=new Fixture(level,sourceAt,actor,0);target=new Fixture(level,targetAt,actor,37);
            var gun=source.gun();gun.setVisual(true,0x44DDFF,0x99FFFF);
            actor.setPos(sourceAt.getX()+1,sourceAt.getY()+.5,sourceAt.getZ()+1);
            CollectorShipCannon.open(actor,gun);
            check(CollectorShipCannon.isBusy(gun) && actor.getVehicle() instanceof CollectorCannonOperatorSeat,"Manual gun operation acquires the standing server anchor and exclusive lease");
            check(gun.tryFire(true,actor),"Manual mode fires the original live gun");
            check(source.soul().getStress()==CollectorGameSettings.cannonCost(level,true),"Manual fire pays two stress points");
            check(!gun.tryFire(true,actor),"The same cannon cannot fire again during its own reload");
            var data=gun.saveWithFullMetadata(level.registryAccess());data.putInt("Cooldown",0);gun.loadWithComponents(data,level.registryAccess());
            check(!gun.tryFire(false,actor),"Remote fire is rejected while the manual lease is still occupied");
            CollectorShipCannon.closeAllOnHelm(actor);
            check(!CollectorShipCannon.isBusy(gun) && !actor.isPassenger(),"Entering helm control unconditionally releases manual operation");
            field(source.flight,"pilot",actor);
            check(gun.tryFire(false,actor),"Helm fire uses the same authoritative cannon");
            check(source.soul().getStress()==CollectorGameSettings.cannonCost(level,true)+CollectorGameSettings.cannonCost(level,false),
                    "Remote fire adds five stress points rather than the manual cost");
            var from=source.pose.toWorld(gun.localMuzzle(Fixture.GUN));
            var to=from.add(45,0,0);
            check(level.clip(new net.minecraft.world.level.ClipContext(from,to,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,net.minecraft.world.phys.shapes.CollisionContext.empty())).getType()==net.minecraft.world.phys.HitResult.Type.MISS,
                    "The live-ship fixture has a genuinely unobstructed firing lane above the GameTest structures");
            var hit=CollectorShip.projectileHit(level,from,to,source.id,actor.getUUID());
            var terrain=level.clip(new net.minecraft.world.level.ClipContext(from,to,net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,net.minecraft.world.phys.shapes.CollisionContext.empty()));
            var obstacles=(java.util.List<AABB>)field(target.flight,"obstacles");
            var localFrom=target.pose.toLocal(from);var localTo=target.pose.toLocal(to);
            check(hit!=null && target.soul().getStress()==CollectorGameSettings.cannonDamage(level,0),"An actual rotated hull takes its light-weight stress damage: hit="+hit
                    +" stress="+target.soul().getStress()+" terrain="+terrain.getType()+":"+terrain.getLocation()+" from="+from+" to="+to+" bounds="+field(target.flight,"bounds")
                    +" local="+localFrom+"->"+localTo+" obstacles="+obstacles+" sameId="+source.id.equals(target.id));
            int before=target.soul().getStress();var wall=BlockPos.containing(from.add(12,0,0));level.setBlockAndUpdate(wall,Blocks.STONE.defaultBlockState());
            try{check(CollectorShip.projectileHit(level,from,to,source.id,actor.getUUID())==null && target.soul().getStress()==before,
                    "Native terrain in front of the target blocks ship damage");}finally{level.removeBlock(wall,false);}
            for(int n=0;n<100 && target.soul()!=null;n++)CollectorShip.projectileHit(level,from,to,source.id,actor.getUUID());
            check(Boolean.TRUE.equals(field(target.flight,"wrecked")) && Boolean.TRUE.equals(field(target.flight,"falling")),
                    "Full stress enters the real failed/falling ship state");
            check(target.soul()==null,"The soul is removed once from the isolated work area during failure");
            check(Boolean.TRUE.equals(invokeStatic("com.mdk.cosmetic.CollectorAirships","dock",new Class<?>[]{target.flight.getClass(),ServerPlayer.class},target.flight,actor)),
                    "The failed hull can be recovered once into ordinary blocks");
            check(!flights(level.getServer()).containsKey(target.id),"Recovery consumes the live flight record");
            check(level.getBlockEntity(targetAt) instanceof CollectorMemoryCoreBlockEntity recovered && recovered.identity().equals(target.id)
                    && amount(recovered,net.minecraft.world.item.Items.DIAMOND)==17,"The original memory and exact inventory survive recovery");
            check(level.getBlockState(targetAt.above(2)).isAir(),"Recovery cannot recreate the escaped soul");
            invokeStatic("com.mdk.cosmetic.CollectorAirships","command",new Class<?>[]{ServerPlayer.class,CollectorShip.AirCommand.class},actor,new CollectorShip.AirCommand(target.id,BlockPos.ZERO,3));
            check(amount((CollectorMemoryCoreBlockEntity)level.getBlockEntity(targetAt),net.minecraft.world.item.Items.DIAMOND)==17,
                    "Repeating an obsolete recovery request cannot duplicate stored resources");
        }finally{
            CollectorShipCannon.closeAllOnHelm(actor);
            level.getEntitiesOfClass(CollectorCannonball.class,new AABB(sourceAt).inflate(70)).forEach(CollectorCannonball::discard);
            level.getEntitiesOfClass(CollectorSoulEntity.class,new AABB(sourceAt).inflate(70)).forEach(CollectorSoulEntity::discard);
            if(source!=null)source.close();if(target!=null)target.close();
            level.getServer().getPlayerList().remove(actor);actor.discard();
        }
        helper.succeed();
    }

    @GameTest(template="automation_empty",timeoutTicks=200)
    public static void brokenMechanismCostsOneShardAndRepairsForFullFiveSeconds(GameTestHelper helper){
        var level=helper.getLevel();var actor=FakePlayerFactory.getMinecraft(level);
        var original=actor.getMainHandItem().copy();var at=helper.absolutePos(new BlockPos(4,32,4));
        level.setBlockAndUpdate(at,CollectorShipCannon.BLOCK.get().defaultBlockState());
        var gun=(CollectorShipCannonBlockEntity)level.getBlockEntity(at);
        try{
            actor.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(MDKCosmetic.POWER_ESSENCE.get(),3));
            gun.setVisual(true,0x33DDFF,0x99FFFF);CollectorShipMechanismDamage.disable(gun);
            check(!gun.ready() && gun.pitch(0)<-30 && gun.stateKey().equals("disabled"),"A broken barrel visibly droops and cannot fire");
            check(CollectorShipMechanismDamage.useRepair(actor,gun) && actor.getMainHandItem().getCount()==2,"Repair consumes exactly one real shard");
            CollectorShipMechanismDamage.useRepair(actor,gun);
            check(actor.getMainHandItem().getCount()==2 && CollectorShipMechanismDamage.repairRemaining(gun)==100,"Repeated clicks neither charge again nor shorten the five-second repair");
            for(int tick=0;tick<40;tick++)gun.serverTick();
            var item=new net.minecraft.world.entity.item.ItemEntity(level,at.getX(),at.getY(),at.getZ(),new net.minecraft.world.item.ItemStack(CollectorShipCannon.ITEM.get()));
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockDropsEvent(level,at,gun.getBlockState(),gun,new java.util.ArrayList<>(java.util.List.of(item)),actor,net.minecraft.world.item.ItemStack.EMPTY));
            var saved=item.getItem().get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
            check(saved!=null,"Mining a mechanism carries its full BE data instead of resetting damage");
            var copy=new CollectorShipCannonBlockEntity(at,gun.getBlockState());copy.setLevel(level);copy.loadWithComponents(saved.copyTag(),level.registryAccess());
            check(CollectorShipMechanismDamage.disabled(copy) && CollectorShipMechanismDamage.repairRemaining(copy)==60,"Damage and remaining repair time survive the item save/load path");
            for(int tick=0;tick<59;tick++)copy.serverTick();
            check(CollectorShipMechanismDamage.disabled(copy) && CollectorShipMechanismDamage.repairRemaining(copy)==1,"The device remains disabled until the final repair tick");
            copy.serverTick();check(!CollectorShipMechanismDamage.disabled(copy) && copy.stateKey().equals("disconnected"),"Only the completed repair restores functionality");
        }finally{actor.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,original);level.removeBlock(at,false);}
        helper.succeed();
    }

    @GameTest(template="automation_empty",timeoutTicks=400)
    public static void directShellHitDisablesTheActualRotatedDevice(GameTestHelper helper){
        var level=helper.getLevel();var actor=FakePlayerFactory.getMinecraft(level);
        var at=helper.absolutePos(new BlockPos(4,205,4));Fixture target=null;
        try{
            target=new Fixture(level,at,actor,43);var gun=target.gun();gun.setVisual(true,0x33DDFF,0x99FFFF);
            var start=target.pose.toWorld(new Vec3(3,.1,-6));var end=target.pose.toWorld(new Vec3(3,.1,2));
            check(CollectorShip.projectileHit(level,start,end,null,actor.getUUID())!=null,"The shell physically intersects the rotated cannon body");
            check(CollectorShipMechanismDamage.disabled(gun) && !gun.ready(),"A direct hit disables the original mechanism BE, not merely the ship HUD");
            var tag=gun.getUpdateTag(level.registryAccess());var clientCopy=new CollectorShipCannonBlockEntity(gun.getBlockPos(),gun.getBlockState());clientCopy.setLevel(level);clientCopy.handleUpdateTag(tag,level.registryAccess());
            check(CollectorShipMechanismDamage.disabled(clientCopy) && clientCopy.pitch(0)<-30,"Broken state and drooping barrel reach detached client render copies");
        }finally{if(target!=null)target.close();}
        helper.succeed();
    }

    private static final class Fixture {
        static final BlockPos GUN=new BlockPos(3,0,0);
        final ServerLevel level;final UUID id;final BlockPos core;final CollectorShipPose pose;final Object flight,workshop;
        Fixture(ServerLevel level,BlockPos core,ServerPlayer owner,float yaw){
            this.level=level;this.core=core;
            level.getChunkAt(core);level.getChunkAt(core.east(5));
            var nativeParts=new java.util.LinkedHashSet<BlockPos>();nativeParts.add(core);nativeParts.add(core.above(2));nativeParts.add(core.offset(GUN));
            for(int x=1;x<=4;x++)for(int z=-1;z<=1;z++)nativeParts.add(core.offset(x,-1,z));
            for(var at:nativeParts)level.removeBlock(at,false);
            level.setBlockAndUpdate(core,MDKCosmetic.COLLECTOR_MEMORY_CORE.get().defaultBlockState());
            level.setBlockAndUpdate(core.above(2),MDKCosmetic.COLLECTOR_SOUL_STORAGE.get().defaultBlockState());
            level.setBlockAndUpdate(core.offset(GUN),CollectorShipCannon.BLOCK.get().defaultBlockState().setValue(CollectorShipCannon.FACING,Direction.EAST));
            for(int x=1;x<=4;x++)for(int z=-1;z<=1;z++)level.setBlockAndUpdate(core.offset(x,-1,z),Blocks.STONE.defaultBlockState());
            var memory=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(core);memory.access().placedBy(owner);id=memory.identity();
            memory.deposit(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND,17));
            pose=new CollectorShipPose(Vec3.atCenterOf(core),yaw,0,0,0);
            try(var alias=workshopAlias(level)){
                var snapshotType=Class.forName("com.mdk.cosmetic.CollectorShipWorld$Snapshot");
                var snapshot=snapshotType.getDeclaredConstructor(net.minecraft.world.level.block.state.BlockState.class,CompoundTag.class);snapshot.setAccessible(true);
                var parts=new HashMap<BlockPos,Object>();
                for(var at:nativeParts){var entity=level.getBlockEntity(at);parts.put(at,snapshot.newInstance(level.getBlockState(at),entity==null?null:entity.saveWithFullMetadata(level.registryAccess())));}
                var assemblyType=Class.forName("com.mdk.cosmetic.CollectorAirshipData$Assembly");var assemblyConstructor=assemblyType.getDeclaredConstructors()[0];assemblyConstructor.setAccessible(true);
                var assembly=assemblyConstructor.newInstance(id,owner.getUUID(),level.dimension(),core,Direction.NORTH,parts,Set.of(),3,pose);
                var flightType=Class.forName("com.mdk.cosmetic.CollectorAirships$Flight");var constructor=flightType.getDeclaredConstructor(ServerLevel.class,assemblyType);constructor.setAccessible(true);
                flight=constructor.newInstance(level,assembly);workshop=field(flight,"workshop");
                flights(level.getServer()).put(id,flight);field(flight,"powered",true);
                for(var at:parts.keySet())level.removeBlock(at,false);
            }catch(Exception error){throw new AssertionError(error);}
        }
        private BlockPos at(BlockPos relative){return (BlockPos)invoke(workshop,"pos",new Class<?>[]{BlockPos.class},relative);}
        private ServerLevel backing(){return (ServerLevel)invoke(workshop,"level",new Class<?>[0]);}
        CollectorShipCannonBlockEntity gun(){return (CollectorShipCannonBlockEntity)backing().getBlockEntity(at(GUN));}
        CollectorSoulStorageBlockEntity soul(){return backing().getBlockEntity(at(new BlockPos(0,2,0))) instanceof CollectorSoulStorageBlockEntity soul?soul:null;}
        void close(){
            flights(level.getServer()).remove(id);invoke(workshop,"clearAndClose",new Class<?>[0]);
            try{var type=Class.forName("com.mdk.cosmetic.CollectorAirshipData");var get=type.getDeclaredMethod("get",MinecraftServer.class);get.setAccessible(true);
                var data=get.invoke(null,level.getServer());invoke(data,"remove",new Class<?>[]{UUID.class},id);
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
        }
    }
    record DimensionAlias(MinecraftServer server,Field field,Object previous) implements AutoCloseable {
        @Override public void close() throws IllegalAccessException{if(field!=null)field.set(server,previous);}
    }
    @SuppressWarnings({"rawtypes","unchecked"}) static DimensionAlias workshopAlias(ServerLevel level) throws ReflectiveOperationException{
        var server=level.getServer();
        var key=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mdkcosmetic","ship_workshop"));
        if(server.getLevel(key)!=null)return new DimensionAlias(null,null,null);
        var field=MinecraftServer.class.getDeclaredField("levels");field.setAccessible(true);var original=(Map)field.get(server);
        var temporary=new java.util.LinkedHashMap(original);temporary.put(key,level);
        // Replace the map for construction only: never mutate the map currently being iterated by the server tick.
        field.set(server,temporary);return new DimensionAlias(server,field,original);
    }
    private static long amount(CollectorMemoryCoreBlockEntity memory,net.minecraft.world.item.Item item){long count=0;for(int i=0;i<memory.types();i++)if(memory.view(i).is(item))count+=memory.countAt(i);return count;}
    private static Object invokeStatic(String type,String name,Class<?>[] types,Object...args){try{var method=Class.forName(type).getDeclaredMethod(name,types);method.setAccessible(true);return method.invoke(null,args);}catch(ReflectiveOperationException error){throw new AssertionError(error);}}
    @SuppressWarnings("unchecked") private static Map<UUID,Object> flights(MinecraftServer server){
        try{var method=Class.forName("com.mdk.cosmetic.CollectorAirships").getDeclaredMethod("flights",MinecraftServer.class);method.setAccessible(true);return (Map<UUID,Object>)method.invoke(null,server);}
        catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static Object invoke(Object object,String name,Class<?>[] types,Object...args){try{var method=object.getClass().getDeclaredMethod(name,types);method.setAccessible(true);return method.invoke(object,args);}catch(ReflectiveOperationException error){throw new AssertionError(error);}}
    private static Object field(Object object,String name){try{var field=object.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(object);}catch(ReflectiveOperationException error){throw new AssertionError(error);}}
    private static void field(Object object,String name,Object value){try{var field=object.getClass().getDeclaredField(name);field.setAccessible(true);field.set(object,value);}catch(ReflectiveOperationException error){throw new AssertionError(error);}}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
