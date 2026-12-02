package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.MysteryBlocks;
import com.mdk.cosmetic.client.MysterySkinScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class MysteryAttachmentClientChecks {
    private static final BlockPos WALL=new BlockPos(0,136,2), TARGET=WALL.north();
    private static final BlockPos JOINED=TARGET.offset(6,0,2), GAP=TARGET.offset(-8,0,2);
    private MysteryAttachmentClientChecks(){}

    static void run(LegacyClientContext ctx,LegacyClientContext.World world) {
        world.getServer().runOnServer(server->{
            var p=server.getPlayerList().getPlayers().getFirst();
            var level=p.serverLevel();
            var block=((BlockItem)MysteryBlocks.whiteBlockItem()).getBlock();
            level.setBlockAndUpdate(new BlockPos(0,134,-2),Blocks.SMOOTH_STONE.defaultBlockState());
            level.setBlockAndUpdate(WALL,Blocks.POLISHED_DEEPSLATE.defaultBlockState());
            for(var anchor:List.of(JOINED,GAP)){
                var stack=new ItemStack(block);
                MysteryBlocks.configure(stack,2,false);
                level.setBlockAndUpdate(anchor,block.defaultBlockState());
                block.setPlacedBy(level,anchor,block.defaultBlockState(),p,stack);
            }
            p.connection.teleport(.5,135,-1.5,0,0);
            p.getInventory().selected=0;
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(block,4));
            p.getInventory().setItem(1,new ItemStack(block,9));
            p.containerMenu.broadcastChanges();
            p.gameMode.useItem(p,level,p.getMainHandItem(),InteractionHand.MAIN_HAND);
        });
        ctx.waitForScreen(MysterySkinScreen.class);
        ctx.runOnClient(mc->{
            var s=mc.screen;
            float scale=Math.min(1F,Math.min((s.width-8F)/284,(s.height-8F)/254));
            int x=Math.round((s.width/scale-284)/2), y=Math.round((s.height/scale-254)/2);
            java.util.function.BiConsumer<Integer,Integer> click=(dx,dy)->{
                s.mouseClicked((x+dx)*scale,(y+dy)*scale,0);
                s.mouseReleased((x+dx)*scale,(y+dy)*scale,0);
            };
            click.accept(28,41);
            for(char c:"minecraft:bricks".toCharArray())s.charTyped(c,0);
            click.accept(22,62);
            click.accept(221,216);
            click.accept(62,237);
            mc.getToasts().clear();
        });
        ctx.waitTicks(5);
        ctx.takeScreenshot("mystery-attachment-controls");
        world.getServer().runOnServer(server->{
            var p=server.getPlayerList().getPlayers().getFirst();
            var stack=p.getMainHandItem();
            check(stack.getCount()==4 && MysteryBlocks.skin(stack)==Blocks.BRICKS
                    && MysteryBlocks.attachment(stack).equals(new MysteryBlocks.Attachment(4,true)),"Native selection reaches server");
            check(MysteryBlocks.attachment(p.getInventory().getItem(1)).equals(MysteryBlocks.Attachment.DEFAULT),"Other stack unchanged");
        });
        ctx.runOnClient(mc->mc.setScreen(null));
        ctx.waitFor(mc->previewReady());
        ctx.takeScreenshot("mystery-attachment-overlap");
        world.getServer().runOnServer(server->{
            var p=server.getPlayerList().getPlayers().getFirst();
            var level=p.serverLevel();
            var hit=new BlockHitResult(Vec3.atCenterOf(WALL).add(0,0,-.5),Direction.NORTH,WALL,false);
            check(p.gameMode.useItemOn(p,level,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit).consumesAction(),"Native block placement");
            var state=level.getBlockState(TARGET);
            check(level.getBlockEntity(TARGET) instanceof MysteryBlocks.Skin skin && skin.face()==Blocks.BRICKS
                    && skin.radius()==4 && skin.isStatic() && p.getUUID().equals(skin.placedOwner()),"Placed anchor retains configuration");
            var save=level.getBlockEntity(TARGET).saveWithFullMetadata(level.registryAccess());
            var load=net.minecraft.world.level.block.entity.BlockEntity.loadStatic(TARGET,state,save,level.registryAccess());
            check(load instanceof MysteryBlocks.Skin skin && skin.radius()==4 && skin.isStatic()
                    && p.getUUID().equals(skin.placedOwner()),"World save round-trip");
            var drops=Block.getDrops(state,level,TARGET,level.getBlockEntity(TARGET));
            check(drops.size()==1 && MysteryBlocks.skin(drops.getFirst())==Blocks.BRICKS
                    && MysteryBlocks.attachment(drops.getFirst()).equals(new MysteryBlocks.Attachment(4,true)),"Drop retains stored configuration");
        });
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_MYSTERY_GLUE_CLIENT_OK normalUse skin radius4 relay separateStack directOverlap gap placement save harvest");
    }

    private static boolean previewReady() {
        try {
            var field=Class.forName("com.mdk.cosmetic.client.MysteryAttachmentPreview").getDeclaredField("preview");
            field.setAccessible(true);
            var scene=field.get(null);
            if(scene==null)return false;
            var proposed=value(scene,"proposed");
            if(proposed==null || !TARGET.equals(value(proposed,"pos")) || !(boolean)value(proposed,"relay"))return false;
            AABB bounds=(AABB)value(proposed,"bounds");
            boolean overlaps=false,gap=false;
            for(var other:(List<?>)value(scene,"neighbors")){
                var p=value(other,"pos");
                boolean touches=bounds.intersects((AABB)value(other,"bounds"));
                if(JOINED.equals(p) && touches)overlaps=true;
                if(GAP.equals(p) && !touches)gap=true;
            }
            return overlaps && gap;
        } catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private static Object value(Object target,String name) throws ReflectiveOperationException {
        var method=target.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        return method.invoke(target);
    }
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}
