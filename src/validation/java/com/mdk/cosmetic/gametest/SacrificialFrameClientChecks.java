package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorMemoryCoreBlockEntity;
import com.mdk.cosmetic.CollectorMeteorRecipes;
import com.mdk.cosmetic.CollectorSacrificialFrame;
import com.mdk.cosmetic.CollectorSacrificialFrameBlockEntity;
import com.mdk.cosmetic.CollectorShip;
import com.mdk.cosmetic.CollectorShipPose;
import com.mdk.cosmetic.CollectorShipSeat;
import com.mdk.cosmetic.CollectorSpawnerRegistry;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.MysteryBlocks;
import com.mdk.cosmetic.client.CollectorShipRenderer;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

final class SacrificialFrameClientChecks {
    private static final BlockPos BASE = new BlockPos(112, 187, 57);
    private static final BlockPos CONTROL = BASE.east(3), HELM = BASE.east(4);
    private static final BlockPos LARGE = BASE.offset(7, 0, -5), SMALL = BASE.offset(-10, 0, 4);
    private static final BlockPos SPAWNER = BASE.east(12).above(6);
    private static final BlockPos CHEST = BASE.offset(6,0,-2);
    private static final BlockPos LADDER = BASE.offset(4,0,-2);
    private SacrificialFrameClientChecks() {}

