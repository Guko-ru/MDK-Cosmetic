package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mdk.cosmetic.jei.OreCrushingJei;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Runs against published controllers, an actual Create zinc ore and test-only datapack loot tables. */
final class OreCrusher42Review {
    private static final BlockPos STAND = new BlockPos(80, -59, 80), FLOOR = STAND.south(13);
    private static final BlockPos CRUSHER = FLOOR.east(3).north(6).above(), CORE = FLOOR.east(14).north(4);
    private static final BlockPos LAST_PIPE = FLOOR.east(3).north(3);

    private static void check(boolean pass, String reason) { if (!pass) throw new AssertionError(reason); }
    private static Item item(String id) { return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); }
    private static ServerPlayer owner(MinecraftServer server) { return server.getPlayerList().getPlayerByName("CreateQA"); }
    private static CollectorGeologyBlockEntity entity(ServerLevel world) {
        return (CollectorGeologyBlockEntity)world.getBlockEntity(CRUSHER);
    }
    private static CollectorGeologyMenu menu(Minecraft mc) {
        return mc.player != null && mc.player.containerMenu instanceof CollectorGeologyMenu m && m.crusher() ? m : null;
    }
    private static void stand(ServerPlayer player, BlockPos pos, float yaw, float pitch) {
        player.serverLevel().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        player.teleportTo(player.serverLevel(), pos.getX()+.5, pos.getY(), pos.getZ()+.5, yaw, pitch);
        player.setDeltaMovement(0, 0, 0);
        player.fallDistance = 0;
    }
    private static void open(MinecraftServer server) {
        for (var player : server.getPlayerList().getPlayers()) {
            player.closeContainer();
            if (player == owner(server)) stand(player, CRUSHER.north(4).west(2), -23, 12);
            else stand(player, CRUSHER.north(4).east(2), 23, 12);
            player.openMenu(entity(server.overworld()));
        }
    }
    private static void checkLoot(ServerLevel world) {
        var zinc = item("create:zinc_ore");
        var raw = item("create:raw_zinc");
        check(zinc != Items.AIR && raw != Items.AIR && OreCrushing.accepts(new ItemStack(zinc)), "Create zinc loaded and recognized by tag");
        check(!OreCrushing.accepts(new ItemStack(Items.CHEST)) && !OreCrushing.accepts(new ItemStack(Items.DIAMOND)), "reject containers and gems");
        var modified = new ItemStack(zinc);
        modified.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("altered"));
        check(!OreCrushing.accepts(modified),"reject component-bearing ore");
        int total = 0;
        for (int n=0; n<48; n++) {
            var drops = OreCrushing.crush(world, CRUSHER, new ItemStack(zinc));
            check(drops.size()==1 && drops.getFirst().is(raw) && drops.getFirst().getCount()>=1
                    && drops.getFirst().getCount()<=4, "real Fortune III zinc loot " + drops);
            total += drops.getFirst().getCount();
        }
        check(total > 48, "Fortune actually increases yield");
        for (var ore : CollectorGeology.Ore.values()) {
            var drops = OreCrushing.crush(world, CRUSHER, new ItemStack(ore.block()));
            check(drops.size()==1 && drops.getFirst().is(ore.raw()), "collector tool-only loot " + ore + " " + drops);
        }
        var self = OreCrushing.crush(world, CRUSHER, new ItemStack(Items.BRICKS));
        check(self.size()==1 && self.getFirst().is(Items.BRICKS) && self.getFirst().getCount()==1,
                "data pack's seven self-drops normalized to one: " + self);
        org.slf4j.LoggerFactory.getLogger("ore-crusher-review").info("MDK_CRUSHER42_FORTUNE 48 Create zinc ores yielded {} raw zinc", total);
    }

    static void host(LegacyClientContext ctx, LegacyClientContext.Server session, LanClientFixture sync) {
        if (Boolean.parseBoolean(System.getenv("MDK_CRUSHER_ROUTING_ONLY"))) {
            routingHost(ctx, session, sync);
            return;
        }
        session.runOnServer(server -> {
            var world = server.overworld();
            var owner = owner(server);
            // Keep both real players on a platform while the processing block, menus and pipe are replaced.
            for (var pos : BlockPos.betweenClosed(STAND.offset(-3,-1,-2),STAND.offset(17,-1,20)))
                world.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
            for (var p : server.getPlayerList().getPlayers()) {
                p.closeContainer();
                server.getPlayerList().op(p.getGameProfile());
                p.setGameMode(GameType.CREATIVE);
                stand(p, STAND, 0, 0);
            }
            for (int x=-32;x<=32;x+=16) for (int z=-16;z<=80;z+=16) world.getChunkAt(FLOOR.offset(x,0,z));
            // Both paths use the exact Build entries that the quick-access buttons dispatch.
            stand(owner, STAND.west(20), 0, 0);
            server.getCommands().performPrefixedCommand(owner.createCommandSourceStack(),"mdkadmin build ore_crusher");
            check(world.getBlockState(STAND.west(20).south(8).above()).is(CollectorGeology.CRUSHER.get()), "standalone quick build");
            stand(owner, STAND, 0, 0);
            server.getCommands().performPrefixedCommand(owner.createCommandSourceStack(),"mdkadmin build industry");
            check(world.getBlockState(CRUSHER).is(CollectorGeology.CRUSHER.get()) && world.getBlockState(LAST_PIPE).is(CollectorEssenceIndustry.PIPE.get()), "full workshop includes piped crusher");
            checkLoot(world);
            var be = entity(world);
            check(be.getItem(1).getCount()==16 && be.getItem(1).is(MDKCosmetic.POWER_ESSENCE.get()), "preloaded standalone fuel");
            be.setItem(1, ItemStack.EMPTY);
            be.setItem(0, new ItemStack(item("create:zinc_ore"), 8));
            owner.setGameMode(GameType.SURVIVAL);
            owner.getInventory().clearContent();
            for (int i=0; i<12; i++) owner.getInventory().setItem(i, new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),64));
            owner.getInventory().setItem(15, new ItemStack(CollectorGeology.CRUSHER_ITEM.get()));
            // Inventory advances are detected by the normal inventory menu listener.
            owner.inventoryMenu.broadcastChanges();
            var advancement = server.getAdvancements().get(ResourceLocation.parse("mdkcosmetic:industry/ore_crusher"));
            check(advancement != null && owner.getAdvancements().getOrStartProgress(advancement).isDone(), "crusher advancement for obtaining the controller");
            open(server);
        });
        sync.signal("crusher42-begin");
        sync.await(ctx,"crusher GUI",mc->menu(mc)!=null && menu(mc).tier()==1);
        IndustryClientTest.click(ctx,300,150);
        sync.await(ctx,"unbound plant stops with no shard",mc->menu(mc)!=null&&menu(mc).status()==5&&!menu(mc).powered()&&menu(mc).getSlot(0).getItem().getCount()==8);
        for(int n=2;n<=10;n++) {
            int expected=n;
            IndustryClientTest.click(ctx,92,276);
            sync.await(ctx,"paid survival speed "+expected,mc->menu(mc)!=null&&menu(mc).tier()==expected);
        }
        sync.await(ctx,"peer saw max",mc->sync.has("crusher42-max"));
        session.runOnServer(server->entity(server.overworld()).setItem(1,new ItemStack(MDKCosmetic.POWER_ESSENCE.get())));
        sync.await(ctx,"synchronized zinc output",mc->menu(mc)!=null&&menu(mc).getSlot(2).getItem().is(item("create:raw_zinc"))&&menu(mc).fuelSeconds()>580);
        sync.await(ctx,"peer saw rolls",mc->sync.has("crusher42-running"));
        session.runOnServer(server->{
            var world=server.overworld(); var be=entity(world);
            // Test a three-product block supplied by the fixture datapack. Neither visible result is overwritten.
            for(int slot=0;slot<4;slot++) be.setItem(slot, ItemStack.EMPTY);
            be.setItem(0,new ItemStack(Items.END_STONE_BRICKS));
        });
        waitForServer(ctx,session,"second output filled",w->entity(w).getItem(3).is(Items.FLINT));
        session.runOnServer(server->{
            var world=server.overworld(); var be=entity(world); var tag=be.saveWithoutMetadata(world.registryAccess());
            check(tag.getList("CrushedProducts",10).size()==1 && be.getItem(0).isEmpty(),"third drop pending once");
            be.loadWithComponents(tag,world.registryAccess());
            check(be.getItem(2).is(Items.AMETHYST_SHARD) && be.getItem(2).getCount()==2 && be.getItem(3).getCount()==3,"preserved first two output stacks");
            be.removeItem(2,2);
        });
        waitForServer(ctx,session,"pending result survived reload",w->entity(w).getItem(2).is(Items.CLAY_BALL)&&entity(w).getItem(2).getCount()==4);
        session.runOnServer(server->{
            var world=server.overworld();var owner=owner(server);var be=entity(world);
            for(var p:server.getPlayerList().getPlayers()) p.closeContainer();
            owner.setGameMode(GameType.CREATIVE);
            MachineGameTests.build(world,CORE.above(2),true);
            var memory=(CollectorMemoryCoreBlockEntity)world.getBlockEntity(CORE);
            memory.access().placedBy(owner);
            owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));
            IndustryIntegrationGameTests.click(owner,CORE);
            IndustryIntegrationGameTests.click(owner,FLOOR.above(4));
            owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            open(server);
            check(OreCrushing.accepts(new ItemStack(Items.DIAMOND_ORE)), "vanilla diamond ore tag");
            be.setItem(0,new ItemStack(Items.DIAMOND_ORE));
        });
        sync.signal("crusher42-memory-open");
        sync.await(ctx,"observer saw powered work and completed ore",180,mc->sync.has("crusher42-linked"));
        session.runOnServer(server->{
            var world=server.overworld();var be=entity(world);var memory=(CollectorMemoryCoreBlockEntity)world.getBlockEntity(CORE);
            long diamonds=CollectorMemoryAutomation.count(memory,new ItemStack(Items.DIAMOND));
            check(diamonds>=1&&diamonds<=4 && CollectorMemoryAutomation.count(memory,new ItemStack(Items.CLAY_BALL))==4
                    && CollectorMemoryAutomation.count(memory,new ItemStack(Items.FLINT))==3,"exact booked exports and Fortune diamonds");
            var tag=be.saveWithoutMetadata(world.registryAccess());tag.putInt("Fuel",0);
            be.loadWithComponents(tag,world.registryAccess());
            // The prebuilt manifold touches the two rear casing cells closest to the mixer.
            world.setBlockAndUpdate(LAST_PIPE,Blocks.AIR.defaultBlockState());
            world.setBlockAndUpdate(LAST_PIPE.west(),Blocks.AIR.defaultBlockState());
            be.setItem(0,new ItemStack(Items.DIAMOND_ORE));
        });
        sync.signal("crusher42-cut");
        sync.await(ctx,"observer saw no-fuel pause after cutting both pipe contacts",mc->sync.has("crusher42-disconnected"));
    }

    private static void waitForServer(LegacyClientContext ctx, LegacyClientContext.Server srv, String label,
                                      java.util.function.Predicate<ServerLevel> predicate) {
        long timeout=System.nanoTime()+java.util.concurrent.TimeUnit.MINUTES.toNanos(3);
        boolean[] done={false};
        while (System.nanoTime()<timeout) {
            srv.runOnServer(s->done[0]=predicate.test(s.overworld()));
            if(done[0]) return;
            ctx.waitTicks(2);
        }
        throw new AssertionError(label);
    }

    private static void routingHost(LegacyClientContext ctx, LegacyClientContext.Server srv, LanClientFixture sync) {
        srv.runOnServer(s->{
            var world=s.overworld();var operator=owner(s);var peer=s.getPlayerList().getPlayerByName("OrePeer");
            for(var p:s.getPlayerList().getPlayers()){
                p.closeContainer();
                s.getPlayerList().op(p.getGameProfile());
                p.setGameMode(GameType.CREATIVE);
            }
            stand(operator,STAND,0,0);
            for (int x=-32;x<=32;x+=16) for (int z=-16;z<=80;z+=16) world.getChunkAt(FLOOR.offset(x,0,z));
            s.getCommands().performPrefixedCommand(operator.createCommandSourceStack(),"mdkadmin build industry");
            var be=entity(world);
            check(be!=null && world.getBlockState(LAST_PIPE).is(CollectorEssenceIndustry.PIPE.get()),"actual full workshop with connected manifold");
            MachineGameTests.build(world,CORE.above(2),true);
            var memory=(CollectorMemoryCoreBlockEntity)world.getBlockEntity(CORE);
            memory.access().placedBy(operator);
            be.setItem(1,ItemStack.EMPTY);
            be.setItem(0,new ItemStack(item("create:zinc_ore")));
            // Keep this remote observer at the same open menu while the other player operates the memory key.
            var seat=CRUSHER.north(4);
            for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                world.setBlockAndUpdate(seat.relative(side),Blocks.GLASS.defaultBlockState());
                world.setBlockAndUpdate(seat.relative(side).above(),Blocks.GLASS.defaultBlockState());
            }
            world.setBlockAndUpdate(seat.above(2),Blocks.GLASS.defaultBlockState());
            peer.setGameMode(GameType.SURVIVAL);
            stand(peer,seat,0,4);
            peer.openMenu(be);
        });
        sync.signal("routing-ready");
        sync.await(ctx,"peer used ordinary crusher GUI to start",180,m->sync.has("routing-needs-fuel"));
        srv.runOnServer(s->{
            var operator=owner(s);operator.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));
            IndustryIntegrationGameTests.click(operator,CORE);
            IndustryIntegrationGameTests.click(operator,FLOOR.above(4));
            operator.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        });
        sync.signal("routing-bound");
        waitForServer(ctx,srv,"released zinc reached owner memory",w-> {
            var memory=(CollectorMemoryCoreBlockEntity)w.getBlockEntity(CORE);
            return entity(w).getItem(0).isEmpty() && CollectorMemoryAutomation.count(memory,new ItemStack(item("create:raw_zinc")))>=1;
        });
        sync.await(ctx,"peer observed authorized storage and disappearing fuel slot",180,m->sync.has("routing-exported"));
        srv.runOnServer(s->{
            var world=s.overworld();var be=entity(world);
            var nbt=be.saveWithoutMetadata(world.registryAccess());
            check(nbt.getInt("Fuel")==0&&be.getItem(1).isEmpty(),"connected work consumed no shards/reserve");
            var mem=(CollectorMemoryCoreBlockEntity)world.getBlockEntity(CORE);
            long amount=CollectorMemoryAutomation.count(mem,new ItemStack(item("create:raw_zinc")));
            check(amount>=1&&amount<=4,"one server roll exported, value="+amount);
            org.slf4j.LoggerFactory.getLogger("crusher42-review").info("MDK_CRUSHER42_ROUTED {} raw zinc; zero fuel",amount);
            world.setBlockAndUpdate(LAST_PIPE,Blocks.AIR.defaultBlockState());
            world.setBlockAndUpdate(LAST_PIPE.west(),Blocks.AIR.defaultBlockState());
            be.setItem(0,new ItemStack(Items.DIAMOND_ORE));
        });
        sync.signal("routing-cut");
        sync.await(ctx,"peer checked disconnected NO_FUEL and preserved diamond ore",180,m->sync.has("routing-stopped"));
        srv.runOnServer(s->{
            var world=s.overworld();var be=entity(world);
            check(be.getItem(0).is(Items.DIAMOND_ORE)&&be.getItem(1).isEmpty(),"unpowered leaves input and output intact");
            be.setItem(1,new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
        });
        sync.await(ctx,"peer checked autonomous restart on one shard",180,m->sync.has("routing-restarted"));
    }

    private static void routingGuest(LegacyClientContext ctx,LanClientFixture sync) {
        sync.await(ctx,"opened full workshop crusher",240,mc->sync.has("routing-ready")&&menu(mc)!=null);
        IndustryClientTest.click(ctx,300,150);
        sync.await(ctx,"unbound pipes alone do not power the crusher",180,mc->menu(mc)!=null&&menu(mc).enabled()
                &&!menu(mc).powered()&&menu(mc).status()==5&&menu(mc).getSlot(0).getItem().is(item("create:zinc_ore")));
        sync.signal("routing-needs-fuel");
        sync.await(ctx,"one ore exported with no separate fuel",180,mc->sync.has("routing-bound")&&menu(mc)!=null&&menu(mc).powered()
                &&menu(mc).memoryTransfer()&&menu(mc).storageAvailable()&&!menu(mc).getSlot(1).isActive()&&menu(mc).getSlot(0).getItem().isEmpty());
        ctx.waitTicks(6);
        ctx.takeScreenshot("crusher42-online-peer");
        sync.signal("routing-exported");
        sync.await(ctx,"fuel required after disconnect",180,mc->sync.has("routing-cut")&&menu(mc)!=null&&!menu(mc).powered()
                &&menu(mc).status()==5&&menu(mc).getSlot(1).isActive()&&menu(mc).getSlot(0).getItem().is(Items.DIAMOND_ORE));
        ctx.waitTicks(6);
        ctx.takeScreenshot("crusher42-unpowered-peer");
        sync.signal("routing-stopped");
        sync.await(ctx,"standalone diamond enters output",180,mc->menu(mc)!=null&&!menu(mc).powered()
                &&menu(mc).fuelSeconds()>580&&menu(mc).getSlot(1).getItem().isEmpty()&&menu(mc).getSlot(2).getItem().is(Items.DIAMOND));
        sync.signal("routing-restarted");
    }

    static void guest(LegacyClientContext ctx,LanClientFixture sync) {
        if (Boolean.parseBoolean(System.getenv("MDK_CRUSHER_ROUTING_ONLY"))) {
            routingGuest(ctx, sync);
            return;
        }
        sync.await(ctx,"workshop ready",240,mc->sync.has("crusher42-begin")&&menu(mc)!=null);
        sync.await(ctx,"remote speed 10",mc->menu(mc)!=null&&menu(mc).tier()==10);
        ctx.takeScreenshot("crusher42-tier10-peer");
        sync.signal("crusher42-max");
        sync.await(ctx,"peer received slots and active machine",mc->menu(mc)!=null&&menu(mc).getSlot(2).getItem().is(item("create:raw_zinc"))
                &&mc.level.getBlockState(CRUSHER).getValue(BlockStateProperties.LIT));
        ctx.runOnClient(mc->mc.player.closeContainer());
        ctx.waitTicks(4);
        ctx.takeScreenshot("crusher42-active-model-peer");
        ctx.runOnClient(mc->{
            check(mc.level.getBlockState(CRUSHER).getValue(CollectorMachineAssembly.ASSEMBLED),"visible assembled controller");
            var recipes=ExchangeJeiProbe.runtime.getRecipeManager().createRecipeLookup(OreCrushingJei.TYPE).get().toList();
            check(recipes.stream().anyMatch(r->r.input()==item("create:zinc_ore")&&r.typicalOutput()==item("create:raw_zinc")),"actual JEI zinc recipe");
        });
        sync.signal("crusher42-running");
        sync.await(ctx,"host completed pending loot and attached the core",240,mc->sync.has("crusher42-memory-open"));
        sync.await(ctx,"remote powered machine completes ore",180,mc->menu(mc)!=null&&menu(mc).powered()&&menu(mc).storageAvailable()
                &&menu(mc).memoryTransfer()&&!menu(mc).getSlot(1).isActive()&&menu(mc).getSlot(0).getItem().isEmpty());
        sync.signal("crusher42-linked");
        sync.await(ctx,"power lost after disconnect",mc->sync.has("crusher42-cut")&&menu(mc)!=null&&!menu(mc).powered()
                &&menu(mc).status()==5&&menu(mc).getSlot(1).isActive()&&menu(mc).getSlot(0).getItem().getCount()==1);
        ctx.waitTicks(6);
        ctx.takeScreenshot("crusher42-disconnected-peer");
        sync.signal("crusher42-disconnected");
    }
}
