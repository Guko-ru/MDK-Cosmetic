package com.mdk.cosmetic;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** One set of notes for JEI and the exported wiki. */
public final class CollectorInteractionGuide {
    private CollectorInteractionGuide() {}

    public static Map<Item, List<Component>> entries() {
        Map<Item, List<Component>> articles = new LinkedHashMap<>();
        for (var item : BuiltInRegistries.ITEM) {
            if (item instanceof BlockItem block) {
                var motion = CollectorInteractionMotion.motion(block.getBlock().defaultBlockState());
                if (motion != null) articles.put(item, List.of(note(blockKey(motion, item))));
            } else if (weapon(item)) {
                articles.put(item, List.of(note("weapon")));
            }
        }
        return articles;
    }

    private static String blockKey(CollectorInteractionMotion.Motion motion, Item item) {
        return switch (motion) {
            case CHEST_OPEN, ENDER_CHEST_OPEN, BARREL_OPEN, SHULKER_OPEN -> "chest";
            case FURNACE_OPEN -> "furnace";
            case COLLECTOR_MACHINE, COLLECTOR_EXTRACTOR -> item == CollectorGeology.GENERATOR_ITEM.get()
                    || item == CollectorGeology.CRUSHER_ITEM.get() || item == CollectorGeology.COMPRESSOR_ITEM.get() || item == CollectorEssenceIndustry.PLANT_PRESS_ITEM.get()
                    || item == CollectorEssenceIndustry.WOOD_PRESS_ITEM.get() || item == CollectorEssenceIndustry.EXTRACTOR_ITEM.get()
                    ? "machine_fuel" : "block";
            default -> "block";
        };
    }

    private static boolean weapon(Item item) {
        var stack = item.getDefaultInstance();
        return item == MDKCosmetic.COLLECTOR_SWORD.get()
                || item == Items.BOW || item == Items.CROSSBOW || item == Items.TRIDENT || item == Items.MACE
                || item == Items.SHIELD || stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES);
    }

    private static Component note(String key) { return Component.translatable("jei.mdkcosmetic.body_" + key); }
}
