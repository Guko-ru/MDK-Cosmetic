package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;

@net.neoforged.neoforge.gametest.GameTestHolder("mdkcosmetic_industry_validation")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class ExtractorGameTests {
    private static void check(boolean v,String reason){if(!v)throw new AssertionError(reason);}
    private static EssenceWorktableBlockEntity table(GameTestHelper h){
        var state=MDKCosmetic.ESSENCE_WORKTABLE.get().defaultBlockState();
        var t=new EssenceWorktableBlockEntity(h.absolutePos(new BlockPos(1,1,1)),state);t.setLevel(h.getLevel());t.setItem(4,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));return t;
    }
    private static void units(GameTestHelper h,EssenceWorktableBlockEntity t,int count){
        for(int n=0;n<count;n++)EssenceWorktableBlockEntity.serverTick(h.getLevel(),t.getBlockPos(),t.getBlockState(),t);
    }
    @GameTest(template="empty") public static void tableExchangesPurifiedCoinsAndLeavesOldShardInputUntouched(GameTestHelper h){
        var t=table(h);t.setItem(0,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));t.setItem(2,new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()));
        units(h,t,63);check(t.getItem(1).isEmpty()&&t.getItem(3).isEmpty()&&t.data.get(0)==0&&t.data.get(1)==63,"Exchange pays at the end of the cycle");
        units(h,t,1);check(t.getItem(0).getCount()==64&&t.getItem(2).isEmpty(),"Retired shard input stays intact");
        check(t.getItem(1).isEmpty()&&t.getItem(3).is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())&&t.getItem(3).getCount()==16
                && t.getItem(4).getCount()==63,"One purified coin and one shard pay for 16 ordinary coins");
        t.setItem(2,new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),2));t.setItem(3,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),49));units(h,t,64);
        check(t.getItem(1).isEmpty()&&t.getItem(2).getCount()==2&&t.data.get(1)==0,"Insufficient output space cannot consume coins");
        t.setItem(1,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),64));t.setItem(3,ItemStack.EMPTY);t.setItem(0,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));units(h,t,64);
        check(t.getItem(3).getCount()==16&&t.getItem(0).getCount()==64,"A full first output cannot stop exchange");
        t.setItem(2,new ItemStack(Items.DIAMOND,64));units(h,t,1);check(t.getItem(2).getCount()==64&&t.data.get(1)==0,"Invalid items must not be consumed even if inserted outside the menu");h.succeed();
    }
    @GameTest(template="empty") public static void extractorPersistenceLegacySaveAndShiftClicks(GameTestHelper h){
        var t=table(h);t.setItem(0,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));t.setItem(2,new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()));units(h,t,23);
        var saved=t.saveWithoutMetadata(h.getLevel().registryAccess());var loaded=table(h);loaded.loadWithComponents(saved,h.getLevel().registryAccess());
        check(loaded.getContainerSize()==5&&loaded.getItem(0).getCount()==64&&loaded.data.get(1)==23&&loaded.getItem(2).getCount()==1,"Legacy shards and partial exchange survive save/load");units(h,loaded,41);
        check(loaded.getItem(1).isEmpty()&&loaded.getItem(3).getCount()==16,"Reloading mid-exchange preserves the result");
        var legacy=new net.minecraft.nbt.CompoundTag();var old=net.minecraft.core.NonNullList.withSize(2,ItemStack.EMPTY);old.set(0,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),17));old.set(1,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),5));net.minecraft.world.ContainerHelper.saveAllItems(legacy,old,h.getLevel().registryAccess());legacy.putInt("EssenceProgress",47);
        legacy.putInt("CoinProgress",19);
        loaded.loadWithComponents(legacy,h.getLevel().registryAccess());check(loaded.getItem(0).getCount()==17&&loaded.getItem(1).getCount()==5&&loaded.saveWithoutMetadata(h.getLevel().registryAccess()).getInt("EssenceProgress")==47&&loaded.data.get(0)==0&&loaded.data.get(1)==0&&loaded.getItem(2).isEmpty()&&loaded.getItem(3).isEmpty(),"Old saves retain original contents and partial progress");
        loaded.removeItem(0, 17);units(h,loaded,1);
        check(loaded.getItem(0).getCount()==47&&loaded.data.get(0)==0,"Old partial conversion returns its shards once");
        loaded.removeItem(1, 5);units(h,loaded,1);
        check(loaded.getItem(1).getCount()==19,"Old partial purification returns the ordinary coins once");
        var p=h.makeMockPlayer(GameType.SURVIVAL);var fresh=table(h);var m=new EssenceWorktableMenu(1,p.getInventory(),fresh,fresh.data);
        check(m.slots.size()==41&&!m.getSlot(1).mayPlace(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get()))&&!m.getSlot(3).mayPlace(new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get())),"Both outputs reject insertion");
        p.getInventory().setItem(0,new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()));m.quickMoveStack(p,32);check(fresh.getItem(2).getCount()==1&&fresh.getItem(0).isEmpty(),"Shift-click purified coins goes only to the exchange input");
        p.getInventory().setItem(1,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));m.quickMoveStack(p,33);check(fresh.getItem(0).isEmpty(),"Shift-click shards cannot feed the retired lane");units(h,fresh,64);
        m.quickMoveStack(p,3);check(fresh.getItem(3).isEmpty()&&p.getInventory().countItem(MDKCosmetic.CHARGED_POWER_ESSENCE.get())==16,"Shift-click safely retrieves the exchange proceeds");
        check(m.quickMoveStack(p,-1).isEmpty()&&m.quickMoveStack(p,41).isEmpty(),"Invalid slot packets are harmless");
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_EXTRACTORS_SERVER_OK: coin exchange, full outputs, legacy refunds and shift-click routing verified");h.succeed();
    }
}
