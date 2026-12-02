package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.CollectorEquipmentScreen;
import com.mdk.cosmetic.client.CollectorEquipmentVisuals;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import org.slf4j.LoggerFactory;

final class BackpackSkins38 {
    private static final BlockPos CENTER = new BlockPos(138,98,136);

    static void host(LegacyClientContext c, LegacyClientContext.Server server, LanClientFixture sync) {
        server.runOnServer(mc -> {
            var player=mc.getPlayerList().getPlayerByName(sync.read("host"));
            var level=mc.overworld();
            MachineGameTests.build(level,CENTER,true);
            // Locate the shoot on the native flat world's ground, beyond the memory structure.
            int x=154, z=101;
            int floor=level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR,x,z);
            for (var at:BlockPos.betweenClosed(new BlockPos(x-8,floor-1,z-9),new BlockPos(x+8,floor+3,z+5)))
                level.setBlock(at,at.getY()==floor-1?Blocks.SMOOTH_STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),3);
            for (var p : mc.getPlayerList().getPlayers()) {
                p.closeContainer(); p.setGameMode(GameType.SURVIVAL);
                p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO); p.fallDistance=0;
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,ItemStack.EMPTY);
                p.connection.teleport(x+.5,floor,z+(p==player?.5:-2.6),0,p==player?0:12);
            }
            var core=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(CENTER.below(2));
            core.access().placedBy(player);
            var bag=new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get());
            CollectorBackpackData.link(bag,core,level);
            CollectorEquipmentData.setBackpack(player,bag);
            CollectorEquipmentData.flag(player,"RocketSkinUnlocked",false);
            CollectorEquipmentData.flag(player,"RetroSkinUnlocked",false);
            CollectorEquipmentData.set(player,"BackpackSkin",3);
            CollectorEquipmentData.syncVisual(player);
            for (var slot : java.util.List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET))
                player.setItemSlot(slot,ItemStack.EMPTY);
            var dye=new ItemStack(net.minecraft.world.item.Items.LEATHER_CHESTPLATE);
            dye.set(net.minecraft.core.component.DataComponents.DYED_COLOR,new net.minecraft.world.item.component.DyedItemColor(0x159eb6,false));
            player.setItemSlot(EquipmentSlot.CHEST,dye);
            player.openMenu(new SimpleMenuProvider((id,inv,p)->new CollectorEquipmentMenu(id,inv),Component.literal("Equipment")));
        });
        c.waitForScreen(CollectorEquipmentScreen.class);
        DevicesClientChecks.click(c,131,179);
        DevicesClientChecks.click(c,220,110); // Fireworks, insufficient balance.
        c.waitFor(mc -> ((CollectorEquipmentScreen)mc.screen).getMenu().backpackSkinError()==1);
        c.runOnClient(mc -> mc.getToasts().clear());
        c.waitTicks(3);
        c.takeScreenshot("pack38-wardrobe");
        server.runOnServer(mc -> {
            var p=mc.getPlayerList().getPlayerByName(sync.read("host"));
            var core=(CollectorMemoryCoreBlockEntity)p.serverLevel().getBlockEntity(CENTER.below(2));
            core.deposit(new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));
            core.deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),32));
            for(int id : new int[]{6,7,8}){
                var adv=mc.getAdvancements().get(ResourceLocation.fromNamespaceAndPath("mdkcosmetic",CollectorBackpackSkins.advancement(id)));
                if(adv==null) throw new AssertionError("Missing unlock "+id);
                for(var key:adv.value().criteria().keySet()) p.getAdvancements().revoke(adv,key);
                if(CollectorBackpackSkins.select(p,id)) throw new AssertionError("Locked skin was selectable "+id);
            }
        });
        for(int row=0;row<CollectorBackpackSkins.STYLES.size();row++){
            int id=CollectorBackpackSkins.STYLES.get(row);
            if(id>=6) server.runOnServer(mc -> {
                var p=mc.getPlayerList().getPlayerByName(sync.read("host"));
                var a=mc.getAdvancements().get(ResourceLocation.fromNamespaceAndPath("mdkcosmetic",CollectorBackpackSkins.advancement(id)));
                for(var key:a.value().criteria().keySet())p.getAdvancements().award(a,key);
            });
            DevicesClientChecks.click(c,220,80+28*row);
            c.waitFor(mc -> ((CollectorEquipmentScreen)mc.screen).getMenu().backpackSkin()==id);
            sync.signal("pack38-"+id);
            sync.await(c,"Peer rendered pack "+id,mc -> sync.has("pack38-viewed-"+id));
        }
        server.runOnServer(mc -> {
            var p=mc.getPlayerList().getPlayerByName(sync.read("host"));
            var core=(CollectorMemoryCoreBlockEntity)p.serverLevel().getBlockEntity(CENTER.below(2));
            if(core.types()!=0 || !CollectorBackpackSkins.select(p,4) || !CollectorBackpackSkins.select(p,5))
                throw new AssertionError("Prices or permanent unlocks did not match");
        });
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_PACK38 purchase=2 legendary=3 oldTierMigrated=true peerModels=6");
    }

    static void guest(LegacyClientContext c,LanClientFixture sync){
        java.util.Set<Object> models=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for(int id:CollectorBackpackSkins.STYLES){
            sync.await(c,"Host selected "+id, mc -> sync.has("pack38-"+id) && mc.level!=null);
            c.runOnClient(mc -> {mc.setScreen(null);mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;});
            c.waitFor(mc -> {
                var info=mc.getConnection().getPlayerInfo(sync.read("host"));
                return info!=null && mc.level.getPlayerByUUID(info.getProfile().getId())!=null
                        && CollectorEquipmentVisuals.get(info.getProfile().getId())!=0
                        && CollectorEquipmentVisuals.skin(info.getProfile().getId())==id;
            });
            c.runOnClient(mc -> {
                var owner=mc.level.getPlayerByUUID(mc.getConnection().getPlayerInfo(sync.read("host")).getProfile().getId());
                var item=new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_BASIC.get());
                var model=mc.getItemRenderer().getModel(item,mc.level,owner,0);
                if(id==1 && (mc.getItemColors().getColor(item,0)&0xffffff)!=0x159eb6)
                    throw new AssertionError("Remote tactical accents did not follow the wearer's dye");
                if(!models.add(model) || model==mc.getModelManager().getMissingModel()) throw new AssertionError("Duplicate/missing geometry "+id);
                var quads=model.getQuads(null,null,net.minecraft.util.RandomSource.create());
                if(quads.size()<100)throw new AssertionError("Missing layered mesh: "+id+" quads="+quads.size());
                mc.getToasts().clear();
            });
            c.waitTicks(3);
            c.takeScreenshot("pack38-peer-"+id);
            sync.signal("pack38-viewed-"+id);
        }
        c.runOnClient(mc -> mc.options.hideGui=false);
    }
}
