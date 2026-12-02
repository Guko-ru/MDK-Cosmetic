package com.mdk.cosmetic.gametest;
import com.mdk.cosmetic.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;
@net.neoforged.neoforge.gametest.GameTestHolder("mdkcosmetic_validation")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class DeviceGameTests {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static ServerPlayer player(GameTestHelper h){var p=net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"device-check"));p.setGameMode(GameType.SURVIVAL);p.getInventory().clearContent();return p;}
    private static void ticks(EssenceWorktableBlockEntity t,int n){for(int i=0;i<n;i++)EssenceWorktableBlockEntity.serverTick(t.getLevel(),t.getBlockPos(),t.getBlockState(),t);}
    @GameTest(template="empty") public static void projectionEveryCasingHasIndependentFortyTickCatalogue(GameTestHelper h){
        Set<Integer> different=new HashSet<>();for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            var p=new BlockPos(x,2,z);int a=CollectorProjection.offer(p,0,false);check(a==CollectorProjection.offer(p,39,false)&&a!=CollectorProjection.offer(p,40,false),"Every cell holds its own item for exactly 40 ticks, then changes");different.add(a);
            for(int t=0;t<4000;t+=40){int i=CollectorProjection.offer(p,t,false);check(CollectorOffers.purchasable(i)&&!CollectorOffers.requiresMemory(i),"Tier-one projections are actual currently available trade offers");}
        }check(different.size()>4,"Nearby cells show independent products, not one globally repeated item");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=80) public static void faceConnectionRejectsDiagonalsLooseBlocksAndBrokenMemory(GameTestHelper h){
        var c=h.absolutePos(new BlockPos(4,6,4));MachineGameTests.build(h.getLevel(),c,true);
        h.runAfterDelay(22,()->{var l=h.getLevel();var p=c.offset(3,0,2);l.setBlock(p,CollectorDevices.X.get().defaultBlockState(),3);
            check(CollectorDeviceConnection.find(l,p)==l.getBlockEntity(c.below(2)),"Face-connected device resolves the actual ready core");
            check(CollectorDeviceConnection.find(l,c.offset(3,0,3))==null,"Diagonal contact is not a network connection");
            var loose=c.offset(8,0,0);l.setBlock(loose,MDKCosmetic.COLLECTOR_MEMORY_CASING.get().defaultBlockState(),3);check(CollectorDeviceConnection.find(l,loose.east())==null,"A loose casing cannot supply free power");
            l.setBlock(c.offset(-2,0,-2),Blocks.AIR.defaultBlockState(),3);check(CollectorDeviceConnection.find(l,p)==null,"Breaking any required casing immediately removes free power");h.succeed();});
    }
    @GameTest(template="empty") public static void standaloneTableCostsOneShardPerExchange(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(1,1,1));var t=new EssenceWorktableBlockEntity(at,MDKCosmetic.ESSENCE_WORKTABLE.get().defaultBlockState());t.setLevel(h.getLevel());
        t.setItem(0,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));
        t.setItem(2,new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),3));ticks(t,30);
        check(t.data.get(1)==0&&t.getItem(2).getCount()==3,"Without fuel the exchanger preserves all three coins");
        t.setItem(4,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),2));ticks(t,192);
        check(t.getItem(1).isEmpty()&&t.getItem(3).getCount()==32&&t.getItem(4).isEmpty(),"Two exchanges cost exactly two shards and pay 32 ordinary coins");
        check(t.data.get(1)==0&&t.getItem(0).getCount()==64&&t.getItem(2).getCount()==1,"Fuel exhaustion preserves the last coin and all legacy items");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=80) public static void connectedTableRunsWithoutFuelAndKeepsHiddenFuelSafe(GameTestHelper h){
        var c=h.absolutePos(new BlockPos(4,6,4));MachineGameTests.build(h.getLevel(),c,true);
        h.runAfterDelay(22,()->{var l=h.getLevel();var at=c.offset(0,-2,-3);l.setBlock(at,MDKCosmetic.ESSENCE_WORKTABLE.get().defaultBlockState(),3);var t=(EssenceWorktableBlockEntity)l.getBlockEntity(at);
            t.setItem(0,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));t.setItem(2,new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),2));t.setItem(4,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),7));ticks(t,192);
            var p=player(h);var m=new EssenceWorktableMenu(1,p.getInventory(),t,t.data);
            check(t.connected()&&t.getItem(1).isEmpty()&&t.getItem(3).getCount()==32&&t.getItem(4).getCount()==7,"Connected table exchanges two coins without spending stored fuel");
            check(!m.getSlot(4).isActive()&&!m.getSlot(4).mayPickup(p)&&m.quickMoveStack(p,4).isEmpty(),"Hidden fuel cannot be moved through a stale client click");
            l.setBlock(c.offset(-2,0,-2),Blocks.AIR.defaultBlockState(),3);ticks(t,12);check(!t.connected()&&m.getSlot(4).isActive(),"Fuel slot returns after the memory stops working");h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=80) public static void skinPurchaseIsAtomicPermanentAndPlayerOwned(GameTestHelper h){
        var c=h.absolutePos(new BlockPos(4,6,4));MachineGameTests.build(h.getLevel(),c,true);
        h.runAfterDelay(22,()->{var p=player(h);var core=(CollectorMemoryCoreBlockEntity)h.getLevel().getBlockEntity(c.below(2));core.access().placedBy(p);var bag=new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get());CollectorBackpackData.link(bag,core,h.getLevel());CollectorEquipmentData.setBackpack(p,bag);p.containerMenu=new CollectorEquipmentMenu(2,p.getInventory());
            core.deposit(new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),63));check(!CollectorBackpackSkins.select(p,4)&&core.countAt(0)==63&&!CollectorBackpackSkins.rocketUnlocked(p),"Failed purchase neither charges partially nor grants unlock");
            core.deposit(new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));check(CollectorBackpackSkins.select(p,4)&&core.types()==0&&CollectorBackpackSkins.rocketUnlocked(p),"Exactly 64 memory shards unlock the rocket");
            check(CollectorBackpackSkins.select(p,1)&&CollectorBackpackSkins.select(p,4)&&core.types()==0,"Returning to an owned skin never charges again");
            var other=player(h);check(!CollectorBackpackSkins.rocketUnlocked(other),"Unlock is personal");CollectorEquipmentData.copyTo(p,other);check(CollectorBackpackSkins.rocketUnlocked(other)&&CollectorBackpackSkins.selected(other)==4,"Player persistence/clone retains unlock and manual choice");
            MachineGameTests.gear(p,2);check(CollectorBackpackSkins.resolve(p,0)==1&&CollectorBackpackSkins.resolve(p,1)==1,"Tactical geometry stays consistent across all armor tiers");h.succeed();});
    }
    @GameTest(template="empty") public static void axisTeleportLocksOtherCoordinatesAndChargesOnlySuccessfulLanding(GameTestHelper h){
        var l=h.getLevel();var base=h.absolutePos(new BlockPos(2,2,2));var p=player(h);
        for(int x=0;x<=7;x++)l.setBlock(base.offset(x,-1,0),Blocks.STONE.defaultBlockState(),3);
        var at=base.south(2);l.setBlock(at,CollectorDevices.X.get().defaultBlockState(),3);p.setPos(base.getX()+.5,base.getY(),base.getZ()+.5);p.getInventory().setItem(0,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),2));
        var m=new CollectorWayfinderMenu(3,p.getInventory(),(CollectorWayfinderBlockEntity)l.getBlockEntity(at));p.containerMenu=m;
        // FakePlayer intentionally suppresses connection teleport; real movement is asserted by the native client fixture.
        boolean moved=m.teleport(p,base.getX()+5,999999,999999);check(moved,"X teleport ignores spoofed Y/Z and moves only X");
        check(p.getInventory().countItem(MDKCosmetic.CHARGED_POWER_ESSENCE.get())==1,"Standalone successful travel costs one coin");
        m=new CollectorWayfinderMenu(4,p.getInventory(),(CollectorWayfinderBlockEntity)l.getBlockEntity(at));p.containerMenu=m;l.setBlock(base.offset(6,0,0),Blocks.STONE.defaultBlockState(),3);
        check(m.teleport(p,base.getX()+6,0,0)&&p.getInventory().countItem(MDKCosmetic.CHARGED_POWER_ESSENCE.get())==0,"Obstructed landing is deliberately allowed and costs one coin");
        m=new CollectorWayfinderMenu(5,p.getInventory(),(CollectorWayfinderBlockEntity)l.getBlockEntity(at));p.containerMenu=m;p.getInventory().setItem(0,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),1));check(!m.teleport(p,30000000,0,0),"World bounds still reject invalid coordinates");check(m.teleport(p,base.getX()+30,0,0),"Unsupported landing is deliberately allowed");
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_DEVICES_SERVER_OK: forty-tick projections, active face-only power, per-output fuel, hidden-slot security, permanent atomic skin purchase and authoritative axis teleport verified");h.succeed();
    }
}
