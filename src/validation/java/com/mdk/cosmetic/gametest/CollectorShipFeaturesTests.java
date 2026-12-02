package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class CollectorShipFeaturesTests {
    @GameTest(template="automation_empty")
    public static void walkingPacketsPreserveJumpClearanceInEveryShipFrame(GameTestHelper helper){
        var floor=new net.minecraft.world.phys.AABB(-2,-1.5,-2,2,-.5,2);
        for(float yaw:new float[]{0,37,120})for(float tilt:new float[]{0,4,-6}){
            var pose=new CollectorShipPose(new Vec3(75,130,-22),yaw,tilt,tilt*.5F,180);
            var deck=new CollectorShipDeck.Frame(pose,java.util.List.of(floor));
            var probe=new Vec3(75,131,-22);
            var probeBody=new net.minecraft.world.phys.AABB(74.7,131,-22.3,75.3,132.8,-21.7);
            var actualSupport=deck.support(probe,probeBody,2.75);
            check(actualSupport!=null,"The tilted deck has a physical top face under the passenger");
            var top=actualSupport.surfaceY();
            if(tilt==0){
                var standing=new net.minecraft.world.phys.AABB(74.7,top+1E-7,-22.3,75.3,top+1.5,-21.7);
                check(deck.collisions(standing).isEmpty(),"A crouching body above the floor receives no non-intersecting collision shapes");
                check(!deck.collisions(standing.move(0,-.1,0)).isEmpty(),"The same floor still supports a downward movement query");
            }
            for(double gap:new double[]{0,.05,.1,.23,1.2}){
                var feet=new Vec3(75,top+gap,-22);
                var body=new net.minecraft.world.phys.AABB(feet.x-.3,feet.y,feet.z-.3,feet.x+.3,feet.y+1.8,feet.z+.3);
                var contact=deck.support(feet,body,2.75);
                check(contact!=null,"Standing and jumping passengers retain their support frame");
                check(deck.carry(contact,feet,pose).distanceToSqr(feet)<1E-12,
                        "An unchanged ship never moves a walking/jumping passenger");
                var translated=new CollectorShipPose(pose.center().add(.4,.15,-.2),yaw,tilt,tilt*.5F,180);
                check(deck.carry(contact,feet,translated).subtract(feet).distanceToSqr(new Vec3(.4,.15,-.2))<1E-12,
                        "A ship translates airborne clearance without snapping it to the floor");
            }
            var penetrated=new Vec3(75,top-.03,-22);
            var body=new net.minecraft.world.phys.AABB(74.7,penetrated.y,-22.3,75.3,penetrated.y+1.8,-21.7);
            var contact=deck.support(penetrated,body);
            var resolved=deck.resolve(body,Vec3.ZERO,0);
            check(contact!=null && !deck.overlaps(body.move(resolved).deflate(.0001)),
                    "Exact collision resolves a small boarding overlap separately from rigid frame transport");
        }
        helper.succeed();
    }
    @GameTest(template="automation_empty")
    public static void collectorShipUsesInertiaAndBanksOnEveryGear(GameTestHelper helper){
        var zero=CollectorShipMotion.stationary(0,90,0,180);
        var light=new CollectorShipMotion.Limits(0);
        var heavy=new CollectorShipMotion.Limits(2);
        var hover=CollectorShipMotion.step(zero,new CollectorShipMotion.Control(0,1,0,false),light);
        check(hover.x()==zero.x() && hover.y()==zero.y() && hover.z()==zero.z()
                && hover.yaw()!=zero.yaw(),"Gear zero turns continuously without translation");
        var thrust=new CollectorShipMotion.Control(3,1,0,false);
        var moving=CollectorShipMotion.step(zero,thrust,light);
        var slow=CollectorShipMotion.step(zero,thrust,heavy);
        check(Math.abs(moving.vz())>Math.abs(slow.vz()) && moving.pitch()>0 && moving.roll()>0,
                "Light hull accelerates faster and pitches up while banking");
        var brake=new CollectorShipMotion.Control(0,0,0,false);
        for(int tick=0;tick<8;tick++)moving=CollectorShipMotion.step(moving,brake,light);
        check(moving.pitch()<0 && moving.z()<zero.z(),"Braking lowers the nose while inertia decays");
        var frozen=CollectorShipMotion.halt(moving);
        check(CollectorShipMotion.step(frozen,new CollectorShipMotion.Control(5,1,1,true),light).equals(frozen),
                "Unpowered hull retains exact position and attitude");
        helper.succeed();
    }
    @GameTest(template="automation_empty")
    public static void signedGearAloneSetsCruiseAndNeutralRetainsLift(GameTestHelper helper){
        var origin=CollectorShipMotion.stationary(0,90,0,0);
        var limits=new CollectorShipMotion.Limits(0);
        double previous=0;
        for(int gear=1;gear<=limits.forwardGears();gear++){
            var forward=origin;
            for(int tick=0;tick<100;tick++)forward=CollectorShipMotion.step(forward,new CollectorShipMotion.Control(gear,0,0,false),limits);
            check(forward.vz()>previous && forward.z()>0,"Higher positive gears cruise forward without a throttle input");
            previous=forward.vz();
            if(gear<=3){
                var reverse=origin;
                for(int tick=0;tick<100;tick++)reverse=CollectorShipMotion.step(reverse,new CollectorShipMotion.Control(-gear,0,0,false),limits);
                check(reverse.vz()<0 && reverse.z()<0 && Math.abs(reverse.vz()+forward.vz())<.001,
                        "Reverse gears have the same proportional speed as their positive counterparts");
            }
        }
        var fast=origin;
        for(int tick=0;tick<80;tick++)fast=CollectorShipMotion.step(fast,new CollectorShipMotion.Control(7,0,0,false),limits);
        var braking=CollectorShipMotion.step(fast,new CollectorShipMotion.Control(-3,0,0,false),limits);
        check(braking.vz()>0 && braking.vz()<fast.vz(),"Changing into reverse brakes momentum before reversing direction");
        for(int tick=0;tick<100;tick++)braking=CollectorShipMotion.step(braking,new CollectorShipMotion.Control(0,0,0,false),limits);
        check(braking.vx()==0 && braking.vz()==0,"Neutral settles horizontal motion to a hover");
        var rising=CollectorShipMotion.step(origin,new CollectorShipMotion.Control(0,1,1,false),limits);
        check(rising.x()==origin.x() && rising.z()==origin.z() && rising.y()>origin.y() && rising.yaw()>origin.yaw(),
                "Hover retains steering and vertical controls without creating horizontal thrust");
        check(new CollectorShipMotion.Control(Integer.MIN_VALUE,0,0,false).gear()==-3
                        && new CollectorShipMotion.Control(Integer.MAX_VALUE,0,0,false).gear()==7,
                "Both ends of the signed gear range are enforced");
        int[] forwardLimits={7,5,3};
        for(int weight=0;weight<forwardLimits.length;weight++){
            var weightLimits=new CollectorShipMotion.Limits(weight);
            int maxGear=forwardLimits[weight];
            var maximum=new CollectorShipMotion.Control(maxGear,0,0,false);
            var overflow=new CollectorShipMotion.Control(Integer.MAX_VALUE,0,0,false);
            check(weightLimits.forwardGears()==maxGear
                            && CollectorShipMotion.step(origin,overflow,weightLimits)
                                    .equals(CollectorShipMotion.step(origin,maximum,weightLimits)),
                    "Cruise respects the configured top gear in each weight class");
        }
        helper.succeed();
    }
    @GameTest(template="automation_empty")
    public static void mysteryFaceSurvivesPlacementWithoutChangingStackIdentity(GameTestHelper helper) {
        var level=helper.getLevel();
        var stack=new ItemStack(MysteryBlocks.whiteBlockItem(),64);
        var other=stack.copy();
        check(MysterySkins.catalogue(level,0).contains(Blocks.OAK_PLANKS)
                && !MysterySkins.catalogue(level,0).contains(Blocks.OAK_SLAB)
                && MysterySkins.catalogue(level,1).contains(Blocks.OAK_SLAB)
                && MysterySkins.catalogue(level,2).contains(Blocks.OAK_STAIRS),"Creative tab and shape filters");
        MysteryBlocks.skin(stack,Blocks.OAK_PLANKS);
        check(MysteryBlocks.skin(stack)==Blocks.OAK_PLANKS && MysteryBlocks.skin(other)==null
                && stack.getCount()==64 && stack.is(MysteryBlocks.whiteBlockItem()),"Only one whole stack changes appearance");
        var block=((net.minecraft.world.item.BlockItem)stack.getItem()).getBlock();
        var pos=helper.absolutePos(new BlockPos(5,3,5));
        level.setBlockAndUpdate(pos,block.defaultBlockState());
        block.setPlacedBy(level,pos,block.defaultBlockState(),null,stack);
        var skin=(MysteryBlocks.Skin)level.getBlockEntity(pos);
        check(skin.getUpdateTag(level.registryAccess()).getString("MDKMysterySkin").equals("minecraft:oak_planks")
                && level.getBlockState(pos).is(block),"Placed block still functions as a Mystery Block");
        helper.succeed();
    }

    @GameTest(template="automation_empty",timeoutTicks=100)
    public static void collectorShipTranslatesTurnsAndPreservesStorage(GameTestHelper helper) {
        var level=helper.getLevel();
        var center=helper.absolutePos(new BlockPos(6,8,6));
        var base=center.below(2);
        try {
            var build=CollectorAdmin.class.getDeclaredMethod("build",ServerLevel.class,BlockPos.class,Direction.class,int.class);
            build.setAccessible(true);
            check(build.invoke(null,level,center,Direction.NORTH,4)==null,"Build memory and spires");
        } catch(ReflectiveOperationException error){throw new AssertionError(error);}
        var mystery=((net.minecraft.world.item.BlockItem)MysteryBlocks.whiteBlockItem()).getBlock().defaultBlockState();
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)if(Math.abs(x)==2 || Math.abs(z)==2)
            level.setBlockAndUpdate(base.offset(x,-1,z),mystery);
        for(var dir:Direction.Plane.HORIZONTAL)for(int i=3;i<=5;i++)level.setBlockAndUpdate(base.relative(dir,i).below(),mystery);
        var chest=base.relative(Direction.NORTH,4);
        level.setBlockAndUpdate(chest,Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH));
        ((ChestBlockEntity)level.getBlockEntity(chest)).setItem(0,new ItemStack(Items.DIAMOND,19));
        var enchantingTable=base.relative(Direction.NORTH,3);
        level.setBlockAndUpdate(enchantingTable,Blocks.ENCHANTING_TABLE.defaultBlockState());
        var memory=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(base);
        var id=memory.identity();
        memory.deposit(new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),50));
        helper.runAfterDelay(10,()->{
            var hull=worldCall("read",new Class<?>[]{ServerLevel.class,BlockPos.class},level,base);
            var captured = (Set<?>)field(hull,"blocks");
            check((boolean)field(hull,"ready") && captured.contains(chest) && captured.contains(enchantingTable),
                    "Full hull includes the glued cargo: "+field(hull,"error"));
            var parts=(Map<?,?>)worldCall("detach",new Class<?>[]{ServerLevel.class,hull.getClass(),
                    net.minecraft.server.level.ServerPlayer.class},level,hull,null);
            var air=(Set<?>)field(hull,"air");
            check(parts!=null && level.getBlockState(base).isAir() && level.getBlockState(chest).isAir(),
                    "Launch removes world blocks while retaining the hull snapshot");
            var obstruction=base.relative(Direction.NORTH,6).below();
            level.setBlockAndUpdate(obstruction,Blocks.OBSIDIAN.defaultBlockState());
            var blocked=new CollectorShipPose(Vec3.atCenterOf(base).add(0,0,-.7),0,0,0,180);
            check(!((boolean)worldCall("canOccupy",new Class<?>[]{ServerLevel.class,Map.class,Set.class,BlockPos.class,
                    CollectorShipPose.class},level,parts,air,base,blocked))
                    && level.getBlockState(obstruction).is(Blocks.OBSIDIAN),"Collision rejects move without overwriting obstacles");
            level.removeBlock(obstruction,false);
            var offset=new BlockPos(0,1,0);
            var target=base.above();
            var angle=new CollectorShipPose(Vec3.atCenterOf(target).add(.19,.28,-.11),61,4,6,180);
            check((boolean)worldCall("canOccupy",new Class<?>[]{ServerLevel.class,Map.class,Set.class,BlockPos.class,
                    CollectorShipPose.class},level,parts,air,base,angle),"A fractional pose and inclined hull are admissible in open air");
            check((boolean)worldCall("restore",new Class<?>[]{ServerLevel.class,Map.class,Set.class,BlockPos.class,BlockPos.class,
                    Rotation.class,net.minecraft.server.level.ServerPlayer.class},level,parts,air,base,target,Rotation.CLOCKWISE_90,null),
                    "Dock the moving hull at a grid-aligned orientation");
            var moved=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(target);
            var newChest=transform(chest,base,offset);
            check(moved!=null && id.equals(moved.identity()) && moved.countAt(0)==50
                    && ((ChestBlockEntity)level.getBlockEntity(newChest)).getItem(0).getCount()==19,"Core and external inventory survive relocation");
            var movedHull=worldCall("read",new Class<?>[]{ServerLevel.class,BlockPos.class},level,target);
            check(level.getBlockState(transform(enchantingTable,base,offset)).is(Blocks.ENCHANTING_TABLE)
                    && (boolean)field(movedHull,"ready") && field(movedHull,"front")==Direction.EAST,
                    "Furniture, shell, spires and facing survive the turn");
            check(CollectorShip.cost(100)==1 && CollectorShip.cost(101)==2 && CollectorShip.cost(121)==4
                    && CollectorShip.weight(150)==0 && CollectorShip.weight(151)==1 && CollectorShip.weight(401)==2,
                    "Fuel and mass thresholds");
            helper.succeed();
        });
    }
    private static BlockPos transform(BlockPos pos,BlockPos center,BlockPos step) {
        return (BlockPos)worldCall("transform",new Class<?>[]{BlockPos.class,BlockPos.class,BlockPos.class,Rotation.class},
                pos,center,step,Rotation.CLOCKWISE_90);
    }
    static Object worldCall(String name,Class<?>[] args,Object... values) {
        try {
            var method=Class.forName("com.mdk.cosmetic.CollectorShipWorld").getDeclaredMethod(name,args);
            method.setAccessible(true);
            return method.invoke(null,values);
        } catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static Object field(Object instance,String name) {
        try {
            var method=instance.getClass().getDeclaredMethod(name);
            method.setAccessible(true);
            return method.invoke(instance);
        } catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}

