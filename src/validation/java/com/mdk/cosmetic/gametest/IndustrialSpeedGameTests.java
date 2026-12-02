package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.LoggerFactory;

import static com.mdk.cosmetic.gametest.AutomationGameTests.check;

@GameTestHolder("mdkcosmetic_speed_validation")
@PrefixGameTestTemplate(false)
public final class IndustrialSpeedGameTests {
    @GameTest(template="automation_empty", timeoutTicks=270)
    public static void timedRockAndOreCycles(GameTestHelper game) {
        var world = game.getLevel();
        var generators = new CollectorGeologyBlockEntity[2];
        var tanks = new CollectorEssenceTank[2];
        for (int i=0; i<2; i++) {
            var pos = game.absolutePos(new BlockPos(4,3,4 + i*10));
            generators[i] = CollectorGeologyGameTests.machine(game,pos,false);
            var press = CollectorGeologyGameTests.machine(game,pos.east(7),true);
            world.setBlockAndUpdate(pos.east(9),CollectorEssenceIndustry.PIPE.get().defaultBlockState());
            tanks[i] = IndustryIntegrationGameTests.tank(world,pos.east(10));
            for (var machine : new CollectorGeologyBlockEntity[]{generators[i],press}) {
                var actor = AutomationGameTests.player(game,machine.getBlockPos());
                var menu = (CollectorGeologyMenu)machine.createMenu(i+1,actor.getInventory(),actor);
                if (i==1) max(menu,actor,1);
                machine.setItem(1,new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
                if (machine==press) machine.setItem(0,new ItemStack(Items.FLINT,10));
                check(menu.clickMenuButton(actor,0),"Start geology machine");
            }
        }
        game.runAfterDelay(246,()->{
            int slow=generators[0].getItem(2).getCount(), fast=generators[1].getItem(2).getCount();
            long first=tanks[0].amount(), second=tanks[1].amount();
            check(slow == 2 && fast >= 16 && first == 500 && second == 1000,
                    "Equal loaded time: rock "+slow+"/"+fast+", molten flint "+first+"/"+second);
            LoggerFactory.getLogger("mdk-speed").info("MDK_SPEED_ROCK {} {} COMPRESSOR {} {}",slow,fast,first,second);
            game.succeed();
        });
    }

    @GameTest(template="automation_empty",timeoutTicks=270)
    public static void timedBotanicalAndTimberCycles(GameTestHelper game) {
        var tanks = new CollectorEssenceTank[4];
        for (int family=0;family<2;family++) for(int tier=0;tier<2;tier++) {
            int i=family*2+tier;
            var at=game.absolutePos(new BlockPos(3+family*10,2,3+tier*10));
            var press=IndustryGameTests.press(game,at,family==1);
            tanks[i]=IndustryIntegrationGameTests.tank(game.getLevel(),at.east(3));
            var actor=AutomationGameTests.player(game,at);
            var menu=(CollectorLiquidProcessorMenu)press.createMenu(1,actor.getInventory(),actor);
            if(tier==1) max(menu,actor,1);
            press.setItem(0,new ItemStack(CollectorExtractCatalog.sourceItem(family==0?"edelweiss":"silver_fir"),16));
            press.setItem(1,new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
            check(menu.clickMenuButton(actor,0),"Start botanical processor");
        }
        game.runAfterDelay(246,()->{
            for(int i:new int[]{0,2}) {
                long slow=tanks[i].amount(),fast=tanks[i+1].amount();
                check(slow >= 1000 && slow<=1250 && fast>=1750,"Press "+i+" quantities: "+slow+" and "+fast);
                LoggerFactory.getLogger("mdk-speed").info("MDK_SPEED_PRESS {} {} {}",i,slow,fast);
            }
            game.succeed();
        });
    }

    @GameTest(template="automation_empty",timeoutTicks=1020)
    public static void timedRoofCoreAndLegacyFloorCore(GameTestHelper game) {
        var world=game.getLevel();
        var mixers=new CollectorExtractor[2];
        var tanks=new CollectorEssenceTank[2];
        var blend=CollectorExtractCatalog.BLENDS.getFirst();
        for(int i=0;i<2;i++) {
            var floor=game.absolutePos(new BlockPos(4,3,4 + i*10));
            var core=i==0?floor:floor.above(4);
            for(int y=0;y<5;y++) for(int z=-2;z<=2;z++) for(int x=-2;x<=2;x++) {
                if(!CollectorExtractor.shell(x,y,z))continue;
                var cell=floor.offset(x,y,z);
                var block=cell.equals(core)?CollectorEssenceIndustry.EXTRACTOR.get():CollectorEssenceIndustry.CASING.get();
                world.setBlockAndUpdate(cell,block.defaultBlockState());
            }
            world.setBlockAndUpdate(floor.east(3),CollectorEssenceIndustry.PIPE.get().defaultBlockState());
            tanks[i]=IndustryIntegrationGameTests.tank(world,floor.east(4));
            check(IndustryIntegrationGameTests.fill(tanks[i],blend.liquid().id(),12000),"Tank primed");
            mixers[i]=(CollectorExtractor)world.getBlockEntity(core);
            var actor=AutomationGameTests.player(game,core);
            var menu=(CollectorExtractorMenu)mixers[i].createMenu(1,actor.getInventory(),actor);
            check(mixers[i].base().equals(floor),"Both assemblies use the same casing coordinates");
            if(i==1) max(menu,actor,9);
            mixers[i].setItem(CollectorExtractor.FUEL,new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
            check(menu.clickMenuButton(actor,CollectorExtractor.HARDEN) && menu.clickMenuButton(actor,CollectorExtractorMenu.TOGGLE),"Start hardening");
        }
        game.runAfterDelay(990,()->{
            int slow=mixers[0].getItem(CollectorExtractor.OUTPUT).getCount(),fast=mixers[1].getItem(CollectorExtractor.OUTPUT).getCount();
            check(slow>0 && fast>slow,"Hardened outputs at equal time "+slow+" and "+fast);
            check(tanks[1].amount()<tanks[0].amount(),"Faster mixer consumed more blend");
            LoggerFactory.getLogger("mdk-speed").info("MDK_SPEED_MIXER {} {}",slow,fast);
            game.succeed();
        });
    }

    private static void max(AbstractContainerMenu menu,net.minecraft.server.level.ServerPlayer actor,int button) {
        actor.getAbilities().instabuild=false;
        check(!menu.clickMenuButton(actor,button),"Reject unfunded upgrade");
        actor.getInventory().setItem(8,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),8));
        check(menu.clickMenuButton(actor,button) && actor.getInventory().getItem(8).isEmpty(),"Charge exactly eight shards for level two");
        actor.getAbilities().instabuild=true;
        for(int level=3;level<=10;level++) check(menu.clickMenuButton(actor,button),"Buy level "+level);
        check(!menu.clickMenuButton(actor,button),"Reject level eleven");
    }
}
