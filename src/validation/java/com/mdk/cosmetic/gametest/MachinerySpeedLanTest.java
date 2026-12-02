package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.*;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The owner operates the actual widgets. A second client observes open menus, casing and delivered fluid. */
final class MachinerySpeedLanTest {
    private static final String PEER = "SpeedPeer";
    private static final BlockPos FLOOR = new BlockPos(16, 120, 16), ROOF = FLOOR.above(4);
    private static final BlockPos PLANT = FLOOR.west(7), TIMBER = FLOOR.north(9);
    private static final BlockPos GENERATOR = FLOOR.east(7).north(), COMPRESSOR = FLOOR.south(7);
    private static final BlockPos TANK = FLOOR.south(8).east(3), MEMORY = FLOOR.west(17);
    private static final BlockPos[] MACHINES = {ROOF, PLANT, TIMBER, GENERATOR, COMPRESSOR};

    static boolean run(LegacyClientContext client) {
        return LanClientFixture.runIfRequested(client, "MDK_MACHINERY_SPEED_LAN", "industryClient",
                "speed-lan", PEER, MachinerySpeedLanTest::build, MachinerySpeedLanTest::host, MachinerySpeedLanTest::guest);
    }

    private static void build(LegacyClientContext.Server server) {
        server.runOnServer(mc -> {
            var world = mc.overworld();
            for (int y = 0; y <= 4; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
                if (CollectorExtractor.shell(x, y, z)) set(world, FLOOR.offset(x,y,z),
                        y == 4 && x == 0 && z == 0 ? CollectorEssenceIndustry.EXTRACTOR.get() : CollectorEssenceIndustry.CASING.get());
            for (var pos : new BlockPos[]{PLANT, TIMBER}) {
                boolean wood = pos.equals(TIMBER);
                for (int y = 0; y <= 2; y++) for (int x = -1; x <= 1; x++) for (int z = 0; z <= (wood ? 3 : 2); z++)
                    if (CollectorLiquidProcessor.shell(x,y,z,wood))
                        set(world,pos.offset(x,y,z),wood ? CollectorEssenceIndustry.WOOD_PRESS_CASING.get() : CollectorEssenceIndustry.PLANT_PRESS_CASING.get());
                set(world,pos,wood ? CollectorEssenceIndustry.WOOD_PRESS.get() : CollectorEssenceIndustry.PLANT_PRESS.get());
            }
            for (var pos : new BlockPos[]{GENERATOR,COMPRESSOR}) {
                var center = pos.south();
                for (var cell : BlockPos.betweenClosed(center.offset(-1,-1,-1), center.offset(1,1,1)))
                    set(world, cell, cell.equals(center) ? Blocks.AIR : CollectorGeology.CASING.get());
                set(world,pos,pos.equals(GENERATOR) ? CollectorGeology.GENERATOR.get() : CollectorGeology.COMPRESSOR.get());
            }
            for (int n = 3; n <= 5; n++) for (var side : Direction.Plane.HORIZONTAL)
                set(world,FLOOR.relative(side,n),CollectorEssenceIndustry.PIPE.get());
            set(world,FLOOR.south(6),CollectorEssenceIndustry.PIPE.get());
            set(world,TANK.west(),CollectorEssenceIndustry.PIPE.get());
            IndustryIntegrationGameTests.tank(world, TANK);
            MachineGameTests.build(world, MEMORY.above(2), true);
            var host = mc.getPlayerList().getPlayers().getFirst();
            memory(world).access().placedBy(host);
            for (var pos : new BlockPos[]{GENERATOR, COMPRESSOR}) {
                var state = world.getBlockState(pos);
                state.getBlock().setPlacedBy(world, pos, state, host, new ItemStack(state.getBlock()));
            }
            host.setGameMode(GameType.CREATIVE);
            move(host,ROOF);
        });
    }
    private static void host(LegacyClientContext client, LegacyClientContext.Server server, LanClientFixture sync) {
        sync.await(client,"remote player joined", mc -> mc.getConnection().getPlayerInfo(PEER) != null);
        server.runOnServer(mc -> {
            var peer = mc.getPlayerList().getPlayerByName(PEER);
            mc.getPlayerList().op(peer.getGameProfile());
            peer.setGameMode(GameType.CREATIVE);
            var lookout = ROOF.offset(5, 4, -7);
            set(mc.overworld(), lookout.below(), Blocks.STONE);
            peer.connection.teleport(lookout.getX()+.5, lookout.getY(), lookout.getZ()+.5, 35.5f, 37f);
        });
        sync.await(client,"roof is assembled",MachinerySpeedLanTest::roof);
        sync.await(client,"guest sees assembled roof", mc -> sync.has("roof"));
        for (int i = 0; i < MACHINES.length; i++) {
            final int index = i;
            openBoth(server,MACHINES[i]);
            sync.await(client,"open machine " + i,mc -> level(mc,index) == 1);
            sync.await(client,"peer sees initial level " + i, mc -> sync.has("opened-" + index));
            int x = i == 0 ? 276 : i <= 2 ? 151 : 93;
            int y = i == 0 ? 182 : i <= 2 ? 43 : 276;
            for (int target = 2; target <= 10; target++) {
                final int expected = target;
                IndustryClientTest.click(client,x,y);
                sync.await(client,"owner upgraded " + i + " to " + expected,mc -> level(mc,index) == expected);
            }
            sync.await(client,"peer saw maximum " + i, mc -> sync.has("max-" + index));
        }
        server.runOnServer(mc -> {
            for (var p : mc.getPlayerList().getPlayers()) p.closeContainer();
            var host = mc.getPlayerList().getPlayers().getFirst();
            host.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));
            IndustryIntegrationGameTests.click(host,MEMORY);
            IndustryIntegrationGameTests.click(host,ROOF);
            host.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        });
        openBoth(server,GENERATOR);
        sync.await(client,"generator authorized storage",mc -> geology(mc,false,false));
        IndustryClientTest.click(client,296,177);
        sync.await(client,"generator auto export on",mc -> geology(mc,false,true));
        server.runOnServer(mc -> {
            var machine = (Container)mc.overworld().getBlockEntity(GENERATOR);
            machine.setItem(2,new ItemStack(Items.COBBLESTONE,7));
            machine.setItem(3,new ItemStack(Items.FLINT,2));
        });
        sync.await(client,"peer saw auto export", mc -> sync.has("export"));
        RegistryBlockClientTest.awaitServer(client,server,"both outputs exported exactly once",world ->
                count((ServerLevel) world, Items.COBBLESTONE) == 7 && count((ServerLevel) world, Items.FLINT) == 2);
        openBoth(server,COMPRESSOR);
        sync.await(client,"compressor authorized storage",mc -> geology(mc,true,false));
        IndustryClientTest.click(client,296,177);
        sync.await(client,"compressor import on",mc -> geology(mc,true,true));
        IndustryClientTest.click(client,297,150);
        sync.await(client,"the press completes two finds",mc -> volume(mc) == 500);
        sync.await(client,"peer verified both connected transfers",mc -> sync.has("liquid"));
        server.runOnServer(mc -> {
            var world=mc.overworld();
            if (count(world,Items.FLINT)!=0 || count(world,Items.COBBLESTONE)!=7)
                throw new AssertionError("Storage lost or duplicated goods, or imported a non-find");
            for (var pos : MACHINES) {
                var be=world.getBlockEntity(pos);
                var tag=be.saveWithoutMetadata(world.registryAccess());
                if (tag.getInt(be instanceof CollectorGeologyBlockEntity ? "Tier" : "SpeedLevel") != 10)
                    throw new AssertionError("Missing persisted upgrade at "+pos);
                if (be instanceof CollectorGeologyBlockEntity && !tag.getBoolean("MemoryTransfer"))
                    throw new AssertionError("Missing persisted switch at "+pos);
            }
        });
        WildSeedsLanChecks.host(client, server, sync, PEER);
    }
    private static void guest(LegacyClientContext client,LanClientFixture sync) {
        sync.await(client,"peer reached overlook and both chamber layers are synchronized", mc ->
                mc.player.blockPosition().equals(ROOF.offset(5,4,-7)) && mc.screen==null && roof(mc));
        client.waitTicks(20);
        IndustryClientTest.shot(client,"machinery36-roof-peer");
        sync.signal("roof");
        for (int i=0;i<MACHINES.length;i++) {
            final int index=i;
            sync.await(client,"peer opened machine " + i,mc -> level(mc,index) == 1);
            sync.signal("opened-" + i);
            sync.await(client,"peer received level 10 on machine " + i,mc -> level(mc,index) == 10);
            IndustryClientTest.shot(client,"machinery36-tier10-peer-" + i);
            sync.signal("max-" + i);
        }
        sync.await(client,"peer sees enabled export",mc -> geology(mc,false,true));
        sync.signal("export");
        sync.await(client,"peer sees active import and both completed doses", mc -> geology(mc,true,true) && volume(mc)==500);
        IndustryClientTest.shot(client,"machinery36-storage-peer");
        sync.signal("liquid");
        WildSeedsLanChecks.guest(client, sync);
        for (var sample : new String[]{"nether", "shears", "end"}) {
            sync.await(client, "host completed survival sample " + sample, 150L, mc -> sync.has("wild-" + sample));
        }
        sync.await(client,"host finished resource accounting",mc -> sync.has("finished"));
    }
    private static void openBoth(LegacyClientContext.Server server,BlockPos pos) {
        server.runOnServer(mc -> {
            for(var player:mc.getPlayerList().getPlayers()) {
                player.closeContainer();
                move(player,pos);
                player.openMenu((MenuProvider)mc.overworld().getBlockEntity(pos));
            }
        });
    }
    private static void move(ServerPlayer player,BlockPos pos) {
        var world=player.serverLevel();
        var stand=pos.above(pos.equals(ROOF)?1:3).north(3);
        set(world,stand.below(),Blocks.SMOOTH_STONE);
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(stand.getX()+.5,stand.getY(),stand.getZ()+.5,0,22);
    }
    private static boolean roof(Minecraft mc) {
        return mc.level != null && mc.level.getBlockState(FLOOR).is(CollectorEssenceIndustry.CASING.get())
                && mc.level.getBlockEntity(ROOF) instanceof CollectorExtractor mixer && mixer.base().equals(FLOOR)
                && mixer.chamber().assembled();
    }
    private static long volume(Minecraft mc) {
        return mc.level.getBlockEntity(TANK) instanceof CollectorEssenceTank tank ? tank.amount() : -1;
    }
    private static int level(Minecraft mc,int index) {
        var menu=mc.player.containerMenu;
        if(index==0 && menu instanceof CollectorExtractorMenu e) return e.speedLevel();
        if(index>=1 && index<=2 && menu instanceof CollectorLiquidProcessorMenu p && p.wood()==(index==2)) return p.speedLevel();
        if(index>=3 && menu instanceof CollectorGeologyMenu g && g.compressor()==(index==4)) return g.tier();
        return -1;
    }
    private static boolean geology(Minecraft mc,boolean compressor,boolean transfer) {
        return mc.player.containerMenu instanceof CollectorGeologyMenu g && g.compressor()==compressor
                && g.powered() && g.storageAvailable() && g.memoryTransfer()==transfer;
    }
    private static long count(ServerLevel world, net.minecraft.world.item.Item item) {
        return CollectorMemoryAutomation.count(memory(world), new ItemStack(item));
    }
    private static CollectorMemoryCoreBlockEntity memory(ServerLevel world) { return (CollectorMemoryCoreBlockEntity)world.getBlockEntity(MEMORY); }
    private static void set(ServerLevel world,BlockPos at,Block block) { IndustryClientTest.set(world,at,block); }
}
