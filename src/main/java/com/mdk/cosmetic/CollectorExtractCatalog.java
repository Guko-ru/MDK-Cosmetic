package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;




/** Catalog shared by processing, the client, JEI and meteor recipes. Volumes are in mB. */

public final class CollectorExtractCatalog {

    public static final int YIELD = 250;

    public static final int MIX_INPUT = 250;

    public static final int MIX_OUTPUT = 500;

    public static final int BOTTLE_COST = 250;

    public static final int SOLID_COST = 500;

    public static final int BUCKET = 1000;



    public record Liquid(String id, int color) {

        public Component name() { return Component.translatable("liquid.mdkcosmetic." + id); }

    }

    public record Blend(String first, String second, Liquid liquid, String solid, Holder<MobEffect> effect,

                        int seconds, int amplifier) {

        public ItemStack potion() {

            ItemStack result = new ItemStack(Items.POTION);

            result.set(DataComponents.POTION_CONTENTS, new PotionContents(java.util.Optional.empty(),

                    java.util.Optional.of(liquid.color()), List.of(new MobEffectInstance(effect, seconds * 20, amplifier)), java.util.Optional.empty()));

            result.set(DataComponents.ITEM_NAME, Component.translatable("potion.mdkcosmetic.blend", liquid.name()));

            return result;

        }

    }



    private static Liquid liquid(String id, int color) { return new Liquid(id, color); }

    public static final List<Liquid> EXTRACTS = List.of(

            liquid("edelweiss", 0xDFE7DC), liquid("moss_campion", 0xD883B6),

            liquid("glacier_lily", 0xFFCF52), liquid("arctic_poppy", 0xF3C552),

            liquid("fireweed", 0xEA639E), liquid("blue_lupine", 0x7974F1),

            liquid("purple_coneflower", 0xCE58B7), liquid("black_eyed_susan", 0xF2A530),

            liquid("wild_bergamot", 0xCB99F0), liquid("blue_flax", 0x609CFC),

            liquid("marsh_marigold", 0xFCD557), liquid("cardinal_flower", 0xDF3158),

            liquid("bog_rosemary", 0xE6ADCF), liquid("water_lotus", 0xF17C9E),

            liquid("ghost_orchid", 0xC6F8F0), liquid("jade_vine", 0x31CFA9),

            liquid("desert_globemallow", 0xFC895A), liquid("desert_marigold", 0xFFCE60),

            liquid("evening_primrose", 0xF5F093), liquid("fire_lily", 0xF34132),

            liquid("silver_fir", 0x8FCEB8), liquid("redwood", 0xAC544C),

            liquid("black_mangrove", 0x8D986B), liquid("baobab", 0xD5A16B),

            liquid("jacaranda", 0xA680EF), liquid("ghaf", 0xB3C85D),

            liquid("tamarack", 0xD2B64C), liquid("stone_pine", 0x6FBE81),

            liquid("hornbeam", 0xC0B8A0), liquid("paperbark", 0xE6D0AC),

            liquid("mineral_malachite", 0x54D09B), liquid("mineral_sphalerite", 0x9B8646),

            liquid("mineral_cassiterite", 0xAF925B), liquid("mineral_cinnabar", 0xEA3E49),

            liquid("mineral_wolframite", 0x707CA1), liquid("mineral_nether_pyrite", 0xEE7F32),

            liquid("mineral_astral_beryl", 0x6ACAEF), liquid("mineral_void_opal", 0x9062BD),

            liquid("mineral_silicate", 0x9A9DA9), liquid("mineral_carbonic", 0x4E485F));



    private static Blend blend(String first, String second, String name, int color, String solid,

                               Holder<MobEffect> effect, int seconds, int amplifier) {

        return new Blend(first, second, liquid(name, color), solid, effect, seconds, amplifier);

    }



