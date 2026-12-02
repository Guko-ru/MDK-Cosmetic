package com.mdk.cosmetic;



import com.mdk.cosmetic.city.CityRegistry;

import com.mdk.cosmetic.endcity.EndCityRegistry;

import com.mdk.cosmetic.progression.EncounterActors;

import com.mdk.cosmetic.progression.VoidIslands;

import java.math.BigDecimal;

import java.util.Collections;

import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;

import net.minecraft.network.chat.Component;

import net.minecraft.world.entity.EquipmentSlot;

import net.minecraft.world.item.Item;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Items;

import net.minecraft.world.level.ItemLike;



/** Item acquisition notes shared by the in-game descriptions and the exported encyclopedia. */

public final class CollectorItemProvenance {

    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,

            EquipmentSlot.LEGS, EquipmentSlot.FEET);



    private CollectorItemProvenance() {}



    public static Map<Item,List<Component>> entries() {

        return Catalog.ENTRIES;

    }



    public static List<Component> collectorBook() {

        return List.of(text("book_table"), text("book_loot"), text("book_trader"));

    }



    private static final class Catalog {

        private static final Map<Item,List<Component>> ENTRIES = create();

    }



    private static Map<Item,List<Component>> create() {

        var entries = new LinkedHashMap<Item,List<Component>>();

        materials(entries);

        equipment(entries);

        backpacks(entries);

        wayfinders(entries);

        liquids(entries);

        geology(entries);

        return Collections.unmodifiableMap(entries);

    }



    private static void geology(Map<Item,List<Component>> entries) {

        var crafting = geo("source_crafting");

        var structure = geo("structure");

        var connection = geo("connection");

        var fuel = geo("fuel");

        put(entries,CollectorGeology.GENERATOR_ITEM.get(),crafting,structure,geo("generator"),connection,fuel);

        put(entries,CollectorGeology.CRUSHER_ITEM.get(),crafting,structure,geo("crusher"),connection,fuel);

        put(entries,CollectorGeology.COMPRESSOR_ITEM.get(),crafting,structure,geo("compressor"),connection,fuel);

        put(entries,CollectorGeology.CASING_ITEM.get(),crafting,structure);

        put(entries,CollectorGeology.SLATE_FLAKE.get(),geo("shale"));

        put(entries,CollectorGeology.SULFUR_NODULE.get(),geo("sulfur"));

        for (var ore : CollectorGeology.Ore.values()) {

            var tool = switch (ore.tier) {

                case 1 -> Items.STONE_PICKAXE;

                case 2 -> Items.IRON_PICKAXE;

                case 3 -> Items.DIAMOND_PICKAXE;

                case 4 -> Items.NETHERITE_PICKAXE;

                default -> MDKCosmetic.COLLECTOR_PICKAXE.get();

            };

            String biome = switch (ore) {

                case SPHALERITE, CINNABAR -> ore.id;

                default -> ore.dimension;

            };

            var origin = geo("source",CollectorGeology.label("dimension." + biome),ore.minY,ore.maxY,tool.getDefaultInstance().getHoverName());

            var frequency = geo(ore.attempts > 0 ? "rate_count" : "rate_chance",Math.abs(ore.attempts));

            put(entries,ore.block(),origin,frequency,geo("generated_ore",ore.generatorLevel),geo("raw"));

            put(entries,ore.raw(),origin,frequency,geo("raw"));

        }

    }



    private static Component geo(String key,Object... args) { return CollectorGeology.label("jei." + key,args); }



    private static void materials(Map<Item,List<Component>> entries) {

        put(entries,MDKCosmetic.POWER_ESSENCE.get(),old("shards_enchant"),old("shards_city"),text("shards_ore"),

                old("shards_recycler"),text("shards_sacrifice"),text("ash_shards"),text("shard_appearance"));

        put(entries,MDKCosmetic.CHARGED_POWER_ESSENCE.get(),text("coins"),text("ash_coins"),text("coin_appearance"));

        put(entries,MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),text("purified"),text("purified_appearance"));

        put(entries,MDKCosmetic.POWER_CONCENTRATE.get(),text("legacy_concentrate"));



        put(entries,MDKCosmetic.COLLECTOR_SOUL.get(),old("soul_spawn"),text("soul_drop"),text("soul_appearance"));

        put(entries,MDKCosmetic.COLLECTOR_MEMORY.get(),text("memory_drop"),text("memory_appearance"));

        put(entries,MDKCosmetic.COLLECTOR_BACKPACK_LINK_KEY.get(),old("uno_spawn"),text("key_drop"),text("key_use"),text("heart_appearance"));



        put(entries,MDKCosmetic.COLLECTOR_SOUL_SPAWN_EGG.get(),text("creative_egg"),old("soul_spawn"),text("soul_drop"));

        put(entries,MDKCosmetic.COLLECTOR_HEART_SPAWN_EGG.get(),text("creative_egg"),text("memory_drop"));

        put(entries,MDKCosmetic.UNO_SPAWN_EGG.get(),text("creative_egg"),old("uno_spawn"),text("key_drop"));

        put(entries,CityRegistry.GUARD_EGG.get(),text("creative_egg"),text("sentinel"));

        put(entries,CityRegistry.BOSS_EGG.get(),text("creative_egg"),text("colossus"));

        put(entries,EncounterActors.ASH_PATROL_EGG.get(),text("creative_egg"),text("ash_patrol"));

        put(entries,EncounterActors.ASH_SENTRY_EGG.get(),text("creative_egg"),text("ash_sentry"));

        put(entries,EncounterActors.ASH_COLOSSUS_EGG.get(),text("creative_egg"),text("ash_colossus"));

        put(entries,EncounterActors.RIFT_ARCHON_EGG.get(),text("creative_egg"),text("rift_archon"));

        put(entries,EndCityRegistry.CITIZEN_EGG.get(),text("creative_egg"),text("archon_citizen"));

        put(entries,VoidIslands.TRADER_EGG.get(),text("creative_egg"),text("void_trader"));



        put(entries,MDKCosmetic.COLLECTOR_ORE_STONE_ITEM.get(),text("ore_stone"),text("ore_block"));

        put(entries,MDKCosmetic.COLLECTOR_ORE_DEEPSLATE_ITEM.get(),text("ore_deepslate"),text("ore_block"));

        put(entries,MDKCosmetic.COLLECTOR_ORE_NETHERRACK_ITEM.get(),text("ore_nether"),text("ore_block"));

        put(entries,MDKCosmetic.COLLECTOR_ORE_END_STONE_ITEM.get(),text("ore_end"),text("ore_block"));

    }



    private static void equipment(Map<Item,List<Component>> entries) {

        var bossArmor = text("armor_boss",CollectorBossArmorDrops.CHANCE_PERCENT,

                decimal(CollectorBossArmorDrops.CHANCE_PERCENT / (double) ARMOR.size()));

        for (var slot : ARMOR) {

            put(entries,CollectorArmorTiers.piece(1,slot),text("meteor"),text("armor_chests"),

                    text("armor_chest_odds"),roulette("armor_t1_" + slot.getSerializedName()));

            put(entries,CollectorArmorTiers.piece(2,slot),text("meteor"),bossArmor,

                    roulette("armor_t2_" + slot.getSerializedName()));

            put(entries,CollectorArmorTiers.piece(3,slot),text("meteor"),roulette("armor_t3_" + slot.getSerializedName()));

            put(entries,CollectorArmorTiers.piece(4,slot),text("meteor"),roulette("armor_t4_" + slot.getSerializedName()));

            for (int tier=1;tier<=4;tier++) {

                var piece=CollectorArmorTiers.piece(tier,slot);

                var names=Component.empty();

                for (var skill : PedestalSkills.branches(new ItemStack(piece))) {

                    if (skill.minTier()>tier) continue;

                    if (!names.getSiblings().isEmpty()) names.append(", ");

                    names.append(skill.title());

                }

                var lines=new java.util.ArrayList<>(entries.get(piece));

                lines.add(text("armor_pedestal_skills",names));

                entries.put(piece,List.copyOf(lines));

            }

        }



        put(entries,MDKCosmetic.COLLECTOR_SWORD.get(),text("sword_meteor"),roulette("collector_sword"),

                text("sword_progress",CollectorSwordProgress.goal(1),CollectorSwordProgress.goal(2),CollectorSwordProgress.goal(3)),

                text("sword_keys",Component.keybind("key.mdkcosmetic.sword_wheel")),text("dual_combat"),text("dual_impact"),text("paired_holsters"));

        put(entries,MDKCosmetic.COLLECTOR_PICKAXE.get(),text("meteor"),roulette("collector_pickaxe"),

                text("multitool"),text("ash_multitool"));

        put(entries,MDKCosmetic.GREED_ORB.get(),text("meteor"),text("shop"),roulette("greed_orb"),

                text("greed",GreedOrbItem.DURATION / 1200));

        put(entries,MDKCosmetic.PRODUCTIVITY_ORB.get(),text("meteor"),text("shop"),roulette("productivity_orb"),

                text("productivity",ProductivityOrbItem.DURATION / 1200));

        put(entries,MDKCosmetic.COLLECTOR_MEMORY_CORE_ITEM.get(),text("memory_core"),roulette("collector_memory_core"));

    }



    private static void backpacks(Map<Item,List<Component>> entries) {

        put(entries,MDKCosmetic.COLLECTOR_BACKPACK_BASIC.get(),text("workbench"),text("basic_backpack"));

        put(entries,MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get(),text("reinforced_backpack"));

        put(entries,MDKCosmetic.COLLECTOR_BACKPACK_FILTER.get(),text("legacy_filter"));

        put(entries,MDKCosmetic.COLLECTOR_BACKPACK_MAGNET.get(),text("workbench"),text("magnet"));

        put(entries,MDKCosmetic.COLLECTOR_BACKPACK_CRAFTING.get(),text("workbench"),text("crafting_module"));

        put(entries,MDKCosmetic.COLLECTOR_BACKPACK_FURNACE.get(),text("workbench"),text("furnace_module"));

        put(entries,MDKCosmetic.COLLECTOR_BACKPACK_TOTEM.get(),text("workbench"),text("totem_module"));

        put(entries,MDKCosmetic.COLLECTOR_BACKPACK_DEATH_VAULT.get(),roulette("collector_backpack_death_vault"),

                text("death_vault"));

    }



    private static void wayfinders(Map<Item,List<Component>> entries) {

        var cost = text("wayfinder_cost");

        var destination = text("wayfinder_risk");

        put(entries,CollectorDevices.X.get(),text("workbench"),text("wayfinder_axis","X"),cost,destination);

        put(entries,CollectorDevices.Y.get(),text("workbench"),text("wayfinder_axis","Y"),cost,destination);

        put(entries,CollectorDevices.Z.get(),text("workbench"),text("wayfinder_axis","Z"),cost,destination);

        put(entries,CollectorDevices.STABLE.get(),text("wayfinder_stable"),cost,destination);

    }



    private static void liquids(Map<Item,List<Component>> entries) {

        var filling = text("bucket_use",CollectorExtractCatalog.BUCKET);

        for (var liquid : CollectorExtractCatalog.EXTRACTS) {

            Item ingredient = CollectorExtractCatalog.sourceItem(liquid.id());

            if (ingredient == Items.AIR) throw new IllegalStateException("No extraction source for " + liquid.id());

            String origin = CollectorExtractCatalog.botanical(liquid.id()) ? "bucket_plant"

                    : CollectorExtractCatalog.wooden(liquid.id()) ? "bucket_wood" : "bucket_mineral";

            put(entries,CollectorEssenceIndustry.bucket(liquid.id()),text(origin,ingredient.getDefaultInstance().getHoverName(),

                    CollectorExtractCatalog.YIELD,liquid.name()),filling);

        }

        for (var blend : CollectorExtractCatalog.BLENDS) {

            var liquid = blend.liquid();

            var first = CollectorExtractCatalog.get(blend.first()).name();

            var second = CollectorExtractCatalog.get(blend.second()).name();

            put(entries,CollectorEssenceIndustry.bucket(liquid.id()),

                    text("bucket_mix",first,second,CollectorExtractCatalog.MIX_INPUT,CollectorExtractCatalog.MIX_OUTPUT),

                    filling);

            var refined = CollectorExtractCatalog.refinedItem(blend.solid());

            put(entries,CollectorEssenceIndustry.element(blend.solid()),

                    text("element",liquid.name(),CollectorExtractCatalog.SOLID_COST),

                    refined == Items.AIR ? text("element_use") : text("element_refine", refined.getDefaultInstance().getHoverName()));

        }

        put(entries,CollectorEssenceIndustry.VESSEL.get(),text("sealed_vessel"));

    }



    private static Component roulette(String id) {

        int offer = CollectorOffers.indexOfId(id);

        if (!CollectorRoulette.eligible(offer)) throw new IllegalStateException("No roulette source for " + id);

        return text("roulette",decimal(CollectorRoulette.baseChance(offer,false)),

                decimal(CollectorRoulette.baseChance(offer,true)));

    }



    private static String decimal(double value) {

        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();

    }



    private static void put(Map<Item,List<Component>> entries, ItemLike item, Component... lines) {

        entries.put(item.asItem(),List.of(lines));

    }



    private static Component text(String key, Object... args) {

        return Component.translatable("provenance.mdkcosmetic." + key,args);

    }



    private static Component old(String key) {

        return Component.translatable("jei.mdkcosmetic." + key);

    }

}

