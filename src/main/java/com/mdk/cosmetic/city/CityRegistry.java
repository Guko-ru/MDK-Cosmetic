package com.mdk.cosmetic.city;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CityRegistry {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MDKCosmetic.MOD_ID);
    private static final DeferredRegister<Item> ITEMS = com.mdk.cosmetic.platform.ContextualRegistrations.create(Registries.ITEM, MDKCosmetic.MOD_ID);
    private static final DeferredRegister<StructureType<?>> STRUCTURES = DeferredRegister.create(Registries.STRUCTURE_TYPE, MDKCosmetic.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, MDKCosmetic.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<CityHumanoid>> GUARD =
            ENTITIES.register("shard_sentinel", () -> EntityType.Builder.of(CityHumanoid::new, MobCategory.MONSTER)
                    .sized(.62f, 1.8f).clientTrackingRange(10).build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:shard_sentinel"))));
    public static final DeferredHolder<EntityType<?>, EntityType<CityHumanoid>> BOSS =
            ENTITIES.register("shard_colossus", () -> EntityType.Builder.of(CityHumanoid::new, MobCategory.MONSTER)
                    .sized(1.55f, 3.6f).fireImmune().clientTrackingRange(12).build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, net.minecraft.resources.ResourceLocation.parse("mdkcosmetic:shard_colossus"))));
    public static final DeferredHolder<Item, SpawnEggItem> GUARD_EGG =
            ITEMS.register("shard_sentinel_spawn_egg", () -> new SpawnEggItem(GUARD.get(), 0x172535, 0x77daf7, new Item.Properties()));
    public static final DeferredHolder<Item, SpawnEggItem> BOSS_EGG =
            ITEMS.register("shard_colossus_spawn_egg", () -> new SpawnEggItem(BOSS.get(), 0x1c263d, 0xb24b55, new Item.Properties()));
    public static final DeferredHolder<StructureType<?>, StructureType<ShardCityStructure>> STRUCTURE =
            STRUCTURES.register("shard_city", () -> () -> ShardCityStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> PIECE =
            PIECES.register("shard_city_piece", () -> (StructurePieceType.ContextlessType) ShardCityPiece::new);

    private CityRegistry() {}

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        ITEMS.register(bus);
        STRUCTURES.register(bus);
        PIECES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(GUARD.get(), CityHumanoid.guardAttributes().build());
            event.put(BOSS.get(), CityHumanoid.bossAttributes().build());
        });
        bus.addListener(CityPayload::register);
        CityEvents.register();
    }
}
