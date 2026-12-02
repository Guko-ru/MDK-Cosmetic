package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.MysteryBlocks;
import com.mdk.cosmetic.MysterySkins;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class MysteryPieceTests {
    @GameTest(template="automation_empty")
    public static void mysteryPiecesUseNativePlacementAndKeepTheirAppearance(GameTestHelper helper) {
        var level=helper.getLevel();
        var base=helper.absolutePos(new BlockPos(5,2,5));
        var pos=base.above();
        var user=helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        user.setPos(Vec3.atCenterOf(base.north(3)));
        level.setBlockAndUpdate(base,Blocks.STONE.defaultBlockState());
        var names=java.util.List.of("trapdoor","fence","carpet","door","button","pressure_plate");
        var faces=java.util.List.of(Blocks.IRON_TRAPDOOR,Blocks.ACACIA_FENCE,Blocks.MOSS_CARPET,
                Blocks.CHERRY_DOOR,Blocks.STONE_BUTTON,Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE);
        var cubes=MysterySkins.catalogue(level,0);
        check(cubes.contains(Blocks.DIRT) && cubes.contains(Blocks.OAK_LEAVES) && cubes.contains(Blocks.GLASS)
                && !cubes.contains(Blocks.DIAMOND_BLOCK) && !cubes.contains(Blocks.NETHERITE_BLOCK)
                && !cubes.contains(Blocks.DEEPSLATE_EMERALD_ORE),"Expanded catalogue and precious material exclusions");
        for(int i=0;i<names.size();i++) {
            var id=net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:blue_mystery_"+names.get(i));
            var block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOrThrow(
                    net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BLOCK,id));
            var face=faces.get(i);
            var compatible=MysterySkins.catalogue(level,MysteryBlocks.shape(block));
            check(compatible.contains(face) && !compatible.contains(Blocks.STONE),"Matching skin class for "+id);
            var stack=new ItemStack(block,4);
            MysteryBlocks.skin(stack,face);
            MysteryBlocks.configure(stack,5,true);
            user.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,stack);
            var hit=new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(base).add(0,.5,0),Direction.UP,base,false);
            var context=new net.minecraft.world.item.context.UseOnContext(user,net.minecraft.world.InteractionHand.MAIN_HAND,hit);
            var item=(net.minecraft.world.item.BlockItem)block.asItem();
            check(item.place(new net.minecraft.world.item.context.BlockPlaceContext(context)).consumesAction(),"Native placement of "+id);
            check(level.getBlockEntity(pos) instanceof MysteryBlocks.Skin skin && skin.face()==face
                    && skin.radius()==5 && skin.isStatic() && user.getUUID().equals(skin.placedOwner())
                    && MysteryBlocks.isMystery(level.getBlockState(pos).getBlock()),"Appearance and ship attachment after placement: "+id);
            var drops=net.minecraft.world.level.block.Block.getDrops(level.getBlockState(pos),level,pos,level.getBlockEntity(pos));
            check(drops.size()==1 && drops.getFirst().is(block.asItem()) && MysteryBlocks.skin(drops.getFirst())==face,
                    "Harvest retains selected appearance: "+id);
            check(MysteryBlocks.attachment(drops.getFirst()).equals(new MysteryBlocks.Attachment(5,true)) &&
                    !drops.getFirst().get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag().contains("MDKPlacedOwner"),
                    "Dropped piece carries its attachment settings and can acquire a new owner: "+id);
            var clone=block.getCloneItemStack(level.getBlockState(pos),hit,level,pos,user);
            check(MysteryBlocks.skin(clone)==face && MysteryBlocks.attachment(clone).radius()==5,"Pick-block retains options: "+id);
            boolean doorPiece=block instanceof net.minecraft.world.level.block.DoorBlock;
            if(doorPiece) {
                check(level.getBlockEntity(pos.above()) instanceof MysteryBlocks.Skin upper && upper.face()==face
                        && upper.radius()==5 && upper.isStatic() && user.getUUID().equals(upper.placedOwner()),
                        "Both door halves display the selected appearance");
                var door=(net.minecraft.world.level.block.DoorBlock)block;
                door.setOpen(user,level,level.getBlockState(pos),pos,true);
                check(level.getBlockState(pos.above()).getValue(net.minecraft.world.level.block.DoorBlock.OPEN),
                        "Upper and lower door open together");
            }
            var occupied=doorPiece ? Set.of(base,pos,pos.above()) : Set.of(base,pos);
            var target=base.east(2);
            transfer(level,base,pos,target,occupied,face);
            check(level.getBlockEntity(target.above()) instanceof MysteryBlocks.Skin moved && moved.face()==face
                    && moved.radius()==5 && moved.isStatic() && user.getUUID().equals(moved.placedOwner()),"Anchor after docking: "+id);
            if(doorPiece)check(level.getBlockEntity(target.above(2)) instanceof MysteryBlocks.Skin upper && upper.face()==face,
                    "Upper door skin survives docking");
            level.removeBlock(target.above(),false);
            level.removeBlock(target,false);
            level.setBlockAndUpdate(base,Blocks.STONE.defaultBlockState());
        }
        helper.succeed();
    }

    private static void transfer(ServerLevel level,BlockPos base,BlockPos anchor,BlockPos target,Set<BlockPos> cells,
                                 net.minecraft.world.level.block.Block face) {
        try {
            var world=Class.forName("com.mdk.cosmetic.CollectorShipWorld");
            var structure=Class.forName("com.mdk.cosmetic.CollectorShipWorld$Hull");
            var constructor=structure.getDeclaredConstructor(BlockPos.class,Direction.class,Set.class,Set.class,int.class,int.class,String.class);
            constructor.setAccessible(true);
            var hull=constructor.newInstance(base,Direction.NORTH,cells,Set.of(),cells.size(),anchor.getY()+1,"");
            var detach=world.getDeclaredMethod("detach",ServerLevel.class,structure,ServerPlayer.class);
            detach.setAccessible(true);
            var parts=(java.util.Map<?,?>)detach.invoke(null,level,hull,null);
            check(parts!=null && parts.containsKey(anchor),"Launch captures "+face);
            var restore=world.getDeclaredMethod("restore",ServerLevel.class,java.util.Map.class,Set.class,BlockPos.class,BlockPos.class,Rotation.class,ServerPlayer.class);
            restore.setAccessible(true);
            check((boolean)restore.invoke(null,level,parts,Set.of(),base,target,Rotation.CLOCKWISE_90,null),"Rotate and dock "+face);
        } catch(ReflectiveOperationException error) {throw new AssertionError(error);}
    }
    private static void check(boolean condition,String message) {
        if(!condition)throw new AssertionError(message);
    }
}
