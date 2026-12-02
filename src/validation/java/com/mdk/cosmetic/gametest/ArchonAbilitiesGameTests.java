package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import com.mojang.authlib.GameProfile;
import java.util.UUID;

@net.neoforged.neoforge.gametest.GameTestHolder("mdkcosmetic_validation")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class ArchonAbilitiesGameTests {
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static void check(boolean v,String why){if(!v)throw new AssertionError(why);}
    private static void tick(net.minecraft.server.level.ServerPlayer player) {
        CollectorEquipmentEffects.onTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
    }
    private static net.minecraft.server.level.ServerPlayer player(GameTestHelper h){var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"archon-test"));p.setGameMode(GameType.SURVIVAL);for(var slot:SLOTS)p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(3,slot)));return p;}
    private static void base(GameTestHelper h,BlockPos c){var l=h.getLevel();for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++)l.setBlock(c.offset(x,y,z),MDKCosmetic.COLLECTOR_CASING.get().defaultBlockState(),3);l.setBlock(c,MDKCosmetic.COLLECTOR_SOUL_STORAGE.get().defaultBlockState(),3);l.setBlock(c.north(),MDKCosmetic.COLLECTOR_LINK.get().defaultBlockState().setValue(CollectorLinkBlock.FACING,Direction.NORTH),3);}
    private static void memory(GameTestHelper h,BlockPos c){var l=h.getLevel();for(int x=-2;x<=2;x++)for(int y=-2;y<=2;y++)for(int z=-2;z<=2;z++){var pos=c.offset(x,y,z);if(x==0&&y==-2&&z==0)l.setBlock(pos,MDKCosmetic.COLLECTOR_MEMORY_CORE.get().defaultBlockState(),3);else if(CollectorMemoryStructure.isCasing(x,y,z))l.setBlock(pos,MDKCosmetic.COLLECTOR_MEMORY_CASING.get().defaultBlockState(),3);else if(CollectorMemoryStructure.isOpenSpace(x,y,z))l.setBlock(pos,Blocks.AIR.defaultBlockState(),3);}}
    @GameTest(template="empty") public static void realT3FlightSpeedBreathingJumpAndIsolation(GameTestHelper h){
        var p=player(h);var menu=new CollectorEquipmentMenu(1,p.getInventory());
        for(int id:new int[]{1,2,5,10,12,13,120,220,308,420})check(menu.clickMenuButton(p,id),"T3 control rejected "+id);
        check(!menu.clickMenuButton(p,121)&&!menu.clickMenuButton(p,221)&&!menu.clickMenuButton(p,309)&&!menu.clickMenuButton(p,421),"Server clamps every slider's packet range");
        CollectorEquipmentData.setFuel(p,new ItemStack(CollectorArmorFuel.currency(3),2));p.tickCount=20;p.setAirSupply(1);p.getAbilities().flying=true;
        tick(p);
        check(p.getAbilities().mayfly&&Math.abs(p.getAbilities().getFlyingSpeed()-.15)<1e-6&&CollectorArmorFuel.remaining(p,3)==2400&&CollectorEquipmentData.fuel(p).getCount()==1,"One purified coin powers all T3 abilities for two minutes");
        check(CollectorArmorFuel.remaining(p,2)==0&&!CollectorEquipmentData.flag(p,"Flight")&&!CollectorEquipmentData.flag(p,"NightVision")&&CollectorEquipmentData.get(p,"Speed")==0,"T3 settings and fuel credit cannot overwrite T2");
        check(p.getAirSupply()==p.getMaxAirSupply()&&p.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION),"Real T3 head effects");
        check(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED)/p.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue()-3)<1e-6,"Real native walking speed reaches 3x");
        check(Math.abs(p.getAttributeValue(Attributes.JUMP_STRENGTH)-ArchonEffects.jumpVelocity(8))<1e-6,"Native jump attribute matches selected eight-block height");
        p.getAbilities().flying=false;var jumpOrigin=h.absolutePos(new BlockPos(2,40,2));p.setPos(jumpOrigin.getX(),jumpOrigin.getY(),jumpOrigin.getZ());p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);double floor=p.getY();p.jumpFromGround();for(int n=0;n<80&&p.getDeltaMovement().y>0;n++)p.travel(net.minecraft.world.phys.Vec3.ZERO);check(p.getY()-floor>7.99&&p.getY()-floor<8.05,"Real native jump and travel physics must reach eight blocks");
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN,100,3));ArchonEffects.update(p);check(!p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN)&&p.hasEffect(MDKCosmetic.ARCHON_UNHINDERED),"T3 ignores potion and ground slows");
        for(var slot:SLOTS)p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(2,slot)));p.tickCount=40;CollectorEquipmentEffects.onTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        check(!p.getAbilities().mayfly&&!p.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION)&&!p.hasEffect(MDKCosmetic.ARCHON_UNHINDERED)&&Math.abs(p.getAttributeValue(Attributes.JUMP_STRENGTH)-.42)<1e-6&&Math.abs(p.getAbilities().getFlyingSpeed()-.05)<1e-6,"Switching to T2 removes every T3 movement enhancement");
        check(!menu.clickMenuButton(p,14)&&!menu.clickMenuButton(p,308)&&!menu.clickMenuButton(p,120),"Forged T3 packets fail for T2");h.succeed();
    }
    @GameTest(template="empty") public static void sharedLightningChargeHostileDamageAndPvpOptIn(GameTestHelper h){
        var p=player(h);var origin=h.absolutePos(new BlockPos(2,35,2));p.setPos(origin.getX(),origin.getY(),origin.getZ());p.tickCount=20;
        var enemy=EntityType.CREEPER.create(h.getLevel());enemy.moveTo(p.getX()+5,p.getY(),p.getZ());enemy.setNoAi(true);enemy.setNoGravity(true);h.getLevel().addFreshEntity(enemy);
        var cow=EntityType.COW.create(h.getLevel());cow.moveTo(p.getX()-5,p.getY(),p.getZ());cow.setNoAi(true);cow.setNoGravity(true);h.getLevel().addFreshEntity(cow);
        var far=EntityType.CREEPER.create(h.getLevel());far.moveTo(p.getX()+22,p.getY(),p.getZ());far.setNoAi(true);far.setNoGravity(true);h.getLevel().addFreshEntity(far);
        var rays=com.mdk.cosmetic.PedestalSkills.Skill.ARMOR_LIGHTNING;
        check(ArchonEffects.strike(p)==0,"Untrained helmet cannot cast rays");
        com.mdk.cosmetic.PedestalSkills.setLevel(p.getItemBySlot(EquipmentSlot.HEAD),rays,100);
        check(ArchonEffects.strike(p)>0 && !enemy.isAlive() && cow.getHealth()==cow.getMaxHealth() && far.getHealth()==far.getMaxHealth(),
                "Trained rays hit in-range hostiles only");
        check(ArchonEffects.strike(p)==0,"Rays obey cooldown");
        var other=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"archon-other"));other.setGameMode(GameType.SURVIVAL);check(ArchonEffects.rayDamage(p,other)==0,"Players are excluded by default");
        var real=new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),"archon-pvp"),net.minecraft.server.level.ClientInformation.createDefault());
        for(var slot:SLOTS)real.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(3,slot)));
        com.mdk.cosmetic.PedestalSkills.setLevel(real.getItemBySlot(EquipmentSlot.HEAD),rays,100);
        boolean old=h.getLevel().getServer().isPvpAllowed();try{h.getLevel().getServer().setPvpAllowed(true);CollectorEquipmentData.flag(real,"T3RayPlayers",true);check(ArchonEffects.rayDamage(real,other)==24,"Enabled player mode deals half of the learned damage");h.getLevel().getServer().setPvpAllowed(false);check(ArchonEffects.rayDamage(real,other)==0,"Server PvP setting is respected");}finally{h.getLevel().getServer().setPvpAllowed(old);}
        p.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
        check(ArchonEffects.rayDamage(p,far)==0,"Removing the learned helmet immediately disables its rays");
        enemy.discard();cow.discard();far.discard();h.succeed();
    }
    @GameTest(template="empty") public static void setHealthAndCinderAbilities(GameTestHelper h){
        var p=player(h);p.setHealth(12);
        int[] health={30,40,60,80};
        for(int tier=1;tier<=4;tier++){
            for(var slot:SLOTS)p.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(tier,slot)));
            ShardGuardEffects.update(p);
            check(p.getMaxHealth()==health[tier-1]&&p.getHealth()==12,"Full tier "+tier+" raises maximum without healing");
        }
        var menu=new CollectorEquipmentMenu(1,p.getInventory());
        CollectorEquipmentData.setFuel(p,new ItemStack(CollectorArmorFuel.currency(4)));
        check(!menu.clickMenuButton(p,14),"Old armor menu activation must remain disabled");
        PedestalSkills.setLevel(p.getItemBySlot(EquipmentSlot.HEAD),PedestalSkills.Skill.ARMOR_LIGHTNING,100);
        var origin=h.absolutePos(new BlockPos(2,35,2));p.setPos(origin.getX(),origin.getY(),origin.getZ());p.tickCount=7;
        var enemy=EntityType.CREEPER.create(h.getLevel());
        enemy.moveTo(p.getX()+5,p.getY(),p.getZ());enemy.setNoAi(true);enemy.setNoGravity(true);h.getLevel().addFreshEntity(enemy);
        ArchonEffects.strike(p);
        check(!enemy.isAlive() && CollectorArmorFuel.remaining(p,4)==0 && !CollectorEquipmentData.fuel(p).isEmpty(),
                "Learned T4 lightning strikes independently of charge");
        tick(p);
        check(p.canStandOnFluid(net.minecraft.world.level.material.Fluids.WATER.defaultFluidState())
                &&menu.clickMenuButton(p,26),"T4 boots offer water walking by default and can toggle it");
        ShardGuardEffects.update(p);
        check(!p.canStandOnFluid(net.minecraft.world.level.material.Fluids.WATER.defaultFluidState()),"Disabling water walking removes collision");
        check(CollectorArmorFuel.remaining(p,4)==1200&&CollectorEquipmentData.fuel(p).isEmpty(),
                "Equipment charge consumes one purified coin for regular movement abilities");
        p.setItemSlot(EquipmentSlot.FEET,ItemStack.EMPTY);ShardGuardEffects.update(p);
        check(p.getMaxHealth()==20,"Removing one piece removes the extra maximum health");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void exactArmorFuelAndFuelFreeHealth(GameTestHelper h) {
        var p = player(h);
        p.tickCount = 1;
        int[] expectedHealth = {30, 40, 60, 80};
        Item[] currency = {MDKCosmetic.POWER_ESSENCE.get(), MDKCosmetic.CHARGED_POWER_ESSENCE.get(),
                MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(), MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()};
        for (int tier = 1; tier <= 4; tier++) {
            for (var slot : SLOTS) p.setItemSlot(slot, new ItemStack(CollectorArmorTiers.piece(tier, slot)));
            ItemStack unwanted = new ItemStack(Items.EMERALD);
            CollectorEquipmentData.setFuel(p, unwanted);
            var menu = new CollectorEquipmentMenu(tier, p.getInventory());
            p.containerMenu = menu;
            var slot = menu.getSlot(CollectorEquipmentMenu.FUEL_SLOT);
            check(!slot.mayPlace(unwanted) && slot.mayPlace(new ItemStack(currency[tier - 1])),
                    "Only this tier's fuel can be inserted");
            tick(p);
            check(!CollectorArmorFuel.powered(p, tier) && slot.getItem().is(Items.EMERALD),
                    "Invalid fuel remains in the old slot and is not consumed");
            slot.set(new ItemStack(currency[tier - 1], 2));
            tick(p);
            int duration = tier == 4 ? 1200 : 2400;
            check(CollectorArmorFuel.remaining(p, tier) == duration && slot.getItem().getCount() == 1,
                    "Exactly one item starts a complete tier charge");
            tick(p);
            check(CollectorArmorFuel.remaining(p, tier) == duration - 1 && slot.getItem().getCount() == 1,
                    "Charge drains one tick without another payment");
            CollectorEquipmentData.set(p, "ArmorCharge" + tier, 1);
            tick(p);
            check(CollectorArmorFuel.remaining(p, tier) == duration && slot.getItem().isEmpty()
                            && CollectorEquipmentData.fuel(p).isEmpty(),
                    "Expiry refills from the open slot once and persists the spent fuel");
            CollectorEquipmentData.set(p, "ArmorCharge" + tier, 1);
            tick(p);
            check(!CollectorArmorFuel.powered(p, tier) && p.getMaxHealth() == expectedHealth[tier - 1],
                    "Full-set hearts persist after charge expiration");
        }
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=160) public static void exchangeUnlockCurrencyAndExactRareChances(GameTestHelper h){
        for(String slot:java.util.List.of("head","chest","legs","feet")){
            int offer=CollectorOffers.indexOfId("armor_t3_"+slot);
            check(offer>=0 && !CollectorOffers.purchasable(offer),"T3 comes from roulette and crafting");
            check(Math.abs(CollectorRoulette.chance(offer,false)-.0025)<1e-12,"Each T3 part is one quarter of its tier chance");
        }
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=80) public static void autoFeedUsesRealMemoryAndPreservesBowls(GameTestHelper h){
        var c=h.absolutePos(new BlockPos(2,5,2));base(h,c);memory(h,c);
        h.runAfterDelay(20,()->{var core=(CollectorMemoryCoreBlockEntity)h.getLevel().getBlockEntity(c.below(2));var p=player(h);core.access().placedBy(p);ArchonEffects.bindMemory(p,core);core.deposit(new ItemStack(Items.MUSHROOM_STEW));core.deposit(new ItemStack(Items.GOLDEN_APPLE));core.deposit(new ItemStack(Items.ROTTEN_FLESH));p.getFoodData().setFoodLevel(5);
            check(ArchonEffects.feedFromMemory(p)&&p.getFoodData().getFoodLevel()==11,"Native food consumption restores hunger from the actual memory entry");long bowls=0,apples=0,rotten=0;for(int i=0;i<core.types();i++){var s=core.view(i);if(s.is(Items.BOWL))bowls+=core.countAt(i);if(s.is(Items.GOLDEN_APPLE))apples+=core.countAt(i);if(s.is(Items.ROTTEN_FLESH))rotten+=core.countAt(i);}check(bowls==1&&apples==1&&rotten==1,"Return the bowl and leave special/harmful food untouched");
            h.getLevel().setBlock(c.below(2),Blocks.AIR.defaultBlockState(),3);check(!ArchonEffects.feedFromMemory(p),"A destroyed or replaced memory is never a source of phantom food");org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ARCHON_ABILITIES_OK: independent T3 controls, native movement, shared armor charge, PvP opt-in, tier-two exchange, exact rare odds and real storage food verified");h.succeed();});
    }
}
