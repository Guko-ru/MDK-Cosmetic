package com.mdk.cosmetic;

import net.neoforged.neoforge.registries.DeferredHolder;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.flag.FeatureFlags;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
public final class CollectorDevices {
    private static final DeferredRegister<Block> BLOCKS=com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.BLOCK,MDKCosmetic.MOD_ID);
    private static final DeferredRegister<Item> ITEMS=com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.ITEM,MDKCosmetic.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.BLOCK_ENTITY_TYPE,MDKCosmetic.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS=com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.MENU,MDKCosmetic.MOD_ID);
    public static final DeferredHolder<Block,CollectorWayfinderBlock> X=block("unstable_wayfinder_x",0),Y=block("unstable_wayfinder_y",1),Z=block("unstable_wayfinder_z",2),STABLE=block("stable_wayfinder",3);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CollectorWayfinderBlockEntity>> BE=ENTITIES.register("collector_wayfinder",()->new BlockEntityType<>(CollectorWayfinderBlockEntity::new, java.util.Set.of(X.get(),Y.get(),Z.get(),STABLE.get())));
    public static final DeferredHolder<MenuType<?>,MenuType<CollectorWayfinderMenu>> MENU=MENUS.register("collector_wayfinder",()->new MenuType<>(CollectorWayfinderMenu::new,FeatureFlags.DEFAULT_FLAGS));
    private static DeferredHolder<Block,CollectorWayfinderBlock> block(String id,int axis){
        var b=BLOCKS.register(id,()->new CollectorWayfinderBlock(axis,BlockBehaviour.Properties.of().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK).strength(4,12).requiresCorrectToolForDrops().noOcclusion()));
        ITEMS.register(id,()->new BlockItem(b.get(),new Item.Properties().rarity(Rarity.RARE)));return b;
    }
    public static void register(IEventBus bus){BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);MENUS.register(bus);bus.addListener(CollectorDevicePayload::register);}
}
