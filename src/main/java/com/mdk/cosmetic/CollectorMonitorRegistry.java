package com.mdk.cosmetic;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class CollectorMonitorRegistry {
    public static final String ID = "collector_monitor";
    public static final DeferredHolder<Block, CollectorMonitorBlock> BLOCK =
            CollectorAutomationRegistry.BLOCKS.register(ID, () -> new CollectorMonitorBlock(
                    BlockBehaviour.Properties.of().strength(2.5F, 8F).sound(SoundType.METAL)));
    public static final DeferredHolder<Item, BlockItem> ITEM =
            CollectorAutomationRegistry.ITEMS.register(ID, () -> new BlockItem(BLOCK.get(),
                    new Item.Properties().rarity(Rarity.UNCOMMON)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CollectorMonitorBlockEntity>> ENTITY =
            CollectorAutomationRegistry.ENTITIES.register(ID, () -> new BlockEntityType<>(CollectorMonitorBlockEntity::new, java.util.Set.of(BLOCK.get())));

    private CollectorMonitorRegistry() {}

    // Initialize the deferred holders before the registry events fire.
    static void register() {}
}
