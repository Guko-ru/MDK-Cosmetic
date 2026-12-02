package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEquipmentMenu;
import com.mdk.cosmetic.CollectorHelpers;
import com.mdk.cosmetic.HelperSkills;
import com.mdk.cosmetic.client.CollectorEquipmentScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class WorkerClientTest implements LegacyClientContext.Fixture {
    private static final BlockPos HOME = new BlockPos(8, 94, 8);
    private static final BlockPos IRON = HOME.offset(3, 0, 2), GOLD = HOME.offset(3, 0, 3);
    private static final BlockPos LOCKED = HOME.offset(3, 0, 4), PROTECTED = HOME.offset(3, 0, 5);
    private static final BlockPos FIRST = HOME.offset(3, 0, -2), LAST = HOME.offset(4, 1, 0);
    private static final BlockPos LEAVES = FIRST.above(), HIVE = FIRST.south(), OUTSIDE = HOME.west(4);

    @Override public void runTest(LegacyClientContext ctx) {
        var guard = new ProtectedOre();
        NeoForge.EVENT_BUS.register(guard);
        try (var world = ctx.worldBuilder().create()) {
            ctx.runOnClient(client -> {
                client.options.languageCode = "ru_ru";
                client.getLanguageManager().setSelected("ru_ru");
                client.reloadResourcePacks();
            });
            ctx.waitFor(client -> client.getOverlay() == null);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = player.serverLevel();
                player.setGameMode(GameType.SURVIVAL);
                for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++)
                    level.setBlockAndUpdate(HOME.offset(x, -1, z), Blocks.BEDROCK.defaultBlockState());
                player.connection.teleport(HOME.getX() + .5, HOME.getY(), HOME.getZ() + .5, 0, 0);
                level.setBlockAndUpdate(IRON, Blocks.IRON_ORE.defaultBlockState());
                level.setBlockAndUpdate(PROTECTED, Blocks.IRON_ORE.defaultBlockState());
                level.setBlockAndUpdate(GOLD, Blocks.GOLD_ORE.defaultBlockState());
                level.setBlockAndUpdate(LOCKED, Blocks.DIAMOND_ORE.defaultBlockState());
                level.setBlockAndUpdate(FIRST, Blocks.OAK_LOG.defaultBlockState());
                level.setBlockAndUpdate(LAST, Blocks.OAK_LOG.defaultBlockState());
                level.setBlockAndUpdate(OUTSIDE, Blocks.OAK_LOG.defaultBlockState());
                level.setBlockAndUpdate(LEAVES, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
                level.setBlockAndUpdate(HIVE, Blocks.BEE_NEST.defaultBlockState());
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK, 17));
                var data = CollectorHelpers.data(player);
                data.putBoolean("Core", true);
                for (int node : new int[]{0, 1, 2, 3, 60, 61, 62, 66, 67, 72, 73, 74, 75, 76, 77, 78, 79,
                        80, 81, 82, 83, 84, 85, 86, 87, 88, 89, 90}) HelperSkills.acquire(data, 0, node);
                player.getPersistentData().put("MDKHelpers", data);
                CollectorHelpers.sync(player);
                open(player);
            });
            ctx.waitForScreen(CollectorEquipmentScreen.class);
            ctx.runOnClient(client -> click(client, 149, 157));
            ctx.waitTicks(6);
            ctx.runOnClient(client -> click(client, 140, 130));
            ctx.waitTicks(6);
            ctx.takeScreenshot("worker-mining");
            ctx.runOnClient(client -> click(client, 85, 278));
            ctx.waitTicks(100);

            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = player.serverLevel();
                check(level.isEmptyBlock(IRON) && level.isEmptyBlock(GOLD), "Unlocked exposed ores were mined");
                check(level.getBlockState(LOCKED).is(Blocks.DIAMOND_ORE), "Locked diamond ore stays untouched");
                check(level.getBlockState(PROTECTED).is(Blocks.IRON_ORE), "Real protection event prevented mining");
                check(player.getMainHandItem().is(Items.STICK) && player.getMainHandItem().getCount() == 17, "Held stack preserved");
                check(dropCount(player, IRON, Items.IRON_ORE) == 1 && dropCount(player, GOLD, Items.RAW_GOLD) >= 1,
                        "Per-ore Silk Touch unlock results in intact iron ore and regular gold drops");
            });

            ctx.runOnClient(client -> {
                click(client, 85, 278);
                click(client, 415, 278);
                click(client, 140, 112);
            });
            ctx.waitTicks(6);
            ctx.runOnClient(client -> click(client, 410, 105));
            ctx.waitForScreen(null);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                mark(player, FIRST);
                mark(player, LAST);
                open(player);
            });
            ctx.waitForScreen(CollectorEquipmentScreen.class);
            ctx.runOnClient(client -> click(client, 149, 157));
            ctx.waitTicks(6);
            ctx.runOnClient(client -> click(client, 140, 112));
            ctx.waitTicks(5);
            ctx.runOnClient(client -> {
                click(client, 140, 124);
                click(client, 140, 148);
            });
            ctx.waitTicks(5);
            ctx.takeScreenshot("worker-logging");
            ctx.runOnClient(client -> click(client, 85, 278));
            ctx.waitTicks(76);

            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = player.serverLevel();
                for (BlockPos pos : List.of(FIRST, LAST, LEAVES, HIVE))
                    check(level.isEmptyBlock(pos), "All selected tree materials in the marked area were gathered");
                check(level.getBlockState(OUTSIDE).is(Blocks.OAK_LOG), "A marked area does not harvest outside its bounds");
                check(dropCount(player, FIRST, Items.OAK_LOG) == 2 && dropCount(player, LEAVES, Items.OAK_LEAVES) == 1
                        && dropCount(player, HIVE, Items.BEE_NEST) == 1, "Logging generates the usual Silk Touch loot");
            });
            ctx.runOnClient(client -> click(client, 85, 278));
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_WORKER_CLIENT_OK real menus, corner selection, protection, ore-specific Silk Touch, logging and loot verified");
        } finally {
            NeoForge.EVENT_BUS.unregister(guard);
        }
    }

    private static void open(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inv, owner) -> new CollectorEquipmentMenu(id, inv), Component.literal("Worker")));
    }

    private static void mark(ServerPlayer player, BlockPos pos) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    private static int dropCount(ServerPlayer p, BlockPos pos, Item item) {
        return p.serverLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3.5),
                entity -> entity.getItem().is(item)).stream().mapToInt(entity -> entity.getItem().getCount()).sum();
    }

    private static void click(Minecraft client, int x, int y) {
        var screen = (CollectorEquipmentScreen) client.screen;
        int w = CollectorEquipmentMenu.WIDTH, h = CollectorEquipmentMenu.HEIGHT;
        float scale = Math.max(.25F, Math.min(1F, Math.min((screen.width - 12F) / w, (screen.height - 12F) / h)));
        double mouseX = (Math.round((screen.width / scale - w) / 2) + x) * scale;
        double mouseY = (Math.round((screen.height / scale - h) / 2) + y) * scale;
        screen.mouseClicked(mouseX, mouseY, 0);
        screen.mouseReleased(mouseX, mouseY, 0);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static final class ProtectedOre {
        @SubscribeEvent public void protect(BlockEvent.BreakEvent event) {
            if (event.getPos().equals(PROTECTED)) event.setCanceled(true);
        }
    }
}