    public static final List<Blend> BLENDS = List.of(

            blend("edelweiss", "silver_fir", "alpine_veil", 0xCFFFF4, "frostglass", MobEffects.RESISTANCE, 75, 0),

            blend("moss_campion", "tamarack", "tundra_bloom", 0xEC91B1, "hemalite", MobEffects.REGENERATION, 16, 0),

            blend("glacier_lily", "blue_lupine", "skyline", 0x9C82FF, "zephyrite", MobEffects.SLOW_FALLING, 90, 0),

            blend("arctic_poppy", "stone_pine", "polar_flare", 0x7DF1A0, "aurorite", MobEffects.NIGHT_VISION, 180, 0),

            blend("fireweed", "redwood", "ember_sap", 0xF85762, "emberstone", MobEffects.FIRE_RESISTANCE, 120, 0),

            blend("purple_coneflower", "black_eyed_susan", "sunstroke", 0xF76B4E, "sunamber", MobEffects.STRENGTH, 65, 0),

            blend("wild_bergamot", "jacaranda", "amethyst_draft", 0xB66EF1, "violet_prism", MobEffects.RESISTANCE, 35, 1),

            blend("blue_flax", "hornbeam", "wind_syrup", 0x4AB7F5, "windglass", MobEffects.SPEED, 100, 0),

            blend("marsh_marigold", "black_mangrove", "marsh_tonic", 0x85B65B, "mirestone", MobEffects.WATER_BREATHING, 150, 0),

            blend("cardinal_flower", "water_lotus", "crimson_tide", 0xF04A91, "tidepearl", MobEffects.DOLPHINS_GRACE, 35, 0),

            blend("bog_rosemary", "paperbark", "pale_resin", 0xF1B9D6, "moon_resin", MobEffects.ABSORPTION, 65, 0),

            blend("ghost_orchid", "jade_vine", "jungle_phantom", 0x55FFBC, "ghost_jade", MobEffects.INVISIBILITY, 100, 0),

            blend("desert_globemallow", "ghaf", "dune_draft", 0xF0B046, "dune_glass", MobEffects.HASTE, 65, 0),

            blend("desert_marigold", "baobab", "golden_oasis", 0xFFCF78, "oasis_calcite", MobEffects.INSTANT_HEALTH, 1, 0),

            blend("evening_primrose", "fire_lily", "nether_twilight", 0xFF6748, "dusk_cinder", MobEffects.LUCK, 150, 0),

            blend("mineral_malachite", "fireweed", "ferrous_nectar", 0x92BC97, "ferroseed", MobEffects.RESISTANCE, 35, 0),

            blend("mineral_cassiterite", "desert_marigold", "auric_nectar", 0xEFBC52, "auric_bloom", MobEffects.ABSORPTION, 30, 0),

            blend("mineral_sphalerite", "hornbeam", "carbonized_resin", 0x75614F, "amber_coal", MobEffects.NIGHT_VISION, 40, 0),

            blend("mineral_cinnabar", "redwood", "spark_sap", 0xF64A69, "spark_resin", MobEffects.HASTE, 35, 0),

            blend("mineral_wolframite", "blue_lupine", "lapis_solution", 0x495AE9, "lapidary", MobEffects.SPEED, 35, 0),

            blend("mineral_silicate", "stone_pine", "siliceous_resin", 0x97AC9C, "flint_glass", MobEffects.HASTE, 25, 0),

            blend("mineral_astral_beryl", "polar_flare", "astral_crucible", 0xA8EDFF, "diamond_matrix", MobEffects.RESISTANCE, 60, 0),

            blend("mineral_nether_pyrite", "nether_twilight", "nether_flux", 0xF55728, "abyssal_flux", MobEffects.FIRE_RESISTANCE, 90, 0),

            blend("mineral_void_opal", "nether_flux", "void_flux", 0x714889, "netherite_matrix", MobEffects.FIRE_RESISTANCE, 110, 0),

            blend("mineral_carbonic", "silver_fir", "black_balsam", 0x63586C, "cinder_resin", MobEffects.NIGHT_VISION, 35, 0));



    public static final List<Liquid> LIQUIDS;

    private static final Map<String, Integer> LIQUID_INDEX;



    static {

        var liquids = new ArrayList<>(EXTRACTS);

        BLENDS.stream().map(Blend::liquid).forEach(liquids::add);

        LIQUIDS = List.copyOf(liquids);

        var indices = new HashMap<String, Integer>();

        for (int i = 0; i < LIQUIDS.size(); i++) indices.put(LIQUIDS.get(i).id(), i);

        LIQUID_INDEX = Map.copyOf(indices);

    }



    public static int index(String id) { return LIQUID_INDEX.getOrDefault(id, -1); }

    public static int blendIndex(String id) {

        for (int i = 0; i < BLENDS.size(); i++) if (BLENDS.get(i).liquid().id().equals(id)) return i;

        return -1;

    }

    public static boolean botanical(String id) { return CollectorBotany.FLOWER_IDS.contains(id); }

    public static boolean wooden(String id) { return CollectorBotany.WOOD_IDS.contains(id); }

    public static boolean mineral(String id) { return id.startsWith("mineral_"); }

    public static Item refinedItem(String solid) {

        return switch (solid) {

            case "ferroseed" -> Items.IRON_INGOT;

            case "auric_bloom" -> Items.GOLD_INGOT;

            case "amber_coal" -> Items.COAL;

            case "spark_resin" -> Items.REDSTONE;

            case "lapidary" -> Items.LAPIS_LAZULI;

            case "flint_glass" -> Items.FLINT;

            case "diamond_matrix" -> Items.DIAMOND;

            case "netherite_matrix" -> Items.NETHERITE_SCRAP;

            case "cinder_resin" -> Items.CHARCOAL;

            default -> Items.AIR;

        };

    }

    public static Liquid get(String id) {

        int index = index(id);

        return index < 0 ? null : LIQUIDS.get(index);

    }

    public static Liquid fromItem(Item item) { return Sources.IDS.get(item); }

    public static Item sourceItem(String id) { return Sources.ITEMS.getOrDefault(id, Items.AIR); }

    private static class Sources {

        private static final Map<String, Item> ITEMS = sources();

        private static final Map<Item, Liquid> IDS = create();

        private static Map<String, Item> sources() {

            var result = CollectorBotany.extractionSources();

            EXTRACTS.stream().filter(liquid -> mineral(liquid.id()))

                    .filter(liquid -> !liquid.id().equals("mineral_carbonic"))

                    .forEach(liquid -> {

                        String itemId = liquid.id().equals("mineral_silicate") ? "slate_flake"

                                : "raw_" + liquid.id().substring("mineral_".length());

                        BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, itemId))

                                .ifPresent(item -> result.put(liquid.id(), item));

                    });

            result.put("mineral_carbonic", net.minecraft.world.item.Items.COAL);

            return Map.copyOf(result);

        }

        private static Map<Item, Liquid> create() {

            var liquids = new HashMap<Item, Liquid>();

            ITEMS.forEach((id, item) -> {

                var liquid = get(id);

                if (liquid != null) liquids.put(item, liquid);

            });

            return Map.copyOf(liquids);

        }

    }



    private CollectorExtractCatalog() {}

}

