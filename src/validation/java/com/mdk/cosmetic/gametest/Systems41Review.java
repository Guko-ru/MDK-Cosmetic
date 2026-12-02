package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mdk.cosmetic.progression.VoidIslands;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

final class Systems41Review {
    private static final BlockPos BASE=new BlockPos(33,100,33);
    private static final UUID ELIGIBLE=new UUID(12345,12345);
    private static void require(boolean condition,String why){if(!condition)throw new AssertionError(why);}
    private static ServerPlayer guest(MinecraftServer server){return server.getPlayerList().getPlayerByName("SystemsPeer");}
    private static ServerPlayer host(MinecraftServer server){return server.getPlayerList().getPlayers().stream().filter(p->p!=guest(server)).findFirst().orElseThrow();}
    private static boolean paid(Minecraft c){return c.player!=null&&c.player.containerMenu instanceof EssenceWorktableMenu m&&m.getSlot(1).getItem().getCount()==64&&m.getSlot(3).getItem().getCount()==16;}
    private static void order(Minecraft game){
        var p=game.player;
        CreativeModeTabs.tryRebuildTabContents(p.connection.enabledFeatures(),p.canUseGameMasterBlocks(),p.registryAccess());
        var ids=MDKCosmetic.COSMETIC_TAB.get().getDisplayItems().stream().map(s->BuiltInRegistries.ITEM.getKey(s.getItem()).getPath()).toList();
        int last=-1;
        for(String id : new String[]{"collector_pickaxe","collector_weapon_pedestal","element_aurorite","arctic_poppy_flower","arctic_poppy_seeds","essence_bucket_arctic_poppy","paperbark_log","collector_ore_stone"}){
            int next=ids.indexOf(id);
            require(next>last,"creative order "+id+" ("+next+" vs "+last+")");last=next;
        }
        require(ids.contains("collector_geology_casing"),"geology machines preserved");
    }
    static void host(LegacyClientContext ctx,LegacyClientContext.Server world,LanClientFixture f){
        world.runOnServer(server->{
            var level=server.overworld();var peer=guest(server);var owner=host(server);
            for(var tile:BlockPos.betweenClosed(BASE.offset(-5,-1,-5),BASE.offset(5,-1,5)))level.setBlockAndUpdate(tile,Blocks.STONE.defaultBlockState());
            for(var player:java.util.List.of(peer,owner)){player.closeContainer();player.getInventory().clearContent();player.setGameMode(GameType.SURVIVAL);player.teleportTo(level,BASE.getX()+.5,BASE.getY(),BASE.getZ()+2.5,180,0);}
            var registry=server.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
            var set=registry.get(ResourceLocation.parse("mdkcosmetic:void_islands"));var arenas=registry.get(ResourceLocation.parse("mdkcosmetic:void_arenas"));
            var voidLevel=server.getLevel(net.minecraft.resources.ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse("mdkcosmetic:void")));
            var current=voidLevel.getChunkSource().getGeneratorState().possibleStructureSets();
            require(current.stream().anyMatch(h->h.value()==set)&&current.stream().anyMatch(h->h.value()==arenas),"live VOID generator actually enables trading islands and arenas");
            var flat=(net.minecraft.world.level.levelgen.FlatLevelSource)voidLevel.getChunkSource().getGenerator();
            var oldPreset=flat.settings().withBiomeAndLayers(flat.settings().getLayersInfo(),java.util.Optional.of(net.minecraft.core.HolderSet.direct(registry.wrapAsHolder(set))),flat.settings().getBiome());
            var migrated=new net.minecraft.world.level.levelgen.FlatLevelSource(oldPreset).createState(registry.asLookup(),voidLevel.getChunkSource().randomState(),voidLevel.getSeed()).possibleStructureSets();
            require(migrated.stream().anyMatch(h->h.value()==arenas)&&migrated.stream().anyMatch(h->h.value()==set),"saved single-set VOID generator gains independent arenas");
            var spread=(RandomSpreadStructurePlacement)set.placement();var old=(RandomSpreadStructurePlacement)arenas.placement();
            require(spread.spacing()==625&&spread.separation()==590&&old.spacing()==72&&old.separation()==49,"island and arena spacing");
            var types=server.registryAccess().registryOrThrow(Registries.STRUCTURE);
            var island=types.getHolderOrThrow(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE,ResourceLocation.parse("mdkcosmetic:void_island")));
            net.minecraft.core.BlockPos previous=null;
            boolean actualPair=false;
            for(int cell=0;cell<5&&!actualPair;cell++){
                var chunk=spread.getPotentialStructureChunk(voidLevel.getSeed(),cell*625,0);
                var pos=voidLevel.getChunkSource().getGenerator().findNearestMapStructure(voidLevel,net.minecraft.core.HolderSet.direct(island),chunk.getMiddleBlockPosition(80),0,false);
                if(pos!=null && previous!=null){
                    int distance=(int)Math.round(Math.sqrt(pos.getFirst().distSqr(previous)));
                    require(distance>=9420&&distance<=10600,"distance of naturally located islands: "+distance);
                    org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_ISLANDS41_LOCATED {} {} {} blocks",previous,pos.getFirst(),distance);
                    actualPair=true;
                }
                previous=pos==null?null:pos.getFirst();
            }
            require(actualPair,"two adjacent natural trading islands located in VOID");
            for(int seed=0;seed<24;seed++){
                var a=spread.getPotentialStructureChunk(seed,0,0);var b=spread.getPotentialStructureChunk(seed,625,0);
                require((b.x-a.x)*16>=9440 && (b.x-a.x)*16<=10560,"merchant island region spacing for seed "+seed);
            }
            level.setBlockAndUpdate(BASE,MDKCosmetic.ESSENCE_WORKTABLE.get().defaultBlockState());
            var table=(EssenceWorktableBlockEntity)level.getBlockEntity(BASE);
            table.setItem(0,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get()));
            table.setItem(2,new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()));
            table.setItem(4,new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),2));
            owner.openMenu(table);peer.openMenu(table);
        });
        f.signal("systems41-table");
        f.await(ctx,"host sees two independent exchange payouts",120,Systems41Review::paid);
        f.await(ctx,"guest sees same 64 shards and 16 coins",120,mc->f.has("systems41-guest-table"));
        world.runOnServer(server->{
            var level=server.overworld();var peer=guest(server);var owner=host(server);var table=(EssenceWorktableBlockEntity)level.getBlockEntity(BASE);
            require(table.getItem(4).isEmpty()&&table.getItem(0).isEmpty()&&table.getItem(2).isEmpty(),"exact payment for both channels");
            owner.closeContainer();peer.closeContainer();
            table.setItem(0,new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get()));table.setItem(4,new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
            for(int i=0;i<65;i++)EssenceWorktableBlockEntity.serverTick(level,BASE,table.getBlockState(),table);
            require(table.getItem(0).getCount()==1 && table.getItem(4).getCount()==1 && table.data.get(0)==0,"full shard output preserves both payments");
            table.setItem(1,ItemStack.EMPTY);
            for(int i=0;i<19;i++)EssenceWorktableBlockEntity.serverTick(level,BASE,table.getBlockState(),table);
            var restored=new EssenceWorktableBlockEntity(BASE,table.getBlockState());restored.setLevel(level);
            restored.loadWithComponents(table.saveWithoutMetadata(level.registryAccess()),level.registryAccess());
            require(restored.data.get(0)==19,"first lane partial cycle persisted");
            for(int i=19;i<64;i++)EssenceWorktableBlockEntity.serverTick(level,BASE,restored.getBlockState(),restored);
            require(restored.getItem(1).getCount()==64 && restored.getItem(0).isEmpty() && restored.getItem(4).isEmpty(),"resumed cycle pays only once");
            var old=new CompoundTag();old.putInt("EssenceProgress",17);old.putInt("CoinProgress",12);
            restored.loadWithComponents(old,level.registryAccess());EssenceWorktableBlockEntity.serverTick(level,BASE,restored.getBlockState(),restored);
            require(restored.getItem(0).is(MDKCosmetic.POWER_ESSENCE.get())&&restored.getItem(0).getCount()==17&&restored.getItem(1).getCount()==12,"pre-exchange save returned both legacy deposits");
            var trader=VoidIslands.TRADER.get().create(level);trader.setUUID(ELIGIBLE);trader.setNoAi(true);
            trader.moveTo(BASE.getX()+2.5,BASE.getY(),BASE.getZ()+2.5,0,0);require(level.addFreshEntity(trader),"island merchant added");
            var ordinary=VoidIslands.TRADER.get().create(level);ordinary.setUUID(new UUID(0,1));
            require(ordinary.getOffers().stream().noneMatch(o->o.getResult().is(RunicProgression.rune(4))),"ordinary merchant without bonus");
            var offers=trader.getOffers();var rune=offers.getLast();
            require(offers.size()==6&&rune.getResult().is(RunicProgression.rune(4))&&rune.getMaxUses()==1&&rune.getBaseCostA().getCount()==32,"rare rune offer");
            peer.getInventory().add(new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),32));
            trader.setTradingPlayer(peer);trader.openTradingScreen(peer,trader.getDisplayName(),1);
        });
        f.signal("systems41-sale");
        f.await(ctx,"guest bought the only rune",120,mc->f.has("systems41-bought"));
        var confirmed=new java.util.concurrent.atomic.AtomicBoolean();
        for(int tick=0;tick<200&&!confirmed.get();tick++){
            world.runOnServer(server->{
                var buyer=guest(server);
                confirmed.set(buyer.getInventory().countItem(RunicProgression.rune(4))==1&&buyer.getInventory().countItem(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get())==0);
            });
            if(!confirmed.get())ctx.waitTick();
        }
        world.runOnServer(server->{
            var level=server.overworld();var peer=guest(server);var owner=host(server);
            require(peer.getInventory().countItem(RunicProgression.rune(4))==1&&peer.getInventory().countItem(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get())==0,"single paid order");
            peer.closeContainer();var trader=(com.mdk.cosmetic.progression.VoidTrader)level.getEntity(ELIGIBLE);
            var saved=trader.saveWithoutId(new CompoundTag());trader.discard();var reloaded=VoidIslands.TRADER.get().create(level);reloaded.load(saved);
            require(level.addFreshEntity(reloaded)&&reloaded.getOffers().getLast().isOutOfStock(),"sold rune persisted after reload");
            reloaded.setTradingPlayer(owner);reloaded.openTradingScreen(owner,reloaded.getDisplayName(),1);
        });
        f.await(ctx,"second buyer sees exhausted stock",120,mc->mc.player.containerMenu instanceof MerchantMenu m && m.getOffers().size()==6 && m.getOffers().getLast().isOutOfStock());
        ctx.runOnClient(mc->{mc.getToasts().clear();mc.gui.getChat().clearMessages(true);});ctx.takeScreenshot("systems41-exhausted-rune");
        world.runOnServer(server->{
            var level=server.overworld();var owner=host(server);var peer=guest(server);owner.closeContainer();
            owner.setGameMode(GameType.CREATIVE);peer.setGameMode(GameType.CREATIVE);
            owner.teleportTo(level,BASE.getX()-2.5,BASE.getY(),BASE.getZ()+3.5,155,12);
            peer.teleportTo(level,BASE.getX()-2.5,BASE.getY(),BASE.getZ()-2.5,0,7);
            owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(CollectorSpawnerRegistry.ITEM.get()));
            level.setBlockAndUpdate(BASE.offset(2,0,0),CollectorSpawnerRegistry.BLOCK.get().defaultBlockState());
        });
        f.await(ctx,"spawner in main hand",120,mc->mc.player.getMainHandItem().is(CollectorSpawnerRegistry.ITEM.get()));
        ctx.runOnClient(mc->{order(mc);mc.options.setCameraType(CameraType.FIRST_PERSON);mc.getToasts().clear();mc.gui.getChat().clearMessages(true);});
        ctx.waitTicks(16);ctx.takeScreenshot("systems41-held-spawner");
        for(int pitch:new int[]{42,65}){
            ctx.runOnClient(mc->{mc.player.setXRot(pitch);mc.player.xRotO=pitch;});ctx.waitTicks(12);
            ctx.takeScreenshot("systems41-held-spawner-down-"+pitch);
        }
        ctx.runOnClient(mc->{
            try {
                var field=com.mdk.cosmetic.client.eyes.BodyClient.class.getDeclaredField("view");field.setAccessible(true);
                field.set(null,com.mdk.cosmetic.client.eyes.BodyClient.view().firstPersonBody(false));
                mc.player.setXRot(22);mc.player.xRotO=22;
            } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
        });
        ctx.waitTicks(20);ctx.takeScreenshot("systems41-native-hand-spawner");
        f.signal("systems41-display");f.await(ctx,"peer observed held cage",120,m->f.has("systems41-peer-view"));
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SYSTEMS41_OK 64 shards + 16 coins, 2 fuel, two buyers and save persistence, ordered tab, held spawner, island spacing");
    }
    static void guest(LegacyClientContext ctx,LanClientFixture f){
        f.await(ctx,"connected exchange",180,mc->f.has("systems41-table")&&paid(mc));ctx.takeScreenshot("systems41-exchange");f.signal("systems41-guest-table");
        f.await(ctx,"rare merchant in native trading menu",120,mc->f.has("systems41-sale") && mc.player.containerMenu instanceof MerchantMenu m && m.getOffers().size()==6);
        ctx.runOnClient(mc->{var m=(MerchantMenu)mc.player.containerMenu;m.setSelectionHint(5);mc.player.connection.send(new ServerboundSelectTradePacket(5));});
        f.await(ctx,"paid rune moved to merchant output",120,mc->mc.player.containerMenu instanceof MerchantMenu m && m.getSlot(2).getItem().is(RunicProgression.rune(4)));
        ctx.runOnClient(mc->{var m=mc.player.containerMenu;mc.gameMode.handleInventoryMouseClick(m.containerId,2,0,ClickType.QUICK_MOVE,mc.player);});
        f.await(ctx,"rune in buyer inventory",120,mc->mc.player.getInventory().countItem(RunicProgression.rune(4))==1);f.signal("systems41-bought");
        f.await(ctx,"peer tracking hand-held spawner",120,mc->f.has("systems41-display")&&mc.level.players().stream().anyMatch(p->p!=mc.player&&p.getMainHandItem().is(CollectorSpawnerRegistry.ITEM.get())));
        ctx.runOnClient(mc->{mc.options.setCameraType(CameraType.FIRST_PERSON);mc.getToasts().clear();mc.gui.getChat().clearMessages(true);});ctx.waitTicks(10);ctx.takeScreenshot("systems41-peer-held-spawner");f.signal("systems41-peer-view");
    }
}
