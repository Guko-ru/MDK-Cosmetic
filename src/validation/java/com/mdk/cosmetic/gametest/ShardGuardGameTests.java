package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import java.util.*;

@net.neoforged.neoforge.gametest.GameTestHolder("mdkcosmetic_validation")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class ShardGuardGameTests {
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static double defense(ItemStack stack,EquipmentSlot slot){double[] n={0};stack.forEachModifier(slot,(attribute,m)->{if(attribute.equals(Attributes.ARMOR))n[0]+=m.amount();});return n[0];}

    @GameTest(template="empty") public static void diamondStatsAndStableCatalog(GameTestHelper h){
        int[] diamond={3,8,6,3},collector={5,10,8,5};
        for(int i=0;i<4;i++){
            var slot=SLOTS[i];var fresh=new ItemStack(CollectorArmorTiers.piece(1,slot));var original=new ItemStack(CollectorArmorTiers.piece(2,slot));
            check(defense(fresh,slot)==diamond[i]&&defense(original,slot)==collector[i],"T1 must be diamond-equivalent; original T2 stats must stay intact");
            check(((ArmorItem)fresh.getItem()).getEquipmentSlot()==slot&&fresh.getMaxStackSize()==1,"Native equipment slots");
            check(fresh.get(DataComponents.ITEM_NAME).getStyle().getColor().getValue()==0x55FFFF,"T1 names must be aqua");
            check(fresh.getMaxDamage()==((ArmorItem)fresh.getItem()).getType().getDurability(33),"Diamond durability");
            int a=CollectorOffers.indexOfId("armor_t2_"+slot.getSerializedName());
            int b=CollectorOffers.indexOfId("armor_t1_"+slot.getSerializedName());
            check(a>=0 && b>=0 && !CollectorOffers.purchasable(a) && !CollectorOffers.purchasable(b),"T1 and T2 armor are no longer sold");
        }
        var p=h.makeMockPlayer(GameType.SURVIVAL);var link=new CollectorLinkMenu(1,p.getInventory());
        check(!link.clickMenuButton(p,CollectorOffers.indexOfId("armor_t1_head")),"Forged hidden T1 shop packet must fail");h.succeed();
    }
    @GameTest(template="empty") public static void perPieceSettingsCannotLeakBetweenTiers(GameTestHelper h){
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        for(var slot:SLOTS)p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(1,slot)));
        var menu=new CollectorEquipmentMenu(1,p.getInventory());
        check(menu.count(1)==4&&!menu.fullArmor()&&!CollectorArmorFear.fullSet(p),"Full T1 cannot enable T2 fear aura");
        check(menu.nightVision()&&menu.flight()&&menu.noFall()&&menu.speed()==10,"Independent T1 defaults must be active");
        check(!menu.clickMenuButton(p,0)&&menu.clickMenuButton(p,1)&&menu.clickMenuButton(p,2)&&menu.clickMenuButton(p,105)&&menu.clickMenuButton(p,5),"T1 controls");
        check(!CollectorEquipmentData.t1Flag(p,"WaterBreathing")&&!CollectorEquipmentData.t1Flag(p,"IceSpikes")&&!CollectorEquipmentData.t1Flag(p,"WaterWalking")&&CollectorEquipmentData.t1Speed(p)==5,"T1 settings must persist independently");
        check(!CollectorEquipmentData.flag(p,"NightVision")&&!CollectorEquipmentData.flag(p,"Flight")&&!CollectorEquipmentData.flag(p,"NoFall")&&CollectorEquipmentData.get(p,"Speed")==0,"T1 controls must not touch T2 keys");
        for(var slot:SLOTS)p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(2,slot)));
        check(menu.clickMenuButton(p,1)&&menu.clickMenuButton(p,2)&&menu.clickMenuButton(p,108)&&menu.clickMenuButton(p,5),"T2 original controls remain available");
        check(CollectorEquipmentData.flag(p,"NightVision")&&CollectorEquipmentData.flag(p,"Flight")&&CollectorEquipmentData.get(p,"Speed")==8&&CollectorEquipmentData.flag(p,"NoFall"),"T2 settings");
        p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(CollectorArmorTiers.piece(1,EquipmentSlot.CHEST)));
        check(menu.count(1)==1&&menu.count(2)==3&&!menu.fullArmor()&&menu.getSlot(1).isActive(),"Mixed sets follow actual pieces and accept fuel for either equipped tier");
        check(!menu.flight(),"Mixed T1 chest must show its own saved ice toggle");h.succeed();
    }
    @GameTest(template="empty") public static void rouletteTotalsAndMoreFrequentTierOne(GameTestHelper h){
        double total=0,boost=0;
        for(int i=0;i<CollectorOffers.COUNT;i++){double n=CollectorRoulette.chance(i,false);total+=n;boost+=CollectorRoulette.chance(i,true);check((n>0)==!CollectorOffers.id(i).equals("dragon_egg"),"The dragon egg is the only shop entry excluded from roulette");}
        check(Math.abs(total-100)<1e-7&&Math.abs(boost-100)<1e-7,"Normal and boosted pools must each total 100 percent");
        for(var part:List.of("head","chest","legs","feet"))check(Math.abs(CollectorRoulette.chance(CollectorOffers.indexOfId("armor_t1_"+part),false)-.05)<1e-7,"Each T1 part has an absolute 0.05 percent chance");
        h.succeed();
    }
    @GameTest(template="empty") public static void realTierOneEffectsAndNoEquipHealing(GameTestHelper h){
        var p=net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"shard-health"));p.setGameMode(GameType.SURVIVAL);p.setHealth(12);
        for(var slot:SLOTS)p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(1,slot)));
        p.tickCount=20;CollectorEquipmentEffects.onTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        check(p.getMaxHealth()==30&&p.getHealth()==12,"Full T1 must add five max hearts without healing on equip");
        check(!p.hasEffect(net.minecraft.world.effect.MobEffects.WATER_BREATHING),"Unpowered T1 grants hearts only");
        CollectorEquipmentData.setFuel(p,new ItemStack(CollectorArmorFuel.currency(1)));
        CollectorEquipmentEffects.onTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        check(p.hasEffect(net.minecraft.world.effect.MobEffects.WATER_BREATHING)&&!p.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION)&&!p.getAbilities().mayfly,"T1 helmet breathes water, chest cannot grant T2 flight");
        check(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED)/p.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue()-1.2)<1e-6,"T1 maximum speed is exactly 1.20x");
        var water=net.minecraft.world.level.block.Blocks.WATER.defaultBlockState().getFluidState();
        check(p.canStandOnFluid(water),"Native water surface collision must work with active T1 boots");
        p.setShiftKeyDown(true);check(!p.canStandOnFluid(water),"Sneak must let the player descend into water");p.setShiftKeyDown(false);
        p.setHealth(30);p.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);p.setItemSlot(EquipmentSlot.FEET,ItemStack.EMPTY);ShardGuardEffects.update(p);
        check(p.getMaxHealth()==20&&p.getHealth()==20&&!p.hasEffect(net.minecraft.world.effect.MobEffects.WATER_BREATHING)&&!p.canStandOnFluid(water),"Removing pieces removes the set, breathing and water walking bonuses");
        p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(CollectorArmorTiers.piece(1,EquipmentSlot.HEAD)));p.setItemSlot(EquipmentSlot.FEET,new ItemStack(CollectorArmorTiers.piece(1,EquipmentSlot.FEET)));ShardGuardEffects.update(p);
        check(p.getHealth()==20&&p.getMaxHealth()==30,"Repeated equip must not regenerate bonus hearts");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=100) public static void iceSpikesRootThenReleaseAndExcludeBosses(GameTestHelper h){
        var p=new net.neoforged.neoforge.common.util.FakePlayer(h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"shard-ice")){
            @Override public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source){return false;}
        };p.setGameMode(GameType.SURVIVAL);p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(MDKCosmetic.SHARD_GUARD_CHESTPLATE.get()));
        CollectorEquipmentData.setFuel(p,new ItemStack(CollectorArmorFuel.currency(1)));
        CollectorEquipmentEffects.onTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        var zombie=h.spawnWithNoFreeWill(EntityType.ZOMBIE,new net.minecraft.core.BlockPos(1,2,1));zombie.setNoGravity(true);
        try{var field=net.minecraft.server.level.ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");field.setAccessible(true);field.setInt(p,0);}catch(ReflectiveOperationException error){throw new AssertionError(error);}
        var difficulty=h.getLevel().getDifficulty();boolean hit;
        try{h.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL,true);hit=p.hurt(p.damageSources().mobAttack(zombie),4);}
        finally{h.getLevel().getServer().setDifficulty(difficulty,true);}
        check(hit,"Test hit must deal real damage after spawn protection expires");
        check(zombie.hasEffect(MDKCosmetic.SHARD_FROZEN)&&zombie.getEffect(MDKCosmetic.SHARD_FROZEN).getDuration()==40,"Real damage event must freeze attacker for exactly 40 ticks");
        var anchor=zombie.position();zombie.setPos(anchor.add(2,0,0));zombie.setDeltaMovement(1,1,1);
        MDKCosmetic.SHARD_FROZEN.get().applyEffectTick(zombie,0);
        check(zombie.position().distanceToSqr(anchor)<1e-8&&zombie.getDeltaMovement().lengthSqr()==0,"Frozen attacker cannot move, jump or retain knockback");
        check(!ShardGuardEffects.canFreeze(EntityType.WITHER.create(h.getLevel()))&&!ShardGuardEffects.canFreeze(MDKCosmetic.COLLECTOR_HEART_ENTITY.get().create(h.getLevel()))&&ShardGuardEffects.canFreeze(p),"Players and normal mobs eligible; vanilla and mod bosses immune");
        h.runAfterDelay(43,()->{check(!zombie.hasEffect(MDKCosmetic.SHARD_FROZEN),"Root must expire after two seconds");zombie.setDeltaMovement(.1,0,0);check(zombie.getDeltaMovement().x>0,"Expired root must allow movement again");h.succeed();});
    }
    @GameTest(template="empty") public static void wanderingOfferPersistsAndNativeTemplatesApply(GameTestHelper h){
        var trader=EntityType.WANDERING_TRADER.create(h.getLevel());long seed=0;while(RandomSource.create(seed).nextInt(4)!=0)seed++;
        trader.getRandom().setSeed(seed);ShardGuardWanderingTrades.addOnce(trader);
        long count=trader.getOffers().stream().filter(o->Arrays.stream(SLOTS).anyMatch(s->o.getResult().is(CollectorArmorTiers.piece(1,s)))).count();
        check(count==1,"Successful trader roll adds exactly one T1 piece");int offers=trader.getOffers().size();
        for(int i=0;i<10;i++)ShardGuardWanderingTrades.addOnce(trader);check(trader.getOffers().size()==offers,"Reopening a trader cannot reroll armor");
        var saved=new net.minecraft.nbt.CompoundTag();trader.saveWithoutId(saved);var restored=EntityType.WANDERING_TRADER.create(h.getLevel());restored.load(saved);ShardGuardWanderingTrades.addOnce(restored);check(restored.getOffers().size()==offers,"Save/load cannot reroll trader armor");
        for(var slot:SLOTS){
            var base=new ItemStack(CollectorArmorTiers.piece(1,slot));var input=new net.minecraft.world.item.crafting.SmithingRecipeInput(new ItemStack(net.minecraft.world.item.Items.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE),base,new ItemStack(net.minecraft.world.item.Items.DIAMOND));
            var recipe=h.getLevel().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMITHING,input,h.getLevel());
            check(recipe.isPresent(),"Every T1 piece must accept real vanilla smithing templates");var result=recipe.get().value().assemble(input,h.getLevel().registryAccess());
            check(result.is(base.getItem())&&result.has(DataComponents.TRIM),"Trim recipe must retain the piece and apply native trim data");
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void chestModifierAddsRareArmorWithoutReplacingLoot(GameTestHelper h){
        var level=h.getLevel();var registry=level.getServer().reloadableRegistries();
        var key=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,net.minecraft.resources.ResourceLocation.withDefaultNamespace("chests/simple_dungeon"));
        var table=registry.getLootTable(key);
        var params=new net.minecraft.world.level.storage.loot.LootParams.Builder(level).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(net.minecraft.core.BlockPos.ZERO))).create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        int hits=0;Set<net.minecraft.world.item.Item> parts=new HashSet<>();boolean vanilla=false;
        for(int i=1;i<=2000;i++)for(var stack:table.getRandomItems(params,i*891761L)){
            boolean armor=Arrays.stream(SLOTS).anyMatch(s->stack.is(CollectorArmorTiers.piece(1,s)));
            if(armor){hits++;parts.add(stack.getItem());}else vanilla=true;
        }
        check(hits>=65&&hits<=140&&parts.size()==4&&vanilla,"Actual chest GLM must add about 5 percent T1 armor and retain vanilla loot; got "+hits);
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SHARD_GUARD_SERVER_OK: diamond T1, isolated tier abilities, health, freeze, water collision, hidden shop, native smithing, persistent trader and live chest loot verified");h.succeed();
    }
    @GameTest(template="empty") public static void bossDropsAreRegisteredRareAndTierTwoOnly(GameTestHelper h){
        var random=RandomSource.create(812812);int count=0;Map<net.minecraft.world.item.Item,Integer> pieces=new HashMap<>();
        for(int i=0;i<50_000;i++){var drop=CollectorBossArmorDrops.roll(random);if(!drop.isEmpty()){count++;check(drop.getCount()==1&&CollectorArmorTiers.isTierTwo(drop),"Boss prize must be one fresh T2 piece");pieces.merge(drop.getItem(),1,Integer::sum);}}
        check(count>2300&&count<2700&&pieces.size()==4,"Seeded boss drops must follow a 5% chance with all four pieces possible");
        long seed=0;while(RandomSource.create(seed).nextInt(100)>=5)seed++;
        var lootRule=h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT);
        boolean originalRule=lootRule.get();lootRule.set(true,h.getLevel().getServer());
        try {
        for(var type:List.of(MDKCosmetic.COLLECTOR_SOUL_ENTITY.get(),MDKCosmetic.COLLECTOR_HEART_ENTITY.get(),MDKCosmetic.UNO_ENTITY.get())){
            var boss=type.create(h.getLevel());boss.getRandom().setSeed(seed);List<ItemEntity> drops=new ArrayList<>();
            NeoForge.EVENT_BUS.post(new LivingDropsEvent(boss,boss.damageSources().genericKill(),drops,true));
            long armor=drops.stream().filter(drop->Arrays.stream(SLOTS).anyMatch(s->drop.getItem().is(CollectorArmorTiers.piece(2,s)))).count();
            check(armor==1,"Registered T2 loot rule must add one armor piece while retaining existing boss loot for "+type+"; armor="+armor);
        }
        var vanilla=EntityType.WITHER.create(h.getLevel());vanilla.getRandom().setSeed(seed);List<ItemEntity> other=new ArrayList<>();
        NeoForge.EVENT_BUS.post(new LivingDropsEvent(vanilla,vanilla.damageSources().genericKill(),other,true));
        check(other.isEmpty(),"Vanilla bosses must not receive mod armor drops");
        lootRule.set(false,h.getLevel().getServer());
        var disabled=MDKCosmetic.UNO_ENTITY.get().create(h.getLevel());disabled.getRandom().setSeed(seed);List<ItemEntity> noLoot=new ArrayList<>();
        NeoForge.EVENT_BUS.post(new LivingDropsEvent(disabled,disabled.damageSources().genericKill(),noLoot,true));
        check(noLoot.stream().noneMatch(drop->Arrays.stream(SLOTS).anyMatch(s->drop.getItem().is(CollectorArmorTiers.piece(2,s)))),"Disabled mob loot must also disable the additional armor drop");
        } finally {lootRule.set(originalRule,h.getLevel().getServer());}
        h.succeed();
    }
}
