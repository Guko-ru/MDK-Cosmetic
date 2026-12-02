package com.mdk.cosmetic.jei;

import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.OreCrushing;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

@JeiPlugin
public final class OreCrushingJei implements IModPlugin {
    public record Recipe(Item input, Item typicalOutput) {}
    public static final RecipeType<Recipe> TYPE = RecipeType.create(MDKCosmetic.MOD_ID, "ore_crushing", Recipe.class);

    @Override public ResourceLocation getPluginUid() { return ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "ore_crushing"); }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(CollectorGeology.CRUSHER_ITEM.get(), TYPE);
    }
    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var icon = registration.getJeiHelpers().getGuiHelper().createDrawableIngredient(VanillaTypes.ITEM_STACK,
                new ItemStack(CollectorGeology.CRUSHER_ITEM.get()));
        registration.addRecipeCategories(new Category(icon));
    }

    private static Item typicalOutput(Item item) {
        var id = BuiltInRegistries.ITEM.getKey(item);
        if (id.getNamespace().equals(MDKCosmetic.MOD_ID)) {
            for (var ore : CollectorGeology.Ore.values()) if (ore.block().asItem() == item) return ore.raw();
            if (id.getPath().startsWith("collector_ore_")) return MDKCosmetic.POWER_ESSENCE.get();
        }
        if (id.getNamespace().equals("minecraft")) return switch (id.getPath().replace("deepslate_", "")) {
            case "coal_ore" -> Items.COAL;
            case "iron_ore" -> Items.RAW_IRON;
            case "gold_ore" -> Items.RAW_GOLD;
            case "copper_ore" -> Items.RAW_COPPER;
            case "lapis_ore" -> Items.LAPIS_LAZULI;
            case "redstone_ore" -> Items.REDSTONE;
            case "emerald_ore" -> Items.EMERALD;
            case "diamond_ore" -> Items.DIAMOND;
            case "nether_quartz_ore" -> Items.QUARTZ;
            case "nether_gold_ore" -> Items.GOLD_NUGGET;
            case "ancient_debris" -> Items.ANCIENT_DEBRIS;
            default -> Items.AIR;
        };
        if (id.getNamespace().equals("create") && (id.getPath().equals("zinc_ore") || id.getPath().equals("deepslate_zinc_ore")))
            return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create", "raw_zinc")).map(net.minecraft.core.Holder::value).orElse(null);
        // Ore-tagged third-party blocks may use weighted, conditional or multi-product loot.
        return Items.AIR;
    }
    @Override public void registerRecipes(IRecipeRegistration registration) {
        var entries = new ArrayList<Recipe>();
        for (var item : BuiltInRegistries.ITEM) if (OreCrushing.accepts(item.getDefaultInstance()))
            entries.add(new Recipe(item, typicalOutput(item)));
        registration.addRecipes(TYPE, List.copyOf(entries));
    }

    private record Category(IDrawable icon) implements IRecipeCategory<Recipe> {
        @Override public RecipeType<Recipe> getRecipeType() { return TYPE; }
        @Override public IDrawable getIcon() { return icon; }
        @Override public Component getTitle() { return CollectorGeology.label("jei.crushing"); }
        @Override public int getWidth() { return 162; }
        @Override public int getHeight() { return 72; }
        @Override public ResourceLocation getRegistryName(Recipe recipe) {
            var id = BuiltInRegistries.ITEM.getKey(recipe.input);
            return ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "crushing/" + id.getNamespace() + "/" + id.getPath());
        }
        @Override public void setRecipe(IRecipeLayoutBuilder layout, Recipe recipe, IFocusGroup focus) {
            layout.addSlot(RecipeIngredientRole.INPUT, 35, 27).addItemStack(recipe.input.getDefaultInstance());
            if (recipe.typicalOutput != Items.AIR) layout.addSlot(RecipeIngredientRole.OUTPUT, 109, 27)
                    .addItemStack(recipe.typicalOutput.getDefaultInstance());
        }
        @Override public void draw(Recipe recipe, IRecipeSlotsView slots, GuiGraphics g, double mx, double my) {
            var font = Minecraft.getInstance().font;
            g.fillGradient(0, 0, 162, 72, 0xFF302B37, 0xFF17151E);
            g.submitOutline(0, 0, 162, 72, 0xFF816D55);
            g.drawCenteredString(font, CollectorGeology.label("jei.fortune"), 81, 8, 0xFFF2CB84);
            g.submitOutline(32, 24, 22, 22, 0xFF836B4A);
            g.submitOutline(106, 24, 22, 22, 0xFF836B4A);
            g.drawCenteredString(font, "→", 80, 30, 0xFFFFCE8B);
            if (recipe.typicalOutput == Items.AIR) g.drawCenteredString(font, "?", 117, 31, 0xFFECD8B4);
            g.drawCenteredString(font, CollectorGeology.label(recipe.typicalOutput == Items.AIR
                    ? "jei.dynamic" : "jei.example"), 81, 54, 0xFFCCBDD8);
        }
    }
}
