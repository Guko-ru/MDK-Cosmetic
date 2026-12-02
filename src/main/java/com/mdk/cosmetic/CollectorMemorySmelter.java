package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;




/** Independent furnace channels on one memory core, with a shared throughput upgrade. */

public final class CollectorMemorySmelter {

    public static final int MAX_LEVEL = 10;

    private static final int[] UPGRADE_PRICES = {32, 48, 64, 12, 24, 48, 2, 3, 5};

    private static final RecipeType<Recipe<SingleRecipeInput>> FURNACE_RECIPES = furnaceRecipeType();



    public record Price(Item currency, int count) {}

    public record AutoResult(int produced, String status, List<ItemStack> missing) {}

    private static final class AutoFurnace {

        ResourceLocation recipe;

        ResourceLocation ingredient;

        ItemStack input = ItemStack.EMPTY;

        ItemStack output = ItemStack.EMPTY;

        int progress;

        long retryAt;

        AutoResult state = status("idle");

    }



    private static final class Furnace {

        ItemStack input = ItemStack.EMPTY;

        ItemStack output = ItemStack.EMPTY;

        int progress;

    }



    private final CollectorMemoryCoreBlockEntity core;

    private final Map<Integer, Furnace> furnaces = new HashMap<>();

    private final Map<Integer, AutoFurnace> automatic = new HashMap<>();

    private final RecipeManager.CachedCheck<SingleRecipeInput, Recipe<SingleRecipeInput>> recipes

            = RecipeManager.createCheck(FURNACE_RECIPES);

    private int count = 1;

    private int level = 1;

    private ItemStack legacyFuel = ItemStack.EMPTY;



    CollectorMemorySmelter(CollectorMemoryCoreBlockEntity core) {

        this.core = core;

    }



    public int count() { return count; }

    public int level() { return level; }

    public int ticksPerItem() { return CollectorMemoryCoreBlockEntity.SMELT_TICKS - 5 * (level - 1); }

    public boolean canExpand() { return count < Integer.MAX_VALUE; }



    public static Price furnacePrice(int currentCount) {

        return currentCount <= CollectorGameSettings.integer("economy.smelter_standard_furnaces")

                ? new Price(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), CollectorGameSettings.integer("economy.smelter_furnace_coin_price"))

