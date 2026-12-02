package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorGeologyBlockEntity;
import com.mdk.cosmetic.CollectorGeologyMenu;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.OreCrushing;
import com.mdk.cosmetic.platform.FarmAutomationActor;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

public final class ForgeRelease42Tests {

    public static void nativeOreDrops(GameTestHelper game) {
        var level = game.getLevel();
        var pos = game.absolutePos(BlockPos.ZERO);
        require(game, !OreCrushing.accepts(new ItemStack(Items.CHEST)), "Reject ordinary blocks");
        require(game, OreCrushing.accepts(new ItemStack(Items.DIAMOND_ORE)), "Recognize Forge diamond ore tags");
        for (var ore : CollectorGeology.Ore.values()) {
            var products = OreCrushing.crush(level, pos, new ItemStack(ore.block()));
            require(game, products.stream().anyMatch(stack -> stack.is(ore.raw())), "Drops for " + ore.id);
        }
        game.succeed();
    }

    public static void crusherUsesShardAndExposesNativeAutomation(GameTestHelper game) {
        var level = game.getLevel();
        var pos = game.absolutePos(new BlockPos(6, 3, 6));
        var center = pos.south();
        for (var at : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
            var block = at.equals(center) ? Blocks.AIR : at.equals(pos)
                    ? CollectorGeology.CRUSHER.get() : CollectorGeology.CASING.get();
            level.setBlockAndUpdate(at, block.defaultBlockState());
        }
        require(game, level.getBlockEntity(pos) instanceof CollectorGeologyBlockEntity, "Registered Forge block entity");
        var crusher = (CollectorGeologyBlockEntity) level.getBlockEntity(pos);
        var owner = FarmAutomationActor.get(level, new GameProfile(UUID.randomUUID(), "ForgeIndustries"));
        owner.setPos(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        var menu = (CollectorGeologyMenu) crusher.createMenu(1, owner.getInventory(), owner);
        require(game, menu != null && menu.clickMenuButton(owner, 0), "Owner starts the machine from its menu");
        require(game, crusher.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).isPresent(), "Expose Forge inventory capability");
        crusher.setItem(0, new ItemStack(Items.DIAMOND_ORE));
        game.startSequence()
                .thenExecuteAfter(22, () -> {
                    require(game, crusher.getItem(0).is(Items.DIAMOND_ORE) && crusher.getItem(2).isEmpty(),
                            "The isolated machine waits without consuming ore");
                    crusher.setItem(1, new ItemStack(MDKCosmetic.POWER_ESSENCE.get()));
                })
                .thenWaitUntil(() -> require(game, crusher.getItem(2).is(Items.DIAMOND), "Fortune product reaches output"))
                .thenExecute(() -> require(game, crusher.getItem(0).isEmpty() && crusher.getItem(1).isEmpty()
                        && menu.fuelSeconds() > 580, "One shard funds a ten-minute cycle"))
                .thenExecute(() -> {
                    var dropArea = new net.minecraft.world.phys.AABB(pos).inflate(2);
                    level.removeBlock(pos, false);
                    int dropped = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropArea,
                            item -> item.getItem().is(Items.DIAMOND)).stream().mapToInt(item -> item.getItem().getCount()).sum();
                    require(game, dropped > 0 && level.getBlockEntity(pos) == null, "Crusher drops output before the block entity is removed");
                })
                .thenSucceed();
    }

    public static void registryBackedSavedData(GameTestHelper game) {
        var level = game.getLevel();
        var provider = level.registryAccess();
        var registeredLooting = provider.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.LOOTING);
        var item = new ItemStack(MDKCosmetic.COLLECTOR_SWORD.get());
        item.enchant(registeredLooting, 3);
        var stackData = new RegistryStackData();
        stackData.stack = item;
        stackData.setDirty();
        try {
            var temp = java.nio.file.Files.createTempDirectory("mdk-forge-saveddata-");
            var dataFixer = net.minecraft.util.datafix.DataFixers.getDataFixer();
            try (var first = new net.minecraft.world.level.storage.DimensionDataStorage(temp, dataFixer, provider)) {
                first.set(RegistryStackData.TYPE, stackData);
            }
            try (var reloaded = new net.minecraft.world.level.storage.DimensionDataStorage(temp, dataFixer, provider)) {
                var test = reloaded.get(RegistryStackData.TYPE);
                require(game, test != null && test.stack.is(MDKCosmetic.COLLECTOR_SWORD.get())
                        && test.stack.getEnchantments().getLevel(registeredLooting) == 3,
                        "Native saved-data reload preserves a registered item and a datapack enchantment");
            }
        } catch (java.io.IOException failure) {
            throw game.assertionException("Could not test native SavedData disk roundtrip: " + failure);
        }
        game.succeed();
    }

    private static final class RegistryStackData extends net.minecraft.world.level.saveddata.SavedData
            implements com.mdk.cosmetic.platform.LegacySavedData {
        static final net.minecraft.world.level.saveddata.SavedDataType<RegistryStackData> TYPE =
                com.mdk.cosmetic.platform.SavedDataTypes.create("mdk_registry_stack_test", RegistryStackData::new,
                        (tag, context) -> {
                            var data = new RegistryStackData();
                            data.stack = com.mdk.cosmetic.platform.StackNbt.parse(context, tag.getCompoundOrEmpty("Item"));
                            return data;
                        });
        ItemStack stack = ItemStack.EMPTY;

        @Override
        public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider context) {
            tag.put("Item", com.mdk.cosmetic.platform.StackNbt.save(stack, context));
            return tag;
        }
    }

    private static void require(GameTestHelper game, boolean condition, String description) {
        if (!condition) throw game.assertionException(description);
    }
}
