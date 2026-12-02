package com.mdk.cosmetic.jei;

import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

@JeiPlugin
public final class CollectorGeologyJei implements IModPlugin {
    record Work(String id, List<ItemStack> input, ItemStack output, ItemStack bonus, int chance, int tier) {}
    private static final RecipeType<Work> WORK = RecipeType.create(MDKCosmetic.MOD_ID, "geology_work", Work.class);
    private static final RecipeType<JeiData.Structure> STRUCTURES =
            RecipeType.create(MDKCosmetic.MOD_ID, "geology_structures", JeiData.Structure.class);

    @Override public ResourceLocation getPluginUid() { return id("geology_jei"); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        var generator = new ItemStack(CollectorGeology.GENERATOR_ITEM.get());
        registration.addRecipeCategories(new MDKJeiPlugin.StructureCategory(STRUCTURES, "geology_structure_title", generator, gui),
                new Category(gui.createDrawableIngredient(VanillaTypes.ITEM_STACK, generator)));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(CollectorGeology.GENERATOR_ITEM.get(), STRUCTURES, WORK);
        registration.addRecipeCatalyst(CollectorGeology.COMPRESSOR_ITEM.get(), STRUCTURES, WORK);
        registration.addRecipeCatalyst(CollectorGeology.CRUSHER_ITEM.get(), STRUCTURES);
        registration.addRecipeCatalyst(CollectorGeology.CASING_ITEM.get(), STRUCTURES);
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(STRUCTURES, List.of(structure(false), structure(true), JeiData.crusher()));
        registration.addRecipes(WORK, processing());
    }

    private static JeiData.Structure structure(boolean compressor) { return JeiData.geology(compressor); }

    private static List<Work> processing() {
        var entries = new ArrayList<Work>();
        for (var stone : CollectorGeology.Stone.values()) {
            var input = stone.needsInput() ? List.of(new ItemStack(stone.input)) : List.<ItemStack>of();
            entries.add(new Work(stone.name().toLowerCase(java.util.Locale.ROOT), input, new ItemStack(stone.output()),
                    new ItemStack(stone.bonus()), stone.bonusChance(), stone.tier));
        }
        var compression = new TreeMap<String, List<ItemStack>>();
        CollectorGeology.compressorInputs().forEach((input, output) ->
                compression.computeIfAbsent(output, key -> new ArrayList<>()).add(new ItemStack(input)));
        compression.forEach((liquid, input) -> entries.add(new Work(liquid, input,
                new ItemStack(CollectorEssenceIndustry.bucket(liquid)), ItemStack.EMPTY, 0, 0)));
        return List.copyOf(entries);
    }

    private static Component label(String key, Object... args) { return CollectorGeology.label("jei." + key, args); }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, path); }

    private record Category(IDrawable icon) implements IRecipeCategory<Work> {
        @Override public RecipeType<Work> getRecipeType() { return WORK; }
        @Override public Component getTitle() { return label("title"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 168; }
        @Override public int getHeight() { return 83; }
        @Override public ResourceLocation getRegistryName(Work recipe) { return id("geology/" + recipe.id()); }

        @Override public void setRecipe(IRecipeLayoutBuilder view, Work recipe, IFocusGroup focuses) {
            if (!recipe.input().isEmpty()) view.addSlot(RecipeIngredientRole.INPUT, 27, 31).addItemStacks(recipe.input());
            view.addSlot(RecipeIngredientRole.OUTPUT, 99, 31).addItemStack(recipe.output());
            if (!recipe.bonus().isEmpty()) view.addSlot(RecipeIngredientRole.OUTPUT, 134, 31).addItemStack(recipe.bonus());
        }

        @Override public void draw(Work recipe, IRecipeSlotsView view, GuiGraphics g, double mx, double my) {
            var font = Minecraft.getInstance().font;
            g.fillGradient(1, 1, 167, 82, 0xFF252036, 0xFF121620);
            g.submitOutline(1, 1, 166, 81, 0xFF695980);
            g.drawCenteredString(font, recipe.tier() == 0 ? label("press") : label("unlocked", recipe.tier()), 84, 12, 0xFFEEE2FF);
            g.drawCenteredString(font, "→", 73, 35, 0xFFCFA5F4);
            g.submitOutline(97, 29, 20, 20, 0xFF71568B);
            if (!recipe.input().isEmpty()) g.submitOutline(25, 29, 20, 20, 0xFF71568B);
            if (recipe.chance() > 0) {
                g.submitOutline(132, 29, 20, 20, 0xFF96724D);
                g.drawCenteredString(font, recipe.chance() + "%", 142, 55, 0xFFFFC17B);
            }
            if (recipe.tier() == 0) g.drawCenteredString(font, label("volume", 250), 84, 63, 0xFFD5ADD9);
            else if (recipe.input().isEmpty()) g.drawCenteredString(font, label("guaranteed"), 84, 63, 0xFFD5ADD9);
        }
    }
}
