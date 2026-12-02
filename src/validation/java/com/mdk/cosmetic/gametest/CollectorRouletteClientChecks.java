package com.mdk.cosmetic.gametest;
import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.lang.reflect.Field;

/** Real input and network checks, exercised on the assembled second-tier machine. */
public final class CollectorRouletteClientChecks {
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 private static Object field(Object o,String n){for(Class<?> c=o.getClass();c!=null;c=c.getSuperclass())try{Field f=c.getDeclaredField(n);f.setAccessible(true);return f.get(o);}catch(NoSuchFieldException e){}catch(Exception e){throw new AssertionError(e);}throw new AssertionError(n);}
 private static CollectorRouletteOverlay overlay(net.minecraft.client.Minecraft mc){return ((CollectorLinkScreen)mc.screen).roulette();}
 private static void click(LegacyClientContext c,int x,int y){
  var p=c.computeOnClient(mc->{var s=(CollectorLinkScreen)mc.screen;float scale=(float)field(s,"uiScale");return new double[]{((int)field(s,"leftPos")+x)*scale*mc.getWindow().getGuiScale(),((int)field(s,"topPos")+y)*scale*mc.getWindow().getGuiScale()};});
  c.getInput().setCursorPos(p[0],p[1]);c.waitTick();c.getInput().pressMouse(0);c.waitTicks(3);
 }
 private static void capture(LegacyClientContext c,String name){c.runOnClient(mc->mc.getToasts().clear());c.getInput().setCursorPos(0,0);c.waitTicks(2);c.takeScreenshot(name);}
 private static CollectorMemoryCoreBlockEntity core(net.minecraft.server.level.ServerPlayer p){return (CollectorMemoryCoreBlockEntity)p.serverLevel().getBlockEntity(new BlockPos(0,98,0));}
 public static void run(LegacyClientContext c,LegacyClientContext.World world){
  world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.getInventory().setItem(0,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),20));check(core(p).rouletteCoins()==0,"Start with coins only in the player inventory");});
  click(c,150,172);c.waitFor(mc->overlay(mc).isOpen()&&!(boolean)field(overlay(mc),"pending"));
  click(c,124,243);c.runOnClient(mc->{check(((Component)field(overlay(mc),"message")).getString().toLowerCase().contains("хранилище"),"Missing storage-only coin warning");});
  click(c,69,281);c.runOnClient(mc->check(((CollectorLinkScreen)mc.screen).getMenu().getCarried().isEmpty(),"Modal clicks must not reach the underlying inventory"));
  world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();check(p.getInventory().getItem(0).getCount()==20&&core(p).rouletteBalance(p.getUUID()).total()==0,"An unsuccessful purchase must not touch player coins");core(p).deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),11));});
  c.waitFor(mc->(long)field(overlay(mc),"coins")==11);click(c,243,243);c.waitFor(mc->overlay(mc).boosted()==10);click(c,124,243);c.waitFor(mc->overlay(mc).regular()==1);
  c.runOnClient(mc->check(!overlay(mc).animating(),"Buying credits must not start a spin"));
  int[][] windows={{854,480,2},{1280,720,3},{1920,1080,4},{854,480,1}};
  for(int[] window:windows){
   c.getInput().resizeWindow(window[0],window[1]);c.runOnClient(mc->{mc.options.guiScale().set(window[2]);mc.resizeDisplay();});c.waitTicks(5);
   c.runOnClient(mc->{var s=(CollectorLinkScreen)mc.screen;float scale=(float)field(s,"uiScale");int l=(int)field(s,"leftPos"),t=(int)field(s,"topPos");check((l+53)*scale>=0&&(l+553)*scale<=s.width&&(t+33)*scale>=0&&(t+275)*scale<=s.height,"Roulette panel escaped the viewport");check(overlay(mc).regular()==1&&overlay(mc).boosted()==10,"Resizing must retain purchased credits");});
   capture(c,"roulette-modal-"+window[0]+"-scale"+window[2]);
  }
  click(c,484,51);capture(c,"roulette-odds");click(c,484,51);
  c.runOnClient(mc->mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE,0,0));c.runOnClient(mc->check(mc.screen instanceof CollectorLinkScreen&&!overlay(mc).isOpen(),"Escape must close only the modal"));
  world.getServer().runOnServer(server->server.getPlayerList().getPlayers().getFirst().closeContainer());c.waitForScreen(null);
  world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.openMenu((CollectorLinkBlockEntity)p.serverLevel().getBlockEntity(new BlockPos(0,100,-1)));});c.waitForScreen(CollectorLinkScreen.class);c.waitTicks(4);
  click(c,150,172);c.waitFor(mc->overlay(mc).regular()==1&&overlay(mc).boosted()==10);capture(c,"roulette-saved-credits");
  click(c,362,243);c.waitFor(mc->overlay(mc).animating());c.waitTicks(7);capture(c,"roulette-spinning");
  c.waitFor(mc->overlay(mc).revealed()==1&&!overlay(mc).animating());capture(c,"roulette-one-result");
  world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();check(core(p).rouletteBalance(p.getUUID()).total()==10,"A single spin must consume exactly one credit");});
  click(c,481,243);c.waitFor(mc->overlay(mc).animating()&&overlay(mc).regular()+overlay(mc).boosted()==0);c.waitTicks(10);
  c.runOnClient(mc->mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE,0,0));c.waitTicks(2);c.runOnClient(mc->check(overlay(mc).revealed()==10&&!overlay(mc).animating(),"Skip must reveal all ten already awarded prizes"));capture(c,"roulette-ten-results");
  c.runOnClient(mc->mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE,0,0));
  world.getServer().runOnServer(server->{
   var p=server.getPlayerList().getPlayers().getFirst();var core=core(p);core.deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),3));var menu=(CollectorLinkMenu)p.containerMenu;
   menu.rouletteAction(p,100_000,CollectorRoulette.BUY_ONE);menu.rouletteAction(p,100_000,CollectorRoulette.BUY_ONE);
   check(core.rouletteCoins()==2&&core.rouletteBalance(p.getUUID()).total()==1,"Replayed network requests must not charge twice");
  });
  c.runOnClient(mc->{var menu=((CollectorLinkScreen)mc.screen).getMenu();net.neoforged.neoforge.network.PacketDistributor.sendToServer(new CollectorRouletteActionPayload(menu.containerId+1,200_000,CollectorRoulette.BUY_ONE));});c.waitTicks(8);
  world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();check(core(p).rouletteCoins()==2&&core(p).rouletteBalance(p.getUUID()).total()==1,"A packet for another menu must be rejected");});
  // Deterministic visual coverage uses the same real server transaction, with a known RNG seed.
  world.getServer().runOnServer(server->server.getPlayerList().getPlayers().getFirst().closeContainer());c.waitForScreen(null);
  world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.openMenu((CollectorLinkBlockEntity)p.serverLevel().getBlockEntity(new BlockPos(0,100,-1)));});c.waitForScreen(CollectorLinkScreen.class);c.waitTicks(4);
  c.getInput().resizeWindow(1280,720);c.runOnClient(mc->{mc.options.guiScale().set(2);mc.resizeDisplay();});c.waitTicks(5);
  click(c,150,172);c.waitFor(mc->overlay(mc).regular()==1&&!(boolean)field(overlay(mc),"pending"));
  int request=c.computeOnClient(mc->(int)field(overlay(mc),"waitingId"));c.waitTicks(22);
  world.getServer().runOnServer(server->{
   var p=server.getPlayerList().getPlayers().getFirst();long seed=1;
   for(;seed<100_000;seed++){var prize=CollectorRoulette.roll(net.minecraft.util.RandomSource.create(seed),1,0).getFirst();if(prize.multiplier()==2&&CollectorOffers.id(prize.offer()).equals("productivity_orb"))break;}
   check(seed<100_000,"Find a seeded double-orb draw for visual coverage");
   var roll=core(p).spinRoulette(p.getUUID(),1,net.minecraft.util.RandomSource.create(seed));check(roll.status()==0&&roll.prizes().getFirst().multiplier()==2,"Visual fixture must award a real double prize into storage");
   var balance=core(p).rouletteBalance(p.getUUID());net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p,new CollectorRouletteStatePayload(p.containerMenu.containerId,request,0,balance.regular(),balance.boosted(),core(p).rouletteCoins(),roll.prizes()));
  });
  c.waitFor(mc->overlay(mc).animating());
  for(int frame=0;frame<125;frame++){c.takeScreenshot(String.format(java.util.Locale.ROOT,"roulette-demo-%03d",frame));c.waitTick();}
  c.waitFor(mc->overlay(mc).revealed()==1&&!overlay(mc).animating());capture(c,"roulette-double-result");
  c.runOnClient(mc->mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE,0,0));
  org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ROULETTE_CLIENT_OK: modal input/blur, four GUI scales, storage-only payment, saved credits, single/bulk animation and replay rejection");
 }
}
