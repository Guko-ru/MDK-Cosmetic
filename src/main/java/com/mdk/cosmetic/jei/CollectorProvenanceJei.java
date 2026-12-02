package com.mdk.cosmetic.jei;

import com.mdk.cosmetic.CollectorEssenceDrops;
import com.mdk.cosmetic.CollectorItemProvenance;
import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.MDKCosmetic;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

@JeiPlugin
public final class CollectorProvenanceJei implements IModPlugin {
    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"item_provenance");
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        CollectorItemProvenance.entries().forEach((item, lines) -> {
            var stack = item == MDKCosmetic.COLLECTOR_SWORD.get() ? CollectorSwordProgress.create() : new ItemStack(item);
            registration.addIngredientInfo(stack,VanillaTypes.ITEM_STACK,lines.toArray(Component[]::new));
        });
        var level = Minecraft.getInstance().level;
        if (level != null) level.registryAccess().lookup(Registries.ENCHANTMENT)
                .flatMap(registry -> registry.get(CollectorEssenceDrops.COLLECTOR))
                .ifPresent(holder -> {
                    var book = new ItemStack(Items.ENCHANTED_BOOK);
                    EnchantmentHelper.updateEnchantments(book, enchantments -> enchantments.set(holder, 1));
                    registration.addIngredientInfo(book, VanillaTypes.ITEM_STACK,
                            CollectorItemProvenance.collectorBook().toArray(Component[]::new));
                });
    }
}
