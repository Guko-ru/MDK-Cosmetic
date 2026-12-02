package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import java.util.*;

@net.neoforged.neoforge.gametest.GameTestHolder("mdkcosmetic_validation")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class CinderGameTests {
    static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    static ServerPlayer player(GameTestHelper h){var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"cinder-test"));p.setGameMode(GameType.SURVIVAL);MachineGameTests.gear(p,4);return p;}
    static List<ItemStack> recipe(EquipmentSlot part,int permutation){
        var a=new ArrayList<ItemStack>();int[][] order={{0,1,2},{0,2,1},{1,0,2},{1,2,0},{2,0,1},{2,1,0}};
        Item[] centers=part==null?new Item[]{CollectorDevices.X.get().asItem(),CollectorDevices.Y.get().asItem(),CollectorDevices.Z.get().asItem()}:new Item[]{CollectorArmorTiers.piece(1,part),CollectorArmorTiers.piece(2,part),CollectorArmorTiers.piece(3,part)};
        for(int face=0;face<3;face++)for(int cell=0;cell<9;cell++)a.add(new ItemStack(cell==4?centers[order[permutation][face]]:part==null?Items.ENDER_EYE:cell==1?MDKCosmetic.COLLECTOR_SOUL.get():cell==7?CollectorDevices.STABLE.get().asItem():Items.NETHERITE_BLOCK));return a;
    }
    static void shell(net.minecraft.server.level.ServerLevel l,BlockPos c){MachineGameTests.build(l,c,true);for(var side:new Direction[]{Direction.WEST,Direction.SOUTH,Direction.EAST})for(int y=-1;y<=1;y++)for(int n=-1;n<=1;n++)l.setBlock(c.offset(side.getStepX()*2+side.getStepZ()*n,y,side.getStepZ()*2+side.getStepX()*n),MDKCosmetic.COLLECTOR_METEOR_BLOCK.get().defaultBlockState(),3);}
    static void insert(CollectorMemoryCoreBlockEntity core,ServerPlayer p,List<ItemStack> stacks){
        core.access().placedBy(p);
        for(int i=0;i<27;i++){
            p.setItemInHand(InteractionHand.MAIN_HAND,stacks.get(i).copy());
            check(core.assembly().interact(p,core.assembly().position(i),core.assembly().side(i/9)),"Face placement rejected "+i);
            check(p.getMainHandItem().isEmpty(),"Exactly one item must be taken per attachment");
        }
    }
    static long count(CollectorMemoryCoreBlockEntity core,Item item){long n=0;for(int i=0;i<core.types();i++)if(core.view(i).is(item))n+=core.countAt(i);return n;}

    @GameTest(template="empty") public static void allRecipePermutationsAndStrictSurrounds(GameTestHelper h){
        for(int permutation=0;permutation<6;permutation++){
            check(CollectorMeteorRecipes.match(recipe(null,permutation)).output().is(CollectorDevices.STABLE.get().asItem()),"XYZ centres may be in every order");
            for(var part:SLOTS){var r=recipe(part,permutation);check(CollectorMeteorRecipes.match(r).output().is(CinderRegistry.item(part)),"T1/T2/T3 order independent for "+part);r.set(0,new ItemStack(Items.NETHERITE_INGOT));check(CollectorMeteorRecipes.match(r)==null,"All eighteen surrounding blocks must be netherite blocks");}
        }
        var wrong=recipe(null,0);wrong.set(13,wrong.get(4).copy());check(CollectorMeteorRecipes.match(wrong)==null,"Duplicate axes cannot make the stable device");wrong=recipe(EquipmentSlot.HEAD,0);wrong.set(13,new ItemStack(CollectorArmorTiers.piece(2,EquipmentSlot.CHEST)));check(CollectorMeteorRecipes.match(wrong)==null,"Armour parts cannot be mixed");wrong=recipe(null,0);wrong.set(26,ItemStack.EMPTY);check(CollectorMeteorRecipes.match(wrong)==null,"No incomplete 26-item craft");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=700) public static void fiveAutomaticCraftsPersistAndConsumeExactlyOnce(GameTestHelper h){
        var c=h.absolutePos(new BlockPos(4,7,4));shell(h.getLevel(),c);var p=player(h);
        h.runAfterDelay(35,()->{var core=(CollectorMemoryCoreBlockEntity)h.getLevel().getBlockEntity(c.below(2));check(CollectorVoidPortalController.hasFinalShell(h.getLevel(),c),"Real three-sided meteor shell");insert(core,p,recipe(null,3));check(core.assembly().working(),"Correct last placement starts automatically");var saved=core.exportMemory(h.getLevel().registryAccess());check(saved.contains("MeteorAssembly"),"Attachments are in portable memory");core.importMemory(saved,h.getLevel().registryAccess());check(!core.assembly().working()&&!core.assembly().isEmpty(),"Reload retains all inputs and safely restarts progress");});
        for(int n=0;n<5;n++){final int step=n;h.runAfterDelay(152+n*115,()->{var core=(CollectorMemoryCoreBlockEntity)h.getLevel().getBlockEntity(c.below(2));Item output=step==0?CollectorDevices.STABLE.get().asItem():CinderRegistry.item(SLOTS[step-1]);check(count(core,output)==1&&core.assembly().isEmpty(),"Exactly one result and no remaining inputs for craft "+step);check(CollectorVoidPortalController.hasFinalShell(h.getLevel(),c),"Nine visual explosions cannot destroy the machine");if(step<4)insert(core,p,recipe(SLOTS[step],step));else {check(core.types()==5,"One stable device and all four T4 results");h.succeed();}});}
    }
    @GameTest(template="empty",timeoutTicks=170) public static void cancellationAndBreakingReturnInputsWithoutOutput(GameTestHelper h){
        var c=h.absolutePos(new BlockPos(4,7,4));shell(h.getLevel(),c);var p=player(h);
        h.runAfterDelay(35,()->{var core=(CollectorMemoryCoreBlockEntity)h.getLevel().getBlockEntity(c.below(2));insert(core,p,recipe(null,0));p.setShiftKeyDown(true);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);core.assembly().interact(p,core.assembly().position(4),core.assembly().side(0));p.setShiftKeyDown(false);check(!core.assembly().working()&&core.assembly().item(4).isEmpty()&&p.getInventory().countItem(CollectorDevices.X.get().asItem())==1,"Shift-click cancels and returns the exact centre");var pos=core.assembly().position(0);h.getLevel().setBlock(pos,Blocks.AIR.defaultBlockState(),3);check(core.assembly().item(0).isEmpty(),"Breaking a panel slot removes its stored attachment");check(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(1)).stream().anyMatch(e->e.getItem().is(Items.ENDER_EYE)),"Broken meteor returns its attached item");});
        h.runAfterDelay(150,()->{var core=(CollectorMemoryCoreBlockEntity)h.getLevel().getBlockEntity(c.below(2));check(core.types()==0,"Canceled/incomplete assembly never grants output");h.succeed();});
    }
    @GameTest(template="empty",timeoutTicks=100) public static void breakingMemoryTurnsOffLinkedPowerAndRebuildRestoresIt(GameTestHelper h){
        var c=h.absolutePos(new BlockPos(4,7,4));MachineGameTests.build(h.getLevel(),c,true);var p=player(h);
        h.runAfterDelay(35,()->{var core=(CollectorMemoryCoreBlockEntity)h.getLevel().getBlockEntity(c.below(2));core.resonance().bind(p);check(core.resonance().powered(),"Completed memory powers linked gradients");var at=c.offset(-2,0,-2);h.getLevel().setBlock(at,Blocks.AIR.defaultBlockState(),3);check(!core.resonance().powered()&&!core.getUpdateTag(h.getLevel().registryAccess()).getBoolean("MemoryPowered"),"Removing casing immediately broadcasts power off");check(core.resonance().owner().equals(p.getUUID()),"Power loss preserves link ownership");h.getLevel().setBlock(at,MDKCosmetic.COLLECTOR_MEMORY_CASING.get().defaultBlockState(),3);});
        h.runAfterDelay(60,()->{var core=(CollectorMemoryCoreBlockEntity)h.getLevel().getBlockEntity(c.below(2));check(core.resonance().powered()&&core.resonance().owner().equals(p.getUUID()),"Rebuilding resumes the original binding");h.succeed();});
    }
    @GameTest(template="empty") public static void t4IndependentControlsCapsAndNativeAttributes(GameTestHelper h){
        var p=player(h);CollectorEquipmentData.setFuel(p,new ItemStack(CollectorArmorFuel.currency(4),2));var m=new CollectorEquipmentMenu(1,p.getInventory());p.containerMenu=m;
        for(int id:new int[]{1,2,5,10,12,13,140,240,308,420,20,23,24,25,590,640})check(m.clickMenuButton(p,id),"T4 rejects "+id);
        for(int id:new int[]{141,241,309,421,591,641})check(!m.clickMenuButton(p,id),"Forged slider exceeds cap "+id);
        p.getAbilities().flying=true;p.setAirSupply(1);p.tickCount=20;CollectorEquipmentEffects.onTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));
        check(Math.abs(p.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE)-10)<1e-6,"Native block interaction attribute reaches ten metres");check(Math.abs(p.getAttributeValue(net.neoforged.neoforge.common.NeoForgeMod.SWIM_SPEED)-5)<1e-6,"Native swimming reaches five times base speed");check(Math.abs(p.getAttributeValue(Attributes.MOVEMENT_SPEED)/p.getAttribute(Attributes.MOVEMENT_SPEED).getBaseValue()-5)<1e-6,"Native walking reaches five times base speed");check(Math.abs(p.getAbilities().getFlyingSpeed()-.25)<1e-6&&CollectorArmorFuel.remaining(p,4)==1200,"T4 five-times flight and a one-minute purified coin charge");check(p.hasEffect(CinderRegistry.LAVA_VISION)&&p.hasEffect(CinderRegistry.LAVA_WALK)&&p.canStandOnFluid(Fluids.LAVA.defaultFluidState()),"Lava vision and lava surface walking are live effects");p.setShiftKeyDown(true);check(!p.canStandOnFluid(Fluids.LAVA.defaultFluidState()),"Sneaking deliberately dives through the lava surface");p.setShiftKeyDown(false);
        check(p.getAirSupply()==p.getMaxAirSupply()&&p.hasEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION)&&p.hasEffect(MDKCosmetic.ARCHON_UNHINDERED),"Inherited head and slow immunity work on T4");check(CollectorEquipmentData.get(p,"T3Speed")==0&&!CollectorEquipmentData.flag(p,"T3Flight")&&!CollectorEquipmentData.flag(p,"T3NightVision"),"T4 settings cannot overwrite T3");
        MachineGameTests.gear(p,3);p.tickCount=40;CollectorEquipmentEffects.onTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));check(!p.hasEffect(CinderRegistry.LAVA_VISION)&&!p.hasEffect(CinderRegistry.LAVA_WALK)&&Math.abs(p.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE)-4.5)<1e-6&&Math.abs(p.getAttributeValue(net.neoforged.neoforge.common.NeoForgeMod.SWIM_SPEED)-1)<1e-6,"Unequipping removes every T4-only modifier");check(!m.clickMenuButton(p,20)&&!m.clickMenuButton(p,590)&&!m.clickMenuButton(p,140),"Lower tiers cannot forge T4 controls");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=50) public static void actualSixtyArmourAndFireImmunity(GameTestHelper h){
        var entity=EntityType.ARMOR_STAND.create(h.getLevel());var at=h.absolutePos(new BlockPos(2,3,2));entity.moveTo(at.getX(),at.getY(),at.getZ());entity.setNoGravity(true);for(var slot:SLOTS)entity.setItemSlot(slot,new ItemStack(CollectorArmorTiers.piece(4,slot)));h.getLevel().addFreshEntity(entity);
        h.runAfterDelay(5,()->{check(Math.abs(entity.getAttributeValue(Attributes.ARMOR)-60)<1e-6,"Native vanilla armour attribute must actually retain sixty, not clamp at thirty");check(entity.getAttributeValue(Attributes.ARMOR_TOUGHNESS)>0,"Native toughness remains applied");var p=player(h);CollectorEquipmentData.flag(p,"T4FireImmunity",true);CollectorEquipmentData.set(p,"ArmorCharge4",1200);p.setRemainingFireTicks(100);var event=new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(p,new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().lava(),8));CinderEffects.onDamage(event);check(event.isCanceled()&&!p.isOnFire(),"Charged T4 leggings cancel actual lava-tagged damage");p.setItemSlot(EquipmentSlot.LEGS,new ItemStack(CollectorArmorTiers.piece(3,EquipmentSlot.LEGS)));var ordinary=new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(p,new net.neoforged.neoforge.common.damagesource.DamageContainer(p.damageSources().lava(),8));CinderEffects.onDamage(ordinary);check(!ordinary.isCanceled(),"Stored toggle cannot protect another tier");entity.discard();h.succeed();});
    }
    @GameTest(template="empty") public static void infernoIgnitesCreaturesAndFlammableWorldBlocks(GameTestHelper h){
        var p=player(h);var at=h.absolutePos(new BlockPos(3,8,3));p.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);var near=EntityType.COW.create(h.getLevel());near.moveTo(p.getX()+3,p.getY(),p.getZ());near.setNoAi(true);near.setNoGravity(true);h.getLevel().addFreshEntity(near);var far=EntityType.COW.create(h.getLevel());far.moveTo(p.getX()+11,p.getY(),p.getZ());far.setNoAi(true);far.setNoGravity(true);h.getLevel().addFreshEntity(far);h.getLevel().setBlock(at.south(4),Blocks.OAK_PLANKS.defaultBlockState(),3);
        check(CinderEffects.ignite(p)==0&&!near.isOnFire(),"Untrained T4 cannot ignite creatures");
        CollectorEquipmentData.set(p,"ArmorCharge4",1200);
        com.mdk.cosmetic.PedestalSkills.setLevel(p.getItemBySlot(EquipmentSlot.CHEST),com.mdk.cosmetic.PedestalSkills.Skill.INFERNO,100);
        CinderEffects.ignite(p);check(near.isOnFire()&&!far.isOnFire()&&!p.isOnFire(),"Aura burns creatures only within ten blocks and excludes its owner");boolean fire=false;for(var d:Direction.values())fire|=h.getLevel().getBlockState(at.south(4).relative(d)).is(Blocks.FIRE);check(fire,"Inferno also ignites flammable blocks in the world");check(!CollectorEquipmentData.flag(p,"T4InfernoPlayers"),"PvP inferno is disabled by default");near.discard();far.discard();h.succeed();
    }
    @GameTest(template="empty") public static void allWayfindersSurviveExplosions(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,4,3));int x=0;for(var block:List.of(CollectorDevices.X.get(),CollectorDevices.Y.get(),CollectorDevices.Z.get(),CollectorDevices.STABLE.get())){var pos=at.offset(x++*3,0,0);h.getLevel().setBlock(pos,block.defaultBlockState(),3);check(Float.isInfinite(block.getExplosionResistance(block.defaultBlockState(),h.getLevel(),pos,null)),"Infinite explosion resistance for every wayfinder");h.getLevel().explode(null,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,4,Level.ExplosionInteraction.TNT);check(h.getLevel().getBlockState(pos).is(block),"Actual TNT explosion cannot destroy wayfinder");}h.succeed();
    }
    @GameTest(template="empty") public static void builtInTeleportNeedsActualFullSetAndCurrentMenu(GameTestHelper h){
        var p=player(h);p.getInventory().clearContent();MachineGameTests.gear(p,4);p.containerMenu=new CollectorEquipmentMenu(8,p.getInventory());
        check(!CinderTeleportPayload.perform(p,8,0,100,0),"Built-in teleport cannot run without a charge");
        CollectorEquipmentData.set(p,"ArmorCharge4",1200);
        check(!CinderTeleportPayload.perform(p,7,0,100,0)&&!CinderTeleportPayload.perform(p,8,30000000,100,0),"Stale menus and out-of-world requests fail");
        check(CinderTeleportPayload.perform(p,8,0,100,0)&&CollectorArmorFuel.remaining(p,4)==1200,"A valid full-set teleport uses the existing charge without a second fee");
        p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(CollectorArmorTiers.piece(3,EquipmentSlot.CHEST)));p.containerMenu=new CollectorEquipmentMenu(9,p.getInventory());check(!CinderTeleportPayload.perform(p,9,0,100,0),"Mixing one lower-tier piece disables built-in teleport");h.succeed();
    }
}
