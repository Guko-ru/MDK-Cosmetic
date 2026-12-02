package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorEssenceDrops;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorFarm;
import com.mdk.cosmetic.CollectorMeteorRecipes;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_industry_validation")
@PrefixGameTestTemplate(false)
public final class EarlyCollectorProgressGameTests {
    @GameTest(template = "empty")
    public static void farmPartsUseTheOrdinaryWorkbench(GameTestHelper helper) {
        var shard = MDKCosmetic.POWER_ESSENCE.get();
        var copper = Items.COPPER_INGOT;
        var planks = Items.SPRUCE_PLANKS;
        var logs = Items.BIRCH_LOG;
        var redstone = Items.REDSTONE;
        craft(helper, "collector_farm_casing", 8, copper, planks, copper, planks, shard, planks, copper, planks, copper);
        craft(helper, "collector_crop_farm", 1, planks, Items.IRON_HOE, planks, copper, Items.COMPOSTER, copper, redstone, shard, redstone);
        craft(helper, "collector_tree_farm", 1, logs, Items.IRON_AXE, logs, copper, Items.PISTON, copper, redstone, shard, redstone);
        helper.assertTrue(CollectorMeteorRecipes.recipes().stream().noneMatch(recipe -> recipe.output().is(CollectorFarm.CASING.get().asItem())
                        || recipe.output().is(CollectorFarm.CROP.get().asItem()) || recipe.output().is(CollectorFarm.TREE.get().asItem())),
                "Farm parts must not remain in the meteor catalogue");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void firstMeteorBlockUsesObsidianAndEightDifferentEssences(GameTestHelper helper) {
        var level = helper.getLevel();
        var id = ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "collector_meteor_block");
        var slots = new ArrayList<ItemStack>();
        for (String element : List.of("hemalite", "zephyrite", "emberstone", "sunamber", "obsidian",
                "windglass", "mirestone", "tidepearl", "dune_glass")) {
            slots.add(new ItemStack(element.equals("obsidian") ? Items.OBSIDIAN : CollectorEssenceIndustry.element(element)));
        }
        var input = CraftingInput.of(3, 3, slots);
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level, id).orElseThrow();
        var result = recipe.value().assemble(input, level.registryAccess());
        helper.assertTrue(recipe.id().equals(id) && result.is(MDKCosmetic.COLLECTOR_METEOR_BLOCK_ITEM.get())
                && result.getCount() == 1, "The ordinary workbench must yield one usable meteor block");

        slots.set(8, slots.getFirst().copy());
        helper.assertTrue(!recipe.value().matches(CraftingInput.of(3, 3, slots), level), "Duplicate essence must fail");
        slots.set(8, new ItemStack(CollectorEssenceIndustry.element("dune_glass")));
        slots.set(4, new ItemStack(Items.CRYING_OBSIDIAN));
        helper.assertTrue(!recipe.value().matches(CraftingInput.of(3, 3, slots), level), "Center must be regular obsidian");
        helper.succeed();
    }

    private static void craft(GameTestHelper helper, String recipeId, int count, ItemLike... ingredients) {
        var level = helper.getLevel();
        var slots = List.of(ingredients).stream().map(ItemStack::new).toList();
        var input = CraftingInput.of(3, 3, slots);
        var id = ResourceLocation.fromNamespaceAndPath("mdkcosmetic", recipeId);
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level, id).orElseThrow();
        var result = recipe.value().assemble(input, level.registryAccess());
        helper.assertTrue(recipe.id().equals(id) && result.getCount() == count, "Wrong workbench result for " + id);
    }

    @GameTest(template = "empty")
    public static void undergroundLootDispensesCollectorBooks(GameTestHelper helper) {
        var level = helper.getLevel();
        var books = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(CollectorEssenceDrops.COLLECTOR);
        var params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(helper.absolutePos(BlockPos.ZERO)))
                .create(LootContextParamSets.CHEST);
        var rates = Map.of("simple_dungeon", 8, "abandoned_mineshaft", 8, "stronghold_library", 12,
                "trial_chambers/reward", 10, "ancient_city", 20);
        for (var source : rates.entrySet()) {
            var key = ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.withDefaultNamespace("chests/" + source.getKey()));
            var table = level.getServer().reloadableRegistries().getLootTable(key);
            int hits = 0;
            for (int seed = 1; seed <= 800; seed++) {
                if (table.getRandomItems(params, 891761L * seed).stream().anyMatch(stack -> stack.is(Items.ENCHANTED_BOOK)
                        && stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).getLevel(books) == 1)) hits++;
            }
            helper.assertTrue(Math.abs(hits - source.getValue() * 8) < 36,
                    "Unexpected frequency of Collector I books in " + source.getKey() + ": " + hits + " of 800");
        }
        helper.succeed();
    }
}
