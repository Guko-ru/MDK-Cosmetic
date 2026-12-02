package com.mdk.cosmetic.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mdk.cosmetic.CollectorBotanyGuide;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorItemProvenance;
import com.mdk.cosmetic.CollectorMechanismInfo;
import com.mdk.cosmetic.CollectorMeteorRecipes;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.jei.JeiData;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Export resolved registrations and the same text and recipes JEI shows. Development only. */
final class WikiCatalogExport {
    private static final String MOD = MDKCosmetic.MOD_ID;

    static void run(ServerStartedEvent event) {
        var report = new JsonObject();
        report.addProperty("version", System.getProperty("mdkcosmetic.wikiVersion", "development"));
        report.add("entries", registry());
        report.add("meteor", meteor());
        report.add("industry", industry());
        report.add("structures", structures());
        report.add("worldStructures", WikiWorldStructures.capture(event.getServer().overworld()));
        Path location = Path.of(System.getProperty("mdkcosmetic.wikiExportFile"));
        try {
            Files.createDirectories(location.getParent());
            try (var out = Files.newBufferedWriter(location)) {
                new GsonBuilder().disableHtmlEscaping().create().toJson(report, out);
            }
        } catch (IOException error) {
            throw new IllegalStateException("Cannot export wiki catalog", error);
        }
        org.slf4j.LoggerFactory.getLogger(WikiCatalogExport.class).info(
                "MDK_WIKI_EXPORT_OK: {} entries from the game registry", report.getAsJsonArray("entries").size());
        event.getServer().halt(false);
    }

    private static JsonArray registry() {
        var items = new TreeMap<ResourceLocation, Item>();
        var blocks = new TreeMap<ResourceLocation, Block>();
        BuiltInRegistries.ITEM.forEach(item -> {
            var id = BuiltInRegistries.ITEM.getKey(item);
            if (id.getNamespace().equals(MOD)) items.put(id, item);
        });
        BuiltInRegistries.BLOCK.forEach(block -> {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (id.getNamespace().equals(MOD)) blocks.put(id, block);
        });
        var botany = CollectorBotanyGuide.entries();
        var botanicalBlocks = CollectorBotanyGuide.blockEntries();
        var itemsGuide = CollectorItemProvenance.entries();
        var mechanisms = CollectorMechanismInfo.entries();
        var motions = com.mdk.cosmetic.CollectorInteractionGuide.entries();
        var ids = new java.util.TreeSet<>(items.keySet());
        ids.addAll(blocks.keySet());
        var output = new JsonArray();
        for (ResourceLocation id : ids) {
            Item item = items.get(id);
            Block block = blocks.get(id);
            var row = new JsonObject();
            row.addProperty("id", id.toString());
            row.addProperty("item", item != null);
            row.addProperty("block", block != null);
            row.add("name", text(item != null ? new ItemStack(item).getHoverName() : block.getName()));
            if (item != null) {
                row.addProperty("stack", new ItemStack(item).getMaxStackSize());
                if (item.getDefaultInstance().isDamageableItem()) row.addProperty("durability", item.getDefaultInstance().getMaxDamage());
            }
            var notes = new java.util.LinkedHashSet<Component>();
            if (item != null) {
                notes.addAll(botany.getOrDefault(item, List.of()));
                notes.addAll(itemsGuide.getOrDefault(item, List.of()));
                notes.addAll(mechanisms.getOrDefault(item, List.of()));
                notes.addAll(motions.getOrDefault(item, List.of()));
            }
            if (block != null) notes.addAll(botanicalBlocks.getOrDefault(block, List.of()));
            var lines = new JsonArray();
            notes.forEach(note -> lines.add(text(note)));
            row.add("lines", lines);
            output.add(row);
        }
        return output;
    }

    private static JsonArray meteor() {
        var result = new JsonArray();
        for (var recipe : CollectorMeteorRecipes.recipes()) {
            var entry = new JsonObject();
            entry.addProperty("id", recipe.id());
            entry.add("result", item(recipe.output()));
            entry.addProperty("swapCenters", recipe.swapCenters());
            var slots = new JsonArray();
            for (var cell : recipe.cells()) {
                var choices = new JsonArray();
                cell.examples().forEach(stack -> choices.add(item(stack)));
                slots.add(choices);
            }
            entry.add("slots", slots);
            result.add(entry);
        }
        return result;
    }

