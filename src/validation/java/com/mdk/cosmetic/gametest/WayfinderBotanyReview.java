package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.placement.*;
import net.minecraft.world.phys.*;
import org.slf4j.LoggerFactory;

final class WayfinderBotanyReview {
    private static final BlockPos BASE = new BlockPos(153, 98, 133);
    private static final int FIRST = 0x56dd86, SECOND = 0xed5679;
    private static final List<CollectorWayfinderBlock> DEVICES = List.of(
            CollectorDevices.X.get(),CollectorDevices.Y.get(),CollectorDevices.Z.get(),CollectorDevices.STABLE.get());
    private static final BlockPos STABLE = BASE.offset(12,0,0);
    private static final Block LOTUS = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("mdkcosmetic","water_lotus_flower"));

    static void host(LegacyClientContext ctx, LegacyClientContext.Server server, LanClientFixture pair) {
        server.runOnServer(mc -> {
            var level = mc.overworld();
            var owner = mc.getPlayerList().getPlayerByName(pair.read("host"));
            var gear = new ItemStack(Items.LEATHER_CHESTPLATE);
            gear.set(DataComponents.DYED_COLOR,new DyedItemColor(FIRST,false));
            for(var slot : List.of(EquipmentSlot.FEET,EquipmentSlot.LEGS,EquipmentSlot.HEAD)) owner.setItemSlot(slot,ItemStack.EMPTY);
            owner.setItemSlot(EquipmentSlot.CHEST,gear);
            for(var pos : BlockPos.betweenClosed(BASE.offset(-4,-1,-12),BASE.offset(17,3,3)))
                level.setBlock(pos,(pos.getY()==BASE.getY()-1 ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(),3);
            int i=0;
            for(var player : mc.getPlayerList().getPlayers()){
                player.closeContainer();
                player.connection.teleport(BASE.getX()+6.5+(i++==0 ? 0 : 1.2),BASE.getY(),BASE.getZ()-9,0,1);
                player.setItemInHand(InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(MDKCosmetic.COLLECTOR_PICKAXE.get()));
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            }
            for(i=0;i<4;i++){
                var pos=BASE.offset(4*i,0,0);
                var block=DEVICES.get(i);
                var stack=new ItemStack(block);
                var hit=new BlockHitResult(Vec3.atBottomCenterOf(pos),Direction.UP,pos.below(),false);
                var place=new BlockPlaceContext(owner,InteractionHand.MAIN_HAND,stack,hit);
                level.setBlock(pos.offset(1,2,1),Blocks.STONE.defaultBlockState(),3);
                check(block.getStateForPlacement(place)==null,"Obelisk would overwrite ceiling");
                level.removeBlock(pos.offset(1,2,1),false);
                check(((BlockItem)block.asItem()).place(place).consumesAction(),"Placement failed");
                for(int part=0;part<12;part++){
                    var state=level.getBlockState(pos.offset(part%2,part/4,part/2%2));
                    check(state.is(block) && state.getValue(CollectorWayfinderBlock.PART)==part,"Missing physical device segment");
                }
            }
            var pond=BASE.offset(7,0,-4);
            for(var p:BlockPos.betweenClosed(pond.offset(-2,-1,-1),pond.offset(2,-1,1))) level.setBlock(p,Blocks.WATER.defaultBlockState(),3);
            for(var species : CollectorBotany.WOOD_IDS) {
                var key=ResourceLocation.fromNamespaceAndPath("mdkcosmetic",species+(species.equals("baobab")?"_giant_tree":"_tree"));
                var feature=level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE).get(key);
                var filter=feature.placement().stream().filter(BlockPredicateFilter.class::isInstance).findFirst().orElseThrow();
                var context=new PlacementContext(level,level.getChunkSource().getGenerator(),Optional.of(feature));
                for(var point : List.of(pond,BASE.offset(-3,0,-3)))
                    check(filter.getPositions(context,RandomSource.create(1),point).findAny().isPresent()==!point.equals(pond),"Soil filter "+key);
            }
            for(var species:CollectorBotany.FLOWER_IDS){
                var block=BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("mdkcosmetic",species+"_flower"));
                check(block.defaultBlockState().canSurvive(level,pond)==block.equals(LOTUS),"Surface flower "+species);
            }
            level.setBlock(pond,LOTUS.defaultBlockState(),3);
            level.setDayTime(6000);
        });
        pair.signal("wayfinder-built");
        inspect(ctx,pair,FIRST,"host");
        pair.await(ctx,"Guest saw original color",mc->pair.has("wayfinder-viewed"));
        server.runOnServer(mc->{
            var owner=mc.getPlayerList().getPlayerByName(pair.read("host"));
            var gear=owner.getItemBySlot(EquipmentSlot.CHEST).copy();
            gear.set(DataComponents.DYED_COLOR,new DyedItemColor(SECOND,false));
            owner.setItemSlot(EquipmentSlot.CHEST,gear);
        });
        awaitColor(ctx,pair,SECOND);
        pair.await(ctx,"Guest saw dye update",mc->pair.has("wayfinder-recolored"));
        server.runOnServer(mc->{
            var level=mc.overworld();
            level.destroyBlock(BASE.offset(1,2,1),false);
            for(var p:BlockPos.betweenClosed(BASE,BASE.offset(1,2,1)))check(level.isEmptyBlock(p),"Partial obelisk left behind");
        });
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_WAYFINDER38_OK models=4 trees=10 flowers=20 clients=2");
    }
    static void guest(LegacyClientContext ctx,LanClientFixture pair){
        pair.await(ctx,"Gallery loaded",mc->pair.has("wayfinder-built"));
        inspect(ctx,pair,FIRST,"guest");pair.signal("wayfinder-viewed");
        awaitColor(ctx,pair,SECOND);pair.signal("wayfinder-recolored");
    }
    private static void awaitColor(LegacyClientContext ctx,LanClientFixture pair,int color){
        pair.await(ctx,"Synced stable rune color",mc -> mc.level!=null && mc.level.getBlockEntity(STABLE) instanceof CollectorWayfinderBlockEntity be && be.color()==color);
    }
    private static void inspect(LegacyClientContext ctx,LanClientFixture pair,int color,String who){
        awaitColor(ctx,pair,color);
        ctx.runOnClient(mc->{
            var missing=mc.getModelManager().getMissingModel();
            for(int i=0;i<4;i++)for(int part=0;part<12;part++){
                var pos=BASE.offset(4*i+part%2,part/4,part/2%2);
                var state=mc.level.getBlockState(pos);
                check(state.is(DEVICES.get(i)) && mc.getBlockRenderer().getBlockModel(state)!=missing,"Missing device model");
                if(i==3)check((mc.getBlockColors().getColor(state,mc.level,pos,0)&0xffffff)==color,"Part tint lookup");
            }
            var pose=new PoseStack();
            var stack=new net.minecraft.world.item.ItemStack(MDKCosmetic.COLLECTOR_PICKAXE.get());
            var model=mc.getItemRenderer().getModel(stack,mc.level,mc.player,1);
            for(var hand:List.of(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,ItemDisplayContext.THIRD_PERSON_LEFT_HAND))
                com.mdk.cosmetic.client.HeldItemScale.apply(stack,hand,pose,model);
            check(pose.last().pose().equals(new org.joml.Matrix4f()),"Multitool hand scale changed");
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.setScreen(null);
        });
        boolean hidden=ctx.computeOnClient(mc->mc.options.hideGui);
        ctx.runOnClient(mc->{mc.options.hideGui=true;mc.getToasts().clear();});
        try {
            ctx.waitTicks(20);
            ctx.takeScreenshot("wayfinder-lotus-"+who);
        } finally { ctx.runOnClient(mc->mc.options.hideGui=hidden); }
    }
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
