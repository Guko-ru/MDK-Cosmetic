package com.mdk.cosmetic;



import java.util.ArrayList;

import java.util.Arrays;

import java.util.HashMap;

import java.util.LinkedHashMap;

import java.util.List;

import java.util.Map;

import java.util.function.Predicate;

import net.minecraft.nbt.Tag;

import net.minecraft.resources.Identifier;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.crafting.CraftingInput;

import net.minecraft.world.item.crafting.CraftingRecipe;

import net.minecraft.world.item.crafting.RecipeType;

import net.minecraft.world.item.crafting.ShapedRecipe;

import net.minecraft.world.item.crafting.ShapelessRecipe;



/** Fixed-output recipes that the memory can construct without a player-provided grid. */

final class CollectorAutocraftRecipe {

    private record Cell(Predicate<ItemStack> accepts, ItemStack example) {}

    record Plan(Map<Integer,Integer> inputs, List<ItemStack> grid, List<ItemStack> products, List<ItemStack> missing) {}



    private static final String METEOR_PATH = "meteor_autocraft/";

    private final Identifier id;

    private final ItemStack output;

    private final CraftingRecipe vanilla;

    private final List<Cell> cells;

    private final int width, height;



    private CollectorAutocraftRecipe(Identifier id, ItemStack output, CraftingRecipe vanilla,

            List<Cell> cells, int width, int height) {

        this.id = id;

        this.output = output;

        this.vanilla = vanilla;

        this.cells = cells;

        this.width = width;

        this.height = height;

    }



    CollectorAutocraft.RecipeEntry entry() { return new CollectorAutocraft.RecipeEntry(id, vanilla == null, output.copy()); }

    int batchSize() { return output.getCount(); }

    private static Identifier meteorId(CollectorMeteorRecipes.Recipe recipe) {

        return CollectorHelpers.id(METEOR_PATH + recipe.id());

    }



    static List<CollectorAutocraft.RecipeEntry> catalog(ServerLevel level) {

        var rows = new ArrayList<CollectorAutocraft.RecipeEntry>();

        for (var holder : NativeRecipes.recipes(level, RecipeType.CRAFTING)) {

            var recipe = of(level, holder.id().identifier(), holder.value());

            if (recipe != null) rows.add(recipe.entry());

        }

        rows.sort(java.util.Comparator

                .comparing((CollectorAutocraft.RecipeEntry r) -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(r.output().getItem()))

                .thenComparing(CollectorAutocraft.RecipeEntry::id));

        for (var recipe : CollectorMeteorRecipes.recipes()) rows.add(meteor(recipe).entry());

        return rows;

    }



    static CollectorAutocraftRecipe resolve(ServerLevel level, Identifier id, boolean meteor) {

        if (meteor) {

            for (var recipe : CollectorMeteorRecipes.recipes()) if (meteorId(recipe).equals(id)) return meteor(recipe);

            return null;

        }

        var holder = level.getServer().getRecipeManager().byKey(NativeRecipes.key(id)).orElse(null);

        return holder != null && holder.value() instanceof CraftingRecipe recipe ? of(level, id, recipe) : null;

    }



    private static CollectorAutocraftRecipe meteor(CollectorMeteorRecipes.Recipe recipe) {

        var cells = recipe.cells().stream().map(cell -> new Cell(cell::accepts, cell.examples().getFirst())).toList();

        return new CollectorAutocraftRecipe(meteorId(recipe), recipe.output(), null, cells, 0, 0);

    }



    private static CollectorAutocraftRecipe of(ServerLevel level, Identifier id, CraftingRecipe recipe) {

        int width, height;

        List<java.util.Optional<net.minecraft.world.item.crafting.Ingredient>> ingredients;

        if (recipe instanceof ShapedRecipe shaped) {

            ingredients = shaped.getIngredients();

            width = shaped.getWidth();

            height = shaped.getHeight();

        } else if (recipe instanceof ShapelessRecipe) {

            ingredients = recipe.placementInfo().ingredients().stream().map(java.util.Optional::of).toList();

            if (ingredients.isEmpty() || ingredients.size() > 9) return null;

            width = Math.min(3, ingredients.size());

            height = (ingredients.size() + width - 1) / width;

        } else return null;

        if (width < 1 || height < 1 || width > 3 || height > 3 || ingredients.size() > width * height

                || recipe.isSpecial() || recipe.placementInfo().isImpossibleToPlace()) return null;

        var output = NativeRecipes.output(recipe, level);

        if (output.isEmpty() || !output.isItemEnabled(level.enabledFeatures())) return null;

        var cells = new ArrayList<Cell>(width * height);

        for (var cell : ingredients) {

            if (cell.isEmpty()) cells.add(null);

            else {

                var ingredient = cell.get();

                var examples = NativeRecipes.examples(ingredient);

                cells.add(new Cell(ingredient::test, examples.isEmpty() ? ItemStack.EMPTY : examples.getFirst()));

            }

        }

        while (cells.size() < width * height) cells.add(null);

        if (cells.stream().allMatch(java.util.Objects::isNull)) return null;

        return new CollectorAutocraftRecipe(id, output, recipe, cells, width, height);

    }



