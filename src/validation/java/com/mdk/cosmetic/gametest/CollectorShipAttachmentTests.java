package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.MysteryBlocks;
import com.mdk.cosmetic.CollectorShip;
import com.mdk.cosmetic.CollectorShipStationBlockEntity;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorSoulStorageBlockEntity;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_industry_validation")
@PrefixGameTestTemplate(false)
public final class CollectorShipAttachmentTests {
    @GameTest(template="automation_empty")
    public static void mysteryScaffoldAttachesExactlyOneBlockOnEveryFace(GameTestHelper helper) {
        var level=helper.getLevel();
        var origin=helper.absolutePos(new BlockPos(6,5,6));
        var mystery=((BlockItem)MysteryBlocks.whiteBlockItem()).getBlock().defaultBlockState();
        level.setBlockAndUpdate(origin,mystery);
        for(var face:Direction.values()){
            level.setBlockAndUpdate(origin.relative(face),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(origin.relative(face,2),Blocks.DIRT.defaultBlockState());
        }
        var captured=new HashSet<BlockPos>();
        captured.add(origin);
        attach(level,Set.of(origin),captured);
        check(captured.size()==7,"Only the scaffold and its six immediate neighbours attach");
        for(var face:Direction.values()){
            check(captured.contains(origin.relative(face)),"First block attaches on "+face);
            check(!captured.contains(origin.relative(face,2)),"Attachment does not propagate through ordinary blocks on "+face);
        }
        helper.succeed();
    }

    @GameTest(template="automation_empty")
    public static void attachedDoorIncludesItsOtherHalf(GameTestHelper helper) {
        var level=helper.getLevel();
        var scaffold=helper.absolutePos(new BlockPos(5,4,5));
        var lower=scaffold.east();
        level.setBlockAndUpdate(scaffold,((BlockItem)MysteryBlocks.whiteBlockItem()).getBlock().defaultBlockState());
        level.setBlockAndUpdate(lower.below(),Blocks.STONE.defaultBlockState());
        var door=Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING,Direction.NORTH);
        level.setBlockAndUpdate(lower,door.setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER));
        level.setBlockAndUpdate(lower.above(),door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
        level.setBlockAndUpdate(lower.above(2),Blocks.OAK_PLANKS.defaultBlockState());
        var captured=new HashSet<BlockPos>();
        captured.add(scaffold);
        attach(level,Set.of(scaffold),captured);
        check(captured.contains(lower) && captured.contains(lower.above()),"The complete two-block door attaches");
        check(!captured.contains(lower.above(2)),"A paired logical block does not spread attachment into a column");
        helper.succeed();
    }

