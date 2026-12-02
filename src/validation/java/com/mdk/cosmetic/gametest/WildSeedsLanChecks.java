package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorBotany;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.slf4j.LoggerFactory;

/** Breaks real plants via the survival game mode and inspects actual, networked item entities. */
final class WildSeedsLanChecks {
    private static final BlockPos AT = new BlockPos(28, 157, 20);
    private static final AABB AREA = new AABB(AT).inflate(2);
    private static final int BATCH = 32, MAX_BREAKS = 2048;

    static void host(LegacyClientContext client, LegacyClientContext.Server server, LanClientFixture pair, String peerName) {
        server.runOnServer(mc -> {
            var peer = mc.getPlayerList().getPlayerByName(peerName);
            peer.closeContainer();
            placeObserver(peer, mc.overworld(), 2.5);
        });
        sample(client,server,Level.OVERWORLD,Blocks.SHORT_GRASS,false,true);
        pair.signal("wild-overworld-drop");
        pair.await(client, "remote observer saw the real survival drop", ignored -> pair.has("wild-seen"));
        sample(client,server,Level.NETHER,Blocks.CRIMSON_ROOTS,false,true);
        pair.signal("wild-nether");
        sample(client,server,Level.OVERWORLD,Blocks.FERN,true,false);
        pair.signal("wild-shears");
        sample(client,server,Level.END,Blocks.SHORT_GRASS,false,false);
        pair.signal("wild-end");
    }

    static void guest(LegacyClientContext client, LanClientFixture pair) {
        pair.await(client, "Overworld seed item from host's grass is visible to guest", mc ->
                pair.has("wild-overworld-drop") && mc.level != null && mc.level.dimension() == Level.OVERWORLD
                && mc.level.getEntitiesOfClass(ItemEntity.class, AREA).stream().anyMatch(item ->
                        seed(item.getItem()) != null && !seed(item.getItem()).equals("fire_lily")));
        IndustryClientTest.shot(client,"wild-seed-peer");
        pair.signal("wild-seen");
    }

    private static void sample(LegacyClientContext client, LegacyClientContext.Server server, ResourceKey<Level> dimension,
                               Block plant, boolean shears, boolean expectSeeds) {
        server.runOnServer(mc -> {
            var world = mc.getLevel(dimension);
            var actor = mc.getPlayerList().getPlayers().getFirst();
            actor.closeContainer();
            actor.setGameMode(GameType.SURVIVAL);
            placeObserver(actor, world, -2);
            world.setBlockAndUpdate(AT.below(), (dimension == Level.NETHER ? Blocks.CRIMSON_NYLIUM : Blocks.GRASS_BLOCK).defaultBlockState());
            for (var old : world.getEntitiesOfClass(ItemEntity.class,AREA)) old.discard();
        });
        int[] found = {0};
        int attempts = 0;
        while (attempts < MAX_BREAKS && (!expectSeeds || found[0] < 3)) {
            server.runOnServer(mc -> {
                var world = mc.getLevel(dimension);
                var actor = mc.getPlayerList().getPlayers().getFirst();
                actor.setItemInHand(InteractionHand.MAIN_HAND,shears ? new ItemStack(Items.SHEARS) : ItemStack.EMPTY);
                for (int i=0; i<BATCH; i++) {
                    world.setBlock(AT,plant.defaultBlockState(),Block.UPDATE_CLIENTS);
                    if (!actor.gameMode.destroyBlock(AT) || !world.isEmptyBlock(AT))
                        throw new AssertionError("Survival could not break " + plant + " in " + dimension.location());
                }
                found[0] = 0;
                for (var item : world.getEntitiesOfClass(ItemEntity.class,AREA)) {
                    String species = seed(item.getItem());
                    if (species == null) { item.discard(); continue; }
                    if (!expectSeeds || species.equals("fire_lily") != (dimension == Level.NETHER))
                        throw new AssertionError("Unexpected seed " + species + " in " + dimension.location() + ", shears=" + shears);
                    found[0] += item.getItem().getCount();
                    item.setNeverPickUp();
                }
            });
            attempts += BATCH;
            client.waitTick();
        }
        if (expectSeeds && found[0] < 3) throw new AssertionError("Missing seed drops in " + dimension.location() + " after " + attempts + " breaks");
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_WILD_SEEDS_SURVIVAL {} at {} plant={} shears={} breaks={} seeds={}",
                dimension.location(), AT, BuiltInRegistries.BLOCK.getKey(plant), shears, attempts, found[0]);
    }

    private static void placeObserver(ServerPlayer player, ServerLevel level, double offset) {
        var position = AT.offset((int)Math.floor(offset),0,-2);
        level.setBlockAndUpdate(position.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(position,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(position.above(),Blocks.AIR.defaultBlockState());
        player.teleportTo(level,position.getX()+.5,position.getY(),position.getZ()+.5,offset>0 ? 45 : -45,24);
    }
    private static String seed(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals("mdkcosmetic") || !id.getPath().endsWith("_seeds")) return null;
        var species = id.getPath().substring(0,id.getPath().length()-6);
        if (!CollectorBotany.FLOWER_IDS.contains(species)) throw new AssertionError("Unknown seed " + id);
        return species;
    }
}
