package com.mdk.cosmetic.jei;

import com.mdk.cosmetic.CollectorBotanyGuide;
import com.mdk.cosmetic.MDKCosmetic;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public final class CollectorBotanyJei implements IModPlugin {
    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "botany_sources");
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        CollectorBotanyGuide.entries().forEach((item, text) -> registration.addIngredientInfo(
                new ItemStack(item), VanillaTypes.ITEM_STACK, text.toArray(Component[]::new)));
    }
}
