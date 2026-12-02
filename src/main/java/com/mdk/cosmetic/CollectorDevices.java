package com.mdk.cosmetic;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.*;
import com.mdk.cosmetic.platform.RegistryBatch;
import com.mdk.cosmetic.platform.RegistryEntry;
public final class CollectorDevices {
    private static final RegistryBatch<Block> BLOCKS=RegistryBatch.create(Registries.BLOCK,MDKCosmetic.MOD_ID);
    private static final RegistryBatch<Item> ITEMS=RegistryBatch.create(Registries.ITEM,MDKCosmetic.MOD_ID);
    private static final RegistryBatch<BlockEntityType<?>> ENTITIES=RegistryBatch.create(Registries.BLOCK_ENTITY_TYPE,MDKCosmetic.MOD_ID);
    private static final RegistryBatch<MenuType<?>> MENUS=RegistryBatch.create(Registries.MENU,MDKCosmetic.MOD_ID);
    public static final RegistryEntry<Block,CollectorWayfinderBlock> X=block("unstable_wayfinder_x",0),Y=block("unstable_wayfinder_y",1),Z=block("unstable_wayfinder_z",2),STABLE=block("stable_wayfinder",3);
    public static final RegistryEntry<BlockEntityType<?>,BlockEntityType<CollectorWayfinderBlockEntity>> BE=ENTITIES.register("collector_wayfinder",()->new BlockEntityType<>(CollectorWayfinderBlockEntity::new, java.util.Set.of(X.get(),Y.get(),Z.get(),STABLE.get())));
    public static final RegistryEntry<MenuType<?>,MenuType<CollectorWayfinderMenu>> MENU=MENUS.register("collector_wayfinder",()->new MenuType<>(CollectorWayfinderMenu::new,FeatureFlags.DEFAULT_FLAGS));
    private static RegistryEntry<Block,CollectorWayfinderBlock> block(String id,int axis){
        var b=BLOCKS.register(id,()->new CollectorWayfinderBlock(axis,BlockBehaviour.Properties.of().pushReaction(net.minecraft.world.level.material.PushReaction.IMMOVEABLE).strength(4,12).requiresCorrectToolForDrops().noOcclusion()));
        ITEMS.register(id,()->new BlockItem(b.get(),new Item.Properties().rarity(Rarity.RARE)));return b;
    }
    public static void register(BusGroup bus){BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);MENUS.register(bus);com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(bus).addListener(CollectorDevicePayload::register);}
}