    private static JsonObject industry() {
        var result = new JsonObject();
        result.addProperty("extract", CollectorExtractCatalog.YIELD);
        result.addProperty("mixInput", CollectorExtractCatalog.MIX_INPUT);
        result.addProperty("mixOutput", CollectorExtractCatalog.MIX_OUTPUT);
        result.addProperty("bottle", CollectorExtractCatalog.BOTTLE_COST);
        result.addProperty("harden", CollectorExtractCatalog.SOLID_COST);
        var liquids = new JsonArray();
        for (var liquid : CollectorExtractCatalog.LIQUIDS) {
            var entry = new JsonObject();
            entry.addProperty("id", liquid.id());
            entry.addProperty("color", liquid.color());
            entry.add("name", text(liquid.name()));
            entry.add("bucket", item(new ItemStack(CollectorEssenceIndustry.bucket(liquid.id()))));
            var source = CollectorExtractCatalog.sourceItem(liquid.id());
            if (source != Items.AIR) entry.add("source", item(new ItemStack(source)));
            if (CollectorExtractCatalog.mineral(liquid.id())) {
                var inputs = new JsonArray();
                com.mdk.cosmetic.CollectorGeology.compressorInputs().entrySet().stream()
                        .filter(pair -> pair.getValue().equals(liquid.id()))
                        .map(Map.Entry::getKey).sorted(java.util.Comparator.comparing(BuiltInRegistries.ITEM::getKey))
                        .forEach(input -> inputs.add(item(new ItemStack(input))));
                entry.add("inputs", inputs);
            }
            liquids.add(entry);
        }
        result.add("liquids", liquids);
        var blends = new JsonArray();
        for (var blend : CollectorExtractCatalog.BLENDS) {
            var entry = new JsonObject();
            entry.addProperty("id", blend.liquid().id());
            entry.addProperty("first", blend.first());
            entry.addProperty("second", blend.second());
            entry.addProperty("seconds", blend.seconds());
            entry.addProperty("level", blend.amplifier() + 1);
            entry.add("effect", text(blend.effect().value().getDisplayName()));
            entry.add("solid", item(new ItemStack(CollectorEssenceIndustry.element(blend.solid()))));
            var resource = CollectorExtractCatalog.refinedItem(blend.solid());
            if (resource != Items.AIR) entry.add("refinesTo", item(new ItemStack(resource)));
            blends.add(entry);
        }
        result.add("blends", blends);
        return result;
    }

    private static JsonArray structures() {
        var result = new JsonArray();
        var templates = Map.ofEntries(Map.entry("soul", JeiData.structure(0)), Map.entry("memory", JeiData.structure(1)),
                Map.entry("void", JeiData.structure(2)), Map.entry("farm", JeiData.farm(false)), Map.entry("forest", JeiData.farm(true)),
                Map.entry("extractor", JeiData.industry(true)), Map.entry("tank", JeiData.industry(false)),
                Map.entry("plant_press", JeiData.press(false)), Map.entry("wood_press", JeiData.press(true)),
                Map.entry("geology", JeiData.geology(false)), Map.entry("compressor", JeiData.geology(true)), Map.entry("ore_crusher", JeiData.crusher()));
        templates.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(pair -> {
            var entry = new JsonObject();
            entry.addProperty("id", pair.getKey());
            var cells = new JsonArray();
            for (var cell : pair.getValue().cells()) {
                var at = new JsonObject();
                at.addProperty("x", cell.x());
                at.addProperty("y", cell.y());
                at.addProperty("z", cell.z());
                at.add("stack", item(cell.item()));
                cells.add(at);
            }
            entry.add("cells", cells);
            result.add(entry);
        });
        return result;
    }
    private static JsonObject item(ItemStack stack) {
        var result = new JsonObject();
        result.addProperty("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        result.addProperty("count", stack.getCount());
        result.add("name", text(stack.getHoverName()));
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents != null) {
            contents.potion().flatMap(holder -> holder.unwrapKey())
                    .ifPresent(key -> result.addProperty("potion", key.location().toString()));
            var effects = new JsonArray();
            for (var effect : contents.getAllEffects()) {
                var row = new JsonObject();
                row.add("name", text(effect.getEffect().value().getDisplayName()));
                row.addProperty("amplifier", effect.getAmplifier());
                row.addProperty("ticks", effect.getDuration());
                effects.add(row);
            }
            if (!effects.isEmpty()) result.add("potionEffects", effects);
        }
        return result;
    }
    private static JsonElement text(Component component) {
        return ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, component).getOrThrow();
    }
}
