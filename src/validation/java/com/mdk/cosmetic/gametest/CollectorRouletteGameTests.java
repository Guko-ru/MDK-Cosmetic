package com.mdk.cosmetic.gametest;
import com.mdk.cosmetic.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import io.netty.buffer.Unpooled;

@net.neoforged.neoforge.gametest.GameTestHolder("mdkcosmetic_validation")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class CollectorRouletteGameTests {
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 private static CollectorMemoryCoreBlockEntity core(GameTestHelper h){var pos=h.absolutePos(new BlockPos(1,2,1));h.getLevel().setBlock(pos,MDKCosmetic.COLLECTOR_MEMORY_CORE.get().defaultBlockState(),3);return (CollectorMemoryCoreBlockEntity)h.getLevel().getBlockEntity(pos);}
 private static long count(CollectorMemoryCoreBlockEntity core,ItemStack sample){long n=0;for(int i=0;i<core.types();i++)if(ItemStack.isSameItemSameComponents(core.view(i),sample))n+=core.countAt(i);return n;}
 @GameTest(template="empty") public static void oddsAndDoubleDrop(GameTestHelper h){
  double sum=0,boosted=0,rare=0,boostRare=0,leastVanilla=100,leastBoostedVanilla=100,mostMod=0,mostBoostedMod=0;
  int dragonEgg=CollectorOffers.indexOfId("dragon_egg");
  check(CollectorOffers.purchasable(dragonEgg)&&!CollectorRoulette.eligible(dragonEgg),"Dragon egg remains in the shop and leaves the roulette");
  check(CollectorRoulette.chance(dragonEgg,false)==0&&CollectorRoulette.chance(dragonEgg,true)==0,"Dragon egg odds are zero in both modes");
  check(CollectorRoulette.prizeCount()==CollectorOffers.COUNT-1,"There is one shop-only offer");
  var displayOrder=new HashSet<Integer>();
  for(int row=0;row<CollectorRoulette.prizeCount();row++)check(displayOrder.add(CollectorRoulette.offerAt(row)),"Each displayed roulette prize appears once");
  check(!displayOrder.contains(dragonEgg),"Dragon egg is removed from the odds list and decorative reel");
  for(int i=0;i<CollectorOffers.COUNT;i++){
   if(!CollectorRoulette.eligible(i))continue;
   double a=CollectorRoulette.chance(i,false),b=CollectorRoulette.chance(i,true);
   check(a>0&&b>0,"Every roulette offer needs a chance");sum+=a;boosted+=b;
   if(CollectorRoulette.exclusive(i)){
    rare+=a;boostRare+=b;mostMod=Math.max(mostMod,a);mostBoostedMod=Math.max(mostBoostedMod,b);
    check(b>a&&b<=a*1.5+1e-9,"Boosted mod prizes gain at most 50 percent");
   }else{leastVanilla=Math.min(leastVanilla,a);leastBoostedVanilla=Math.min(leastBoostedVanilla,b);}
  }
  check(Math.abs(sum-100)<1e-7&&Math.abs(boosted-100)<1e-7,"Both complete chance tables must total 100%");
  check(mostMod<leastVanilla&&mostBoostedMod<leastBoostedVanilla,"All mod prizes must be rarer than every vanilla prize");
  for(String id:List.of("greed_orb","productivity_orb","collector_memory_core","collector_pickaxe","collector_sword"))
   check(Math.abs(CollectorRoulette.chance(CollectorOffers.indexOfId(id),false)-.05)<1e-9,id+" has 0.05%");
  org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ROULETTE_ODDS vanilla floor {}/{} mod ceiling {}/{}",
          leastVanilla,leastBoostedVanilla,mostMod,mostBoostedMod);
  var random=RandomSource.create(743020);int ordinaryRare=0,packRare=0,doubles=0;int n=50_000;
  for(int i=0;i<n;i++){
   int ordinary=CollectorRoulette.rollOffer(random,false),pack=CollectorRoulette.rollOffer(random,true);
   check(ordinary!=dragonEgg&&pack!=dragonEgg,"Regular and boosted rolls must exclude the dragon egg");
   if(CollectorRoulette.exclusive(ordinary))ordinaryRare++;
   if(CollectorRoulette.exclusive(pack))packRare++;
  }
  for(int i=0;i<n/10;i++)for(var prize:CollectorRoulette.roll(random,10,10))if(prize.multiplier()==2)doubles++;
  check(Math.abs(ordinaryRare/(double)n-rare/100)<.003&&Math.abs(packRare/(double)n-boostRare/100)<.003,"Seeded draws must match the declared chances");
  check(Math.abs(doubles/(double)n-.05)<.008,"Independent double-drop draws must match 5%");
  var prizes=CollectorRoulette.roll(random,10,7);check(prizes.size()==10&&prizes.stream().filter(CollectorRoulette.Prize::boosted).count()==7,"Mixed batches retain exactly seven boosted credits");
  h.succeed();
 }
 @GameTest(template="empty",timeoutTicks=100) public static void memoryFundsAndTenSpinTransaction(GameTestHelper h){
  var core=core(h);var player=h.makeMockPlayer(GameType.SURVIVAL);UUID id=player.getUUID();player.getInventory().setItem(0,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),20));
  check(core.buyRoulette(id,1)==CollectorRoulette.NO_COINS,"Coins in a player inventory must not pay for a spin");
  var coins=new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),4);core.deposit(coins);
  var named=new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),7);named.set(DataComponents.CUSTOM_NAME,Component.literal("saved coins"));core.deposit(named);
  check(core.buyRoulette(id,10)==CollectorRoulette.OK&&core.rouletteCoins()==1&&core.rouletteBalance(id).boosted()==10,"Ten coins across memory entries must buy ten boosted credits");
  check(core.buyRoulette(id,1)==CollectorRoulette.OK&&core.rouletteCoins()==0&&core.rouletteBalance(id).regular()==1,"Single purchase must create a regular credit");
  check(player.getInventory().getItem(0).getCount()==20,"Purchases must leave player inventory coins untouched");
  var roll=core.spinRoulette(id,10,RandomSource.create(27183));check(roll.status()==CollectorRoulette.OK&&roll.prizes().size()==10,"Bulk spin must award ten results");
  check(roll.prizes().stream().allMatch(CollectorRoulette.Prize::boosted),"Purchased bonus credits must be spent first");
  check(core.rouletteBalance(id).regular()==1&&core.rouletteBalance(id).boosted()==0,"Bulk spin must consume exactly ten credits");
  Map<Integer,Integer> expected=new HashMap<>();for(var p:roll.prizes())expected.merge(p.offer(),p.stack().getCount(),Integer::sum);
  expected.forEach((offer,total)->check(count(core,CollectorOffers.delivery(offer,h.getLevel().registryAccess()))==total,"Every prize, including double drops, must already be in persistent memory"));
  check(core.spinRoulette(id,1,RandomSource.create(1)).status()==CollectorRoulette.BUSY&&core.rouletteBalance(id).total()==1,"Repeated requests must not consume another credit during the cooldown");
  h.runAfterDelay(21,()->{var last=core.spinRoulette(id,1,RandomSource.create(17));check(last.status()==CollectorRoulette.OK&&!last.prizes().getFirst().boosted()&&core.rouletteBalance(id).total()==0,"The remaining ordinary spin keeps ordinary odds");h.succeed();});
 }
 @GameTest(template="empty",timeoutTicks=100) public static void portableCreditsArePersonalAndDurable(GameTestHelper h){
  var core=core(h);UUID alice=UUID.randomUUID(),bob=UUID.randomUUID();core.deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),10));core.buyRoulette(alice,10);
  check(!core.isEmptyMemory()&&core.rouletteBalance(bob).total()==0,"Credits belong to their purchaser, and keep an otherwise empty vault nonempty");
  var saved=core.exportMemory(h.getLevel().registryAccess());var restored=new CollectorMemoryCoreBlockEntity(core.getBlockPos(),core.getBlockState());restored.setLevel(h.getLevel());restored.importMemory(saved,h.getLevel().registryAccess());
  check(restored.identity().equals(core.identity())&&restored.rouletteBalance(alice).boosted()==10&&restored.rouletteBalance(bob).total()==0,"Memory export/import must retain identity and personal bonus credits");
  var pos=core.getBlockPos();h.getLevel().destroyBlock(pos,true);
  h.runAfterDelay(2,()->{
   var drops=h.getLevel().getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(2),e->e.getItem().is(MDKCosmetic.COLLECTOR_MEMORY_CORE_ITEM.get()));check(drops.size()==1,"Breaking a core must yield one portable core");
   var memory=drops.getFirst().getItem().get(DataComponents.CUSTOM_DATA).copyTag().getCompound("MDKMemory");var ledger=new CollectorRouletteLedger();ledger.load(memory.getList("RouletteAccounts",10));
   check(ledger.balance(alice).boosted()==10,"Unspent spins must survive in the dropped core item");h.succeed();
  });
 }
 @GameTest(template="empty") public static void fullMemoryKeepsCreditsAndPacketBounds(GameTestHelper h){
  var core=core(h);UUID id=UUID.randomUUID();core.deposit(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),10));core.buyRoulette(id,10);
  var saved=core.exportMemory(h.getLevel().registryAccess());ListTag entries=new ListTag();
  for(int i=0;i<CollectorOffers.COUNT;i++){CompoundTag entry=new CompoundTag();entry.put("Item",CollectorOffers.preview(i).copyWithCount(1).saveOptional(h.getLevel().registryAccess()));entry.putLong("Count",Long.MAX_VALUE/8);entries.add(entry);}
  saved.put("Entries",entries);core.importMemory(saved,h.getLevel().registryAccess());
  check(core.spinRoulette(id,10,RandomSource.create(42)).status()==CollectorRoulette.MEMORY_FULL&&core.rouletteBalance(id).total()==10,"A full vault must reject the whole batch and retain all ten spins");
  check(core.buyRoulette(id,-1)==CollectorRoulette.INVALID&&core.spinRoulette(id,999,RandomSource.create()).status()==CollectorRoulette.INVALID,"Invalid amounts must not mutate the ledger");
  var state=new CollectorRouletteStatePayload(12,5,0,1,10,100,CollectorRoulette.roll(RandomSource.create(2),10,10));var buffer=Unpooled.buffer();
  try{CollectorRouletteStatePayload.STREAM_CODEC.encode(buffer,state);check(CollectorRouletteStatePayload.STREAM_CODEC.decode(buffer).equals(state),"Network codec must retain all ten results and balances");}finally{buffer.release();}
  org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ROULETTE_SERVER_OK: exact odds, storage-only payment, durable personal credits, atomic awards and bounded packets");h.succeed();
 }
}
