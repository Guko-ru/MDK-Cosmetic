package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mdk.cosmetic.CollectorEquipmentActionPayload;
import com.mdk.cosmetic.client.CollectorEquipmentScreen;
import com.mdk.cosmetic.client.CollectorHelmetHeadLayer;
import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.LoggerFactory;
import java.util.List;

public final class ArmorVisibilityReview {
    private static final String GUEST="ArmorViewer";
    private static final List<EquipmentSlot> SLOTS=List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET);
    private static final Item[] DIAMOND={Items.DIAMOND_HELMET,Items.DIAMOND_CHESTPLATE,Items.DIAMOND_LEGGINGS,Items.DIAMOND_BOOTS};

    static boolean run(LegacyClientContext c) {
        return CreatePackLanReview.runPair(c,GUEST,s->{},ArmorVisibilityReview::host,ArmorVisibilityReview::guest,()->c.worldBuilder().create());
    }

    static void host(LegacyClientContext c,LegacyClientContext.Server server,LanClientFixture fixture){
        String host=fixture.read("host");
        final String peer=c.computeOnClient(mc->mc.getConnection().getOnlinePlayers().stream().map(info->info.getProfile().getName())
                .filter(playerName->!playerName.equals(host)).findFirst().orElseThrow());
        server.runOnServer(mc->{
            var level=mc.overworld();
            for(var at:BlockPos.betweenClosed(-2,149,-3,3,149,3))level.setBlockAndUpdate(at,Blocks.SMOOTH_STONE.defaultBlockState());
            var owner=mc.getPlayerList().getPlayerByName(host);
            var visitor=mc.getPlayerList().getPlayerByName(peer);
            owner.setGameMode(GameType.SURVIVAL);
            visitor.setGameMode(GameType.CREATIVE);
            owner.teleportTo(level,.5,150,.5,java.util.Set.of(),180,0);
            visitor.teleportTo(level,.5,150,-2.5,java.util.Set.of(),0,0);
            var old=owner.getPersistentData();
            old.remove("MDKExpressionBodyVersion");
            old.putInt("MDKExpressionBody",BodyNetwork.Feature.WALK.bit());
            require(BodyNetwork.enabled(owner,BodyNetwork.Feature.BLOCK_ACTIONS)
                    && old.getInt("MDKExpressionBody")==(BodyNetwork.Feature.WALK.bit()|BodyNetwork.Feature.BLOCK_ACTIONS.bit()),
                    "Migrated pre-versioned profile with visible armor and original interaction defaults");
            old.putInt("MDKExpressionBodyVersion",2);
            old.putInt("MDKExpressionBody",(1<<16)|BodyNetwork.Feature.BODY.bit());
            require(BodyNetwork.enabled(owner,BodyNetwork.Feature.BODY)
                    && old.getInt("MDKExpressionBodyVersion")==3
                    && old.getInt("MDKExpressionBody")==(BodyNetwork.Feature.BODY.bit()|BodyNetwork.HIDE_ARMOR),"Migrated 1.20.33 hide-all setting on the server");
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARMOR_MIGRATION_OK hidden legacy kit, visible unversioned kit and unrelated motion flags");
            equip(owner,true);
            equip(visitor,false);
        });
        update(c,false);
        fixture.signal("armor-equipped");
        verify(c,host,peer,false,false,"initial");
        fixture.await(c,"Guest captured both initially visible kits",mc->fixture.has("armor-guest-visible"));
        for(int mask:slotChecks()){
            c.runOnClient(mc->PacketDistributor.sendToServer(new BodyNetwork.Update(BodyNetwork.ALL|mask)));
            checkSlots(c,host,mask);
            fixture.await(c,"Observer independently measured partial armor mask "+mask,mc->fixture.has("armor-slot-"+mask));
        }
        c.runOnClient(mc->PacketDistributor.sendToServer(new BodyNetwork.Update(0)));
        c.waitFor(mc->BodyClient.flags(mc.player)==0);
        hideUsingEditor(c);
        verify(c,host,peer,true,false,"host-hidden");
        fixture.signal("armor-host-checked-own");
        fixture.await(c,"Guest saw hidden owner and its own diamond kit",mc->fixture.has("armor-guest-checked-host"));
        fixture.await(c,"Guest toggled independently",mc->fixture.has("armor-guest-hidden"));
        verify(c,host,peer,true,true,"both-hidden");
        server.runOnServer(mc->{
            var owner=mc.getPlayerList().getPlayerByName(host);
            var visitor=mc.getPlayerList().getPlayerByName(peer);
            require(owner.getPersistentData().getInt("MDKExpressionBody")==BodyNetwork.HIDE_ARMOR,"Hide works with all body motion off; unsupported bits filtered");
            require(visitor.getPersistentData().getInt("MDKExpressionBody")==BodyNetwork.HIDE_ARMOR,"Peer owns a distinct stored profile");
            require(CollectorArmorTiers.fullSet(owner,2)&&owner.getArmorValue()>0,"Collector T2 set bonus prerequisites and protection");
            require(visitor.getArmorValue()==20,"Vanilla diamond protection is still active");
            require(owner.getArmorSlots().iterator().hasNext() && visitor.getItemBySlot(EquipmentSlot.FEET).is(Items.DIAMOND_BOOTS),"Server still has equipped boots");
            owner.invulnerableTime=0;
            owner.setAbsorptionAmount(0);
            owner.setHealth(owner.getMaxHealth());
            float previous=owner.getHealth();
            require(owner.hurt(owner.damageSources().mobAttack(visitor),8),"Real attack reached the equipped Survival owner");
            float damage=previous-owner.getHealth();
            require(damage>0 && damage<8,"Hidden set reduced the actual 8-point hit: "+damage);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARMOR_DEFENSE_OK applied={} raw=8",damage);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARMOR_SERVER_OK hostArmor={} diamondArmor={} fullT2=true bothSaved=true",
                    owner.getArmorValue(),visitor.getArmorValue());
        });
        server.runOnServer(mc->{
            var owner=mc.getPlayerList().getPlayerByName(host);
            mc.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY).set(true,mc);
            owner.setRespawnPosition(mc.overworld().dimension(),new BlockPos(0,150,0),180,true,false);
            owner.kill();
        });
        c.waitFor(mc->mc.player!=null && mc.player.isDeadOrDying());
        c.runOnClient(mc->mc.player.respawn());
        c.waitFor(mc->mc.player!=null && mc.player.isAlive() && mc.screen==null && mc.player.getY()>=150);
        verify(c,host,peer,true,true,"respawn-hidden");
        server.runOnServer(mc->{
            var replacement=mc.getPlayerList().getPlayerByName(host);
            require(replacement.getPersistentData().getInt("MDKExpressionBody")==BodyNetwork.HIDE_ARMOR,
                    "Hidden preference survived replacement of the server player on death");
            require(CollectorArmorTiers.fullSet(replacement,2),"Respawn kept the hidden T2 set");
        });
        fixture.signal("armor-host-respawned");
        fixture.await(c,"Guest has seen the respawned owner in hidden armor",mc->fixture.has("armor-guest-saw-respawn"));
        update(c,false);
        verify(c,host,peer,false,true,"host-restored");
        fixture.signal("armor-host-restored");
        fixture.await(c,"Peer restored its own armor",mc->fixture.has("armor-guest-restored"));
        verify(c,host,peer,false,false,"restored");
        fixture.signal("armor-check-finished");
        if(net.neoforged.fml.ModList.get().isLoaded("create")) ExternalArmorReview.host(c,server,fixture,host);
    }

    static void guest(LegacyClientContext c,LanClientFixture fixture){
        String host=fixture.read("host");
        String guest=c.computeOnClient(mc->mc.player.getScoreboardName());
        fixture.await(c,"Equipped real players",mc->fixture.has("armor-equipped"));
        update(c,false);
        verify(c,host,guest,false,false,"initial");
        photo(c,"armor-visible-on-peer");
        fixture.signal("armor-guest-visible");
        for(int mask:slotChecks()){
            checkSlots(c,host,mask);
            if(mask==BodyNetwork.armorBit(EquipmentSlot.HEAD)) photo(c,"armor-helmet-hidden-on-peer");
            fixture.signal("armor-slot-"+mask);
        }
        verify(c,host,guest,true,false,"host-hidden");
        photo(c,"armor-hidden-on-peer");
        fixture.signal("armor-guest-checked-host");
        fixture.await(c,"Owner sampled the one-hidden state before the second edit",mc->fixture.has("armor-host-checked-own"));
        update(c,true);
        verify(c,host,guest,true,true,"both-hidden");
        fixture.signal("armor-guest-hidden");
        fixture.await(c,"Owner respawned with same preference",mc->fixture.has("armor-host-respawned"));
        verify(c,host,guest,true,true,"respawn-hidden");
        fixture.signal("armor-guest-saw-respawn");
        fixture.await(c,"Owner restored its own armor",mc->fixture.has("armor-host-restored"));
        verify(c,host,guest,false,true,"host-restored");
        update(c,false);
        verify(c,host,guest,false,false,"restored");
        fixture.signal("armor-guest-restored");
        fixture.await(c,"Owner finished visibility checks",mc->fixture.has("armor-check-finished"));
        if(net.neoforged.fml.ModList.get().isLoaded("create")) ExternalArmorReview.guest(c,fixture,host);
    }
    private static int[] slotChecks(){
        return new int[]{BodyNetwork.armorBit(EquipmentSlot.HEAD),BodyNetwork.armorBit(EquipmentSlot.CHEST),
                BodyNetwork.armorBit(EquipmentSlot.LEGS),BodyNetwork.armorBit(EquipmentSlot.FEET),
                BodyNetwork.armorBit(EquipmentSlot.HEAD)|BodyNetwork.armorBit(EquipmentSlot.FEET)};
    }
    private static void checkSlots(LegacyClientContext c,String name,int mask){
        c.waitFor(mc->actor(mc,name)!=null && BodyClient.hiddenArmor(actor(mc,name))==mask);
        c.runOnClient(mc->{
            var wearer=actor(mc,name);
            var reference=new net.minecraft.client.player.RemotePlayer(mc.level,
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"VisibleSlots"));
            for(var slot:SLOTS){
                var stack=wearer.getItemBySlot(slot);
                require(stack.is(CollectorArmorTiers.piece(2,slot)),"Actual worn item retained in "+slot);
                if((mask&BodyNetwork.armorBit(slot))==0)reference.setItemSlot(slot,stack.copy());
            }
            int[] expect=armorVertices(mc,reference), seen=armorVertices(mc,wearer);
            require(java.util.Arrays.equals(expect,seen),"Partial armor must match only visible equipment: "+mask+" actual "+
                    java.util.Arrays.toString(seen)+" reference "+java.util.Arrays.toString(expect));
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARMOR_SLOTS_OK mask={} plates={} helmet={}",mask,seen[0],seen[1]);
        });
    }

    private static void hideUsingEditor(LegacyClientContext c){
        c.runOnClient(mc->PacketDistributor.sendToServer(new CollectorEquipmentActionPayload(0)));
        c.waitForScreen(CollectorEquipmentScreen.class);
        c.runOnClient(mc->{
            click(mc,149,74);
            click(mc,320,149);
            click(mc,13+375,14+52);
        });
        c.waitTicks(4);
        var preview=c.computeOnClient(mc->{
            var overlay=((CollectorEquipmentScreen)mc.screen).emotions();
            try{
                var body=overlay.getClass().getDeclaredField("bodyEditor");
                body.setAccessible(true);
                var editor=body.get(overlay);
                var model=editor.getClass().getDeclaredField("preview");
                model.setAccessible(true);
                return (AbstractClientPlayer)model.get(editor);
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
        });
        c.runOnClient(mc->{
            require(ready(preview,true,false),"Editor preview initially wears the owner's full T2 set");
            click(mc,13+310,14+113);
            for(int i=0;i<SLOTS.size();i++){
                click(mc,13+310,14+77+i*23);
                require(BodyClient.hidesArmor(preview,SLOTS.get(i)),"The real editor toggled "+SLOTS.get(i));
            }
            click(mc,13+310,14+174);
            require(BodyClient.hiddenArmor(preview)==0,"Show all restored every slot in preview");
            click(mc,13+310,14+174);
            require(BodyClient.hiddenArmor(preview)==BodyNetwork.HIDE_ARMOR,"Hide all hid every slot in preview");
        });
        c.waitFor(mc->ready(preview,true,true));
        c.runOnClient(mc->{
            int[] layers=armorVertices(mc,preview);
            require(layers[0]==0 && layers[1]==0 && BodyClient.hiddenArmor(mc.player)==0,"Only the draft preview changed before Save");
        });
        c.takeScreenshot("armor-editor-draft");
        c.runOnClient(mc->{
            click(mc,13+403,14+259);
            var overlay=((CollectorEquipmentScreen)mc.screen).emotions();
            require(!overlay.open && overlay.savedNotice(),"Saved through the real modal button");
            mc.player.closeContainer();
        });
        c.waitForScreen(null);
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARMOR_EDITOR_OK actual gear menu, Emotions, Body, Camera, draft visible to owner only, Save");
    }
    private static void click(Minecraft mc,int x,int y){
        var screen=(CollectorEquipmentScreen)mc.screen;
        int width=screen.width,height=screen.height;
        float scale=Math.max(.25f,Math.min(1f,Math.min((width-12f)/500,(height-12f)/308)));
        double mouseX=(Math.round((width/scale-500)/2)+x)*scale;
        double mouseY=(Math.round((height/scale-308)/2)+y)*scale;
        screen.mouseClicked(mouseX,mouseY,0);
        screen.mouseReleased(mouseX,mouseY,0);
    }
    static void photo(LegacyClientContext c,String name){
        boolean hud=c.computeOnClient(mc->mc.options.hideGui);
        c.runOnClient(mc->{mc.options.hideGui=true;mc.getToasts().clear();});
        try {
            c.waitTicks(3);
            c.takeScreenshot(name);
        } finally { c.runOnClient(mc->mc.options.hideGui=hud); }
    }
    private static void update(LegacyClientContext c,boolean hide){
        int flags=hide ? BodyNetwork.HIDE_ARMOR | (1<<29) : BodyNetwork.ALL;
        c.runOnClient(mc->PacketDistributor.sendToServer(new BodyNetwork.Update(flags)));
    }
    private static void equip(ServerPlayer entity,boolean collector){
        for(int i=0;i<SLOTS.size();i++){
            var slot=SLOTS.get(i);
            entity.setItemSlot(slot,new ItemStack(collector?CollectorArmorTiers.piece(2,slot):DIAMOND[i]));
        }
    }
    private static AbstractClientPlayer actor(Minecraft mc,String name){
        return mc.level.players().stream().filter(p->p.getScoreboardName().equals(name)).findFirst().orElse(null);
    }
    private static boolean ready(AbstractClientPlayer actor,boolean collector,boolean hidden){
        if(actor==null || BodyClient.hiddenArmor(actor)!=(hidden?BodyNetwork.HIDE_ARMOR:0))return false;
        for(int i=0;i<SLOTS.size();i++){
            var slot=SLOTS.get(i);
            if(!actor.getItemBySlot(slot).is(collector?CollectorArmorTiers.piece(2,slot):DIAMOND[i]))return false;
        }
        return true;
    }
    private static void verify(LegacyClientContext c,String owner,String peer,boolean hideOwner,boolean hidePeer,String stage){
        c.waitFor(mc->ready(actor(mc,owner),true,hideOwner)&&ready(actor(mc,peer),false,hidePeer));
        c.runOnClient(mc->{
            var collector=armorVertices(mc,actor(mc,owner));
            var diamond=armorVertices(mc,actor(mc,peer));
            require(hideOwner?collector[0]==0 && collector[1]==0:collector[0]>0 && collector[1]>0,"Collector plate and special helmet "+stage);
            require(hidePeer?diamond[0]==0:diamond[0]>0,"Diamond armor "+stage);
            require(diamond[1]==0,"Vanilla helmet never uses the Collector helmet layer");
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARMOR_DRAWN {} collector={} helmet={} diamond={}",stage,collector[0],collector[1],diamond[0]);
        });
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private static int[] armorVertices(Minecraft mc,AbstractClientPlayer actor){
        var renderer=(PlayerRenderer)mc.getEntityRenderDispatcher().getRenderer(actor);
        try {
            var field=LivingEntityRenderer.class.getDeclaredField("layers");
            field.setAccessible(true);
            int[] count={0,0};
            for(var object:(List<?>)field.get(renderer)){
                int index=object instanceof HumanoidArmorLayer?0:object instanceof CollectorHelmetHeadLayer?1:-1;
                if(index<0)continue;
                var counter=new Count();
                ((RenderLayer)object).render(new PoseStack(),type->counter,15728880,actor,0,0,.5F,actor.tickCount,0,0);
                count[index]+=counter.vertices;
            }
            return count;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static final class Count implements VertexConsumer {
        int vertices;
        public VertexConsumer addVertex(float x,float y,float z){vertices++;return this;}
        public VertexConsumer setColor(int r,int g,int b,int a){return this;}
        public VertexConsumer setUv(float u,float v){return this;}
        public VertexConsumer setUv1(int u,int v){return this;}
        public VertexConsumer setUv2(int u,int v){return this;}
        public VertexConsumer setNormal(float x,float y,float z){return this;}
    }
    private static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private ArmorVisibilityReview(){}
}