    @GameTest(template="automation_empty")
    public static void staticAttachmentCapsOneSideAndDoesNotBridgeAcrossIt(GameTestHelper helper) {
        var level=helper.getLevel();
        var center=helper.absolutePos(new BlockPos(7,30,7));
        loadNeighbors(level,center);
        var wall=center.east();
        var outsideAnchor=center.east(3);
        var outsideCargo=center.offset(2,1,1);
        var insideCargo=center.offset(-3,1,1);
        placeAnchor(level,center,5,false);
        placeAnchor(level,wall,3,true);
        placeAnchor(level,outsideAnchor,4,false);
        level.setBlockAndUpdate(outsideCargo,Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(insideCargo,Blocks.STONE.defaultBlockState());
        var captured=new HashSet<>(Set.of(center));
        attach(level,Set.of(center),captured);
        helper.assertTrue(captured.equals(Set.of(center,wall,insideCargo)),"The wall stops cargo and the anchor beyond it: "+captured);
        helper.succeed();
    }

    @GameTest(template="automation_empty")
    public static void standaloneShipLaunchesWithRemoteFuelAndStress(GameTestHelper helper) throws ReflectiveOperationException {
        var level=helper.getLevel();
        var control=helper.absolutePos(new BlockPos(7,55,7));
        var helm=control.east();
        var corePos=control.east(12);
        loadNeighbors(level,control);
        var owner=CombatPlayerFactory.create(level);
        var shipCode=Class.forName("com.mdk.cosmetic.CollectorAirships");
        var read=Class.forName("com.mdk.cosmetic.CollectorShipWorld").getDeclaredMethod("readAttached",
                ServerLevel.class,BlockPos.class,Predicate.class);
        read.setAccessible(true);
        try {
            level.setBlockAndUpdate(control,CollectorShip.CONTROL_ITEM.get().getBlock().defaultBlockState());
            level.setBlockAndUpdate(helm,CollectorShip.HELM_ITEM.get().getBlock().defaultBlockState());
            placeAnchor(level,control.below(),2,false);
            level.setBlockAndUpdate(control.north().below(),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(corePos,MDKCosmetic.COLLECTOR_MEMORY_CORE.get().defaultBlockState());
            level.setBlockAndUpdate(corePos.above(2),MDKCosmetic.COLLECTOR_SOUL_STORAGE.get().defaultBlockState());
            var core=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(corePos);
            var stress=(CollectorSoulStorageBlockEntity)level.getBlockEntity(corePos.above(2));
            core.access().placedBy(owner);core.deposit(new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),10));
            var console=(CollectorShipStationBlockEntity)level.getBlockEntity(control);
            var claim=console.getClass().getDeclaredMethod("claim",UUID.class);
            claim.setAccessible(true);claim.invoke(console,owner.getUUID());
            var bind=console.getClass().getDeclaredMethod("bind",CollectorMemoryCoreBlockEntity.class,UUID.class);
            bind.setAccessible(true);bind.invoke(console,core,owner.getUUID());
            var idMethod=console.getClass().getDeclaredMethod("identity");
            idMethod.setAccessible(true);UUID id=(UUID)idMethod.invoke(console);
            var hull=read.invoke(null,level,control,(Predicate<UUID>)owner.getUUID()::equals);
            var error=hull.getClass().getDeclaredMethod("error");error.setAccessible(true);
            helper.assertTrue(error.invoke(hull).equals(""),"Independent hull discovery succeeds: "+error.invoke(hull));
            var launch=shipCode.getDeclaredMethod("launch",ServerPlayer.class,UUID.class,UUID.class,hull.getClass());
            launch.setAccessible(true);
            owner.setPos(Vec3.atBottomCenterOf(control.north()));
            // GameTestServer creates the three vanilla levels. The existing combat fixture supplies an isolated backing plot.
            try(var ignored=CollectorCannonCombatTests.workshopAlias(level)) {
                helper.assertTrue(Boolean.TRUE.equals(launch.invoke(null,owner,id,owner.getUUID(),hull)),
                        "A console and helm attached to mystery blocks launch with no physical or spires structure in the hull");
            }
            helper.assertTrue(level.getBlockEntity(corePos)==core && core.countAt(0)==9,"Fuel comes from the stationary memory");
            helper.assertTrue(level.getBlockState(control).isAir() && level.getBlockState(helm).isAir(),"The active hull is detached from terrain");
            var find=shipCode.getDeclaredMethod("flights",net.minecraft.server.MinecraftServer.class);
            find.setAccessible(true);
            var flight=((java.util.Map<?,?>)find.invoke(null,level.getServer())).get(id);
            var damage=shipCode.getDeclaredMethod("damage",flight.getClass(),int.class);
            damage.setAccessible(true);damage.invoke(null,flight,19);
            helper.assertTrue(stress.getStress()==19,"Combat stress lands on the stationary soul");
            var command=shipCode.getDeclaredMethod("command",ServerPlayer.class,CollectorShip.AirCommand.class);
            command.setAccessible(true);
            command.invoke(null,owner,new CollectorShip.AirCommand(id,BlockPos.ZERO,0));
            command.invoke(null,owner,new CollectorShip.AirCommand(id,BlockPos.ZERO,3));
            var returned=(CollectorShipStationBlockEntity)level.getBlockEntity(control);
            helper.assertTrue(returned!=null && id.equals(idMethod.invoke(returned)),"Docking restores the same console identity");
            helper.succeed();
        } finally {
            level.getServer().getPlayerList().remove(owner);
            owner.discard();
        }
    }

    private static void placeAnchor(ServerLevel level,BlockPos at,int radius,boolean relay) {
        var stack=new ItemStack(MysteryBlocks.whiteBlockItem());
        var block=((BlockItem)stack.getItem()).getBlock();
        MysteryBlocks.configure(stack,radius,relay);
        level.setBlockAndUpdate(at,block.defaultBlockState());
        block.setPlacedBy(level,at,block.defaultBlockState(),null,stack);
    }

    private static void loadNeighbors(ServerLevel level,BlockPos at) {
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)level.getChunk((at.getX()>>4)+x,(at.getZ()>>4)+z);
    }

    static void attach(ServerLevel level,Set<BlockPos> glue,Set<BlockPos> captured) {
        try {
            var type=Class.forName("com.mdk.cosmetic.CollectorShipGlue");
            var ctor=type.getDeclaredConstructor(ServerLevel.class,com.mdk.cosmetic.CollectorMemoryCoreBlockEntity.class,Set.class);
            ctor.setAccessible(true);
            var collect=type.getDeclaredMethod("collect",Set.class);
            collect.setAccessible(true);
            check(collect.invoke(ctor.newInstance(level,null,captured),glue).equals(""),"Attachment succeeds");
        }catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }

    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
