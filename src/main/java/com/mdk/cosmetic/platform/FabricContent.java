package com.mdk.cosmetic.platform;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.GenerationStep.Decoration;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue;

/** Fabric's data registration for the mod's biome features and chest loot. */
public final class FabricContent {
    private FabricContent() {}

    private record Feature(String tag, Decoration step, String id) {}
    private record ChestLoot(String table, float chance) {}

    private static final List<Feature> FEATURES = List.of(
            new Feature("mdkcosmetic:botany/arctic_poppy_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:arctic_poppy_flower"),
            new Feature("mdkcosmetic:botany/baobab_giant_tree", Decoration.LOCAL_MODIFICATIONS, "mdkcosmetic:baobab_giant_tree"),
            new Feature("mdkcosmetic:botany/black_eyed_susan_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:black_eyed_susan_flower"),
            new Feature("mdkcosmetic:botany/black_mangrove_tree", Decoration.LOCAL_MODIFICATIONS, "mdkcosmetic:black_mangrove_tree"),
            new Feature("mdkcosmetic:botany/blue_flax_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:blue_flax_flower"),
            new Feature("mdkcosmetic:botany/blue_lupine_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:blue_lupine_flower"),
            new Feature("mdkcosmetic:botany/bog_rosemary_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:bog_rosemary_flower"),
            new Feature("mdkcosmetic:botany/cardinal_flower_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:cardinal_flower_flower"),
            new Feature("mdkcosmetic:botany/desert_globemallow_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:desert_globemallow_flower"),
            new Feature("mdkcosmetic:botany/desert_marigold_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:desert_marigold_flower"),
            new Feature("mdkcosmetic:botany/edelweiss_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:edelweiss_flower"),
            new Feature("mdkcosmetic:botany/evening_primrose_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:evening_primrose_flower"),
            new Feature("mdkcosmetic:botany/fire_lily_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:fire_lily_flower"),
            new Feature("mdkcosmetic:botany/fireweed_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:fireweed_flower"),
            new Feature("mdkcosmetic:botany/ghaf_tree", Decoration.LOCAL_MODIFICATIONS, "mdkcosmetic:ghaf_tree"),
            new Feature("mdkcosmetic:botany/ghost_orchid_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:ghost_orchid_flower"),
            new Feature("mdkcosmetic:botany/glacier_lily_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:glacier_lily_flower"),
            new Feature("mdkcosmetic:botany/hornbeam_tree", Decoration.LOCAL_MODIFICATIONS, "mdkcosmetic:hornbeam_tree"),
            new Feature("mdkcosmetic:botany/jacaranda_tree", Decoration.LOCAL_MODIFICATIONS, "mdkcosmetic:jacaranda_tree"),
            new Feature("mdkcosmetic:botany/jade_vine_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:jade_vine_flower"),
            new Feature("mdkcosmetic:botany/marsh_marigold_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:marsh_marigold_flower"),
            new Feature("mdkcosmetic:botany/moss_campion_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:moss_campion_flower"),
            new Feature("mdkcosmetic:botany/paperbark_tree", Decoration.LOCAL_MODIFICATIONS, "mdkcosmetic:paperbark_tree"),
            new Feature("mdkcosmetic:botany/purple_coneflower_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:purple_coneflower_flower"),
            new Feature("mdkcosmetic:botany/redwood_tree", Decoration.LOCAL_MODIFICATIONS, "mdkcosmetic:redwood_tree"),
            new Feature("mdkcosmetic:botany/silver_fir_tree", Decoration.LOCAL_MODIFICATIONS, "mdkcosmetic:silver_fir_tree"),
            new Feature("mdkcosmetic:botany/stone_pine_tree", Decoration.LOCAL_MODIFICATIONS, "mdkcosmetic:stone_pine_tree"),
            new Feature("mdkcosmetic:botany/tamarack_tree", Decoration.LOCAL_MODIFICATIONS, "mdkcosmetic:tamarack_tree"),
            new Feature("mdkcosmetic:botany/water_lotus_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:water_lotus_flower"),
            new Feature("mdkcosmetic:botany/wild_bergamot_flower", Decoration.VEGETAL_DECORATION, "mdkcosmetic:wild_bergamot_flower"),
            new Feature("c:is_end", Decoration.UNDERGROUND_ORES, "mdkcosmetic:collector_ore_end"),
            new Feature("c:is_end", Decoration.UNDERGROUND_ORES, "mdkcosmetic:collector_ore_end_surface"),
            new Feature("c:is_nether", Decoration.UNDERGROUND_ORES, "mdkcosmetic:collector_ore_nether"),
            new Feature("c:is_overworld", Decoration.UNDERGROUND_ORES, "mdkcosmetic:collector_ore_overworld"),
            new Feature("c:is_overworld", Decoration.UNDERGROUND_ORES, "mdkcosmetic:geology/astral_beryl"),
            new Feature("c:is_overworld", Decoration.UNDERGROUND_ORES, "mdkcosmetic:geology/cassiterite"),
            new Feature("mdkcosmetic:geology/cinnabar", Decoration.UNDERGROUND_ORES, "mdkcosmetic:geology/cinnabar"),
            new Feature("c:is_overworld", Decoration.UNDERGROUND_ORES, "mdkcosmetic:geology/malachite"),
            new Feature("c:is_nether", Decoration.UNDERGROUND_ORES, "mdkcosmetic:geology/nether_pyrite"),
            new Feature("mdkcosmetic:geology/sphalerite", Decoration.UNDERGROUND_ORES, "mdkcosmetic:geology/sphalerite"),
            new Feature("c:is_end", Decoration.UNDERGROUND_ORES, "mdkcosmetic:geology/void_opal"),
            new Feature("c:is_overworld", Decoration.UNDERGROUND_ORES, "mdkcosmetic:geology/wolframite")
    );

