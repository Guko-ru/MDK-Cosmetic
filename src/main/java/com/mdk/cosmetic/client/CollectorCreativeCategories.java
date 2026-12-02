package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;




/** Creative tabs overlap. Each item retains all its category flags. */

final class CollectorCreativeCategories {

    static final int COUNT = 8; // All + the seven creative filters used by the shop.

    private final Map<Item, Integer> categories = new HashMap<>();



    CollectorCreativeCategories() {

        var player = Minecraft.getInstance().player;

        if (player == null) return;

        var tabs = List.of(CreativeModeTabs.BUILDING_BLOCKS, CreativeModeTabs.COLORED_BLOCKS,

                CreativeModeTabs.NATURAL_BLOCKS, CreativeModeTabs.FUNCTIONAL_BLOCKS,

                CreativeModeTabs.REDSTONE_BLOCKS, CreativeModeTabs.FOOD_AND_DRINKS, CreativeModeTabs.INGREDIENTS);

        CreativeModeTabs.tryRebuildTabContents(player.connection.enabledFeatures(),

                player.canUseGameMasterBlocks(), player.registryAccess());

        for (int i = 0; i < tabs.size(); i++) {

            int bit = 1 << i;

            var tab = BuiltInRegistries.CREATIVE_MODE_TAB.getValue(tabs.get(i));

            if (tab == null) continue;

            for (var item : tab.getDisplayItems()) categories.merge(item.getItem(), bit, (a, b) -> a | b);

        }

        categories.put(MDKCosmetic.GREED_ORB.get(), 1 << 5);

        categories.put(MDKCosmetic.PRODUCTIVITY_ORB.get(), 1 << 5);

    }



    boolean matches(ItemStack stack, String term, int mask) {

        return (mask == 0 || (categories.getOrDefault(stack.getItem(), 0) & mask) != 0)

                && (term.isEmpty() || stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(term)

                        || BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().contains(term));

    }

}

