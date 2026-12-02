package com.mdk.cosmetic.jei;

import com.mdk.cosmetic.CollectorBotany;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.level.ItemLike;

@JeiPlugin
public final class CollectorIndustryJei implements IModPlugin {
    record Part(ItemStack item, int volume) {}
    record Entry(String key, String operation, List<Part> input, Part output, Component effect) {}
    private static final RecipeType<Entry> TYPE = RecipeType.create(MDKCosmetic.MOD_ID, "essence_processing", Entry.class);

    @Override public ResourceLocation getPluginUid() { return id("industry_jei"); }
    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new Category(gui.createDrawableIngredient(VanillaTypes.ITEM_STACK,
                new ItemStack(CollectorEssenceIndustry.EXTRACTOR_ITEM.get()))));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(CollectorEssenceIndustry.EXTRACTOR_ITEM.get()), TYPE);
        registration.addRecipeCatalyst(new ItemStack(CollectorEssenceIndustry.PLANT_PRESS_ITEM.get()), TYPE);
        registration.addRecipeCatalyst(new ItemStack(CollectorEssenceIndustry.WOOD_PRESS_ITEM.get()), TYPE);
    }
    @Override public void registerRecipes(IRecipeRegistration registration) {
        var entries = new ArrayList<Entry>();
        CollectorBotany.extractionSources().forEach((key, item) -> entries.add(new Entry(key,
                CollectorExtractCatalog.botanical(key) ? "plant_extract" : "wood_extract",
                List.of(item(item)), liquid(key, CollectorExtractCatalog.YIELD), null)));
        for (var blend : CollectorExtractCatalog.BLENDS) {
            String key = blend.liquid().id();
            var input = List.of(liquid(blend.first(), CollectorExtractCatalog.MIX_INPUT),
                    liquid(blend.second(), CollectorExtractCatalog.MIX_INPUT));
            entries.add(new Entry(key, "mix", input, liquid(key, CollectorExtractCatalog.MIX_OUTPUT), null));
            var effect = Component.translatable("industry.mdkcosmetic.effect",
                    blend.effect().value().getDisplayName(), blend.seconds());
            entries.add(new Entry(key, "bottle", List.of(liquid(key, CollectorExtractCatalog.BOTTLE_COST),
                    item(Items.GLASS_BOTTLE)), new Part(blend.potion(), 0), effect));
            entries.add(new Entry(key, "harden", List.of(liquid(key, CollectorExtractCatalog.SOLID_COST)),
                    item(CollectorEssenceIndustry.element(blend.solid())), null));
            var refined = CollectorExtractCatalog.refinedItem(blend.solid());
            if (refined != Items.AIR) entries.add(new Entry(key, "refine", List.of(liquid(key, CollectorExtractCatalog.SOLID_COST)),
                    item(refined), null));
        }
        registration.addRecipes(TYPE, entries);
    }
    private static Part liquid(String id, int volume) { return new Part(new ItemStack(CollectorEssenceIndustry.bucket(id)), volume); }
    private static Part item(ItemLike item) { return new Part(new ItemStack(item), 0); }
    private static Component tr(String key) { return Component.translatable("industry.mdkcosmetic.jei." + key); }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, path); }

    private record Category(IDrawable icon) implements IRecipeCategory<Entry> {
        @Override public RecipeType<Entry> getRecipeType() { return TYPE; }
        @Override public Component getTitle() { return tr("title"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 164; }
        @Override public int getHeight() { return 92; }
        @Override public ResourceLocation getRegistryName(Entry recipe) {
            return id("industry/" + recipe.operation() + "/" + recipe.key());
        }
        @Override public void setRecipe(IRecipeLayoutBuilder builder, Entry recipe, IFocusGroup focuses) {
            for (int i = 0; i < recipe.input().size(); i++)
                builder.addSlot(RecipeIngredientRole.INPUT, 17 + i * 40, 35).addItemStack(recipe.input().get(i).item());
            builder.addSlot(RecipeIngredientRole.OUTPUT, 131, 35).addItemStack(recipe.output().item());
        }
        @Override public void draw(Entry recipe, IRecipeSlotsView view, GuiGraphics g, double mx, double my) {
            var font = Minecraft.getInstance().font;
            g.fillGradient(1, 1, 163, 90, 0xFF241934, 0xFF11141F);
            g.submitOutline(1, 1, 162, 89, 0xFF71548F);
            g.drawCenteredString(font, tr(recipe.operation()), 82, 12, 0xFFECDDFE);
            g.drawCenteredString(font, "→", 102, 39, 0xFFCFA1FC);
            for (int i = 0; i < recipe.input().size(); i++) amount(g, recipe.input().get(i), 25 + i * 40);
            amount(g, recipe.output(), 139);
            if (recipe.effect() != null) g.drawCenteredString(font, recipe.effect(), 82, 72, 0xFFECDDFE);
        }
        private static void amount(GuiGraphics g, Part part, int x) {
            g.submitOutline(x - 10, 33, 20, 20, 0xFF70588C);
            if (part.volume() > 0) g.drawCenteredString(Minecraft.getInstance().font,
                    Component.translatable("industry.mdkcosmetic.amount", part.volume()), x, 57, 0xFFD2B9F5);
        }
    }
}
