package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.PedestalSkills.Skill;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import org.slf4j.LoggerFactory;

final class Skills39Test {
    private static final BlockPos STAND = new BlockPos(5,165,5);
    static boolean run(LegacyClientContext client) {
        return LanClientFixture.runIfRequested(client,"MDK_SKILLS_LAN","expressionsClient","skills39","RunePeer",
                server -> {}, Skills39Test::host,Skills39Test::guest);
    }
    private static void check(boolean good,String label) {
        if (!good) throw new AssertionError(label);
    }
    private static void host(LegacyClientContext ctx, LegacyClientContext.Server server, LanClientFixture pair) {
        server.runOnServer(s -> {
            var owner=s.getPlayerList().getPlayerByName(pair.read("host"));
            var peer=s.getPlayerList().getPlayerByName("RunePeer");
            var world=s.overworld();
            for (var at:BlockPos.betweenClosed(STAND.offset(-4,-1,-4),STAND.offset(4,-1,4)))
                world.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
            check(CollectorWeaponPedestal.place(world,STAND,Direction.SOUTH),"place pedestal");
            owner.teleportTo(world,5.5,165,3.5,0,10);
            peer.teleportTo(world,7,165,3.5,30,10);
            owner.setGameMode(GameType.SURVIVAL);
            var stand=(CollectorWeaponPedestal.Stand)world.getBlockEntity(STAND);
            owner.openMenu(stand);
            var menu=(CollectorPedestalMenu)owner.containerMenu;
            var sword=CollectorSwordProgress.create(1);
            check(PedestalSkills.level(sword,Skill.ECHO)==0,"fresh sword");
            var old=sword.copy();
            CustomData.update(DataComponents.CUSTOM_DATA,old,t->t.remove("PedestalSkills"));
            PedestalSkills.initializeSword(old);
            check(PedestalSkills.level(old,Skill.ECHO)==1,"existing tier one ability preserved");
            PedestalSkills.setLevel(old,Skill.ECHO,0);
            PedestalSkills.initializeSword(old);
            check(PedestalSkills.level(old,Skill.ECHO)==0,"migration cannot repeat");
            menu.getSlot(0).set(sword);
            check(!com.mdk.cosmetic.combat.DualCombat.weapon(RunicProgression.tool(4)),"multitool excluded from dual wield");
            check(RunicProgression.required(25)==1 && RunicProgression.required(26)==2 && RunicProgression.required(50)==2
                    && RunicProgression.required(51)==3 && RunicProgression.required(100)==3 && RunicProgression.required(101)==4,"rune schedule");
            s.getPlayerList().op(owner.getGameProfile());
            for (int kit=1;kit<=4;kit++){
                owner.getInventory().clearContent();
                s.getCommands().performPrefixedCommand(owner.createCommandSourceStack(),"mdkadmin quick "+owner.getScoreboardName()+" kit_"+kit);
                int tools=0,armors=0,swords=0,rank=kit==4?200:PedestalSkills.cap(kit);
                for(var piece:owner.getInventory().items) {
                    if(!PedestalSkills.accepts(piece))continue;
                    if(PedestalSkills.isTool(piece))tools++;else if(CollectorWeaponUpgrades.accepts(piece))swords++;else armors++;
                    check(PedestalSkills.tier(piece)==kit,"kit tier");
                    for(var sk:PedestalSkills.branches(piece))if(sk.minTier()<=kit)check(PedestalSkills.level(piece,sk)==rank,"kit "+kit+" "+sk.key());
                }
                check(tools==2&&swords==1&&armors==4,"complete kit "+kit);
            }
            owner.getInventory().clearContent();
            var training=CollectorSwordProgress.create(4);
            PedestalSkills.setLevel(training,Skill.LUNGE,200);
            for(var price:PedestalSkills.price(training,Skill.LUNGE))owner.getInventory().add(price.copy());
            menu.getSlot(0).set(training);
            check(menu.clickMenuButton(owner,PedestalSkills.FIRST_BUTTON+Skill.LUNGE.ordinal())
                    && PedestalSkills.level(training,Skill.LUNGE)==201,"T4 can purchase beyond the admin preset");
            for (String entry : java.util.List.of("pedestal/first_rune","pedestal/endless")) {
                var achievement=s.getAdvancements().get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mdkcosmetic",entry));
                check(achievement!=null && owner.getAdvancements().getOrStartProgress(achievement).isDone(),entry+" awarded");
            }
            menu.getSlot(0).set(sword);
            check(owner.getInventory().isEmpty(),"T4 takes exact materials");
            check(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mdkcosmetic","purified_shard"))==MDKCosmetic.POWER_ESSENCE.get(),"legacy shard resolves to ordinary shard");
            var ranged=CollectorSwordProgress.create(3);
            PedestalSkills.setLevel(ranged,Skill.WAVE_REACH,99);
            for(var price:PedestalSkills.price(ranged,Skill.WAVE_REACH))owner.getInventory().add(price.copy());
            check(PedestalSkills.purchase(owner,ranged,Skill.WAVE_REACH)&&PedestalSkills.level(ranged,Skill.WAVE_REACH)==100,"pay for maximum slash flight");
            var unlock=s.getAdvancements().get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mdkcosmetic","weapon/far_slash"));
            check(unlock!=null && owner.getAdvancements().getOrStartProgress(unlock).isDone(),"far slash advancement");
            var id=PedestalSkills.FIRST_BUTTON+Skill.WAVE_COUNT.ordinal();
            owner.getInventory().clearContent();
            check(!menu.clickMenuButton(owner,id),"insufficient funds");
            owner.getInventory().add(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),30));
            check(!menu.clickMenuButton(owner,id),"rune missing, no partial debit");
            owner.getInventory().add(new ItemStack(RunicProgression.rune(1)));
            check(!menu.clickMenuButton(owner,PedestalSkills.FIRST_BUTTON+Skill.PUSH.ordinal()),"unlock tier");
            PedestalSkills.setLevel(sword,Skill.WAVE_RADIUS,25);
            check(!menu.clickMenuButton(owner,PedestalSkills.FIRST_BUTTON+Skill.WAVE_RADIUS.ordinal()),"rank cap");
            check(owner.getInventory().countItem(MDKCosmetic.CHARGED_POWER_ESSENCE.get())==30,"no charge for blocked nodes");
            for (var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST}) {
                var prior=new ItemStack(CollectorArmorTiers.piece(1,slot));
                check(menu.getSlot(0).mayPlace(prior),"armor pedestal slot");
                var skill=slot==EquipmentSlot.HEAD?Skill.FEAR:Skill.TAUNT;
                PedestalSkills.setLevel(prior,skill,5);
                var recipe=CollectorMeteorRecipes.recipes().stream().filter(r->r.output().is(CollectorArmorTiers.piece(2,slot))).findFirst().orElseThrow();
                var grid=new java.util.ArrayList<>(recipe.cells().stream().map(cell->cell.examples().getFirst().copy()).toList());
                grid.set(13,prior);
                var match=CollectorMeteorRecipes.match(grid);
                check(match!=null && PedestalSkills.level(match.output(),skill)==5,"armor progression on meteor craft");
            }
            menu.broadcastChanges();
        });
        pair.await(ctx,"pedestal opens",m->m.player.containerMenu instanceof CollectorPedestalMenu menu && !menu.weapon().isEmpty());
        if(net.neoforged.fml.ModList.get().isLoaded("jei"))pair.await(ctx,"JEI runtime",m->WikiJeiClientTest.runicRuntimeReady());
        ctx.waitTicks(16);
        ctx.runOnClient(m -> {m.getToasts().clear(); if(net.neoforged.fml.ModList.get().isLoaded("jei"))WikiJeiClientTest.verifyRunicTraining();});
        ctx.waitTicks(3);
        ctx.takeScreenshot("skills40-pedestal");
        ctx.runOnClient(m -> {
            float scale=Math.min(1f,Math.min((m.screen.width-6f)/584,(m.screen.height-6f)/324));
            int left=Math.round((m.screen.width/scale-584)/2), top=Math.round((m.screen.height/scale-324)/2);
            check(m.screen.mouseClicked((left+313)*scale,(top+183)*scale,0),"select repeat on unified tree");
            check(m.screen.mouseClicked((left+88)*scale,(top+196)*scale,0),"pay with rune and coins");

        });
        pair.await(ctx,"paid rank arrived",m->m.player.containerMenu instanceof CollectorPedestalMenu menu && PedestalSkills.level(menu.weapon(),Skill.WAVE_COUNT)==1);
        pair.await(ctx,"observer saw same upgraded item",m->pair.has("pedestal39-viewed"));
        server.runOnServer(s -> {
            var p=s.getPlayerList().getPlayerByName(pair.read("host"));
            var menu=(CollectorPedestalMenu)p.containerMenu;
            check(p.getInventory().countItem(MDKCosmetic.CHARGED_POWER_ESSENCE.get())==26 && p.getInventory().countItem(RunicProgression.rune(1))==0,"one exact debit");
            var copy=ItemStack.parseOptional(s.registryAccess(),(net.minecraft.nbt.CompoundTag)menu.weapon().save(s.registryAccess()));
            check(PedestalSkills.level(copy,Skill.WAVE_COUNT)==1,"item save/load");
            menu.getSlot(0).set(RunicProgression.tool(4));
            p.closeContainer();
            p.teleportTo(s.overworld(),9,165,2.5,0,0);
            var peer=s.getPlayerList().getPlayerByName("RunePeer");
            peer.teleportTo(s.overworld(),5.5,165,2.5f,0,0);
        });
        pair.await(ctx,"observer captured the display-size tool",m->pair.has("pedestal42-rendered"));
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_PEDESTAL39_OK purchase caps migration crafted-armor remote-stack");
        Powers40Review.host(ctx,server,pair);
        Multitool39Review.host(ctx,server,pair);
        Sword39Checks.host(ctx,server,pair);
        pair.await(ctx,"second client read the item and guide articles",120,m->pair.has("runic-wiki-viewed"));
    }
    private static void guest(LegacyClientContext ctx,LanClientFixture pair) {
        pair.await(ctx,"pedestal block entity sync",m->m.level!=null&&m.level.getBlockEntity(STAND) instanceof CollectorWeaponPedestal.Stand be
                && PedestalSkills.level(be.weapon(),Skill.WAVE_COUNT)==1);
        pair.signal("pedestal39-viewed");
        pair.await(ctx,"observer received display multitool",m->m.level!=null&&m.level.getBlockEntity(STAND) instanceof CollectorWeaponPedestal.Stand be
                && PedestalSkills.isTool(be.weapon()));
        ctx.runOnClient(m->{m.gui.getChat().clearMessages(false);m.getToasts().clear();m.options.hideGui=true;});
        ctx.waitTicks(8);
        ctx.takeScreenshot("pedestal42-multitool");
        ctx.runOnClient(m->m.options.hideGui=false);
        pair.signal("pedestal42-rendered");
        Powers40Review.guest(ctx,pair);
        Multitool39Review.guest(ctx,pair);
        Sword39Checks.guest(ctx,pair);
        WikiNativeValidation.reviewRunicCatalog(ctx);
        pair.signal("runic-wiki-viewed");
    }
}
