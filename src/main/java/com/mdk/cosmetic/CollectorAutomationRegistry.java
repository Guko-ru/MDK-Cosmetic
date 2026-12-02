package com.mdk.cosmetic;

import net.neoforged.neoforge.registries.DeferredHolder;

import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.flag.FeatureFlags;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.capabilities.*;
public final class CollectorAutomationRegistry {
    static final DeferredRegister<Block> BLOCKS=com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.BLOCK,MDKCosmetic.MOD_ID);
    static final DeferredRegister<Item> ITEMS=com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.ITEM,MDKCosmetic.MOD_ID);
    static final DeferredRegister<BlockEntityType<?>> ENTITIES=com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.BLOCK_ENTITY_TYPE,MDKCosmetic.MOD_ID);
    static final DeferredRegister<MenuType<?>> MENUS=com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.MENU,MDKCosmetic.MOD_ID);
    public static final DeferredHolder<Block,CollectorRecyclerBlock> RECYCLER=BLOCKS.register("collector_recycler",()->new CollectorRecyclerBlock(BlockBehaviour.Properties.of().strength(3.5F,12).sound(SoundType.METAL).noOcclusion().lightLevel(s->s.getValue(CollectorRecyclerBlock.ACTIVE)?5:0)));
    public static final DeferredHolder<Block,CollectorTransferBlock> IMPORT=port("collector_import_bus",true),EXPORT=port("collector_export_bus",false);
    public static final DeferredHolder<Item,BlockItem> RECYCLER_ITEM=ITEMS.register("collector_recycler",()->new CollectorRecyclerItem(RECYCLER.get(),new Item.Properties().rarity(Rarity.UNCOMMON)));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CollectorRecyclerBlockEntity>> RECYCLER_BE=ENTITIES.register("collector_recycler",()->new BlockEntityType<>(CollectorRecyclerBlockEntity::new, java.util.Set.of(RECYCLER.get())));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CollectorTransferBlockEntity>> PORT_BE=ENTITIES.register("collector_transfer_bus",()->new BlockEntityType<>(CollectorTransferBlockEntity::new, java.util.Set.of(IMPORT.get(),EXPORT.get())));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CollectorMemoryPortBlockEntity>> MEMORY_PORT_BE=ENTITIES.register("collector_memory_port",()->new BlockEntityType<>(CollectorMemoryPortBlockEntity::new, java.util.Set.of(MDKCosmetic.COLLECTOR_MEMORY_CASING.get())));
    public static final DeferredHolder<MenuType<?>,MenuType<CollectorRecyclerMenu>> RECYCLER_MENU=MENUS.register("collector_recycler",()->new MenuType<>(CollectorRecyclerMenu::new,FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>,MenuType<CollectorTransferMenu>> PORT_MENU=MENUS.register("collector_transfer_bus",()->new MenuType<>(CollectorTransferMenu::new,FeatureFlags.DEFAULT_FLAGS));
    private static DeferredHolder<Block,CollectorTransferBlock> port(String id,boolean importer){var b=BLOCKS.register(id,()->new CollectorTransferBlock(importer,BlockBehaviour.Properties.of().strength(2,12).sound(SoundType.METAL).noOcclusion().lightLevel(s->s.getValue(CollectorTransferBlock.ACTIVE)?4:0)));ITEMS.register(id,()->new CollectorTransferItem(b.get(),new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));return b;}
    public static void register(IEventBus bus){BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);MENUS.register(bus);bus.addListener(CollectorAutomationRegistry::capabilities);}
    private static void capabilities(RegisterCapabilitiesEvent event){
        event.registerBlockEntity(Capabilities.Item.BLOCK,MDKCosmetic.COLLECTOR_MEMORY_CORE_BE.get(),(core,side)->CollectorMemoryAutomation.resourceHandler(core.getLevel(),core.getBlockPos()));
        event.registerBlock(Capabilities.Item.BLOCK,(level,pos,state,be,side)->CollectorMemoryAutomation.resourceHandler(level,pos),MDKCosmetic.COLLECTOR_MEMORY_CASING.get());
        event.registerBlockEntity(Capabilities.Item.BLOCK,RECYCLER_BE.get(),(be,side)->be.resourceHandler(side));
    }
}
