package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import org.lwjgl.glfw.GLFW;
import java.util.*;

/** Real native screens, network buttons, physical mouse clicks, storage and module panels. */
public final class ResonanceClientTest implements LegacyClientContext.Fixture {
    static final EquipmentSlot[] ARMOR={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    static final BlockPos CENTER=new BlockPos(0,100,0),LINK=CENTER.north();
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static Object field(Object object,String name){for(Class<?> type=object.getClass();type!=null;type=type.getSuperclass())try{var f=type.getDeclaredField(name);f.setAccessible(true);return f.get(object);}catch(NoSuchFieldException ignored){}catch(ReflectiveOperationException e){throw new AssertionError(e);}throw new AssertionError(name);}
    static float scale(Object s){return (float)field(s,s instanceof CollectorLinkScreen?"uiScale":"scale");}
    static void point(LegacyClientContext c,int x,int y){var xy=c.computeOnClient(mc->{var s=mc.screen;float scale=scale(s);return new double[]{((int)field(s,"leftPos")+x)*scale*mc.getWindow().getGuiScale(),((int)field(s,"topPos")+y)*scale*mc.getWindow().getGuiScale()};});c.getInput().setCursorPos(xy[0],xy[1]);c.waitTick();}
    static void click(LegacyClientContext c,int x,int y){point(c,x,y);c.getInput().pressMouse(0);c.waitTicks(3);}
    static void capture(LegacyClientContext c,String name){c.getInput().setCursorPos(0,0);c.runOnClient(mc->mc.getToasts().clear());c.waitTicks(3);c.takeScreenshot(name);}
    static void movie(LegacyClientContext c,int start){for(int i=start;i<start+48;i++){c.waitTick();c.takeScreenshot(String.format("resonance-demo-%03d",i));}}
    static void close(LegacyClientContext c,LegacyClientContext.World w){w.getServer().runOnServer(server->server.getPlayerList().getPlayers().getFirst().closeContainer());c.waitForScreen(null);}
    static void armor(LegacyClientContext c,LegacyClientContext.World w,int tier){w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();for(var slot:ARMOR)p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(tier,slot)));p.inventoryMenu.broadcastChanges();});c.waitTicks(6);}
    static void equipment(LegacyClientContext c,LegacyClientContext.World w){w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.openMenu(new SimpleMenuProvider((id,inv,owner)->new CollectorEquipmentMenu(id,inv),Component.literal("Equipment")));});c.waitForScreen(CollectorEquipmentScreen.class);c.waitTicks(7);}
    static void viewport(LegacyClientContext c,int width,int height,int gui){c.getInput().resizeWindow(width,height);c.runOnClient(mc->{mc.options.guiScale().set(gui);mc.resizeDisplay();});c.waitTicks(5);}
    static void fits(LegacyClientContext c,int w,int h){c.runOnClient(mc->{var s=mc.screen;float v=scale(s);int x=(int)field(s,"leftPos"),y=(int)field(s,"topPos");check(x*v>=0&&y*v>=0&&(x+w)*v<=s.width&&(y+h)*v<=s.height,"Scaled resonance screen escapes viewport");});}
    static void slots(LegacyClientContext c){
        int size=c.computeOnClient(mc->((AbstractContainerScreen<?>)mc.screen).getMenu().slots.size());
        for(int i=0;i<size;i++){
            final int id=i;var xy=c.computeOnClient(mc->{var s=((AbstractContainerScreen<?>)mc.screen).getMenu().getSlot(id);return s.isActive()?new int[]{s.x+8,s.y+8}:null;});if(xy==null)continue;
            boolean hit=false;
            for(int frame=0;frame<12;frame++){
                // A real OS mouse move can arrive between synthetic input and the next render.
                // Reassert the same drawn center; keep the native hover assertion strict.
                point(c,xy[0],xy[1]);hit=c.computeOnClient(mc->field(mc.screen,"hoveredSlot")==((AbstractContainerScreen<?>)mc.screen).getMenu().getSlot(id));if(hit)break;
            }
            if(!hit)c.takeScreenshot("resonance-failure-slot-"+id);
            check(hit,"Native slot hover differs from drawn slot "+id+" on "+c.computeOnClient(mc->mc.screen.getClass().getSimpleName()+" mouse="+mc.mouseHandler.xpos()+","+mc.mouseHandler.ypos()+" hovered="+field(mc.screen,"hoveredSlot")));
        }
    }
    static void setupStorage(LegacyClientContext c,LegacyClientContext.World w){
        w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();var level=p.serverLevel();p.setNoGravity(true);p.teleportTo(.5,100,-3.5);
            for(int x=-4;x<=4;x++)for(int z=-7;z<=-3;z++)level.setBlock(new BlockPos(x,99,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),3);
            for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++)level.setBlock(CENTER.offset(x,y,z),MDKCosmetic.COLLECTOR_CASING.get().defaultBlockState(),3);
            level.setBlock(CENTER,MDKCosmetic.COLLECTOR_SOUL_STORAGE.get().defaultBlockState(),3);level.setBlock(LINK,MDKCosmetic.COLLECTOR_LINK.get().defaultBlockState().setValue(CollectorLinkBlock.FACING,Direction.NORTH),3);
            for(int x=-2;x<=2;x++)for(int y=-2;y<=2;y++)for(int z=-2;z<=2;z++){
                var pos=CENTER.offset(x,y,z);
                if(x==0&&y==-2&&z==0)level.setBlock(pos,MDKCosmetic.COLLECTOR_MEMORY_CORE.get().defaultBlockState(),3);
                else if(CollectorMemoryStructure.isCasing(x,y,z))level.setBlock(pos,MDKCosmetic.COLLECTOR_MEMORY_CASING.get().defaultBlockState(),3);
                else if(CollectorMemoryStructure.isOpenSpace(x,y,z))level.setBlock(pos,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),3);
            }
            var core=(CollectorMemoryCoreBlockEntity)level.getBlockEntity(CENTER.below(2));core.deposit(new ItemStack(Items.DIAMOND,128));int count=0;
            for(var item:BuiltInRegistries.ITEM){if(item==Items.AIR||item==Items.DIAMOND)continue;core.deposit(new ItemStack(item,Math.min(32,item.getDefaultMaxStackSize())));if(++count>=70)break;}
        });c.waitTicks(40);
        w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.teleportTo(.5,100,-3.5);p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);});
    }
    @Override public void runTest(LegacyClientContext c){
        try(var w=c.worldBuilder().create()){
            viewport(c,1280,720,3);c.runOnClient(mc->{mc.options.languageCode="en_us";mc.getLanguageManager().setSelected("en_us");mc.reloadResourcePacks();});c.waitFor(mc->mc.getOverlay()==null);c.waitTicks(20);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.setGameMode(GameType.CREATIVE);p.setInvulnerable(true);for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.DIAMOND,16+i));p.inventoryMenu.broadcastChanges();});
            c.runOnClient(mc->{
                check(CollectorEquipmentKeys.EQUIPMENT.getDefaultKey().getValue()==GLFW.GLFW_KEY_C&&CollectorEquipmentKeys.EQUIPMENT.matches(GLFW.GLFW_KEY_C,0)&&!CollectorEquipmentKeys.EQUIPMENT.matches(GLFW.GLFW_KEY_V,0),"C must replace the legacy V binding");
                try{var text=java.nio.file.Files.readString(mc.gameDirectory.toPath().resolve("config/mdkcosmetic-keymap-v2.properties"));check(text.contains("previous_binding=key.keyboard.v"),"Fixture must actually upgrade a saved old V binding");}catch(java.io.IOException e){throw new AssertionError(e);}
            });
            armor(c,w,2);c.runOnClient(mc->KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_V)));c.waitTicks(4);c.runOnClient(mc->check(mc.screen==null,"V must no longer open equipment"));
            c.runOnClient(mc->KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_C)));c.waitForScreen(CollectorEquipmentScreen.class);c.waitTicks(7);
            click(c,300,225);
            w.getServer().runOnServer(server->{
                var player=server.getPlayerList().getPlayers().getFirst();
                check(PedestalSkills.level(player.getItemBySlot(EquipmentSlot.HEAD),PedestalSkills.Skill.FEAR)==0,
                        "Equipment screen cannot unlock a pedestal skill");
            });capture(c,"resonance-t2-pedestal-skills");movie(c,0);close(c,w);
            armor(c,w,1);equipment(c,w);capture(c,"resonance-t1-cyan");close(c,w);
            armor(c,w,2);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.setItemSlot(EquipmentSlot.LEGS,new ItemStack(MDKCosmetic.SHARD_GUARD_LEGGINGS.get()));var boots=new ItemStack(Items.DIAMOND_BOOTS);boots.set(DataComponents.CUSTOM_NAME,Component.literal("Solar Boots").withStyle(ChatFormatting.GOLD));p.setItemSlot(EquipmentSlot.FEET,boots);p.inventoryMenu.broadcastChanges();});c.waitTicks(5);equipment(c,w);
            c.runOnClient(mc->{var s=(CollectorEquipmentScreen)mc.screen;var theme=s.resonanceTheme();int purple=EquipmentResonanceTheme.displayNameColor(mc.player.getItemBySlot(EquipmentSlot.HEAD));check(theme.colorCount()==3&&Math.abs(theme.weight(purple)-.5)<1e-9&&theme.dominantColor()==purple,"Two purple pieces must get half the mixed gradient, with each minority receiving one quarter");check(Math.abs(theme.weight(ChatFormatting.GOLD.getColor())-.25)<1e-9,"A custom colored ordinary item must contribute its visible name color");});
            for(int[] v:new int[][]{{854,480,2},{1920,1080,4},{1280,720,3}}){viewport(c,v[0],v[1],v[2]);fits(c,500,308);slots(c);}
            capture(c,"resonance-mixed-purple-majority");movie(c,48);click(c,442,74);capture(c,"resonance-ordinary-boots");
            click(c,300,165);w.getServer().runOnServer(server->check(!CollectorEquipmentData.flag(server.getPlayerList().getPlayers().getFirst(),"NoFall"),"An unsupported gray tab must not expose a working tier toggle"));close(c,w);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();var fox=new ItemStack(Items.TURTLE_HELMET);fox.set(DataComponents.CUSTOM_NAME,Component.literal("Ember Turtle Helmet").withStyle(style->style.withColor(0xEF8B3F)));p.setItemSlot(EquipmentSlot.HEAD,fox);p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));p.inventoryMenu.broadcastChanges();});c.waitTicks(5);equipment(c,w);click(c,290,74);
            c.runOnClient(mc->{var s=(CollectorEquipmentScreen)mc.screen;check(s.getMenu().tier(EquipmentSlot.HEAD)==0&&s.getMenu().armorStack(EquipmentSlot.HEAD).is(Items.TURTLE_HELMET),"Untiered helmet must appear without tier powers");check(Math.abs(s.resonanceTheme().weight(0xEF8B3F)-.25)<1e-9&&Math.abs(s.resonanceTheme().weight(0xFFFFFF)-.25)<1e-9,"Nested custom RGB and vanilla white names both participate in the gradient");});capture(c,"resonance-untiered-and-vanilla");close(c,w);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();var bag=new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get());List<ItemStack> contents=new ArrayList<>();for(int i=0;i<45;i++)contents.add(new ItemStack(i%2==0?Items.AMETHYST_SHARD:Items.DIAMOND,8+i));CollectorBackpackData.saveItems(bag,contents,p.registryAccess());CollectorBackpackData.saveUpgradeItems(bag,List.of(new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_MAGNET.get()),new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_CRAFTING.get()),new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_FURNACE.get()),new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_TOTEM.get()),new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_DEATH_VAULT.get())),p.registryAccess());CollectorEquipmentData.setBackpack(p,bag);p.openMenu(new SimpleMenuProvider((id,inv,owner)->new CollectorBackpackMenu(id,inv,true),Component.literal("Backpack")));});c.waitForScreen(CollectorBackpackScreen.class);c.waitTicks(7);
            for(int[] v:new int[][]{{854,480,2},{1280,720,3}}){viewport(c,v[0],v[1],v[2]);fits(c,442,234);slots(c);}
            click(c,222,42);slots(c);capture(c,"resonance-backpack-magnet");movie(c,96);
            click(c,222,64);slots(c);capture(c,"resonance-backpack-crafting");click(c,222,86);slots(c);capture(c,"resonance-backpack-furnace");
            click(c,16,42);c.runOnClient(mc->check(!mc.player.containerMenu.getCarried().isEmpty(),"Backpack native pickup"));c.waitTicks(8);click(c,16,42);c.runOnClient(mc->check(mc.player.containerMenu.getCarried().isEmpty(),"Backpack native return"));close(c,w);
            setupStorage(c,w);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();var core=(CollectorMemoryCoreBlockEntity)p.serverLevel().getBlockEntity(CENTER.below(2));var bag=CollectorEquipmentData.backpack(p).copy();CollectorBackpackData.link(bag,core,p.serverLevel());CollectorEquipmentData.setBackpack(p,bag);p.openMenu(new SimpleMenuProvider((id,inv,owner)->new CollectorBackpackMenu(id,inv,true),Component.literal("Memory terminal")));});c.waitForScreen(CollectorBackpackScreen.class);c.waitTicks(8);
            c.runOnClient(mc->check(((CollectorBackpackScreen)mc.screen).getMenu().isRemote(),"Linked backpack must use real memory"));slots(c);capture(c,"resonance-backpack-memory");movie(c,144);close(c,w);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();var link=(CollectorLinkBlockEntity)p.serverLevel().getBlockEntity(LINK);p.openMenu(new SimpleMenuProvider((id,inv,owner)->new CollectorMemoryMenu(id,inv,link.memoryCore(),link),Component.literal("Collector Memory")));});c.waitForScreen(CollectorMemoryScreen.class);c.waitTicks(7);
            for(int[] v:new int[][]{{854,480,2},{1280,720,3}}){viewport(c,v[0],v[1],v[2]);fits(c,176,208);slots(c);}
            click(c,154,95);c.runOnClient(mc->check(((CollectorMemoryScreen)mc.screen).getMenu().getPage()==1,"Native memory next page"));click(c,21,95);c.runOnClient(mc->check(((CollectorMemoryScreen)mc.screen).getMenu().getPage()==0,"Native memory previous page"));capture(c,"resonance-memory-pages");movie(c,192);close(c,w);
            w.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.teleportTo(.5,100,-3.5);p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);p.openMenu((CollectorLinkBlockEntity)p.serverLevel().getBlockEntity(LINK));});c.waitForScreen(CollectorLinkScreen.class);c.waitTicks(8);fits(c,606,308);slots(c);capture(c,"resonance-multiblock-storage");movie(c,240);close(c,w);
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_RESONANCE_CLIENT_OK: legacy V migrated to C; English fear spacing and clicks; weighted RGB/custom/vanilla colors; disabled ordinary armor; animated backpack modules and both storage screens; native slots and pagination verified");
        }
    }
}
