package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorSpawnerCatalog;
import com.mdk.cosmetic.CollectorSpawnerMenu;
import com.mdk.cosmetic.CollectorSpawnerRegistry;
import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.CollectorSpawnerScreen;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class SpawnerClientTest implements LegacyClientContext.Fixture {
    private static final BlockPos POS = new BlockPos(8, 200, 8);

    @Override public void runTest(LegacyClientContext context) {
        try (var world = context.worldBuilder().createNormal(13706)) {
            context.runOnClient(mc -> {
                mc.options.languageCode = "ru_ru";
                mc.getLanguageManager().setSelected("ru_ru");
                mc.options.guiScale().set(2);
                mc.resizeDisplay();
                mc.reloadResourcePacks();
            });
            context.waitFor(mc -> mc.getOverlay() == null);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = player.serverLevel();
                level.getChunkAt(POS);
                level.setDayTime(6000);
                for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
                    level.setBlock(POS.offset(x, -9, z), Blocks.STONE.defaultBlockState(), 3);
                }
                for (int x = -1; x <= 1; x++) for (int z = -4; z <= 0; z++) {
                    level.setBlock(POS.offset(x, -1, z), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
                }
                player.connection.teleport(8.5, 200, 5.5, 0, 9);
                for (int tier = 1; tier <= 4; tier++) player.getInventory().setItem(9 + tier, CollectorSwordProgress.create(tier));
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CollectorSpawnerRegistry.ITEM.get()));
                var hit = new BlockHitResult(Vec3.atBottomCenterOf(POS), Direction.UP, POS.below(), false);
                player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
                check(level.getBlockState(POS).is(CollectorSpawnerRegistry.BLOCK.get()), "Native placement");
            });
            context.waitForScreen(CollectorSpawnerScreen.class);
            context.waitTicks(10);
            context.runOnClient(mc -> mc.getToasts().clear());
            context.takeScreenshot("collector-spawner-menu");

            int zombie = entry("zombie"), skeleton = entry("skeleton");
            UUID[] identity = new UUID[1];
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var menu = (CollectorSpawnerMenu) player.containerMenu;
                check(menu.count() == 4 && menu.chosen() == -1 && !menu.owned(zombie), "Default settings");
                check(!menu.clickMenuButton(player, CollectorSpawnerMenu.SELECT + zombie), "Locked mob cannot spawn");
                player.getInventory().setItem(26, new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), 20));
                menu.getSlot(0).set(new ItemStack(Items.ROTTEN_FLESH, 63));
                check(!menu.clickMenuButton(player, CollectorSpawnerMenu.UNLOCK + zombie)
                        && player.getInventory().getItem(26).getCount() == 20, "An incomplete offering consumes no coins");
                unlock(player, menu, zombie, new ItemStack(Items.ROTTEN_FLESH, 64));
                unlock(player, menu, skeleton, new ItemStack(Items.BONE, 64));
                check(player.getInventory().getItem(26).isEmpty(), "Two ordinary unlocks each consume 10 coins");
                int warden = entry("warden"), shulker = entry("shulker"), witherSkeleton = entry("wither_skeleton");
                int silverfish = entry("silverfish");
                player.getInventory().setItem(27, new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), 62));
                check(!menu.clickMenuButton(player, CollectorSpawnerMenu.UNLOCK + warden)
                        && player.getInventory().getItem(27).getCount() == 62, "Ordinary currency cannot buy the Warden");
                player.getInventory().setItem(28, new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()));
                unlock(player, menu, warden, ItemStack.EMPTY);
                unlock(player, menu, witherSkeleton, new ItemStack(Items.BONE, 64));
                unlock(player, menu, shulker, new ItemStack(Items.SHULKER_SHELL, 64));
                unlock(player, menu, silverfish, ItemStack.EMPTY);
                check(player.getInventory().getItem(27).isEmpty() && player.getInventory().getItem(28).isEmpty(),
                        "Special prices are paid once with their own offering and currency");
                for (int slot = 20; slot < 26; slot++) player.getInventory().setItem(slot, new ItemStack(MDKCosmetic.POWER_ESSENCE.get(), 64));
                player.getInventory().setItem(26, new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), 16));
                buy(player, menu, 0, 2);
                buy(player, menu, 1, 6);
                buy(player, menu, 2, 2);
                for (int i = 3; i <= 6; i++) buy(player, menu, i, 1);
                check(menu.count() == 6 && menu.value(2) == 2 && menu.value(3) == 1, "Purchased stats");
                check(menu.clickMenuButton(player, CollectorSpawnerMenu.MIX + zombie + 1)
                        && menu.clickMenuButton(player, CollectorSpawnerMenu.MIX + 256 + skeleton + 1), "Two distinct species");
                menu.clickMenuButton(player, CollectorSpawnerMenu.PORTION + 6);
                check(menu.portion(0) == 6 && menu.portion(1) == 0, "Portions cannot exceed purchased count");
                menu.clickMenuButton(player, CollectorSpawnerMenu.PORTION + 16 + 2);
                check(menu.portion(0) == 4 && menu.portion(1) == 2, "Increasing a portion reduces the others");
                check(menu.clickMenuButton(player, CollectorSpawnerMenu.SYM_TOGGLE), "Enable mixed cycle");
                menu.clickMenuButton(player, CollectorSpawnerMenu.TUNE);
                check(menu.count() == 4 && menu.portion(0) + menu.portion(1) <= 4, "Lowering count trims mix");
                menu.clickMenuButton(player, CollectorSpawnerMenu.TUNE + 2);
                menu.clickMenuButton(player, CollectorSpawnerMenu.PORTION + 16 + 2);
                menu.clickMenuButton(player, CollectorSpawnerMenu.SELECT + zombie);
                check(!menu.symbiosis(), "A single selection exits symbiosis");
                menu.clickMenuButton(player, CollectorSpawnerMenu.SYM_TOGGLE);
                menu.clickMenuButton(player, CollectorSpawnerMenu.BORDERS);
                player.closeContainer();
                var be = (com.mdk.cosmetic.CollectorSpawnerBlockEntity) player.serverLevel().getBlockEntity(POS);
                identity[0] = be.identity();
                player.connection.teleport(296.5, 200, 5.5, 0, 0);
            });
            context.waitForScreen(null);
            context.waitTicks(165);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = player.serverLevel();
                var mobs = level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(POS).inflate(7, 28, 7),
                        m -> m.getPersistentData().hasUUID("MDKSpawner"));
                var current = (com.mdk.cosmetic.CollectorSpawnerBlockEntity) level.getBlockEntity(POS);
                org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("Spawner cycle: active={}, remaining={}, mobs={}",
                        current.active(), current.remaining(), mobs.stream().map(m -> m.getType().toString()).toList());
                check(mobs.stream().anyMatch(m -> m.getType() == net.minecraft.world.entity.EntityType.ZOMBIE)
                        && mobs.stream().anyMatch(m -> m.getType() == net.minecraft.world.entity.EntityType.SKELETON)
                        && mobs.stream().allMatch(m -> m.isNoAi() && m.isSilent()), "Remote daylight spawn, mixed types, silent and no AI");
                player.connection.teleport(8.5, 200, 5.5, 0, 9);
                level.destroyBlock(POS, true);
                var dropped = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new AABB(POS).inflate(2), item -> item.getItem().is(CollectorSpawnerRegistry.ITEM.get())).getFirst();
                level.setBlock(POS, CollectorSpawnerRegistry.BLOCK.get().defaultBlockState(), 3);
                CollectorSpawnerRegistry.BLOCK.get().setPlacedBy(level, POS, level.getBlockState(POS), null, dropped.getItem());
                dropped.discard();
                var restored = (com.mdk.cosmetic.CollectorSpawnerBlockEntity) level.getBlockEntity(POS);
                check(restored.identity().equals(identity[0]) && restored.count() == 6 && restored.radius() == 6 && restored.borders(),
                        "Mining and placing preserve identity, upgrades and bounds");
                player.openMenu(restored);
                var menu = (CollectorSpawnerMenu) player.containerMenu;
                check(menu.owned(zombie) && menu.owned(skeleton) && menu.symbiosis(), "Mining preserves purchases and symbiosis");
                menu.clickMenuButton(player, CollectorSpawnerMenu.TOGGLE);
                menu.clickMenuButton(player, CollectorSpawnerMenu.BORDERS);
                player.closeContainer();
            });
            context.waitForScreen(null);
            context.waitTicks(8);
            context.runOnClient(mc -> { mc.options.hideGui = true; mc.getToasts().clear(); });
            context.takeScreenshot("collector-spawner-block");
            world.getServer().runOnServer(server -> {
                var level = server.overworld();
                level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(POS).inflate(12, 30, 12),
                        mob -> mob.getPersistentData().hasUUID("MDKSpawner")).forEach(net.minecraft.world.entity.Entity::discard);
                level.setBlock(POS, Blocks.AIR.defaultBlockState(), 3);
            });
            for (int placement = 1; placement <= 2; placement++) {
                final int carry = placement;
                world.getServer().runOnServer(server -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    var level = player.serverLevel();
                    var style = new net.minecraft.nbt.CompoundTag();
                    style.putInt("Carry", carry);
                    style.putInt("SwordSkin", 2);
                    player.getPersistentData().put("MDKCollectorStyle", style);
                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    level.setBlock(POS.offset(0, -1, -3), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
                    player.connection.teleport(8.5, 200, 5.5, 0, 10);
                });
                context.runOnClient(mc -> mc.options.setCameraType(carry == 1
                        ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.THIRD_PERSON_BACK));
                context.waitTicks(15);
                context.takeScreenshot(placement == 1 ? "collector-sword-back" : "collector-sword-hip");
            }
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_SPAWNER_OK placement, payment, remote midair spawning, mix limits, restore");
        }
    }

    private static int entry(String path) {
        var entries = CollectorSpawnerCatalog.entries();
        for (int i = 0; i < entries.size(); i++) if (entries.get(i).id().getPath().equals(path)) return i;
        throw new AssertionError(path);
    }

    private static void unlock(ServerPlayer player, CollectorSpawnerMenu menu, int id, ItemStack offering) {
        menu.getSlot(0).set(offering);
        check(menu.clickMenuButton(player, CollectorSpawnerMenu.UNLOCK + id) && menu.owned(id)
                && menu.getSlot(0).getItem().isEmpty(), "Offering consumed exactly once");
    }

    private static void buy(ServerPlayer player, CollectorSpawnerMenu menu, int id, int steps) {
        for (int i = 0; i <= steps; i++) check(menu.clickMenuButton(player, CollectorSpawnerMenu.BUY + id), "Purchase " + id + "/" + i);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
