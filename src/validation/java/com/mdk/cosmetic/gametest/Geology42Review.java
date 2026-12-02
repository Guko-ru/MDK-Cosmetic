package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorGeology.Stone;
import com.mdk.cosmetic.CollectorGeologyBlockEntity;
import com.mdk.cosmetic.CollectorGeologyMenu;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.EnumSet;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class Geology42Review {
    private static final BlockPos CENTER = new BlockPos(42, 98, 42);
    private static final BlockPos PANEL = CENTER.north();
    private static final java.util.List<Stone> ORES = java.util.List.of(Stone.MALACHITE, Stone.SPHALERITE,
            Stone.CASSITERITE, Stone.CINNABAR, Stone.WOLFRAMITE, Stone.NETHER_PYRITE, Stone.VOID_OPAL, Stone.ASTRAL_BERYL);
    private static final int[] LEVELS = {5, 6, 6, 7, 8, 9, 10, 10};

    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    private static CollectorGeologyBlockEntity machine(MinecraftServer server) {
        return (CollectorGeologyBlockEntity)server.overworld().getBlockEntity(PANEL);
    }
    private static ServerPlayer owner(MinecraftServer server) {
        return server.getPlayerList().getPlayers().stream().filter(p -> !p.getGameProfile().getName().equals("OrePeer")).findFirst().orElseThrow();
    }
    private static void await(LegacyClientContext c, LanClientFixture f, String why, Predicate<CollectorGeologyMenu> test) {
        f.await(c,why,180,mc -> mc.player != null && mc.player.containerMenu instanceof CollectorGeologyMenu m && test.test(m));
    }
    private static boolean output(CollectorGeologyMenu m, Stone recipe, int count) {
        var stack = m.getSlot(2).getItem();
        return stack.is(recipe.output().asItem()) && stack.getCount() == count;
    }
    private static void upgrade(LegacyClientContext c, LanClientFixture f, int level) {
        IndustryClientTest.click(c,110,276);
        await(c,f,"synchronized paid level " + level,m -> m.tier() == level);
    }

    static void host(LegacyClientContext c, LegacyClientContext.Server world, LanClientFixture f) {
        world.runOnServer(server -> {
            var level = server.overworld();
            for (var pos : BlockPos.betweenClosed(CENTER.offset(-4,-2,-5),CENTER.offset(4,-2,4)))
                level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            for (var pos : BlockPos.betweenClosed(CENTER.offset(-1,-1,-1),CENTER.offset(1,1,1)))
                if (!pos.equals(CENTER)) level.setBlockAndUpdate(pos,CollectorGeology.CASING.get().defaultBlockState());
            level.setBlockAndUpdate(PANEL,CollectorGeology.GENERATOR.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH));
            var machine = machine(server);
            var main = owner(server);
            var all = EnumSet.allOf(Stone.class);
            check(all.size()==18 && ORES.size()==CollectorGeology.Ore.values().length,"nine rocks, one vanilla iron, eight mineral ores");
            check(Stone.IRON_ORE.input==Items.CALCITE && Stone.IRON_ORE.tier==5,"iron unlock and calcite input");
            for(int i=0;i<ORES.size();i++) check(ORES.get(i).input==Items.IRON_ORE && ORES.get(i).tier==LEVELS[i],"mineral catalog " + ORES.get(i));
            for(var p : server.getPlayerList().getPlayers()){
                p.closeContainer();p.setGameMode(GameType.SURVIVAL);p.getInventory().clearContent();
                p.teleportTo(level,CENTER.getX()+.5,CENTER.getY()-1,CENTER.getZ()-3.5,0,0);p.openMenu(machine);
            }
            // Production genuinely begins with cobblestone. No iron or mod ores are given to the machine.
            machine.setItem(0,new ItemStack(Items.COBBLESTONE,8));
            machine.setItem(1,new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
            int due=0;
            for(int i=1;i<10;i++)due+=CollectorGeologyMenu.upgradeCost(i);
            while(due>0){int stack=Math.min(64,due);main.getInventory().add(new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),stack));due-=stack;}
            var m=(CollectorGeologyMenu)main.containerMenu;
            for(var recipe:ORES) check(!m.clickMenuButton(main,16+recipe.ordinal()),"level-one gate " + recipe);
            check(!m.clickMenuButton(main,16+Stone.IRON_ORE.ordinal()),"level-one iron gate");
            check(machine.canPlaceItemThroughFace(0,new ItemStack(Items.CALCITE),Direction.UP)
                    && machine.canPlaceItemThroughFace(0,new ItemStack(Items.IRON_ORE),Direction.UP)
                    && !machine.canPlaceItemThroughFace(0,new ItemStack(Items.IRON_INGOT),Direction.UP),"hopper accepts only supported raw materials");
        });
        await(c,f,"two players viewing generator",m->m.tier()==1);
        for(int level=2;level<=5;level++)upgrade(c,f,level);
        IndustryClientTest.click(c,88,249);
        await(c,f,"native Rocks tab calcite recipe",m->m.selection()==Stone.CALCITE.ordinal());
        IndustryClientTest.click(c,310,150);
        await(c,f,"eight calcite from cobble",m->output(m,Stone.CALCITE,8)&&m.getSlot(0).getItem().isEmpty());
        IndustryClientTest.click(c,148,65); // Ores page
        IndustryClientTest.click(c,89,89);  // iron
        await(c,f,"native Ores tab iron recipe",m->m.selection()==Stone.IRON_ORE.ordinal());
        world.runOnServer(s->{
            var m=machine(s);
            check(m.canPlaceItem(0,m.getItem(2)),"calcite accepted");
            m.setItem(0,m.removeItem(2,8));
        });
        await(c,f,"eight iron ore from calcite",m->output(m,Stone.IRON_ORE,8)&&m.getSlot(0).getItem().isEmpty());
        world.runOnServer(s->{
            var m=machine(s);
            check(m.getItem(1).isEmpty(),"paid a single shard");
            check(owner(s).getInventory().add(m.removeItem(2,8)),"store eight actual iron ore");
        });
        int tier=5;
        for(int i=0;i<ORES.size();i++){
            var recipe=ORES.get(i);
            if(tier<recipe.tier){
                world.runOnServer(s->check(!((CollectorGeologyMenu)owner(s).containerMenu).clickMenuButton(owner(s),16+recipe.ordinal()),"server rejects early " + recipe));
                upgrade(c,f,++tier);
            }
            IndustryClientTest.click(c,90,89+20*(i+1));
            await(c,f,"selected "+recipe,m->m.selection()==recipe.ordinal());
            world.runOnServer(s->{
                var m=machine(s);var inv=owner(s).getInventory();
                int slot=inv.findSlotMatchingItem(new ItemStack(Items.IRON_ORE));
                check(slot>=0,"iron produced by preceding stage");
                m.setItem(0,inv.removeItem(slot,1));
            });
            await(c,f,"one "+recipe+" from one iron",m->output(m,recipe,1)&&m.getSlot(0).getItem().isEmpty());
            f.signal("ore-ready-"+i);
            final int stage=i;
            f.await(c,"peer saw "+recipe,120,mc->f.has("ore-seen-"+stage));
            if(i==ORES.size()-1){c.runOnClient(mc->{mc.gui.getChat().clearMessages(true);mc.getToasts().clear();});c.takeScreenshot("generator-42-ores");}
            world.runOnServer(s->{
                var machine=machine(s);
                var product=machine.removeItem(2,1);
                check(CollectorGeology.liquidFor(product)!=null,"accepted by compressor: "+recipe);
                check(machine.saveWithoutMetadata(s.registryAccess()).getInt("Stone")==recipe.ordinal(),"selected ore survives save");
            });
        }
        world.runOnServer(s->{
            var inv=owner(s).getInventory();
            check(inv.countItem(Items.IRON_ORE)==0 && inv.countItem(MDKCosmetic.POWER_ESSENCE.get())==0,"all eight iron and exact leveling cost consumed");
            var m=machine(s);m.setItem(0,new ItemStack(Items.COBBLESTONE));
        });
        await(c,f,"wrong input is rejected after selecting ore",m->m.status()==3);
        c.waitTicks(40);
        world.runOnServer(s->{
            var m=machine(s);
            check(m.getItem(0).is(Items.COBBLESTONE)&&m.getItem(2).isEmpty(),"wrong raw material was not consumed");
            for(var p:s.getPlayerList().getPlayers()) p.closeContainer();
        });
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_GEOLOGY42_OK 8 cobble -> 8 calcite -> 8 iron -> 8 distinct ores; survival levels 5–10, peer sync, wrong input preserved");
        f.signal("geology-finished");
    }

    static void guest(LegacyClientContext c,LanClientFixture f) {
        await(c,f,"open the same geology controller",m->!m.compressor()&&!m.crusher());
        IndustryClientTest.click(c,148,65);
        f.await(c,"live JEI recipe registry",180,mc->ExchangeJeiProbe.runtime!=null);
        c.runOnClient(mc->WikiJeiClientTest.verifyGeology42());
        f.await(c,"first mineral produced by both prerequisite stages",1200,mc->f.has("ore-ready-0"));
        for(int i=0;i<ORES.size();i++){
            final int stage=i;var recipe=ORES.get(i);
            await(c,f,"guest receives ore result "+recipe,m-> f.has("ore-ready-"+stage) && m.selection()==recipe.ordinal() && output(m,recipe,1));
            if(i==0||i==ORES.size()-1){
                c.runOnClient(mc->{mc.gui.getChat().clearMessages(true);mc.getToasts().clear();});
                c.takeScreenshot("peer-generator-42-level-"+recipe.tier);
            }
            f.signal("ore-seen-"+i);
        }
        f.await(c,"generator inspection finished",120,mc->f.has("geology-finished"));
    }
}