    private static final Map<String, List<ChestLoot>> CHESTS = Map.ofEntries(
            Map.entry("minecraft:chests/abandoned_mineshaft", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f), new ChestLoot("mdkcosmetic:chests/collector_book", 0.08f))),
            Map.entry("minecraft:chests/ancient_city", List.of(new ChestLoot("mdkcosmetic:chests/collector_book", 0.2f))),
            Map.entry("minecraft:chests/desert_pyramid", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f))),
            Map.entry("minecraft:chests/jungle_temple", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f))),
            Map.entry("minecraft:chests/pillager_outpost", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f))),
            Map.entry("minecraft:chests/shipwreck_treasure", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f))),
            Map.entry("minecraft:chests/simple_dungeon", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f), new ChestLoot("mdkcosmetic:chests/collector_book", 0.08f))),
            Map.entry("minecraft:chests/stronghold_corridor", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f))),
            Map.entry("minecraft:chests/stronghold_crossing", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f))),
            Map.entry("minecraft:chests/stronghold_library", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f), new ChestLoot("mdkcosmetic:chests/collector_book", 0.12f))),
            Map.entry("minecraft:chests/trial_chambers/reward", List.of(new ChestLoot("mdkcosmetic:chests/collector_book", 0.1f))),
            Map.entry("minecraft:chests/underwater_ruin_big", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f))),
            Map.entry("minecraft:chests/village/village_armorer", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f))),
            Map.entry("minecraft:chests/village/village_toolsmith", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f))),
            Map.entry("minecraft:chests/village/village_weaponsmith", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f))),
            Map.entry("minecraft:chests/woodland_mansion", List.of(new ChestLoot("mdkcosmetic:chests/shard_guard_t1_bonus", 1.0f)))
    );

    public static void initialize() {
        for (Feature feature : FEATURES) {
            var biomes = BiomeSelectors.tag(TagKey.create(Registries.BIOME, Identifier.parse(feature.tag)));
            var key = ResourceKey.create(Registries.PLACED_FEATURE, Identifier.parse(feature.id));
            BiomeModifications.addFeature(biomes, feature.step, key);
        }
        LootTableEvents.MODIFY.register((key, builder, source, registries) -> {
            for (ChestLoot loot : CHESTS.getOrDefault(key.identifier().toString(), List.of())) {
                var nested = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(loot.table));
                var pool = LootPool.lootPool().setRolls(net.minecraft.core.Holder.direct(new ConstantValue(1)))
                        .add(NestedLootTable.lootTableReference(registries.lookupOrThrow(Registries.LOOT_TABLE).getOrThrow(nested)));
                if (loot.chance < 1) pool.when(net.minecraft.core.Holder.direct(LootItemRandomChanceCondition.randomChance(loot.chance).build()));
                builder.withPool(pool);
            }
        });
    }
}
