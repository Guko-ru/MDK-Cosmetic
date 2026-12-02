package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.client.EssenceWorktableScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.*;
import java.lang.reflect.Field;

/** Real native clicks and synchronized inventories at both common and compact GUI sizes. */
public final class ExtractorClientChecks {
    private static final BlockPos POS=new BlockPos(18,100,0);
    private static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    private static int field(Object target,String name){for(Class<?> c=target.getClass();c!=null;c=c.getSuperclass())try{Field f=c.getDeclaredField(name);f.setAccessible(true);return f.getInt(target);}catch(NoSuchFieldException ignored){}catch(ReflectiveOperationException e){throw new AssertionError(e);}throw new AssertionError(name);}
    private static void click(LegacyClientContext c,int slot){
        double[] xy=c.computeOnClient(mc->{var s=(EssenceWorktableScreen)mc.screen;var cell=s.getMenu().getSlot(slot);double scale=mc.getWindow().getGuiScale();return new double[]{(field(s,"leftPos")+cell.x+8)*scale,(field(s,"topPos")+cell.y+8)*scale};});
        c.getInput().setCursorPos(xy[0],xy[1]);c.waitTicks(2);c.getInput().pressMouse(0);c.waitTicks(3);
    }
    public static void run(LegacyClientContext c,LegacyClientContext.World world){
        world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();p.closeContainer();p.getInventory().clearContent();var level=p.serverLevel();for(int x=17;x<=20;x++)for(int z=-4;z<=1;z++)level.setBlock(new BlockPos(x,99,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),3);level.setBlock(POS,MDKCosmetic.ESSENCE_WORKTABLE.get().defaultBlockState(),3);p.teleportTo(18.5,100,-2);p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);var t=(EssenceWorktableBlockEntity)level.getBlockEntity(POS);t.setItem(4,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),2));t.setItem(0,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));t.setItem(2,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),64));p.openMenu(t);});
        c.waitForScreen(EssenceWorktableScreen.class);c.waitTicks(15);
        for(int[] size:new int[][]{{1280,720,3},{854,480,2}}){
            c.getInput().resizeWindow(size[0],size[1]);c.runOnClient(mc->{mc.options.guiScale().set(size[2]);mc.resizeDisplay();});c.waitTicks(5);
            c.runOnClient(mc->{var s=(EssenceWorktableScreen)mc.screen;check(field(s,"leftPos")>=0&&field(s,"topPos")>=0&&field(s,"leftPos")+176<=s.width&&field(s,"topPos")+218<=s.height,"Both extractors and inventory must fit the viewport");check(s.getMenu().getProgress(0)>0&&s.getMenu().getProgress(1)>0,"Both progress bars synchronize independently");});
            c.getInput().setCursorPos(0,0);c.runOnClient(mc->mc.getToasts().clear());c.takeScreenshot("collector-dual-extractor-"+size[0]);
        }
        c.waitTicks(200);c.runOnClient(mc->{var m=((EssenceWorktableScreen)mc.screen).getMenu();check(m.getSlot(1).getItem().is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())&&m.getSlot(3).getItem().is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()),"Both real server products synchronize to their own client output");});
        click(c,3);c.runOnClient(mc->check(mc.player.containerMenu.getCarried().is(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()),"Clicking drawn purified output must pick up exactly that output"));click(c,32);c.runOnClient(mc->check(mc.player.containerMenu.getCarried().isEmpty(),"Native player hotbar slot must line up with its drawing"));
        c.getInput().setCursorPos(0,0);c.takeScreenshot("collector-dual-extractor-complete");
        world.getServer().runOnServer(server->{var p=server.getPlayerList().getPlayers().getFirst();check(p.getInventory().countItem(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get())==1,"Client clicks must update the authoritative player inventory");p.closeContainer();});c.waitForScreen(null);
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_EXTRACTORS_CLIENT_OK: synchronized dual progress and outputs, two viewport sizes and native output-to-inventory clicks verified");
    }
}