                : new Price(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(), CollectorGameSettings.integer("economy.smelter_furnace_purified_price"));

    }



    public static Price levelPrice(int currentLevel) {

        if (currentLevel < 1 || currentLevel >= MAX_LEVEL) return null;

        Item currency = currentLevel <= 3 ? MDKCosmetic.POWER_ESSENCE.get()

                : currentLevel <= 6 ? MDKCosmetic.CHARGED_POWER_ESSENCE.get() : MDKCosmetic.PURIFIED_COLLECTOR_COIN.get();

        return new Price(currency, CollectorGameSettings.scaled("economy.smelter_upgrade_multiplier",UPGRADE_PRICES[currentLevel - 1]));

    }



    void addFurnace() {

        count++;

        core.smelterChanged();

    }



    void increaseLevel() {

        level++;

        core.smelterChanged();

    }



    public int progress(int index) {

        Furnace furnace = furnaces.get(index);

        return furnace == null ? 0 : furnace.progress;

    }



    public boolean autoLocked(int index) { return automatic.containsKey(index); }



    public boolean canStartAutomatic(int index) {

        if (index < 0 || index >= count) return false;

        var manual = furnaces.get(index);

        return manual == null || manual.input.isEmpty() && manual.output.isEmpty();

    }



    public void lockAutomatic(int index) {

        if (canStartAutomatic(index)) automatic.computeIfAbsent(index, unused -> new AutoFurnace());

    }



    public void releaseAutomatic(int index) { automatic.remove(index); }



    int visibleProgress(int index) {

        var channel = automatic.get(index);

        return channel == null ? progress(index) : channel.progress;

    }



    ItemStack visibleStack(int index, boolean output) {

        var channel = automatic.get(index);

        if (channel == null) return stack(index, output);

        return output ? channel.output : channel.input;

    }



    void legacyProgress(int value) {

        if (!stack(0, false).isEmpty()) {

            furnaces.get(0).progress = Math.clamp(value, 0, ticksPerItem());

            core.smelterChanged();

        }

    }



    ItemStack legacyFuel() { return legacyFuel; }



    void setLegacyFuel(ItemStack value) {

        legacyFuel = value;

        core.smelterChanged();

    }



    public ItemStack stack(int index, boolean output) {

        Furnace furnace = furnaces.get(index);

        if (furnace == null) return ItemStack.EMPTY;

        return output ? furnace.output : furnace.input;

    }



    void setStack(int index, boolean output, ItemStack value) {

        if (index < 0 || index >= count || autoLocked(index)) return;

        Furnace furnace = furnaces.get(index);

        if (furnace == null) {

            if (value.isEmpty()) return;

            furnace = new Furnace();

            furnaces.put(index, furnace);

        }

        if (output) furnace.output = value;

        else {

            if (value.isEmpty() || !ItemStack.isSameItemSameComponents(furnace.input, value)) furnace.progress = 0;

            furnace.input = value;

        }

        if (furnace.input.isEmpty() && furnace.output.isEmpty()) furnaces.remove(index);

        core.smelterChanged();

    }



    boolean accepts(ItemStack stack, Level level) {

        if (stack.isEmpty()) return false;

        if (level instanceof ServerLevel server) return recipes.getRecipeFor(new SingleRecipeInput(stack), server).isPresent();

        return level.recipeAccess().propertySet(net.minecraft.world.item.crafting.RecipePropertySet.FURNACE_INPUT).test(stack);

    }



    /** Preserve the furnace input contract while accepting custom implementations of the same recipe type. */

    @SuppressWarnings("unchecked")

    private static RecipeType<Recipe<SingleRecipeInput>> furnaceRecipeType() {

        return (RecipeType<Recipe<SingleRecipeInput>>) (RecipeType<?>) RecipeType.SMELTING;

    }



    @SuppressWarnings("unchecked")

    public static Recipe<SingleRecipeInput> smeltingRecipe(ServerLevel world, ResourceLocation id) {

        var found = world.getServer().getRecipeManager().byKey(NativeRecipes.key(id)).orElse(null);

        return found != null && found.value().getType() == FURNACE_RECIPES

                ? (Recipe<SingleRecipeInput>) found.value() : null;

    }



    public static List<RecipeHolder<Recipe<SingleRecipeInput>>> smeltingCatalog(ServerLevel world) {

        return NativeRecipes.recipes(world, FURNACE_RECIPES);

    }



    private static AutoResult status(String status) { return new AutoResult(0,status,List.of()); }



    public AutoResult autoSmelt(ServerLevel world, int index, ResourceLocation recipeId, int remaining) {

        return autoSmelt(world,index,recipeId,remaining,null);

    }



    public AutoResult autoSmelt(ServerLevel world, int index, ResourceLocation recipeId, int remaining, ResourceLocation ingredientId) {

        if (!canStartAutomatic(index)) return status("furnace_busy");

        lockAutomatic(index);

        var furnace = automatic.get(index);

        if (!recipeId.equals(furnace.recipe) || !Objects.equals(ingredientId,furnace.ingredient)) {

            furnace.recipe = recipeId;

            furnace.ingredient = ingredientId;

            furnace.input = ItemStack.EMPTY;

            furnace.output = ItemStack.EMPTY;

            furnace.progress = 0;

            furnace.retryAt = 0;

            furnace.state = status("idle");

        }

        long time = world.getGameTime();

        if (furnace.retryAt > time) return furnace.state;

        var recipe = smeltingRecipe(world,recipeId);

        if (recipe == null) return wait(furnace,time,status("invalid"));

        Item selected = ingredientId == null ? null : BuiltInRegistries.ITEM.getOptional(ingredientId).orElse(null);

        if (ingredientId != null && selected == null) return wait(furnace,time,status("invalid"));

        var ingredients = recipe.placementInfo().ingredients();

        Ingredient ingredient = ingredients.size() == 1 ? ingredients.getFirst() : null;

        if (furnace.input.isEmpty()) {

            furnace.input = findInput(world,recipe,ingredient,selected);

            if (furnace.input.isEmpty()) return wait(furnace,time,missing(ingredient,selected));

        }

        if (furnace.progress < ticksPerItem()) furnace.progress++;

        if (furnace.progress < ticksPerItem()) return status("working");



        var input = new SingleRecipeInput(furnace.input);

        int source = core.automationIndex(furnace.input);

        if (source < 0 || !recipe.matches(input,world)) {

            furnace.input = ItemStack.EMPTY;

            furnace.progress = 0;

            return wait(furnace,time,missing(ingredient,selected));

        }

        var products = new ArrayList<ItemStack>();

        ItemStack output = recipe.assemble(input,world.registryAccess());

        int size = output.getCount();

        if (output.isEmpty() || !output.isItemEnabled(world.enabledFeatures()) || remaining > 0 && remaining % size != 0)

            return wait(furnace,time,status("invalid"));

        products.add(output);

        ItemStack remainder = furnace.input.copyWithCount(1).getCraftingRemainder();

        if (!remainder.isEmpty()) products.add(remainder);

        if (!core.craftStored(Map.of(source,1),products)) return wait(furnace,time,status("no_space"));

        furnace.output = output.copy();

        furnace.input = ItemStack.EMPTY;

        furnace.progress = 0;

        furnace.retryAt = 0;

        return new AutoResult(size,"working",List.of());

    }



    private AutoResult wait(AutoFurnace furnace, long time, AutoResult result) {

        furnace.state = result;

        furnace.retryAt = time + 8;

        return result;

    }



    private static AutoResult missing(Ingredient ingredient, Item selected) {

        if (ingredient != null) {

            for (var exemplar : NativeRecipes.examples(ingredient)) {

                if (selected == null || exemplar.is(selected))

                    return new AutoResult(0,"waiting",List.of(exemplar.copyWithCount(1)));

            }

        }

        return new AutoResult(0,"waiting",selected == null ? List.of() : List.of(new ItemStack(selected)));

    }



    private ItemStack findInput(ServerLevel world, Recipe<SingleRecipeInput> recipe, Ingredient ingredient, Item selected) {

        if (ingredient != null) {

            for (var exemplar : NativeRecipes.examples(ingredient)) {

                if ((selected != null && !exemplar.is(selected)) || core.automationIndex(exemplar) < 0) continue;

                var stack = exemplar.copyWithCount(1);

                if (recipe.matches(new SingleRecipeInput(stack),world)) return stack;

            }

        }

        for (int entry = 0; entry < core.types(); entry++) {

            var stack = core.view(entry);

            if (stack.isEmpty() || selected != null && !stack.is(selected)) continue;

            var single = stack.copyWithCount(1);

            if (recipe.matches(new SingleRecipeInput(single),world)) return single;

        }

        return ItemStack.EMPTY;

    }



    boolean untouched() {

        return count == 1 && level == 1 && legacyFuel.isEmpty()

                && stack(0, false).isEmpty() && stack(0, true).isEmpty();

    }



    void migrateLegacyFuel() {

        if (legacyFuel.isEmpty()) return;

        int accepted = core.deposit(legacyFuel);

        if (accepted > 0) {

            legacyFuel.shrink(accepted);

            if (legacyFuel.isEmpty()) legacyFuel = ItemStack.EMPTY;

            core.smelterChanged();

        }

    }



    boolean hasInput() {

        for (Furnace furnace : furnaces.values()) if (!furnace.input.isEmpty()) return true;

        return false;

    }



    void tick(Level level) {

        if (!(level instanceof ServerLevel world)) return;

        int duration = ticksPerItem();

        boolean changed = false;

        var cursor = furnaces.values().iterator();

        while (cursor.hasNext()) {

            Furnace furnace = cursor.next();

            ItemStack result = ItemStack.EMPTY;

            if (!furnace.input.isEmpty()) {

                var input = new SingleRecipeInput(furnace.input);

                var recipe = recipes.getRecipeFor(input, world);

                if (recipe.isPresent()) result = recipe.get().value().assemble(input, world.registryAccess());

            }

            if (result.isEmpty() || result.getCount() > result.getMaxStackSize()

                    || !furnace.output.isEmpty() && (!ItemStack.isSameItemSameComponents(furnace.output, result)

                    || furnace.output.getCount() + result.getCount() > furnace.output.getMaxStackSize())) {

                if (furnace.progress != 0) {

                    furnace.progress = 0;

                    changed = true;

                }

                if (furnace.input.isEmpty() && furnace.output.isEmpty()) cursor.remove();

                continue;

            }

            changed = true;

            if (++furnace.progress < duration) continue;

            furnace.progress = 0;

            furnace.input.shrink(1);

            if (furnace.input.isEmpty()) furnace.input = ItemStack.EMPTY;

            if (furnace.output.isEmpty()) furnace.output = result.copy();

            else furnace.output.grow(result.getCount());

        }

        if (changed) core.smelterChanged();

    }



    void save(CompoundTag tag, HolderLookup.Provider provider) {

        var first = NonNullList.of(ItemStack.EMPTY, stack(0, false), legacyFuel, stack(0, true));

        com.mdk.cosmetic.platform.LegacyValues.saveItems(tag, first, provider);

        tag.putInt("Cook", progress(0));

        if (count == 1 && level == 1) return;

        CompoundTag upgrades = new CompoundTag();

        upgrades.putInt("Furnaces", count);

        upgrades.putInt("Level", level);

        ListTag extras = new ListTag();

        furnaces.forEach((index, furnace) -> {

            if (index == 0 || furnace.input.isEmpty() && furnace.output.isEmpty()) return;

            CompoundTag entry = new CompoundTag();

            entry.putInt("Index", index);

            entry.put("Input", com.mdk.cosmetic.platform.StackNbt.save(furnace.input, provider));

            entry.put("Output", com.mdk.cosmetic.platform.StackNbt.save(furnace.output, provider));

            entry.putInt("Progress", furnace.progress);

            extras.add(entry);

        });

        upgrades.put("Channels", extras);

        tag.put("SmelterUpgrades", upgrades);

    }



    void load(CompoundTag tag, HolderLookup.Provider provider) {

        var upgrades = tag.getCompoundOrEmpty("SmelterUpgrades");

        count = Math.max(1, upgrades.getIntOr("Furnaces", 0));

        level = Math.clamp(upgrades.getIntOr("Level", 0), 1, MAX_LEVEL);

        furnaces.clear();

        automatic.clear();



        var first = NonNullList.withSize(3, ItemStack.EMPTY);

        com.mdk.cosmetic.platform.LegacyValues.loadItems(tag, first, provider);

        restore(0, first.get(0), first.get(2), tag.getIntOr("Cook", 0));

        legacyFuel = first.get(1);



        ListTag extras = upgrades.getListOrEmpty("Channels");

        for (int i = 0; i < extras.size(); i++) {

            var entry = extras.getCompoundOrEmpty(i);

            int index = entry.getIntOr("Index", 0);

            if (index <= 0 || index >= count || furnaces.containsKey(index)) continue;

            restore(index, com.mdk.cosmetic.platform.StackNbt.parse(provider, entry.getCompoundOrEmpty("Input")),

                    com.mdk.cosmetic.platform.StackNbt.parse(provider, entry.getCompoundOrEmpty("Output")), entry.getIntOr("Progress", 0));

        }

    }



    private void restore(int index, ItemStack input, ItemStack output, int progress) {

        if (input.isEmpty() && output.isEmpty()) return;

        Furnace furnace = new Furnace();

        furnace.input = input;

        furnace.output = output;

        furnace.progress = input.isEmpty() ? 0 : Math.clamp(progress, 0, ticksPerItem());

        furnaces.put(index, furnace);

    }

}

