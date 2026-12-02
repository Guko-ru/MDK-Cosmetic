package com.mdk.cosmetic.jei;

import com.mdk.cosmetic.CollectorMechanismInfo;
import com.mdk.cosmetic.CollectorInteractionGuide;
import com.mdk.cosmetic.CollectorMeteorRecipes;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public final class CollectorMechanismJei implements IModPlugin {
    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "mechanism_info");
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        Map<List<Component>, List<ItemStack>> guides = new LinkedHashMap<>();
        var entries = CollectorMechanismInfo.entries();
        entries.forEach((item, description) ->
                guides.computeIfAbsent(description, ignored -> new ArrayList<>()).add(new ItemStack(item)));
        CollectorInteractionGuide.entries().forEach((item, description) ->
                guides.computeIfAbsent(description, ignored -> new ArrayList<>()).add(new ItemStack(item)));
        guides.forEach((description, items) ->
                registration.addIngredientInfo(items, VanillaTypes.ITEM_STACK, description.toArray(Component[]::new)));
        registration.addIngredientInfo(java.util.List.of(
                new ItemStack(com.mdk.cosmetic.CollectorGeology.GENERATOR_ITEM.get()),
                new ItemStack(com.mdk.cosmetic.CollectorGeology.COMPRESSOR_ITEM.get()),
                new ItemStack(com.mdk.cosmetic.CollectorGeology.CRUSHER_ITEM.get()),
                new ItemStack(com.mdk.cosmetic.CollectorEssenceIndustry.PLANT_PRESS_ITEM.get()),
                new ItemStack(com.mdk.cosmetic.CollectorEssenceIndustry.WOOD_PRESS_ITEM.get())),
                VanillaTypes.ITEM_STACK, Component.translatable("jei.mdkcosmetic.admin_quick_structures"));
        for (var recipe : CollectorMeteorRecipes.recipes()) {
            if (recipe.output().getItem() instanceof BlockItem && !entries.containsKey(recipe.output().getItem()))
                registration.addIngredientInfo(recipe.output().copy(), VanillaTypes.ITEM_STACK,
                        Component.translatable("jei.mdkcosmetic.mechanism_panels"));
        }
    }
}
