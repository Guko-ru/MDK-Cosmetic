package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.LoggerFactory;
import java.util.List;
import java.util.function.Consumer;

/** Runs only in the installed Create pack. Other clients compile and run without its classes. */
final class ExternalArmorReview {
    private static final String PACKAGE="com.simibubi.create.content.equipment.armor.";
    private static Item item(String id){
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("create:"+id)).orElseThrow();
    }
    private static final List<String> STAGES=List.of("visible","helmet-only","chest-only","boots-only","hidden","restored");
    private static int mask(String step){
        return switch(step){
            case "helmet-only" -> BodyNetwork.armorBit(EquipmentSlot.HEAD);
            case "chest-only" -> BodyNetwork.armorBit(EquipmentSlot.CHEST);
            case "boots-only" -> BodyNetwork.armorBit(EquipmentSlot.FEET);
            case "hidden" -> BodyNetwork.HIDE_ARMOR;
            default -> 0;
        };
    }
    static void host(LegacyClientContext c,LegacyClientContext.Server server,LanClientFixture f,String name){
        server.runOnServer(mc->{
            var owner=mc.getPlayerList().getPlayerByName(name);
            var level=mc.overworld();
            for(var at:net.minecraft.core.BlockPos.betweenClosed(13,149,-3,18,149,3))
                level.setBlockAndUpdate(at,net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
            owner.teleportTo(level,15.5,150,.5,java.util.Set.of(),0,0);
            for(var viewer:mc.getPlayerList().getPlayers())if(viewer!=owner)
                viewer.teleportTo(level,15.5,150,-2.5,java.util.Set.of(),0,0);
            owner.setItemSlot(EquipmentSlot.HEAD,new ItemStack(item("netherite_diving_helmet")));
            owner.setItemSlot(EquipmentSlot.CHEST,new ItemStack(item("netherite_backtank")));
            owner.setItemSlot(EquipmentSlot.LEGS,new ItemStack(Items.NETHERITE_LEGGINGS));
            owner.setItemSlot(EquipmentSlot.FEET,new ItemStack(item("netherite_diving_boots")));
            owner.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_PICKAXE));
        });
        f.signal("create-armor-equipped");
        for(String step:STAGES){
            int hiddenMask=mask(step);
            boolean hide=(hiddenMask&BodyNetwork.armorBit(EquipmentSlot.CHEST))!=0;
            c.runOnClient(mc->PacketDistributor.sendToServer(new BodyNetwork.Update(BodyNetwork.ALL|hiddenMask)));
            c.waitFor(mc->ready(mc.player,hiddenMask));
            c.waitTicks(3);
            c.runOnClient(mc->checkGlove(mc,hide,step));
            server.runOnServer(mc->{
                var p=mc.getPlayerList().getPlayerByName(name);
                require(p.getItemBySlot(EquipmentSlot.CHEST).is(item("netherite_backtank")) && p.getArmorValue()>0,"Server retained real Create backtank and protection");
            });
            f.await(c,"Guest measured Create mesh "+step,mc->f.has("create-armor-guest-"+step));
        }
        f.signal("create-armor-finished");
    }
    static void guest(LegacyClientContext c,LanClientFixture f,String name){
        f.await(c,"Server equipped the Create diving suit",mc->f.has("create-armor-equipped"));
        for(String step:STAGES){
            int hiddenMask=mask(step);
            boolean hidden=(hiddenMask&BodyNetwork.armorBit(EquipmentSlot.CHEST))!=0;
            c.waitFor(mc->ready(actor(mc,name),hiddenMask));
            var probe=c.computeOnClient(mc->capture(mc,actor(mc,name),hiddenMask));
            try{
                f.await(c,"Create's own layer rendered the observed player",mc->probe.vertices>=0 || probe.error!=null);
                if(probe.error!=null)throw new AssertionError("Capturing Create's mesh",probe.error);
                require(hidden?probe.vertices==0:probe.vertices>0,"Unexpected Create mesh count "+probe.vertices+" at "+step);
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_CREATE_ARMOR_PEER_OK stage={} backtankVertices={} originalInventory=true heldTool=true",step,probe.vertices);
            }finally{c.runOnClient(mc->probe.uninstall());}
            if(List.of("visible","helmet-only","chest-only","hidden").contains(step))ArmorVisibilityReview.photo(c,"armor-create-"+step);
            f.signal("create-armor-guest-"+step);
        }
        f.await(c,"Owner finished modded armor checks",mc->f.has("create-armor-finished"));
    }
    private static boolean ready(AbstractClientPlayer actor,int hiddenMask){
        return actor!=null && BodyClient.hiddenArmor(actor)==hiddenMask
                && actor.getItemBySlot(EquipmentSlot.HEAD).is(item("netherite_diving_helmet"))
                && actor.getItemBySlot(EquipmentSlot.CHEST).is(item("netherite_backtank"))
                && actor.getItemBySlot(EquipmentSlot.FEET).is(item("netherite_diving_boots"))
                && actor.getMainHandItem().is(Items.IRON_PICKAXE);
    }
    private static AbstractClientPlayer actor(Minecraft mc,String name){
        return mc.level.players().stream().filter(p->p.getScoreboardName().equals(name)).findFirst().orElse(null);
    }
    /** A normal MC vertex builder also counts optimized mesh writes from Catnip/Sodium. */
    private static int vertices(Consumer<MultiBufferSource> draw){
        try(var arena=new ByteBufferBuilder(131072)){
            var builder=new BufferBuilder(arena,VertexFormat.Mode.QUADS,DefaultVertexFormat.NEW_ENTITY);
            draw.accept(type->builder);
            try(var mesh=builder.build()){
                return mesh==null?0:mesh.drawState().vertexCount();
            }
        }
    }
    private static final class Counter implements VertexConsumer {
        int count;
        public VertexConsumer addVertex(float x,float y,float z){count++;return this;}
        public VertexConsumer setColor(int r,int g,int b,int a){return this;}
        public VertexConsumer setUv(float u,float v){return this;}
        public VertexConsumer setUv1(int u,int v){return this;}
        public VertexConsumer setUv2(int u,int v){return this;}
        public VertexConsumer setNormal(float x,float y,float z){return this;}
    }
    private static void checkGlove(Minecraft mc,boolean hide,String step){
        try{
            var cls=Class.forName(PACKAGE+"NetheriteBacktankFirstPersonRenderer");
            var callback=cls.getMethod("onRenderPlayerHand",RenderArmEvent.class);
            int count=vertices(source->{
                var event=new RenderArmEvent(new PoseStack(),source,15728880,mc.player,HumanoidArm.RIGHT);
                try{callback.invoke(null,event);}catch(ReflectiveOperationException e){throw new AssertionError(e);}
                require(event.isCanceled()!=hide,"Create glove overrides the hand only for visible armor");
            });
            require(hide?count==0:count>0,"Unexpected first-person Create glove at "+step+": "+count);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_CREATE_ARMOR_GLOVE_OK stage={} gloveVertices={}",step,count);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static class Probe extends RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>>{
        final List<RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>>> layers;
        final RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>> original;
        final AbstractClientPlayer subject;
        final int hiddenMask;
        final int index;
        int vertices=-1;
        Throwable error;
        Probe(PlayerRenderer parent,List<RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>>> layers,int index,
              AbstractClientPlayer subject,int hiddenMask){
            super(parent); this.layers=layers; this.index=index; this.original=layers.get(index); this.subject=subject; this.hiddenMask=hiddenMask;
        }
        void uninstall(){layers.set(index,original);}
        @Override public void render(PoseStack matrices, MultiBufferSource source,int light,AbstractClientPlayer p,
                                     float swing,float amount,float partial,float age,float yaw,float pitch){
            if(p==subject && vertices<0 && error==null)try{
                var worn=p.getArmorSlots().iterator();
                for(var slot:List.of(EquipmentSlot.FEET,EquipmentSlot.LEGS,EquipmentSlot.CHEST,EquipmentSlot.HEAD)){
                    boolean hidden=(hiddenMask&BodyNetwork.armorBit(slot))!=0;
                    require(p.getItemBySlot(slot).isEmpty()==hidden,"Slot read while drawing "+slot);
                    require(p.getInventory().getArmor(slot.getIndex()).isEmpty()==hidden,"Inventory read while drawing "+slot);
                    require(p.getInventory().getItem(net.minecraft.world.entity.player.Inventory.INVENTORY_SIZE+slot.getIndex()).isEmpty()==hidden,
                            "Combined inventory index while drawing "+slot);
                    require(worn.next().isEmpty()==hidden,"Armor list while drawing "+slot);
                }
                require(p.getInventory().armor.get(2).is(item("netherite_backtank")),"Original inventory still contains its real tank while rendering");
                require(p.getMainHandItem().is(Items.IRON_PICKAXE),"Hand remains visible");
                // Minecraft composes separate consumers for the block texture and its foil pass.
                var passes=new java.util.IdentityHashMap<net.minecraft.client.renderer.RenderType,Counter>();
                original.render(matrices,type->passes.computeIfAbsent(type,k->new Counter()),light,p,swing,amount,partial,age,yaw,pitch);
                vertices=passes.values().stream().mapToInt(x->x.count).sum();
            }catch(RuntimeException | AssertionError failure){error=failure;}
            original.render(matrices,source,light,p,swing,amount,partial,age,yaw,pitch);
        }
    }
    @SuppressWarnings("unchecked")
    private static Probe capture(Minecraft mc,AbstractClientPlayer subject,int hiddenMask){
        try{
            var field=LivingEntityRenderer.class.getDeclaredField("layers");field.setAccessible(true);
            var renderer=(PlayerRenderer)mc.getEntityRenderDispatcher().getRenderer(subject);
            var layers=(List<RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>>>)field.get(renderer);
            for(int i=0;i<layers.size();i++){
                if(!layers.get(i).getClass().getName().equals(PACKAGE+"BacktankArmorLayer"))continue;
                var probe=new Probe(renderer,layers,i,subject,hiddenMask);layers.set(i,probe);return probe;
            }
            throw new AssertionError("Create did not install its independent BacktankArmorLayer");
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
    private ExternalArmorReview(){}
}
