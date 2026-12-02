package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorMemoryAutomation;
import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorAutocraftSpire;
import com.mdk.cosmetic.CollectorAutocraft;
import com.mdk.cosmetic.CollectorLinkBlockEntity;
import com.mdk.cosmetic.CollectorLinkMenu;
import com.mdk.cosmetic.CollectorAutocraftSpireBlockEntity;
import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class AutocraftGameTests {
    private static CompoundTag step(String recipe, int amount) {
        var value = new CompoundTag();
        value.putString("Recipe",recipe);
        value.putInt("Amount",amount);
        return value;
    }

    private static void queue(CollectorMemoryCoreBlockEntity core, CompoundTag... steps) {
        queue(core,false,steps);
    }

    private static void queue(CollectorMemoryCoreBlockEntity core, boolean meteor, CompoundTag... steps) {
        var task = new CompoundTag();
        task.putInt("Id",1);
        task.putString("Name","Test autocraft");
        task.putBoolean("Running",true);
        task.putBoolean("Meteor",meteor);
        var sub = new ListTag();
        for (var step : steps) sub.add(step);
        task.put("Steps",sub);
        var tasks = new ListTag();
        tasks.add(task);
        var queue = new CompoundTag();
        queue.put("Tasks",tasks);
        var provider = core.getLevel().registryAccess();
        var data = core.exportMemory(provider);
        data.put("Autocraft",queue);
        core.importMemory(data,provider);
    }

    private static long count(CollectorMemoryCoreBlockEntity core, Item item) {
        return CollectorMemoryAutomation.count(core,new ItemStack(item));
    }

    @GameTest(template="automation_empty")
    public static void catalogueExpandsVanillaAndModdedTagRecipes(GameTestHelper helper) {
        var level = helper.getLevel();
        try {
            var catalog = CollectorAutocraft.class.getDeclaredMethod("catalog",net.minecraft.server.level.ServerLevel.class,boolean.class);
            catalog.setAccessible(true);
            var entries = (java.util.List<?>)catalog.invoke(null,level,true);
            var rows = entries.stream().map(CollectorAutocraft.RecipeEntry.class::cast).toList();
            var charcoal = rows.stream().filter(row -> row.output().is(Items.CHARCOAL)).map(row -> row.input().getItem()).toList();
            var logs = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ITEM)
                    .getTagOrEmpty(net.minecraft.tags.ItemTags.LOGS_THAT_BURN);
            for (var log : logs) AutomationGameTests.check(charcoal.contains(log.value()),"Charcoal input missing: " + log);
            var modded = rows.stream().filter(row -> row.id().toString().equals("mdkcosmetic_validation:autosmelting_custom"))
                    .map(row -> row.input().getItem()).toList();
            AutomationGameTests.check(modded.size()==3 && modded.containsAll(java.util.List.of(Items.CALCITE,Items.TUFF,
                    MDKCosmetic.POWER_ESSENCE.get())),"Every modded tag ingredient must have its own catalogue row");
            helper.succeed();
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    @GameTest(template="automation_empty",timeoutTicks=130)
    public static void taskPurchasesCrossOldLimitAndOnlySendRequestedDetails(GameTestHelper helper) {
        AutomationGameTests.machine(helper,core -> {
            var level = helper.getLevel();
            var pos = core.getBlockPos().above(2).north();
            var link = (CollectorLinkBlockEntity)level.getBlockEntity(pos);
            var player = AutomationGameTests.player(helper,pos);
            core.access().placedBy(player);
            var menu = (CollectorLinkMenu)link.createMenu(7,player.getInventory(),player);
            var regular = MDKCosmetic.CHARGED_POWER_ESSENCE.get();
            var purified = MDKCosmetic.PURIFIED_COLLECTOR_COIN.get();
            for (int i=0;i<16;i++) core.deposit(new ItemStack(regular,64));
            core.deposit(new ItemStack(purified,32));
            try {
                var method = CollectorAutocraft.class.getDeclaredMethod("handle",net.minecraft.server.level.ServerLevel.class,
                        net.minecraft.server.level.ServerPlayer.class,CollectorLinkMenu.class,CollectorAutocraft.Request.class);
                method.setAccessible(true);
                var step = new CollectorAutocraft.StepInput(net.minecraft.resources.ResourceLocation.withDefaultNamespace("stick"),4);
                for (int i=1;i<=33;i++) {
                    var request = new CollectorAutocraft.Request(7,1,-1,"Test " + i,false,java.util.List.of(step),-1,false,0,-1);
                    var state = (CollectorAutocraft.Snapshot)method.invoke(core.autocraft(),level,player,menu,request);
                    AutomationGameTests.check(state.result().equals("saved") && state.boughtTasks()==i,
                            "The next paid task is accepted and recorded");
                    if (i==32) AutomationGameTests.check(count(core,regular)==0 && count(core,purified)==32,
                            "First thirty-two tasks use only regular coins");
                }
                var request = new CollectorAutocraft.Request(7,0,-1,"",false,java.util.List.of(),-1,false,2,33);
                var state = (CollectorAutocraft.Snapshot)method.invoke(core.autocraft(),level,player,menu,request);
                AutomationGameTests.check(count(core,purified)==0 && state.taskTotal()==33 && state.tasks().size()==1
                                && state.tasks().getFirst().steps().isEmpty() && state.detail().steps().size()==1,
                        "Thirty-third task pays purified coins and separate details are available");
                var provider = level.registryAccess();
                core.importMemory(core.exportMemory(provider),provider);
                state = (CollectorAutocraft.Snapshot)method.invoke(core.autocraft(),level,player,menu,request);
                AutomationGameTests.check(state.boughtTasks()==33 && state.taskTotal()==33 && state.detail().id()==33,
                        "The queue and pricing tier survive reload beyond the old cap");
                helper.succeed();
            } catch (ReflectiveOperationException error) {
                throw new AssertionError(error);
            }
        });
    }

    @GameTest(template="automation_empty",timeoutTicks=160)
    public static void finiteOrderAndRepeatingStepsSurviveWaitingAndSerialization(GameTestHelper helper) {
        AutomationGameTests.machine(helper,core -> {
            core.deposit(new ItemStack(Items.IRON_INGOT,2));
            core.deposit(new ItemStack(Items.COAL,1));
            queue(core,step("minecraft:torch",0),step("minecraft:stick",4),step("minecraft:shears",1));
            helper.runAfterDelay(26,() -> {
                AutomationGameTests.check(count(core,Items.IRON_INGOT)==2 && count(core,Items.SHEARS)==0,
                        "The second finite step cannot run ahead of a waiting first step");
                var provider = helper.getLevel().registryAccess();
                core.importMemory(core.exportMemory(provider),provider);
                core.deposit(new ItemStack(Items.OAK_PLANKS,2));
                helper.runAfterDelay(42,() -> {
                    AutomationGameTests.check(count(core,Items.STICK)==3 && count(core,Items.TORCH)==4
                            && count(core,Items.SHEARS)==1 && count(core,Items.IRON_INGOT)==0,
                            "Reloaded finite steps finish in order and the infinite step runs alongside them");
                    var task = core.exportMemory(provider).getCompound("Autocraft").getList("Tasks",10).getCompound(0);
                    AutomationGameTests.check(task.getBoolean("Running"),"The repeating step keeps its task running");
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template="automation_empty",timeoutTicks=130)
    public static void shapedCraftCreditsRemaindersAndStopsExactlyAtTarget(GameTestHelper helper) {
        AutomationGameTests.machine(helper,core -> {
            core.deposit(new ItemStack(Items.MILK_BUCKET,3));
            core.deposit(new ItemStack(Items.WHEAT,3));
            core.deposit(new ItemStack(Items.SUGAR,2));
            core.deposit(new ItemStack(Items.EGG));
            queue(core,step("minecraft:cake",1));
            helper.runAfterDelay(32,() -> {
                AutomationGameTests.check(count(core,Items.CAKE)==1 && count(core,Items.BUCKET)==3
                        && count(core,Items.MILK_BUCKET)==0 && count(core,Items.WHEAT)==0,
                        "One shaped craft spends ingredients and returns the three empty buckets");
                var task = core.exportMemory(helper.getLevel().registryAccess())
                        .getCompound("Autocraft").getList("Tasks",10).getCompound(0);
                AutomationGameTests.check(!task.getBoolean("Running") && task.getList("Steps",10).getCompound(0).getInt("Completed")==1,
                        "The finite task is complete and no further crafting is scheduled");
                helper.succeed();
            });
        });
    }

    @GameTest(template="automation_empty",timeoutTicks=240)
    public static void moonSpireDisconnectionCancelsMeteorCraftBeforeCommit(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(6,7,6));
        var base = center.below(2);
        CinderGameTests.shell(level,center);
        helper.runAfterDelay(32,() -> {
            var core = (CollectorMemoryCoreBlockEntity)level.getBlockEntity(base);
            core.resonance().updatePower();
            var block = MDKCosmetic.COLLECTOR_AUTOCRAFT_SPIRE.get();
            var state = block.defaultBlockState();
            for (Direction side : new Direction[]{Direction.EAST,Direction.WEST,Direction.SOUTH}) {
                var pos = base.relative(side,5);
                level.setBlockAndUpdate(pos,state);
                block.setPlacedBy(level,pos,state,null,ItemStack.EMPTY);
            }
            AutomationGameTests.check(CollectorAutocraftSpire.ready(core),"Three spires connect");
            var shard = MDKCosmetic.POWER_ESSENCE.get();
            var prize = MDKCosmetic.GREED_ORB.get();
            core.deposit(new ItemStack(shard,8));
            core.deposit(new ItemStack(Items.GOLDEN_APPLE,18));
            core.deposit(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
            queue(core,true,step("mdkcosmetic:meteor_autocraft/greed_orb",1));
            helper.runAfterDelay(25,() -> {
                var east = base.east(5);
                var west = (CollectorAutocraftSpireBlockEntity)level.getBlockEntity(base.west(5));
                AutomationGameTests.check(west.start()>=0 && count(core,shard)==8 && count(core,prize)==0,
                        "The meteor beam plays before stock is debited");
                level.removeBlock(east.above(),false);
                helper.runAfterDelay(18,() -> {
                    AutomationGameTests.check(west.start()<0 && count(core,shard)==8 && count(core,prize)==0,
                            "A missing spire interrupts the cast without losing inventory");
                    level.setBlockAndUpdate(east,state);
                    block.setPlacedBy(level,east,state,null,ItemStack.EMPTY);
                    helper.runAfterDelay(128,() -> {
                        AutomationGameTests.check(count(core,shard)==0 && count(core,Items.GOLDEN_APPLE)==0
                                && count(core,Items.ENCHANTED_GOLDEN_APPLE)==0 && count(core,prize)==1,
                                "After reconnecting, one successful meteor craft consumes the exact 27 ingredients");
                        helper.succeed();
                    });
                });
            });
        });
    }
}
