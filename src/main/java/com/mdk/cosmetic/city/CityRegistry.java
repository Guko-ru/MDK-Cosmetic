package com.mdk.cosmetic.city;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import com.mdk.cosmetic.platform.RegistryEntry;
import com.mdk.cosmetic.platform.RegistryBatch;

public final class CityRegistry {
    private static final RegistryBatch<EntityType<?>> ENTITIES = RegistryBatch.create(Registries.ENTITY_TYPE, MDKCosmetic.MOD_ID);
    private static final RegistryBatch<Item> ITEMS = RegistryBatch.create(Registries.ITEM, MDKCosmetic.MOD_ID);
    private static final RegistryBatch<StructureType<?>> STRUCTURES = RegistryBatch.create(Registries.STRUCTURE_TYPE, MDKCosmetic.MOD_ID);
    private static final RegistryBatch<StructurePieceType> PIECES = RegistryBatch.create(Registries.STRUCTURE_PIECE, MDKCosmetic.MOD_ID);

    public static final RegistryEntry<EntityType<?>, EntityType<CityHumanoid>> GUARD =
            ENTITIES.register("shard_sentinel", () -> EntityType.Builder.of(CityHumanoid::new, MobCategory.MONSTER)
                    .sized(.62f, 1.8f).notInPeaceful().clientTrackingRange(10).build(com.mdk.cosmetic.platform.RegistryContext.entityKey()));
    public static final RegistryEntry<EntityType<?>, EntityType<CityHumanoid>> BOSS =
            ENTITIES.register("shard_colossus", () -> EntityType.Builder.of(CityHumanoid::new, MobCategory.MONSTER)
                    .sized(1.55f, 3.6f).fireImmune().clientTrackingRange(12).build(com.mdk.cosmetic.platform.RegistryContext.entityKey()));
    public static final RegistryEntry<Item, SpawnEggItem> GUARD_EGG =
            ITEMS.register("shard_sentinel_spawn_egg", () -> new SpawnEggItem(new Item.Properties().spawnEgg(GUARD.get())));
    public static final RegistryEntry<Item, SpawnEggItem> BOSS_EGG =
            ITEMS.register("shard_colossus_spawn_egg", () -> new SpawnEggItem(new Item.Properties().spawnEgg(BOSS.get())));
    public static final RegistryEntry<StructureType<?>, StructureType<ShardCityStructure>> STRUCTURE =
            STRUCTURES.register("shard_city", () -> () -> ShardCityStructure.CODEC);
    public static final RegistryEntry<StructurePieceType, StructurePieceType> PIECE =
            PIECES.register("shard_city_piece", () -> (StructurePieceType.ContextlessType) ShardCityPiece::new);

    private CityRegistry() {}

    public static void register(BusGroup bus) {
        ENTITIES.register(bus);
        ITEMS.register(bus);
        STRUCTURES.register(bus);
        PIECES.register(bus);
        net.minecraftforge.event.entity.EntityAttributeCreationEvent.getBus(bus).addListener((EntityAttributeCreationEvent event) -> {
            event.put(GUARD.get(), CityHumanoid.guardAttributes().build());
            event.put(BOSS.get(), CityHumanoid.bossAttributes().build());
        });
        com.mdk.cosmetic.platform.ForgePayloads.Registration.getBus(bus).addListener(CityPayload::register);
        CityEvents.register();
    }
}
