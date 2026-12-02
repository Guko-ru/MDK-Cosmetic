package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

/** Preserves recipe identifiers and the native ingredient predicate across the recipe display transition. */
final class NativeRecipes {
    private NativeRecipes() {}

    static ResourceKey<Recipe<?>> key(ResourceLocation id) {
        return ResourceKey.create(Registries.RECIPE, id);
    }

    @SuppressWarnings("unchecked")
    static <I extends RecipeInput, T extends Recipe<I>> List<RecipeHolder<T>> recipes(ServerLevel level, RecipeType<T> type) {
        var recipes = new ArrayList<RecipeHolder<T>>();
        for (var entry : level.getServer().getRecipeManager().getRecipes()) {
            if (entry.value().getType() == type) recipes.add((RecipeHolder<T>) entry);
        }
        return recipes;
    }

    static List<ItemStack> examples(Ingredient ingredient) {
        return ingredient.items().stream().map(ItemStack::new).toList();
    }

    static ItemStack output(Recipe<?> recipe, ServerLevel level) {
        var context = SlotDisplayContext.fromLevel(level);
        return recipe.display().stream().flatMap(display -> display.result().resolveForStacks(context).stream())
                .filter(stack -> !stack.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
    }
}
