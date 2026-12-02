package com.mdk.cosmetic;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

/** Botanical provenance shared by JEI and the external wiki export. */
public final class CollectorBotanyGuide {
    private static final String ROOT = "botany.mdkcosmetic.";

    public record Species(String id, boolean flower, List<ResourceLocation> biomes,
                          int rarity, int attempts, List<Double> seedChances) {
        public Item primaryItem() { return item(id + (flower ? "_flower" : "_log")); }
        public Component name() { return flower ? nameOf(primaryItem()) : tr("species." + id); }
    }

    private enum WoodPart {
        LOG, WOOD, STRIPPED_LOG, STRIPPED_WOOD, PLANKS, STAIRS, SLAB, FENCE, FENCE_GATE,
        DOOR, TRAPDOOR, BUTTON, PRESSURE_PLATE, LEAVES, SAPLING, SIGN, HANGING_SIGN;

        String path(String species) {
            if (this == STRIPPED_LOG) return "stripped_" + species + "_log";
            if (this == STRIPPED_WOOD) return "stripped_" + species + "_wood";
            return species + "_" + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final class Catalog {
        static final List<Species> SPECIES = loadSpecies();
        static final Map<Item, List<Component>> ITEMS = itemEntries();
        static final Map<Block, List<Component>> BLOCKS = allBlockEntries();
    }

    public static List<Species> species() { return Catalog.SPECIES; }
    public static Map<Item, List<Component>> entries() { return Catalog.ITEMS; }
    public static Map<Block, List<Component>> blockEntries() { return Catalog.BLOCKS; }

    private static List<Species> loadSpecies() {
        var stream = CollectorBotanyGuide.class.getResourceAsStream("/assets/mdkcosmetic/botany_guide.json");
        if (stream == null) throw new IllegalStateException("Missing botanical guide data");
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var rows = JsonParser.parseReader(reader).getAsJsonArray();
            List<Species> species = new ArrayList<>(rows.size());
            for (var data : rows) {
                var row = data.getAsJsonObject();
                var biomes = row.getAsJsonArray("biomes").asList().stream()
                        .map(JsonElement::getAsString).map(ResourceLocation::parse).toList();
                var chances = row.getAsJsonArray("seed_chances").asList().stream().map(JsonElement::getAsDouble).toList();
                species.add(new Species(row.get("id").getAsString(), row.get("kind").getAsString().equals("flower"),
                        biomes, row.get("rarity").getAsInt(), row.get("attempts").getAsInt(), chances));
            }
            return List.copyOf(species);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read botanical guide data", failure);
        }
    }

    private static Map<Item, List<Component>> itemEntries() {
        Map<Item, List<Component>> items = new LinkedHashMap<>();
        for (var family : Catalog.SPECIES) {
            var habitat = habitat(family);
            if (family.flower()) {
                var flower = family.primaryItem();
                var seed = item(family.id() + "_seeds");
                var crop = tr("flower.cultivation", nameOf(flower), nameOf(seed), percent(family.seedChances().get(1)));
                items.put(flower, with(habitat, tr("flower.harvest", nameOf(seed), percent(family.seedChances().getFirst())), crop));
                items.put(seed, with(habitat, tr("flower.seeds", nameOf(flower), percent(family.seedChances().getFirst())),
                        tr(family.id().equals("fire_lily") ? "flower.wild_nether" : "flower.wild_overworld"), crop));
            } else {
                for (var part : WoodPart.values()) {
                    items.put(item(part.path(family.id())), with(habitat, woodSource(family, part), treeGrowth(family)));
                }
            }
        }
        return Collections.unmodifiableMap(items);
    }

    private static Map<Block, List<Component>> allBlockEntries() {
        Map<Block, List<Component>> blocks = new LinkedHashMap<>();
        for (var family : Catalog.SPECIES) {
            String id = family.id();
            if (family.flower()) {
                blocks.put(block(id + "_flower"), Catalog.ITEMS.get(family.primaryItem()));
                var seed = item(id + "_seeds");
                blocks.put(block(id + "_crop"), with(habitat(family),
                        tr("flower.cultivation", nameOf(family.primaryItem()), nameOf(seed), percent(family.seedChances().get(1)))));
            } else {
                for (var part : WoodPart.values()) {
                    String path = part.path(id);
                    blocks.put(block(path), Catalog.ITEMS.get(item(path)));
                }
                blocks.put(block(id + "_wall_sign"), with(habitat(family), tr("wood.wall_sign", nameOf(item(id + "_sign")))));
                blocks.put(block(id + "_wall_hanging_sign"), with(habitat(family), tr("wood.wall_sign", nameOf(item(id + "_hanging_sign")))));
            }
        }
        return Collections.unmodifiableMap(blocks);
    }

