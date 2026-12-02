package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Items;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

/** Extra cosmetic descriptions, visible with Shift; the vanilla armor tooltip is kept intact. */
public final class CollectorTooltip {
    private static final Set<String> MODULES = Set.of(
            "collector_backpack_filter", "collector_backpack_magnet", "collector_backpack_crafting",
            "collector_backpack_furnace", "collector_backpack_totem", "collector_backpack_death_vault");
    private static final Set<String> FRAGMENTS = Set.of("collector_soul", "collector_memory");
    private CollectorTooltip() { }

    public static void onTooltip(ItemTooltipEvent event) {
        if (event.getItemStack().isEmpty()) return;
        // Enchanted books are vanilla items; detect the Collector enchantment from their stored data.
        if (event.getItemStack().is(Items.ENCHANTED_BOOK)) {
            var stored = event.getItemStack().get(DataComponents.STORED_ENCHANTMENTS);
            if (stored != null && stored.entrySet().stream().anyMatch(entry ->
                    entry.getKey().unwrapKey().map(key ->
                            key.location().equals(MDKCosmetic.COLLECTOR_ENCHANTMENT_ID)).orElse(false))) {
                event.getToolTip().add(Component.translatable("tooltip.mdkcosmetic.rework.collector_book")
                        .withStyle(ChatFormatting.LIGHT_PURPLE));
            }
            return;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (!MDKCosmetic.MOD_ID.equals(id.getNamespace())) return;
        String path = id.getPath();
        if(path.startsWith("cinder_")){
            if(!event.getToolTip().isEmpty())event.getToolTip().set(0,event.getToolTip().getFirst().copy().withStyle(style->style.withColor(0xFF6622)));
            event.getToolTip().add(Component.translatable("tooltip.mdkcosmetic.cinder").withStyle(ChatFormatting.GRAY));return;
        }
        if(path.startsWith("archon_")){
            if(!event.getToolTip().isEmpty())event.getToolTip().set(0,event.getToolTip().getFirst().copy().withStyle(ChatFormatting.GOLD));
            event.getToolTip().add(Component.translatable("tooltip.mdkcosmetic.archon").withStyle(ChatFormatting.GRAY));return;
        }
        if (event.getItemStack().is(MDKCosmetic.SHARD_GUARD_HELMET.get()) || event.getItemStack().is(MDKCosmetic.SHARD_GUARD_CHESTPLATE.get()) || event.getItemStack().is(MDKCosmetic.SHARD_GUARD_LEGGINGS.get()) || event.getItemStack().is(MDKCosmetic.SHARD_GUARD_BOOTS.get())) {
            if (!event.getToolTip().isEmpty()) event.getToolTip().set(0,event.getToolTip().getFirst().copy().withStyle(ChatFormatting.AQUA));
            event.getToolTip().add(Component.translatable("tooltip.mdkcosmetic.shard_guard").withStyle(ChatFormatting.GRAY));
            event.getToolTip().add(Component.translatable("tooltip.mdkcosmetic.shard_guard_set").withStyle(ChatFormatting.AQUA));
            return;
        }
        String tooltipKey = switch (path) {
            case "essence_worktable" -> "essence_worktable";
            case "power_essence" -> "power_essence";
            case "charged_power_essence" -> "charged_power_essence";
            case "purified_collector_coin" -> "purified_collector_coin";
            case "collector_pickaxe" -> "collector_multitool";
            case "collector_backpack_link_key" -> "heart_link";
            case "greed_orb" -> "greed_orb";
            case "productivity_orb" -> "productivity_orb";
            default -> null;
        };
        if (tooltipKey != null) {
            event.getToolTip().add(Component.translatable("tooltip.mdkcosmetic.rework." + tooltipKey)
                    .withStyle(path.equals("power_essence") ? ChatFormatting.AQUA
                            : path.equals("charged_power_essence") ? ChatFormatting.LIGHT_PURPLE
                            : ChatFormatting.GRAY));
            return;
        }
        if (MODULES.contains(path)) {
            event.getToolTip().add(Component.translatable("tooltip.mdkcosmetic.rework.backpack_module")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        if (FRAGMENTS.contains(path)) {
            event.getToolTip().add(Component.translatable("tooltip.mdkcosmetic.rework.collector_fragment")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            return;
        }
        if (path.endsWith("_spawn_egg")) {
            event.getToolTip().add(Component.translatable("tooltip.mdkcosmetic.rework.spawn_egg")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        if (id.getPath().equals("collector_helmet") || id.getPath().equals("collector_chestplate")
                || id.getPath().equals("collector_leggings") || id.getPath().equals("collector_boots")) {
            event.getToolTip().add(Component.translatable("item.mdkcosmetic.collector_armor_set_bonus")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            return;
        }
    }
}