    Plan plan(ServerLevel level, CollectorMemoryCoreBlockEntity core) {

        var stock = new ArrayList<ItemStack>(core.types());

        for (int index = 0; index < core.types(); index++) stock.add(core.view(index).copyWithCount(1));

        var choices = new ArrayList<List<Integer>>(cells.size());

        for (Cell cell : cells) {

            var matching = new ArrayList<Integer>();

            if (cell != null) {

                for (int i = 0; i < stock.size(); i++) if (cell.accepts.test(stock.get(i))) matching.add(i);

                // Preserve customized or damaged equipment if an unused plain item can be used.

                matching.sort(java.util.Comparator.comparing(i -> !stock.get(i).getComponentsPatch().isEmpty()));

            }

            choices.add(matching);

        }

        int[] allocation = new int[cells.size()];

        Arrays.fill(allocation, -1);

        var owners = new HashMap<Integer,List<Integer>>();

        var order = new ArrayList<Integer>();

        for (int i = 0; i < cells.size(); i++) if (cells.get(i) != null) order.add(i);

        order.sort(java.util.Comparator.comparingInt(i -> choices.get(i).size()));



        var missing = new LinkedHashMap<CollectorItemKey,ItemStack>();

        boolean unmatched = false;

        for (int cell : order) {

            if (match(cell, choices, allocation, owners, core, new boolean[cells.size()])) continue;

            unmatched = true;

            var example = cells.get(cell).example;

            if (!example.isEmpty()) {

                var prior = missing.putIfAbsent(CollectorItemKey.of(example), example.copyWithCount(1));

                if (prior != null) prior.grow(1);

            }

        }

        if (unmatched) return new Plan(Map.of(), List.of(), List.of(), missing.values().stream().limit(12).toList());



        var grid = new ArrayList<ItemStack>(cells.size());

        var inputs = new HashMap<Integer,Integer>();

        for (int index : allocation) {

            grid.add(index < 0 ? ItemStack.EMPTY : stock.get(index).copy());

            if (index >= 0) inputs.merge(index, 1, Integer::sum);

        }

        if (vanilla == null) return new Plan(inputs, grid, List.of(PedestalSkills.crafted(output, grid)), List.of());

        var input = CraftingInput.of(width, height, grid);

        if (!vanilla.matches(input, level)) return null;

        var result = vanilla.assemble(input, level.registryAccess());

        if (result.isEmpty() || result.getCount() != batchSize() || !result.isItemEnabled(level.enabledFeatures())) return null;

        var products = new ArrayList<ItemStack>();

        products.add(result);

        products.addAll(vanilla.getRemainingItems(input));

        return new Plan(inputs, grid, products, List.of());

    }



    /** Reassigns flexible cells when their initial choice is also needed by a stricter cell. */

    private static boolean match(int cell, List<List<Integer>> choices, int[] allocation,

            Map<Integer,List<Integer>> owners, CollectorMemoryCoreBlockEntity core, boolean[] visited) {

        if (visited[cell]) return false;

        visited[cell] = true;

        for (int index : choices.get(cell)) {

            var current = owners.computeIfAbsent(index, unused -> new ArrayList<>());

            if (current.size() < core.countAt(index)) {

                allocate(cell, index, allocation, owners);

                return true;

            }

        }

        for (int index : choices.get(cell)) {

            for (int other : List.copyOf(owners.get(index))) {

                if (!match(other, choices, allocation, owners, core, visited)) continue;

                allocate(cell, index, allocation, owners);

                return true;

            }

        }

        return false;

    }



    private static void allocate(int cell, int index, int[] allocation, Map<Integer,List<Integer>> owners) {

        if (allocation[cell] >= 0) owners.get(allocation[cell]).remove(Integer.valueOf(cell));

        allocation[cell] = index;

        owners.get(index).add(cell);

    }

}