    private static List<Component> habitat(Species family) {
        var biomes = ComponentUtils.formatList(family.biomes(), where -> Component.translatable(Util.makeDescriptionId("biome", where)));
        var lines = new ArrayList<Component>();
        if (family.id().equals("fire_lily")) {
            lines.add(tr("habitat.bastion"));
        }
        lines.add(tr("habitat.biomes", biomes));
        if (!family.id().equals("fire_lily")) {
            lines.add(tr(family.attempts() == 1 ? "habitat.rarity" : "habitat.rarity_multi", family.rarity(), family.attempts()));
        }
        switch (family.id()) {
            case "edelweiss" -> lines.add(tr("habitat.altitude", CollectorBotany.EDELWEISS_MIN_Y));
            case "marsh_marigold", "cardinal_flower" -> lines.add(tr("habitat.shore"));
            case "ghost_orchid" -> lines.add(tr("habitat.canopy"));
            case "water_lotus" -> lines.add(tr("habitat.water"));
            case "baobab" -> lines.add(tr("habitat.giant_baobab"));
            case "redwood" -> lines.add(tr("habitat.tall_redwood"));
        }
        return List.copyOf(lines);
    }

    private static Component woodSource(Species family, WoodPart part) {
        String id = family.id();
        var log = nameOf(family.primaryItem());
        var planks = nameOf(item(id + "_planks"));
        var stripped = nameOf(item("stripped_" + id + "_log"));
        return switch (part) {
            case LOG -> tr("wood.log", family.name());
            case WOOD -> tr("wood.wood", log);
            case STRIPPED_LOG -> tr("wood.stripped_log", log);
            case STRIPPED_WOOD -> tr("wood.stripped_wood", nameOf(item(id + "_wood")), stripped);
            case PLANKS -> tr("wood.planks");
            case STAIRS, SLAB, DOOR, TRAPDOOR, BUTTON, PRESSURE_PLATE -> tr("wood.craft_planks", planks);
            case FENCE, FENCE_GATE, SIGN -> tr("wood.craft_sticks", planks, nameOf(Items.STICK));
            case HANGING_SIGN -> tr("wood.craft_hanging", stripped, nameOf(Items.IRON_CHAIN));
            case LEAVES -> tr("wood.leaves", family.name());
            case SAPLING -> tr("wood.sapling", nameOf(item(id + "_leaves")),
                    percent(family.seedChances().get(0)), percent(family.seedChances().get(1)),
                    percent(family.seedChances().get(2)), percent(family.seedChances().get(3)));
        };
    }

    private static Component treeGrowth(Species family) {
        Item sapling = item(family.id() + "_sapling");
        var seed = nameOf(sapling);
        return tr(family.id().equals("redwood") || family.id().equals("baobab") ? "wood.grow_giant" : "wood.grow", seed);
    }

    private static List<Component> with(List<Component> habitat, Component... instructions) {
        var lines = new ArrayList<Component>(habitat.size() + instructions.length);
        Collections.addAll(lines, instructions);
        lines.addAll(habitat);
        return List.copyOf(lines);
    }

    private static Component percent(double probability) {
        int value = (int) Math.round(probability * 10_000);
        int whole = value / 100;
        int fraction = value % 100;
        return fraction == 0 ? tr("percent", whole)
                : tr("percent_fraction", whole, fraction < 10 ? "0" + fraction : Integer.toString(fraction));
    }

    private static Component nameOf(Item item) { return new ItemStack(item).getHoverName(); }
    private static Item item(String path) { return BuiltInRegistries.ITEM.getOptional(id(path)).orElseThrow(); }
    private static Block block(String path) { return BuiltInRegistries.BLOCK.getOptional(id(path)).orElseThrow(); }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, path); }
    private static Component tr(String key, Object... args) { return Component.translatable(ROOT + key, args); }

    private CollectorBotanyGuide() {}
}
