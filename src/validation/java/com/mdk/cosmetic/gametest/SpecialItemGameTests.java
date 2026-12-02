package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorBackpackData;
import com.mdk.cosmetic.CollectorBackpackMenu;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceTank;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorGeologyBlockEntity;
import com.mdk.cosmetic.CollectorGeologyMenu;
import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.GreedOrbItem;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.ProductivityOrbItem;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_special_items_validation")
@PrefixGameTestTemplate(false)
public final class SpecialItemGameTests {
    private static final List<GameType> PLAY_MODES = List.of(GameType.SURVIVAL, GameType.CREATIVE);

    private record Egg(String item, String entity) {}

    @GameTest(template = "automation_empty")
    public static void eachSpawnEggCreatesItsOwnEntity(GameTestHelper game) {
        var level = game.getLevel();
        var target = game.absolutePos(new BlockPos(6, 3, 6));
        var hit = new BlockHitResult(Vec3.atCenterOf(target).relative(Direction.UP, .5), Direction.UP, target, false);
        level.setBlockAndUpdate(target, Blocks.STONE.defaultBlockState());
        var eggs = List.of(new Egg("collector_heart_spawn_egg", "collector_heart"), new Egg("collector_soul_spawn_egg", "collector_soul_entity"),
                new Egg("uno_spawn_egg", "uno"), new Egg("shard_sentinel_spawn_egg", "shard_sentinel"),
                new Egg("shard_colossus_spawn_egg", "shard_colossus"));
        for (var mode : PLAY_MODES) {
            var player = player(game, target, mode);
            for (var recipe : eggs) {
                var egg = item(recipe.item());
                var entity = ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, recipe.entity());
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(egg));
                var result = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
                var label = recipe.item() + " in " + mode.getName();
                game.assertTrue(result.consumesAction(), label + " rejected use on ground");
                var spawned = level.getEntitiesOfClass(Entity.class, new AABB(target).inflate(4), candidate ->
                        BuiltInRegistries.ENTITY_TYPE.getKey(candidate.getType()).equals(entity));
                game.assertTrue(spawned.size() == 1, label + " must spawn exactly one " + entity + " (found " + spawned.size() + ")");
                var after = player.getMainHandItem();
                game.assertTrue(mode.isCreative() ? after.is(egg) && after.getCount() == 1 : after.isEmpty(),
                        label + " must respect the game's consumption rules");
                spawned.forEach(Entity::discard);
            }
        }
        LogUtils.getLogger().info("MDK_SPECIAL_EGGS_OK eggs={} modes={}", eggs.size(), PLAY_MODES.size());
        game.succeed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 90)
    public static void bothOrbsApplyTimedEffectsAndRespectCreative(GameTestHelper game) {
        var target = game.absolutePos(new BlockPos(6, 3, 6));
        var cases = PLAY_MODES.stream().flatMap(mode -> List.of(
                orb(game, target, mode, MDKCosmetic.GREED_ORB.get()),
                orb(game, target, mode, MDKCosmetic.PRODUCTIVITY_ORB.get())).stream()).toList();
        for (int step = 1; step <= 34; step++) {
            game.runAtTickTime(step, () -> cases.forEach(entry -> entry.player().doTick()));
        }
        game.runAtTickTime(35, () -> {
            for (var entry : cases) {
                var player = entry.player();
                var key = BuiltInRegistries.ITEM.getKey(entry.sphere()) + " in " + entry.mode().getName();
                var after = player.getMainHandItem();
                game.assertTrue(entry.mode().isCreative() ? after.is(entry.sphere()) && after.getCount() == 1 : after.isEmpty(),
                        key + " did not consume one sphere at the end of eating");
                boolean greed = entry.sphere() == MDKCosmetic.GREED_ORB.get();
                var aura = player.getEffect(greed ? MDKCosmetic.GREED_AURA : MDKCosmetic.PRODUCTIVITY_AURA);
                int duration = greed ? GreedOrbItem.DURATION : ProductivityOrbItem.DURATION;
                game.assertTrue(aura != null && aura.getDuration() <= duration && aura.getDuration() >= duration - 4,
                        key + " did not grant an aura with its configured duration");
                var effect = player.getEffect(greed ? MobEffects.DAMAGE_BOOST : MobEffects.DIG_SPEED);
                game.assertTrue(effect != null && effect.getAmplifier() == (greed ? 1 : 2) && player.hasEffect(MobEffects.REGENERATION)
                        && player.hasEffect(MobEffects.ABSORPTION) && player.hasEffect(MobEffects.MOVEMENT_SPEED),
                        key + " did not grant the configured set of effects");
                game.assertTrue(player.hasEffect(MobEffects.DAMAGE_RESISTANCE) == greed, key + " granted incorrect resistance");
            }
            LogUtils.getLogger().info("MDK_SPECIAL_ORBS_OK uses={}", cases.size());
            game.succeed();
        });
    }

    @GameTest(template = "automation_empty")
    public static void multitoolMinesAndSwordHitsWithTheRealPlayer(GameTestHelper game) {
        var level = game.getLevel();
        var target = game.absolutePos(new BlockPos(7, 3, 6));
        for (var mode : PLAY_MODES) {
            var player = player(game, target, mode);
            var tool = new ItemStack(MDKCosmetic.COLLECTOR_PICKAXE.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            var samples = List.of(Blocks.STONE, Blocks.OAK_LOG, Blocks.DIRT, MDKCosmetic.COLLECTOR_ORE_STONE.get());
            for (var sample : samples) {
                level.setBlockAndUpdate(target, sample.defaultBlockState());
                game.assertTrue(player.gameMode.destroyBlock(target) && level.isEmptyBlock(target),
                        "Collector multitool could not break " + sample + " in " + mode.getName());
            }
            game.assertTrue(tool.getDamageValue() == (mode.isCreative() ? 0 : samples.size()),
                    "Multitool durability deviated from the player's game mode");
            var shardDrops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new AABB(target).inflate(2), drop -> drop.getItem().is(MDKCosmetic.POWER_ESSENCE.get()));
            game.assertTrue(shardDrops.isEmpty() == mode.isCreative(), "Collector ore shards could not be recovered in the intended mode");
            shardDrops.forEach(Entity::discard);

            var sword = CollectorSwordProgress.create();
            player.setItemInHand(InteractionHand.MAIN_HAND, sword);
            player.doTick();
            var victim = EntityType.ZOMBIE.create(level);
            game.assertTrue(victim != null, "The test target could not be created");
            victim.setNoAi(true);
            victim.setPos(Vec3.atBottomCenterOf(target));
            level.addFreshEntity(victim);
            float health = victim.getHealth();
            player.attack(victim);
            game.assertTrue(victim.getHealth() < health && sword.getDamageValue() == (mode.isCreative() ? 0 : 1),
                    "Collector sword did not deliver a native attack with the expected durability");
            victim.discard();
        }
        LogUtils.getLogger().info("MDK_SPECIAL_TOOLS_OK pickaxe and sword modes={}", PLAY_MODES.size());
        game.succeed();
    }

    @GameTest(template = "mineral_compressors", timeoutTicks = 260)
    public static void allTenMineralItemsProduceTheirOwnFluid(GameTestHelper game) {
        var feeds = new ArrayList<MineralInput>();
        for (var ore : CollectorGeology.Ore.values()) feeds.add(new MineralInput(ore.raw(), ore.liquid()));
        feeds.add(new MineralInput(CollectorGeology.SLATE_FLAKE.get(), "mineral_silicate"));
        feeds.add(new MineralInput(CollectorGeology.SULFUR_NODULE.get(), "mineral_cinnabar"));
        var cases = new ArrayList<Compression>();
        for (var mode : PLAY_MODES) {
            for (var input : feeds) {
                int index = cases.size();
                var controller = game.absolutePos(new BlockPos(3 + index % 4 * 8, 3, 3 + index / 4 * 5));
                cases.add(compression(game, input, mode, controller));
            }
        }
        var level = game.getLevel();
        game.startSequence()
                .thenWaitUntil(() -> {
                    for (var entry : cases) {
                        var label = BuiltInRegistries.ITEM.getKey(entry.input().item()) + " in " + entry.mode().getName();
                        if (!(level.getBlockEntity(entry.tank()) instanceof CollectorEssenceTank tank)
                                || tank.amount() != 250 || !tank.liquid().equals(entry.input().liquid())) {
                            throw new GameTestAssertException(label + " didn't deliver exactly 250 mB of " +
                                    entry.input().liquid() + " (compressor status " + entry.menu().status() + ")");
                        }
                        game.assertTrue(entry.machine().getItem(CollectorGeologyMenu.INPUT).isEmpty()
                                        && entry.machine().getItem(CollectorGeologyMenu.FUEL).isEmpty(),
                                label + " did not consume one raw item and one shard");
                    }
                }).thenExecute(() -> LogUtils.getLogger().info("MDK_SPECIAL_MINERALS_OK inputs={} production cases={}",
                        feeds.size(), cases.size())).thenSucceed();
    }

    private record MineralInput(Item item, String liquid) {}
    private record Compression(MineralInput input, GameType mode, BlockPos tank,
                               CollectorGeologyBlockEntity machine, CollectorGeologyMenu menu) {}

    private static Compression compression(GameTestHelper game, MineralInput input, GameType mode, BlockPos controller) {
        var level = game.getLevel();
        var center = controller.south();
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
            var pos = center.offset(x, y, z);
            var block = pos.equals(center) ? Blocks.AIR : pos.equals(controller)
                    ? CollectorGeology.COMPRESSOR.get() : CollectorGeology.CASING.get();
            level.setBlockAndUpdate(pos, block.defaultBlockState());
        }
        var pipe = controller.east(2);
        var anchor = pipe.east();
        level.setBlockAndUpdate(pipe, CollectorEssenceIndustry.PIPE.get().defaultBlockState());
        for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) {
            var pos = anchor.offset(x, 0, z);
            level.setBlockAndUpdate(pos, CollectorEssenceIndustry.TANK.get().defaultBlockState());
        }
        var player = player(game, controller, mode);
        var hit = new BlockHitResult(Vec3.atCenterOf(controller).relative(Direction.NORTH, .5), Direction.NORTH, controller, false);
        var clicked = player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
        game.assertTrue(clicked.consumesAction() && player.containerMenu instanceof CollectorGeologyMenu,
                "The " + mode.getName() + " operator couldn't open the real compressor interface");
        var menu = (CollectorGeologyMenu) player.containerMenu;
        player.getInventory().setItem(0, new ItemStack(input.item()));
        player.getInventory().setItem(1, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
        for (int slot = 0; slot < menu.slots.size(); slot++) {
            var target = menu.getSlot(slot);
            if (target.container == player.getInventory() && target.getContainerSlot() < 2) {
                game.assertTrue(!menu.quickMoveStack(player, slot).isEmpty(), "Compressor rejected a valid mineral or shard");
            }
        }
        game.assertTrue(menu.clickMenuButton(player, 0), "The compressor wouldn't start from its interface");
        return new Compression(input, mode, anchor, (CollectorGeologyBlockEntity) level.getBlockEntity(controller), menu);
    }

    @GameTest(template = "automation_empty")
    public static void openingAnOldBackpackRetainsTheReclaimedFilterAfterTheFirstEdit(GameTestHelper game) {
        var target = game.absolutePos(new BlockPos(7, 3, 6));
        for (var mode : PLAY_MODES) {
            var player = player(game, target, mode);
            var bag = new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_BASIC.get());
            var legacy = MDKCosmetic.COLLECTOR_BACKPACK_FILTER.get();
            var magnet = MDKCosmetic.COLLECTOR_BACKPACK_MAGNET.get();
            CollectorBackpackData.saveItems(bag, List.of(new ItemStack(Items.EMERALD, 11)), player.registryAccess());
            CollectorBackpackData.saveUpgradeItems(bag, List.of(new ItemStack(legacy), new ItemStack(magnet)), player.registryAccess());
            player.setItemInHand(InteractionHand.MAIN_HAND, bag);

            var menu = openBackpack(game, player);
            game.assertTrue(menu.capacity() == 27 && menu.hasMagnet(), "The old backpack must open with its normal capacity and retained magnet");
            player.getInventory().setItem(1, new ItemStack(Items.IRON_INGOT));
            game.assertTrue(!menu.quickMoveStack(player, playerSlot(menu, player, 1)).isEmpty(),
                    "First inventory edit after migration was rejected in " + mode.getName());
            int recovered = CollectorBackpackData.items(bag, player.registryAccess()).stream()
                    .filter(stack -> stack.is(legacy)).mapToInt(ItemStack::getCount).sum();
            game.assertTrue(recovered == 1, "First edit destroyed or duplicated the reclaimed filter in " + mode.getName());
            game.assertTrue(menu.slots.subList(0, menu.capacity()).stream().anyMatch(slot -> slot.getItem().is(legacy)),
                    "The reclaimed module is missing from the first open menu in " + mode.getName());

            player.closeContainer();
            var reopened = openBackpack(game, player);
            game.assertTrue(reopened.getSlot(0).getItem().is(Items.EMERALD) && reopened.getSlot(0).getItem().getCount() == 11,
                    "Reopening lost or changed existing backpack contents");
            game.assertTrue(reopened.slots.subList(0, reopened.capacity()).stream().anyMatch(slot -> slot.getItem().is(legacy)),
                    "The reclaimed module disappeared on reopening");
            player.closeContainer();
        }
        LogUtils.getLogger().info("MDK_SPECIAL_BACKPACK_MIGRATION_OK modes={}", PLAY_MODES.size());
        game.succeed();
    }

    @GameTest(template = "automation_empty")
    public static void freeingAnOldFullBackpackDoesNotLeaveItsModuleInTwoPlaces(GameTestHelper game) {
        var target = game.absolutePos(new BlockPos(7, 3, 6));
        for (var mode : PLAY_MODES) {
            var player = player(game, target, mode);
            var bag = new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_BASIC.get());
            var legacy = MDKCosmetic.COLLECTOR_BACKPACK_FILTER.get();
            var magnet = MDKCosmetic.COLLECTOR_BACKPACK_MAGNET.get();
            CollectorBackpackData.saveItems(bag, Collections.nCopies(27, new ItemStack(Items.STONE, 64)), player.registryAccess());
            CollectorBackpackData.saveUpgradeItems(bag, List.of(new ItemStack(legacy), new ItemStack(magnet)), player.registryAccess());
            player.setItemInHand(InteractionHand.MAIN_HAND, bag);
            var menu = openBackpack(game, player);
            game.assertTrue(menu.moduleAt(0).is(legacy), "A full old bag must retain its filter in a reclaimable slot");
            game.assertTrue(!menu.quickMoveStack(player, 0).isEmpty() && menu.hasMagnet(), "The user must be able to free a storage slot");
            var visibleCargo = menu.slots.subList(0, menu.capacity()).stream().map(slot -> slot.getItem())
                    .filter(stack -> stack.is(legacy)).count();
            var serializedCargo = CollectorBackpackData.items(bag, player.registryAccess()).stream()
                    .filter(stack -> stack.is(legacy)).count();
            game.assertTrue(visibleCargo == serializedCargo, "An open old backpack's filter moved behind the live menu in " + mode.getName());

            menu.clicked(45, 0, ClickType.PICKUP, player);
            game.assertTrue(menu.getCarried().is(legacy) && !menu.moduleAt(0).is(legacy),
                    "The retained legacy module must be reclaimable after freeing cargo slots");
            int count = CollectorBackpackData.items(bag, player.registryAccess()).stream().filter(stack -> stack.is(legacy))
                    .mapToInt(ItemStack::getCount).sum();
            count += CollectorBackpackData.upgradeItems(bag, player.registryAccess()).stream().filter(stack -> stack.is(legacy))
                    .mapToInt(ItemStack::getCount).sum();
            game.assertTrue(count == 0, "Picking up the retained module must not leave a second stored copy");
            player.closeContainer();
        }
        game.succeed();
    }

    @GameTest(template = "automation_empty", timeoutTicks = 270)
    public static void reinforcedBackpackUsesAllFiveLiveModuleSlots(GameTestHelper game) {
        var target = game.absolutePos(new BlockPos(7, 3, 6));
        var tested = new ArrayList<ServerPlayer>();
        var modules = List.of(MDKCosmetic.COLLECTOR_BACKPACK_MAGNET.get(), MDKCosmetic.COLLECTOR_BACKPACK_CRAFTING.get(),
                MDKCosmetic.COLLECTOR_BACKPACK_FURNACE.get(), MDKCosmetic.COLLECTOR_BACKPACK_TOTEM.get(),
                MDKCosmetic.COLLECTOR_BACKPACK_DEATH_VAULT.get());
        for (var mode : PLAY_MODES) {
            var player = player(game, target, mode);
            var bag = new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, bag);
            var menu = openBackpack(game, player);
            game.assertTrue(menu.capacity() == 45 && !menu.canUpgrade(), "The reinforced bag should open all 45 slots");
            for (int module = 0; module < modules.size(); module++) {
                player.getInventory().setItem(module + 1, new ItemStack(modules.get(module)));
                game.assertTrue(!menu.quickMoveStack(player, playerSlot(menu, player, module + 1)).isEmpty()
                                && menu.moduleAt(module).is(modules.get(module)),
                        "Live backpack refused a legal module in " + mode.getName());
            }
            player.getInventory().setItem(6, new ItemStack(modules.getFirst()));
            game.assertTrue(menu.quickMoveStack(player, playerSlot(menu, player, 6)).isEmpty()
                            && player.getInventory().getItem(6).is(modules.getFirst()),
                    "Duplicate module should remain in inventory");

            game.assertTrue(menu.clickMenuButton(player, 3000) && menu.hasMagnet(), "Magnet screen couldn't be opened");
            game.assertTrue(menu.clickMenuButton(player, 2) && menu.whitelist(), "Magnet whitelist switch did not update");
            menu.setCarried(new ItemStack(Items.EMERALD));
            menu.clicked(50, 0, ClickType.PICKUP, player);
            game.assertTrue(CollectorBackpackData.filterItems(bag, player.registryAccess()).getFirst().is(Items.EMERALD)
                            && menu.getCarried().is(Items.EMERALD),
                    "A ghost filter must keep the player's actual item");
            menu.setCarried(ItemStack.EMPTY);

            game.assertTrue(menu.clickMenuButton(player, 3001) && menu.craftingVisible(), "Portable crafting module failed to open");
            var craftSlot = menu.slots.stream().filter(slot -> slot.container instanceof TransientCraftingContainer)
                    .findFirst().orElseThrow();
            var resultSlot = menu.slots.stream().filter(ResultSlot.class::isInstance).findFirst().orElseThrow();
            menu.setCarried(new ItemStack(Items.OAK_LOG));
            menu.clicked(craftSlot.index, 0, ClickType.PICKUP, player);
            game.assertTrue(resultSlot.getItem().is(Items.OAK_PLANKS) && resultSlot.getItem().getCount() == 4,
                    "Portable crafting did not load the vanilla log recipe");
            menu.clicked(resultSlot.index, 0, ClickType.PICKUP, player);
            game.assertTrue(menu.getCarried().is(Items.OAK_PLANKS) && !craftSlot.hasItem(),
                    "Portable crafting did not deliver and charge for the item");
            menu.setCarried(ItemStack.EMPTY);

            game.assertTrue(menu.clickMenuButton(player, 3003) && menu.clickMenuButton(player, 5002)
                            && !menu.totemEnabled(), "Portable totem doesn't accept its off action");
            game.assertTrue(menu.clickMenuButton(player, 3004) && menu.clickMenuButton(player, 5003)
                            && !menu.deathVaultEnabled(), "Memory insurance doesn't accept its off action");

            game.assertTrue(menu.clickMenuButton(player, 3002) && menu.furnaceVisible(), "Portable furnace did not open");
            for (var slot : menu.slots) {
                if (slot.container == menu.furnaceStorage() && slot.getContainerSlot() < 2) {
                    menu.setCarried(new ItemStack(slot.getContainerSlot() == 0 ? Items.RAW_IRON : Items.COAL));
                    menu.clicked(slot.index, 0, ClickType.PICKUP, player);
                    game.assertTrue(menu.getCarried().isEmpty(), "Portable furnace rejected its input");
                }
            }
            tested.add(player);
        }
        for (int step = 1; step <= 215; step++) game.runAtTickTime(step, () -> tested.forEach(ServerPlayer::doTick));
        game.runAtTickTime(216, () -> {
            for (var player : tested) {
                var menu = (CollectorBackpackMenu) player.containerMenu;
                var storage = menu.furnaceStorage();
                game.assertTrue(storage.getItem(2).is(Items.IRON_INGOT) && storage.getItem(2).getCount() == 1
                                && storage.getItem(0).isEmpty() && storage.getItem(1).isEmpty(),
                        "Portable furnace did not smelt one ingot from its two active slots");
                player.closeContainer();
                var reopened = openBackpack(game, player);
                game.assertTrue(reopened.furnaceStorage().getItem(2).is(Items.IRON_INGOT) && reopened.whitelist()
                                && !reopened.totemEnabled() && !reopened.deathVaultEnabled(),
                        "Backpack settings or furnace output were lost on reopen");
                player.closeContainer();
            }
            LogUtils.getLogger().info("MDK_SPECIAL_BACKPACK_MODULES_OK modules={} modes={}", modules.size(), tested.size());
            game.succeed();
        });
    }

    @GameTest(template = "automation_empty")
    public static void soulAndMemoryBecomeTheirOwnBlocksInTheWorkbench(GameTestHelper game) {
        var level = game.getLevel();
        var workbench = game.absolutePos(new BlockPos(6, 3, 6));
        level.setBlockAndUpdate(workbench, Blocks.CRAFTING_TABLE.defaultBlockState());
        var contact = new BlockHitResult(Vec3.atCenterOf(workbench).relative(Direction.NORTH, .5), Direction.NORTH, workbench, false);
        var shard = MDKCosmetic.POWER_ESSENCE.get();
        var aurorite = item("element_aurorite");
        var soul = MDKCosmetic.COLLECTOR_SOUL.get();
        var memory = MDKCosmetic.COLLECTOR_MEMORY.get();
        var memoryRecipe = new ArrayList<Item>(Collections.nCopies(9, Items.DIAMOND_BLOCK));
        memoryRecipe.set(4, memory);
        var soulRecipe = List.of(shard, aurorite, shard, shard, soul, shard, shard, aurorite, shard);
        for (var mode : PLAY_MODES) {
            var player = player(game, workbench, mode);
            craft(game, player, contact, memoryRecipe, MDKCosmetic.COLLECTOR_MEMORY_CORE_ITEM.get());
            craft(game, player, contact, soulRecipe, item("collector_soul_storage"));
        }
        LogUtils.getLogger().info("MDK_SPECIAL_SOUL_MEMORY_OK recipes=2 modes={}", PLAY_MODES.size());
        game.succeed();
    }

    private static void craft(GameTestHelper game, ServerPlayer player, BlockHitResult contact, List<Item> ingredients, Item result) {
        var opened = player.gameMode.useItemOn(player, game.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, contact);
        game.assertTrue(opened.consumesAction() && player.containerMenu instanceof CraftingMenu,
                "The player could not open Minecraft's native workbench");
        var menu = (CraftingMenu) player.containerMenu;
        var matrix = menu.slots.stream().filter(slot -> slot.container instanceof TransientCraftingContainer).toList();
        var output = menu.slots.stream().filter(ResultSlot.class::isInstance).findFirst().orElseThrow();
        for (int slot = 0; slot < ingredients.size(); slot++) {
            menu.setCarried(new ItemStack(ingredients.get(slot)));
            menu.clicked(matrix.get(slot).index, 0, ClickType.PICKUP, player);
            game.assertTrue(menu.getCarried().isEmpty(), "Workbench rejected an ingredient");
        }
        game.assertTrue(output.getItem().is(result), "Workbench resolved the wrong modded recipe");
        menu.clicked(output.index, 0, ClickType.PICKUP, player);
        game.assertTrue(menu.getCarried().is(result) && matrix.stream().noneMatch(slot -> slot.hasItem()),
                "Workbench did not charge one full grid for the correct result");
        menu.setCarried(ItemStack.EMPTY);
        player.closeContainer();
    }

    private static int playerSlot(net.minecraft.world.inventory.AbstractContainerMenu menu, ServerPlayer player, int index) {
        for (int slot = 0; slot < menu.slots.size(); slot++) {
            var entry = menu.getSlot(slot);
            if (entry.container == player.getInventory() && entry.getContainerSlot() == index) return slot;
        }
        throw new IllegalStateException("The inventory slot is absent from the opened menu");
    }

    private static CollectorBackpackMenu openBackpack(GameTestHelper game, ServerPlayer player) {
        var result = player.gameMode.useItem(player, game.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
        game.assertTrue(result.consumesAction() && player.containerMenu instanceof CollectorBackpackMenu,
                "The backpack item must open its own server menu");
        return (CollectorBackpackMenu) player.containerMenu;
    }

    private record OrbUse(ServerPlayer player, GameType mode, Item sphere) {}

    private static OrbUse orb(GameTestHelper game, BlockPos target, GameType mode, Item sphere) {
        var player = player(game, target, mode);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(sphere));
        var result = player.gameMode.useItem(player, game.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
        game.assertTrue(result.consumesAction() && player.isUsingItem(), "Sphere did not start the eating animation");
        return new OrbUse(player, mode, sphere);
    }

    private static ServerPlayer player(GameTestHelper game, BlockPos target, GameType mode) {
        var player = CombatPlayerFactory.create(game.getLevel());
        player.setGameMode(mode);
        player.setPos(Vec3.atBottomCenterOf(target.north(2)));
        return player;
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, id));
    }
}