    static void run(LegacyClientContext context, LegacyClientContext.World test) {
        UUID[] id = {null};
        UUID[] hardyMob = {null};
        ServerPlayer[] other = {null};
        test.getServer().runOnServer(server -> {
            var player = player(server);
            var level = player.serverLevel();
            for (int x = -24; x <= 40; x += 16) for (int z = -24; z <= 24; z += 16) level.getChunkAt(BASE.offset(x,0,z));
            check(call(type("CollectorAdmin"), "build", new Class<?>[]{ServerLevel.class, BlockPos.class, Direction.class, int.class},
                    level, BASE.above(2), Direction.NORTH, 4) == null, "Build second-phase memory");
            var core = (CollectorMemoryCoreBlockEntity) level.getBlockEntity(BASE);
            core.access().placedBy(player);
            id[0] = core.identity();
            core.deposit(new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 64));
            placeRing(level, SMALL, 3);
            placeRing(level, LARGE, 12);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                if (Math.abs(x) == 2 || Math.abs(z) == 2) anchor(level, BASE.offset(x, -1, z), 1);
            }
            for (var side : Direction.Plane.HORIZONTAL) for (int arm = 3; arm <= 5; arm++) {
                anchor(level, BASE.relative(side,arm).below(), 1);
            }
            anchor(level, HELM.north().below(), 1);
            anchor(level, HELM.south().below(), 1);
            anchor(level, LADDER.below(), 1);
            anchor(level, BASE.east(6).below(), 5);
            anchor(level, BASE.east(11).above(4), 5);
            level.setBlockAndUpdate(CONTROL, CollectorShip.CONTROL_ITEM.get().getBlock().defaultBlockState());
            level.setBlockAndUpdate(HELM, CollectorShip.HELM_ITEM.get().getBlock().defaultBlockState());
            level.setBlockAndUpdate(SPAWNER, CollectorSpawnerRegistry.ITEM.get().getBlock().defaultBlockState());
            level.setBlockAndUpdate(LADDER, com.mdk.cosmetic.CollectorShipLadder.BLOCK.get().defaultBlockState()
                    .setValue(com.mdk.cosmetic.CollectorShipLadder.FACING,Direction.NORTH));
            var ladder = (com.mdk.cosmetic.CollectorShipLadderBlockEntity)level.getBlockEntity(LADDER);
            var rope = ladder.getUpdateTag(level.registryAccess());
            rope.putFloat("Extension",5);
            rope.putString("LadderState","lowered");
            ladder.handleUpdateTag(rope,level.registryAccess());
            level.setBlockAndUpdate(CHEST, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
            ((net.minecraft.world.level.block.entity.ChestBlockEntity)level.getBlockEntity(CHEST)).setItem(0,new ItemStack(Items.EMERALD,5));
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            aimAt(player, BASE, 2);
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get()));
            check(useKey(player, BASE), "Native right click selects the memory core");
            aimAt(player,LARGE.east(3),2);
            check(useKey(player,LARGE.east(3)), "Native right click links from any side of the frame");
            aimAt(player,CONTROL,2);
        });
        context.waitTicks(36);
        test.getServer().runOnServer(server -> {
            var level = player(server).serverLevel();
            var small = (CollectorSacrificialFrameBlockEntity) level.getBlockEntity(SMALL);
            var large = (CollectorSacrificialFrameBlockEntity) level.getBlockEntity(LARGE);
            check(small.ring() != null && small.ring().size() == 3 && large.ring() != null && large.ring().size() == 12,
                    "Both outer sizes activate automatically");
            check(large.saveWithoutMetadata(level.registryAccess()).getCompound("SacrificialLink").getUUID("Identity").equals(id[0]),
                    "The key linked the correct core");
            var pig = EntityType.PIG.create(level);
            pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
            pig.setHealth(100);
            pig.setNoAi(true);
            pig.setNoGravity(true);
            pig.setPos(Vec3.atBottomCenterOf(SMALL.offset(1, 0, 1)).add(0, .2, 0));
            hardyMob[0] = pig.getUUID();
            level.addFreshEntity(pig);
        });
        context.waitTicks(7);
        test.getServer().runOnServer(server -> {
            var level = player(server).serverLevel();
            check(level.getEntity(hardyMob[0]) instanceof net.minecraft.world.entity.LivingEntity alive && alive.getHealth() == 60,
                    "One hit deals exactly 40 HP without repeating every tick");
            level.removeBlock(SMALL.east(), false);
        });
        context.waitTicks(22);
        test.getServer().runOnServer(server -> {
            var pilot = player(server);
            var level = pilot.serverLevel();
            check(level.getEntity(hardyMob[0]) instanceof net.minecraft.world.entity.LivingEntity alive && alive.getHealth() == 60,
                    "Opening the frame removes the hazard");
            check(((CollectorSacrificialFrameBlockEntity)level.getBlockEntity(SMALL)).ring() == null,"Broken frame deactivates");
            var hull = call(type("CollectorShipWorld"),"read",new Class<?>[]{ServerLevel.class,BlockPos.class},level,BASE);
            check(Boolean.TRUE.equals(call(hull,"ready",new Class<?>[0])),"Hull ready: "+call(hull,"error",new Class<?>[0]));
            var attached = (java.util.Set<?>) call(hull,"blocks",new Class<?>[0]);
            check(attached.contains(CONTROL) && attached.contains(HELM) && attached.contains(SPAWNER),"Control, helm and spawner are attached");
            pilot.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            pilot.setDeltaMovement(Vec3.ZERO);
            aimAt(pilot, CONTROL, 2);
        });
        context.waitTicks(4);
        context.runOnClient(game -> PacketDistributor.sendToServer(new CollectorShip.Command(CONTROL, 0)));
        context.waitTicks(16);
        test.getServer().runOnServer(server -> {
            var player = player(server);
            var flight = pose(player.serverLevel(), id[0]);
            check(flight != null, "Launch succeeded");
            check(player.serverLevel().getBlockState(LARGE.offset(11,0,11)).isAir(),
                    "The opposite side of the 12×12 frame was carried by the same glue connection");
            var near = flight.toWorld(new Vec3(4, .4, -.6));
            player.connection.teleport(near.x, near.y, near.z, 0, 0);
            call(type("CollectorAirships"), "use", new Class<?>[]{ServerPlayer.class, CollectorShip.AirUse.class},
                    player, new CollectorShip.AirUse(id[0], HELM.subtract(BASE)));
            check(player.getVehicle() instanceof CollectorShipSeat, "Helm engaged");
            call(type("CollectorAirships"), "input", new Class<?>[]{ServerPlayer.class, CollectorShip.Input.class},
                    player, new CollectorShip.Input(0, 1, false));
            call(type("CollectorAirships"), "input", new Class<?>[]{ServerPlayer.class, CollectorShip.Input.class},
                    player, new CollectorShip.Input(0, 0, true));
            var core = movingCore(server,id[0]);
            check(core != null && core.automationReady(), "Live storage in the workshop");
            var spawner = core.getLevel().getBlockEntity(core.getBlockPos().offset(SPAWNER.subtract(BASE)));
            var settings = new CompoundTag();
            var owned = new CompoundTag();
            owned.putBoolean("minecraft:pig", true);
            settings.put("Owned", owned);
            settings.putString("Chosen", "minecraft:pig");
            settings.putInt("Remaining", 25);
            settings.putIntArray("Purchased", new int[]{0,0,0,1});
            settings.putIntArray("Values", new int[]{0,0,0,1});
            call(spawner, "restore",new Class<?>[]{CompoundTag.class},settings);
            var spectatorPoint = flight.toWorld(new Vec3(7, 9, -8));
            player.connection.teleport(spectatorPoint.x, spectatorPoint.y, spectatorPoint.z, -37, 40);
        });
        context.runOnClient(game -> game.setScreen(null));
        context.waitTicks(80);
        test.getServer().runOnServer(server -> {
            var core = movingCore(server,id[0]);
            check(pose(player(server).serverLevel(),id[0]).center().distanceTo(Vec3.atCenterOf(BASE)) > 1,
                    "The vessel traveled while the batch ran");
            check(CinderGameTests.count(core, Items.PORKCHOP) >= 2, "Real spawner loot arrived in the moving core");
            long shards = CinderGameTests.count(core,MDKCosmetic.POWER_ESSENCE.get());
            check(shards >= 64 && shards <= 65, "One or two shards from four pigs after the one-shard fuel payment: " + shards);
        });
        context.waitFor(game -> CollectorShipRenderer.visualStats().stream().anyMatch(s -> s.id().equals(id[0]) && s.frames() > 0));
        context.takeScreenshot("sacrificial-frame-in-flight");
        test.getServer().runOnServer(server -> {
            var host = player(server);
            var level = host.serverLevel();
            var pose = pose(level,id[0]);
            var guest = CombatPlayerFactory.create(level,UUID.randomUUID(),"DeckGuest");
            other[0] = guest;
            var feet = new Vec3(5,-.49,-1);
            var guestPosition = pose.toWorld(feet);
            guest.setPos(guestPosition);
            guest.setNoGravity(true);
            host.connection.send(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(guest)));
            level.addNewPlayer(guest);
            call(type("CollectorAirships"),"movePassenger",new Class<?>[]{ServerPlayer.class,com.mdk.cosmetic.CollectorShipRiderSync.class},
                    guest,new com.mdk.cosmetic.CollectorShipRiderSync(id[0],1,1,0,feet.x,feet.y,feet.z,0,0,true));
            var hostPosition = pose.toWorld(new Vec3(5,-.49,-3));
            host.connection.teleport(hostPosition.x,hostPosition.y,hostPosition.z,0,0);
            var hit = new CollectorShip.AirUse(id[0],CHEST.subtract(BASE));
            call(type("CollectorAirships"), "use", new Class<?>[]{ServerPlayer.class,CollectorShip.AirUse.class},guest,hit);
            call(type("CollectorAirships"), "use", new Class<?>[]{ServerPlayer.class,CollectorShip.AirUse.class},host,hit);
            check(guest.containerMenu instanceof net.minecraft.world.inventory.ChestMenu
                            && host.containerMenu instanceof net.minecraft.world.inventory.ChestMenu
                            && guest.containerMenu.getSlot(0).getItem().is(Items.EMERALD),
                    "Both crew members can concurrently open the same moving chest");
        });
        context.waitFor(game -> {
            var guest = game.level.getEntity(other[0].getId());
            return guest instanceof net.minecraft.client.player.RemotePlayer
                    && CollectorShipRenderer.cameraOffset(guest,1) != null
                    && Math.abs(guest.getY() - game.player.getY()) < 2;
        });
        context.runOnClient(game -> {
            if (!net.neoforged.fml.ModList.get().isLoaded("entityculling")) return;
            var guest = game.level.getEntity(other[0].getId());
            try {
                var api = Class.forName("dev.tr7zw.entityculling.access.Cullable");
                check(Boolean.TRUE.equals(api.getMethod("isForcedVisible").invoke(guest)),
                        "EntityCulling preserves a tracked crew member on a rendered ship");
            } catch (ReflectiveOperationException error) {
                throw new AssertionError(error);
            }
        });
        test.getServer().runOnServer(server -> {
            var guest = other[0];
            check(guest.containerMenu.stillValid(guest), "Second player keeps the moving inventory open");
            guest.closeContainer();
            player(server).closeContainer();
            var pose = pose(guest.serverLevel(),id[0]);
            guest.setPos(pose.toWorld(new Vec3(4,-2.2,-2.8)));
            check(com.mdk.cosmetic.CollectorShipLadder.contact(guest) != null,"Hanging crew can still climb");
            guest.setPos(pose.toWorld(new Vec3(4,-.49,-2.62)));
            check(com.mdk.cosmetic.CollectorShipLadder.contact(guest) == null,"At the top, the adjacent deck takes priority over the rope");
            guest.serverLevel().removePlayerImmediately(guest,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            var host = player(server);
            var control = CONTROL.subtract(BASE);
            var at = pose.toWorld(Vec3.atLowerCornerOf(control).add(0,1,2));
            host.connection.teleport(at.x,at.y,at.z,180,15);
            call(type("CollectorAirships"),"command",new Class<?>[]{ServerPlayer.class,CollectorShip.AirCommand.class},
                    host,new CollectorShip.AirCommand(id[0],control,0));
            call(type("CollectorAirships"),"command",new Class<?>[]{ServerPlayer.class,CollectorShip.AirCommand.class},
                    host,new CollectorShip.AirCommand(id[0],control,3));
            check(movingCore(server,id[0]) == null, "The complete farm docks after the crew test");
        });
        var recipe = CollectorMeteorRecipes.recipes().stream().filter(r -> r.output().is(CollectorSacrificialFrame.ITEM.get())).findFirst().orElseThrow();
        var match = CollectorMeteorRecipes.match(recipe.cells().stream().map(c -> c.examples().getFirst()).toList());
        check(match != null && match.output().is(CollectorSacrificialFrame.ITEM.get()) && match.output().getCount() == 1,
                "Meteoritic recipe matches all 27 ingredients");
        context.waitFor(game -> ExchangeJeiProbe.runtime != null);
        context.runOnClient(game -> check(ExchangeJeiProbe.runtime.getRecipeManager().createRecipeLookup(com.mdk.cosmetic.jei.MDKJeiPlugin.METEOR)
                .get().anyMatch(r -> r.id().equals(recipe.id())), "The same recipe is visible in live JEI"));
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SACRIFICIAL_FRAME_OK sizes3and12 keyLink 40hp brokenRing movingSpawnerLoot shardCycle liveJei crewVisibility concurrentChest ropeAndDeck");
    }

    private static void placeRing(ServerLevel level, BlockPos corner, int size) {
        for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) {
            if (x == 0 || z == 0 || x == size - 1 || z == size - 1)
                level.setBlockAndUpdate(corner.offset(x,0,z), CollectorSacrificialFrame.BLOCK.get().defaultBlockState());
        }
    }
    private static void anchor(ServerLevel level, BlockPos at, int radius) {
        var stack = new ItemStack(MysteryBlocks.whiteBlockItem());
        MysteryBlocks.configure(stack, radius, false);
        var block = ((BlockItem)stack.getItem()).getBlock();
        level.setBlockAndUpdate(at,block.defaultBlockState());
        block.setPlacedBy(level, at, block.defaultBlockState(), null, stack);
    }
    private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }
    private static CollectorMemoryCoreBlockEntity movingCore(MinecraftServer server, UUID id) {
        return (CollectorMemoryCoreBlockEntity)call(type("CollectorAirships"), "loadedMemory",new Class<?>[]{MinecraftServer.class,UUID.class}, server,id);
    }
    private static CollectorShipPose pose(ServerLevel level, UUID id) { return CollectorShip.shipPose(level,id); }
    private static void aimAt(ServerPlayer player, BlockPos position, int south) {
        var at = Vec3.atCenterOf(position.south(south));
        player.connection.teleport(at.x, at.y, at.z, 180, 35);
    }
    private static boolean useKey(ServerPlayer player, BlockPos pos) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0,0,.5),Direction.SOUTH,pos,false);
        return player.gameMode.useItemOn(player,player.serverLevel(),player.getMainHandItem(), InteractionHand.MAIN_HAND,hit).consumesAction();
    }
    private static Class<?> type(String name) {
        try { return Class.forName("com.mdk.cosmetic." + name); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static Object call(Object receiver,String name,Class<?>[] signature,Object... args) {
        try {
            var method = (receiver instanceof Class<?> c ? c : receiver.getClass()).getDeclaredMethod(name,signature);
            method.setAccessible(true);
            return method.invoke(receiver instanceof Class<?> ? null : receiver,args);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static void check(boolean yes,String message) { if (!yes) throw new AssertionError(message); }
}
