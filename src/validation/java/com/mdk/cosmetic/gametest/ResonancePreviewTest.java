package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import java.util.*;
import static com.mdk.cosmetic.gametest.ResonanceClientTest.*;

/** Presentation only: use actual unrenamed T1/T2 pieces, with no synthetic gold-name samples. */
public final class ResonancePreviewTest implements LegacyClientContext.Fixture {
    @Override public void runTest(LegacyClientContext c){
        try(var w=c.worldBuilder().create()){
            viewport(c,1280,720,3);c.runOnClient(mc->{mc.options.languageCode="en_us";mc.getLanguageManager().setSelected("en_us");mc.reloadResourcePacks();});c.waitFor(mc->mc.getOverlay()==null);c.waitTicks(20);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.setGameMode(GameType.CREATIVE);p.setInvulnerable(true);CollectorEquipmentData.set(p,"FearMode",0);for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(i%2==0?Items.DIAMOND:Items.AMETHYST_SHARD,16+i));p.inventoryMenu.broadcastChanges();});
            armor(c,w,2);equipment(c,w);capture(c,"resonance-t2-fear-gap");movie(c,0);close(c,w);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.setItemSlot(EquipmentSlot.LEGS,new ItemStack(MDKCosmetic.SHARD_GUARD_LEGGINGS.get()));p.setItemSlot(EquipmentSlot.FEET,new ItemStack(MDKCosmetic.SHARD_GUARD_BOOTS.get()));p.inventoryMenu.broadcastChanges();});c.waitTicks(6);equipment(c,w);capture(c,"resonance-mixed-tier-preview");movie(c,48);close(c,w);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET));p.inventoryMenu.broadcastChanges();});c.waitTicks(6);equipment(c,w);click(c,290,74);capture(c,"resonance-vanilla-helmet-disabled");close(c,w);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(MDKCosmetic.COLLECTOR_HELMET.get()));p.inventoryMenu.broadcastChanges();var bag=new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get());List<ItemStack> contents=new ArrayList<>();for(int i=0;i<45;i++)contents.add(new ItemStack(i%2==0?Items.AMETHYST_SHARD:Items.DIAMOND,8+i));CollectorBackpackData.saveItems(bag,contents,p.registryAccess());CollectorBackpackData.saveUpgradeItems(bag,List.of(new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_MAGNET.get()),new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_CRAFTING.get()),new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_FURNACE.get()),new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_TOTEM.get()),new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_DEATH_VAULT.get())),p.registryAccess());CollectorEquipmentData.setBackpack(p,bag);p.openMenu(new SimpleMenuProvider((id,inv,owner)->new CollectorBackpackMenu(id,inv,true),Component.literal("Backpack")));});c.waitForScreen(CollectorBackpackScreen.class);c.waitTicks(8);
            click(c,222,42);capture(c,"resonance-backpack-magnet");movie(c,96);click(c,222,64);capture(c,"resonance-backpack-crafting");click(c,222,86);capture(c,"resonance-backpack-furnace");close(c,w);
            setupStorage(c,w);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();var core=(CollectorMemoryCoreBlockEntity)p.serverLevel().getBlockEntity(CENTER.below(2));var bag=CollectorEquipmentData.backpack(p).copy();CollectorBackpackData.link(bag,core,p.serverLevel());CollectorEquipmentData.setBackpack(p,bag);p.openMenu(new SimpleMenuProvider((id,inv,owner)->new CollectorBackpackMenu(id,inv,true),Component.literal("Memory terminal")));});c.waitForScreen(CollectorBackpackScreen.class);c.waitTicks(8);capture(c,"resonance-backpack-memory");movie(c,144);close(c,w);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();var link=(CollectorLinkBlockEntity)p.serverLevel().getBlockEntity(LINK);p.openMenu(new SimpleMenuProvider((id,inv,owner)->new CollectorMemoryMenu(id,inv,link.memoryCore(),link),Component.literal("Collector Memory")));});c.waitForScreen(CollectorMemoryScreen.class);c.waitTicks(8);capture(c,"resonance-memory-pages");movie(c,192);close(c,w);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.teleportTo(.5,100,-3.5);p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);p.openMenu((CollectorLinkBlockEntity)p.serverLevel().getBlockEntity(LINK));});c.waitForScreen(CollectorLinkScreen.class);c.waitTicks(8);capture(c,"resonance-multiblock-storage");movie(c,240);close(c,w);
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_RESONANCE_PREVIEW_OK: actual unrenamed T1/T2 pieces; purple/cyan equipment, backpack and memory preview captured without synthetic gold names");
        }
    }
}
