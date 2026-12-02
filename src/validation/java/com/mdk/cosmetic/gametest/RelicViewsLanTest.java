package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorSwordItem;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.EquipmentResonanceTheme;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;

/** Tail of the two-client equipment scenario. Uses the world model and the wearer's replicated equipment. */
final class RelicViewsLanTest {
    private static final String[][] PAIRS = {
            {"power_essence", "charged_power_essence"}, {"power_essence", "purified_collector_coin"},
            {"collector_soul", "collector_memory"}, {"collector_backpack_link_key", "cinder_chestplate"}
    };
    private static final int[] ARMOR = {0x32d589,0xe44237};
    private static final ItemDisplayContext[] HANDS = {ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, ItemDisplayContext.FIRST_PERSON_LEFT_HAND,
            ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, ItemDisplayContext.THIRD_PERSON_LEFT_HAND};

    static void host(LegacyClientContext ctx, LegacyClientContext.Server server, LanClientFixture f) {
        ctx.runOnClient(mc -> audit(mc, f));
        for (int phase=0; phase<PAIRS.length; phase++) {
            int step=phase;
            server.runOnServer(s -> {
                var player=s.getPlayerList().getPlayerByName(f.read("host"));
                var peer=s.getPlayerList().getPlayerByName("GearPeer");
                for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET})
                    player.setItemSlot(slot,ItemStack.EMPTY);
                if (step<ARMOR.length) {
                    var hat=new ItemStack(Items.LEATHER_HELMET);
                    hat.set(DataComponents.DYED_COLOR,new net.minecraft.world.item.component.DyedItemColor(ARMOR[step],true));
                    player.setItemSlot(EquipmentSlot.HEAD,hat);
                }
                player.connection.teleport(10.5,181,10.5,180,0);
                peer.connection.teleport(10.5,181.2,7.8,0,15);
                player.setItemInHand(InteractionHand.MAIN_HAND,stack(PAIRS[step][0]));
                player.setItemInHand(InteractionHand.OFF_HAND,stack(PAIRS[step][1]));
            });
            f.await(ctx,"local relics "+phase,mc -> verify(mc,mc.player,step));
            ctx.runOnClient(mc -> { mc.player.setXRot(47); mc.player.xRotO=47; });
            ctx.waitTicks(5);
            ctx.takeScreenshot("relic-hand-"+phase);
            if (step<ARMOR.length) {
                ctx.runOnClient(mc -> { mc.options.hideGui=false; mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)); });
                f.await(ctx,"inventory in colored phase",mc -> colored(mc));
                ctx.takeScreenshot("relic-inventory-"+phase);
                ctx.runOnClient(mc -> { mc.setScreen(null); mc.player.setXRot(0); mc.player.xRotO=0; });
            }
            f.signal("relic-held-"+phase);
            f.await(ctx,"peer photographed "+phase,mc -> f.has("relic-peer-"+step));
        }
    }

    static void guest(LegacyClientContext ctx, LanClientFixture f) {
        for(int phase=0; phase<PAIRS.length; phase++) {
            int step=phase;
            f.await(ctx,"replicated relics and tint "+phase,mc -> {
                var actor=mc.level.players().stream().filter(p -> p.getScoreboardName().equals(f.read("host"))).findFirst().orElse(null);
                return f.has("relic-held-"+step) && actor!=null && verify(mc,actor,step);
            });
            ctx.waitTicks(5);
            if(step<ARMOR.length)f.await(ctx,"photograph colored phase",RelicViewsLanTest::colored);
            ctx.takeScreenshot("relic-observer-"+phase);
            f.signal("relic-peer-"+phase);
        }
    }

    private static boolean colored(Minecraft mc) {
        return Math.sin(mc.level.getGameTime()*Math.PI/60)<-.1;
    }

    private static ItemStack stack(String name) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("mdkcosmetic",name)).getDefaultInstance();
    }

    private static boolean verify(Minecraft mc, LivingEntity wearer,int step) {
        if (!wearer.getMainHandItem().is(stack(PAIRS[step][0]).getItem()) || !wearer.getOffhandItem().is(stack(PAIRS[step][1]).getItem())) return false;
        for (var hand:new ItemStack[]{wearer.getMainHandItem(),wearer.getOffhandItem()}) {
            var model=mc.getItemRenderer().getModel(hand,mc.level,wearer,0);
            if (model==mc.getModelManager().getMissingModel()) throw new AssertionError("Missing relic "+hand);
            if (!hand.is(MDKCosmetic.POWER_ESSENCE.get())) continue;
            var hat=wearer.getItemBySlot(EquipmentSlot.HEAD);
            var dye=hat.get(DataComponents.DYED_COLOR);
            if (dye==null || dye.rgb()!=ARMOR[step]) return false;
            boolean tinted=model.getQuads(null,null,net.minecraft.util.RandomSource.create(42)).stream().anyMatch(q -> q.getTintIndex()==0);
            if (!tinted) throw new AssertionError("Shard material has no baked tint");
            double t=mc.level.getGameTime()+mc.getTimer().getGameTimeDeltaPartialTick(false);
            double glint=(1+Math.sin(Math.PI*t/60))*.5;
            int expected=EquipmentResonanceTheme.mix(0xff000000|ARMOR[step],0xfffbf6ff,.04+.88*glint*glint*glint);
            if (mc.getItemColors().getColor(hand,0)!=expected) return false;
        }
        return true;
    }

    private static final class Extents {
        float minX=Float.POSITIVE_INFINITY,minY=minX,minZ=minX;
        float maxX=Float.NEGATIVE_INFINITY,maxY=maxX,maxZ=maxX;
        void add(float x,float y,float z) {
            minX=Math.min(x,minX);minY=Math.min(y,minY);minZ=Math.min(z,minZ);
            maxX=Math.max(x,maxX);maxY=Math.max(y,maxY);maxZ=Math.max(z,maxZ);
        }
        float span(){return Math.max(maxX-minX,Math.max(maxY-minY,maxZ-minZ));}
    }
    private record Capture(Extents extents) implements VertexConsumer {
        public VertexConsumer addVertex(float x,float y,float z){extents.add(x,y,z);return this;}
        public VertexConsumer setColor(int r,int g,int b,int a){return this;}
        public VertexConsumer setUv(float u,float v){return this;}
        public VertexConsumer setUv1(int u,int v){return this;}
        public VertexConsumer setUv2(int u,int v){return this;}
        public VertexConsumer setNormal(float x,float y,float z){return this;}
    }

    private static void audit(Minecraft mc,LanClientFixture f) {
        var lines=new ArrayList<String>();
        var errors=new ArrayList<String>();
        for(var item:BuiltInRegistries.ITEM) {
            var id=BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals(MDKCosmetic.MOD_ID) || item instanceof CollectorSwordItem) continue;
            var stack=item.getDefaultInstance();
            var model=mc.getItemRenderer().getModel(stack,mc.level,mc.player,0);
            for (var view:HANDS) {
                boolean left=view==ItemDisplayContext.THIRD_PERSON_LEFT_HAND || view==ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
                var transform=model.getTransforms().getTransform(view);
                var transformPose=new PoseStack();
                transform.apply(left,transformPose);
                // Drop position and rotation for the measurement, keeping the actual rendered hand scale.
                var pose=new PoseStack();
                pose.scale(transform.scale.x,transform.scale.y,transform.scale.z);
                pose.mulPose(new Matrix4f(transformPose.last().pose()).invert());
                var bounds=new Extents();
                mc.getItemRenderer().render(stack,view,left,pose,type -> new Capture(bounds),
                        LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,model);
                float size=bounds.span();
                float target=item instanceof BlockItem ? (view.firstPerson()?.40f:.375f):(view.firstPerson()?.61f:.49f);
                lines.add(String.format(Locale.ROOT,"%s\t%s\t%.3f",id,view,size));
                if (!Float.isFinite(size) || Math.abs(size-target)>.13f*target || model==mc.getModelManager().getMissingModel())
                    errors.add(lines.getLast());
            }
        }
        try { Files.write(f.log().getParent().resolve("held-item-sizes.tsv"),lines); }
        catch(IOException e){throw new UncheckedIOException(e);}
        if (!errors.isEmpty()) throw new AssertionError("Hand scales: "+errors.subList(0,Math.min(30,errors.size())));
    }
}
