package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorShipDeck;
import com.mdk.cosmetic.CollectorShipPose;
import com.mdk.cosmetic.MysteryBlocks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_combat_validation")
@PrefixGameTestTemplate(false)
public final class CollectorShipAreaTests {
    @GameTest(template="automation_empty")
    public static void sealedDeckCarriesLiquidLevelsWithoutTakingAnAdjacentRiver(GameTestHelper helper){
        var level=helper.getLevel();
        var base=helper.absolutePos(new BlockPos(3,62,3));
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)level.getChunk((base.getX()>>4)+x,(base.getZ()>>4)+z);
        var glue=((BlockItem)MysteryBlocks.whiteBlockItem()).getBlock().defaultBlockState();
        var anchors=Set.of(base,base.east(),base.east(2));
        for(var pos:anchors)level.setBlock(pos,glue,2);
        var water=base.above();var flow=water.east();
        level.setBlock(water,Blocks.WATER.defaultBlockState(),2);
        level.setBlock(flow,Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,3),2);
        var hull=new HashSet<>(anchors);
        CollectorShipAttachmentTests.attach(level,anchors,hull);
        helper.assertTrue(hull.containsAll(Set.of(water,flow)),"Supported source and flowing cell belong to hull");
        level.setBlock(flow.east(),Blocks.WATER.defaultBlockState(),2);
        level.setBlock(flow.east(2),Blocks.WATER.defaultBlockState(),2);
        hull=new HashSet<>(anchors);
        CollectorShipAttachmentTests.attach(level,anchors,hull);
        helper.assertTrue(!hull.contains(water) && !hull.contains(flow),"Open body beyond the deck belongs to the world");
        helper.succeed();
    }

    @GameTest(template="automation_empty")
    public static void staticRelayConnectsTouchingZonesAndLeavesCargoBehind(GameTestHelper helper) {
        var level=helper.getLevel();
        var start=helper.absolutePos(new BlockPos(0,65,0));
        var relay=start.east(6);
        var end=relay.east(8);
        var isolated=end.east(7);
        var stack=new ItemStack(MysteryBlocks.whiteBlockItem());
        var block=((BlockItem)stack.getItem()).getBlock();
        for(var at:new BlockPos[]{start,relay,end,isolated}) {
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)level.getChunk((at.getX()>>4)+dx,(at.getZ()>>4)+dz);
            MysteryBlocks.configure(stack,at.equals(relay)?5:at.equals(end)?3:1,at.equals(relay));
            level.setBlockAndUpdate(at,block.defaultBlockState());
            block.setPlacedBy(level,at,block.defaultBlockState(),null,stack);
        }
        var edge=end.offset(3,3,3);
        var disconnected=edge.east();
        for(var at:new BlockPos[]{edge,disconnected,relay.above(),isolated.above()})
            level.setBlockAndUpdate(at,Blocks.OAK_PLANKS.defaultBlockState());
        var hull=new HashSet<>(Set.of(start));
        CollectorShipAttachmentTests.attach(level,Set.of(start),hull);
        helper.assertTrue(hull.equals(Set.of(start,relay,end,edge)),
                "The relay connects both touching fields and picks up no ordinary blocks: "+hull);
        helper.succeed();
    }

    @GameTest(template="automation_empty")
    public static void compactLargeDeckKeepsHolesAndPartialBlocks(GameTestHelper helper) {
        var shapes=new ArrayList<AABB>();
        for(int x=0;x<72;x++)for(int z=0;z<72;z++)
            if(x!=36 || z!=36)shapes.add(new AABB(x-.5,-.5,z-.5,x+.5,.5,z+.5));
        var slab=new AABB(35.5,-.5,35.5,36.5,0,36.5);
        shapes.add(slab);
        var compact=CollectorShipDeck.compact(shapes);
        helper.assertTrue(compact.size()<110 && compact.contains(slab),"5,184 deck pieces reduce to exact local collision volumes");
        double volume=compact.stream().mapToDouble(box->box.getXsize()*box.getYsize()*box.getZsize()).sum();
        helper.assertTrue(volume==5183.5 && compact.stream().noneMatch(box->box.contains(36,.25,36)),"The recess above the half slab stays open");
        helper.succeed();
    }

    @GameTest(template="automation_empty")
    public static void largeDeckDetectsFenceFromSectionBelow(GameTestHelper helper) {
        var level=helper.getLevel();
        var origin=helper.absolutePos(new BlockPos(0,48,0));
        var base=new BlockPos(origin.getX(),(origin.getY()+15)&~15,origin.getZ());
        var parts=new java.util.HashMap<BlockPos,Object>();
        for(int x=0;x<32;x++)parts.put(base.east(x),null);
        for(int dx=-16;dx<=48;dx+=16)for(int dz=-16;dz<=16;dz+=16)level.getChunkAt(base.offset(dx,0,dz));
        var pose=new CollectorShipPose(net.minecraft.world.phys.Vec3.atCenterOf(base).add(0,.25,0),0,0,0,0);
        var signature=new Class<?>[]{net.minecraft.server.level.ServerLevel.class,java.util.Map.class,
                Set.class,BlockPos.class,CollectorShipPose.class};
        helper.assertTrue(Boolean.TRUE.equals(CollectorShipFeaturesTests.worldCall("canOccupy",signature,level,parts,Set.of(),base,pose)),
                "An empty flight path allows a large deck to move");
        var obstruction=base.east(15).below();
        level.setBlockAndUpdate(obstruction,Blocks.OAK_FENCE.defaultBlockState());
        helper.assertTrue(Boolean.FALSE.equals(CollectorShipFeaturesTests.worldCall("canOccupy",signature,level,parts,Set.of(),base,pose)),
                "A projecting fence in the neighboring section still hits the deck");
        level.removeBlock(obstruction,false);
        helper.succeed();
    }

    @GameTest(template="automation_empty")
    public static void allNewSurfacesRetainSkinsWhenUsedOnShips(GameTestHelper helper) {
        MysteryPieceTests.mysteryPiecesUseNativePlacementAndKeepTheirAppearance(helper);
    }
}
