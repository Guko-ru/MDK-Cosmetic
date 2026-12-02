package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorBotanyGuide;
import com.mdk.cosmetic.CollectorEssenceIndustry;
import com.mdk.cosmetic.CollectorEssenceDrops;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorGeology;
import com.mdk.cosmetic.CollectorInteractionGuide;
import com.mdk.cosmetic.CollectorItemProvenance;
import com.mdk.cosmetic.CollectorMechanismInfo;
import com.mdk.cosmetic.CollectorMeteorRecipes;
import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mdk.cosmetic.jei.JeiData;
import com.mdk.cosmetic.jei.MDKJeiPlugin;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.vanilla.IJeiIngredientInfoRecipe;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.slf4j.LoggerFactory;

/** Queries the JEI runtime after its real plugin registration, without replacing any registered guide. */
@JeiPlugin
public final class WikiJeiClientTest implements IModPlugin, LegacyClientContext.Fixture {
    private static volatile IJeiRuntime runtime;

    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("mdkcosmetic_validation", "wiki_jei_probe");
    }

    @Override public void onRuntimeAvailable(IJeiRuntime active) {
        if (Boolean.getBoolean("mdkcosmetic.wikiJeiValidation") || "true".equals(System.getenv("MDK_SKILLS_LAN"))) runtime = active;
    }

    @Override public void onRuntimeUnavailable() { runtime = null; }

    @Override public void runTest(LegacyClientContext context) {
        context.runOnClient(client -> {
            client.options.languageCode = "ru_ru";
            client.getLanguageManager().setSelected("ru_ru");
            client.reloadResourcePacks();
        });
        context.waitFor(client -> client.getOverlay() == null);
        try (var world = context.worldBuilder().create()) {
            context.waitFor(client -> runtime != null);
            context.runOnClient(client -> {
                var active = runtime;
                var botanical = CollectorBotanyGuide.entries();
                var mechanisms = CollectorMechanismInfo.entries();
                var provenance = CollectorItemProvenance.entries();
                var interaction = CollectorInteractionGuide.entries();
                if (botanical.size() != 210 || mechanisms.isEmpty() || provenance.isEmpty()) {
                    throw new AssertionError("Guide inventory is unexpectedly incomplete");
                }

                List<String> missing = new ArrayList<>();
                verify(active, botanical, ItemStack::new, missing);
                verify(active, mechanisms, ItemStack::new, missing);
                verify(active, provenance, item -> item == MDKCosmetic.COLLECTOR_SWORD.get()
                        ? CollectorSwordProgress.create() : new ItemStack(item), missing);
                verify(active, interaction, ItemStack::new, missing);
                var covered = new HashSet<Item>();
                for (var descriptions : List.of(botanical, mechanisms, provenance, interaction)) covered.addAll(descriptions.keySet());
                var registered = BuiltInRegistries.ITEM.stream()
                        .filter(item -> BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(MDKCosmetic.MOD_ID)).toList();
                for (var item : registered) if (!covered.contains(item)) missing.add(BuiltInRegistries.ITEM.getKey(item) + " / no information card");
                var meteorBlocks = CollectorMeteorRecipes.recipes().stream().map(CollectorMeteorRecipes.Recipe::output)
                        .filter(stack -> stack.getItem() instanceof BlockItem && !mechanisms.containsKey(stack.getItem())).toList();
                for (ItemStack output : meteorBlocks) {
                    verify(active, output, List.of(Component.translatable("jei.mdkcosmetic.mechanism_panels")), missing);
                }

                var enchantment = client.level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                        .getHolderOrThrow(CollectorEssenceDrops.COLLECTOR);
                var book = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchantment, 1));
                verify(active, book, CollectorItemProvenance.collectorBook(), missing);
                if (!missing.isEmpty()) {
                    throw new AssertionError("Missing JEI info text for " + missing.size() + " entries: "
                            + missing.stream().limit(12).toList());
                }
                verifyIndustry(active);

                LoggerFactory.getLogger("mdkcosmetic-test").info(
                        "MDK_WIKI_JEI_OK allItems={} botanical={} mechanisms={} meteorFallbacks={} provenance={} interaction={} collectorBook=true locale={}",
                        registered.size(), botanical.size(), mechanisms.size(), meteorBlocks.size(), provenance.size(), interaction.size(),
                        client.getLanguageManager().getSelected());
            });
        }
    }

    static boolean runicRuntimeReady() { return runtime != null; }

    static void verifyGeology42() {
        var active = java.util.Objects.requireNonNull(ExchangeJeiProbe.runtime);
        var geology = active.getRecipeManager().getRecipeType(id("geology_work")).orElseThrow();
        for (var stone : CollectorGeology.Stone.values()) {
            String path = "geology/" + stone.name().toLowerCase(java.util.Locale.ROOT);
            slots(active, geology, path, stone.needsInput() ? List.of(stone.input) : List.of(), stone.output().asItem());
        }
    }

    static void verifyRunicTraining() {
        var active=java.util.Objects.requireNonNull(runtime, "JEI has not published its runtime");
        var manager=active.getRecipeManager();
        var type=manager.getRecipeType(id("runic_training")).orElseThrow();
        verifyRunicTraining(active,type);
    }

    private static <T> void verifyRunicTraining(IJeiRuntime active,RecipeType<T> type) {
        var manager=active.getRecipeManager();
        var category=manager.getRecipeCategory(type);
        var entries=manager.createRecipeLookup(type).get().toList();
        int branches=com.mdk.cosmetic.PedestalSkills.Skill.values().length+com.mdk.cosmetic.CollectorWeaponUpgrades.Branch.values().length;
        require(entries.size()==branches*4+3,"Missing pedestal recipes in JEI");
        var runeCounts=new int[4];
        for(var entry:entries){
            var view=layout(active,type,entry);
            require(view.getSlotViews(RecipeIngredientRole.OUTPUT).size()==1,"Missing trained item in JEI");
            if(category.getRegistryName(entry).getPath().contains("calibration"))continue;
            var inputs=view.getSlotViews(RecipeIngredientRole.INPUT);
            int seen=0;
            for(int rune=1;rune<=4;rune++){
                var item=com.mdk.cosmetic.RunicProgression.rune(rune);
                if(inputs.stream().anyMatch(slot->slot.getItemStacks().anyMatch(stack->stack.is(item)&&stack.getCount()==1))){
                    runeCounts[rune-1]++;seen++;
                }
            }
            require(seen==1,"One rune tier per training recipe");
        }
        for(int count:runeCounts)require(count==branches,"JEI missing a rune band");
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_RUNIC_JEI_OK {} recipes",entries.size());
    }

    static void verifyIndustry(IJeiRuntime active) {
        var recipes = active.getRecipeManager();
        var processing = recipes.getRecipeType(id("essence_processing")).orElseThrow();
        var geology = recipes.getRecipeType(id("geology_work")).orElseThrow();
        var geologyStructures = recipes.getRecipeType(id("geology_structures"), JeiData.Structure.class).orElseThrow();
        var blend = CollectorExtractCatalog.BLENDS.stream()
                .filter(candidate -> candidate.liquid().id().equals("ferrous_nectar")).findFirst().orElseThrow();
        Item blendBucket = CollectorEssenceIndustry.bucket(blend.liquid().id());
        slots(active, processing, "industry/plant_extract/edelweiss", List.of(CollectorExtractCatalog.sourceItem("edelweiss")),
                CollectorEssenceIndustry.bucket("edelweiss"));
        slots(active, processing, "industry/wood_extract/silver_fir", List.of(CollectorExtractCatalog.sourceItem("silver_fir")),
                CollectorEssenceIndustry.bucket("silver_fir"));
        slots(active, processing, "industry/mix/ferrous_nectar",
                List.of(CollectorEssenceIndustry.bucket(blend.first()), CollectorEssenceIndustry.bucket(blend.second())), blendBucket);
        slots(active, processing, "industry/bottle/ferrous_nectar", List.of(blendBucket, Items.GLASS_BOTTLE), blend.potion());
        slots(active, processing, "industry/harden/ferrous_nectar", List.of(blendBucket), CollectorEssenceIndustry.element(blend.solid()));
        slots(active, processing, "industry/refine/ferrous_nectar", List.of(blendBucket), Items.IRON_INGOT);
        slots(active, geology, "geology/cobblestone", List.of(), Items.COBBLESTONE);
        var pressInput = CollectorGeology.compressorInputs().entrySet().iterator().next();
        slots(active, geology, "geology/" + pressInput.getValue(), List.of(pressInput.getKey()),
                CollectorEssenceIndustry.bucket(pressInput.getValue()));

        var industry = recipes.createRecipeLookup(MDKJeiPlugin.INDUSTRY_STRUCTURE).get().toList();
        var earthworks = recipes.createRecipeLookup(geologyStructures).get().toList();
        require(industry.size() == 4 && earthworks.size() == 3, "Missing JEI structure entries");
        structure(active, MDKJeiPlugin.INDUSTRY_STRUCTURE, industry, "industry_extractor_title",
                Map.of(CollectorEssenceIndustry.EXTRACTOR_ITEM.get(), 1, CollectorEssenceIndustry.CASING_ITEM.get(), 97));
        structure(active, MDKJeiPlugin.INDUSTRY_STRUCTURE, industry, "industry_tank_title",
                Map.of(CollectorEssenceIndustry.TANK_ITEM.get(), 6));
        structure(active, MDKJeiPlugin.INDUSTRY_STRUCTURE, industry, "industry_plant_press_title",
                Map.of(CollectorEssenceIndustry.PLANT_PRESS_ITEM.get(), 1, CollectorEssenceIndustry.PLANT_PRESS_CASING_ITEM.get(), 25));
        structure(active, MDKJeiPlugin.INDUSTRY_STRUCTURE, industry, "industry_wood_press_title",
                Map.of(CollectorEssenceIndustry.WOOD_PRESS_ITEM.get(), 1, CollectorEssenceIndustry.WOOD_PRESS_CASING_ITEM.get(), 33));
        structure(active, geologyStructures, earthworks, "geology_structure_crusher",
                Map.of(CollectorGeology.CRUSHER_ITEM.get(), 1, CollectorGeology.CASING_ITEM.get(), 25));
        structure(active, geologyStructures, earthworks, "geology_structure_generator",
                Map.of(CollectorGeology.GENERATOR_ITEM.get(), 1, CollectorGeology.CASING_ITEM.get(), 25));
        structure(active, geologyStructures, earthworks, "geology_structure_compressor",
                Map.of(CollectorGeology.COMPRESSOR_ITEM.get(), 1, CollectorGeology.CASING_ITEM.get(), 25));

        coin(active, "mystery_coin_mint", MDKCosmetic.POWER_ESSENCE.get(), MDKCosmetic.CHARGED_POWER_ESSENCE.get(), 4,
                Map.of(1, "sunamber", 4, "windglass", 10, "ferroseed", 13, "dusk_cinder", 16, "auric_bloom",
                        19, "amber_coal", 22, "spark_resin"));
        coin(active, "purified_coin_mint", MDKCosmetic.CHARGED_POWER_ESSENCE.get(), MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(), 1,
                Map.of(1, "frostglass", 4, "ghost_jade", 10, "lapidary", 13, "diamond_matrix", 19, "abyssal_flux", 22, "netherite_matrix"));
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_INDUSTRY_JEI_OK eight operations, six multiblock layouts, two exact 27-cell mints");
    }

    private static <T> void slots(IJeiRuntime active, RecipeType<T> type, String key, List<Item> required, Item product) {
        slots(active, type, key, required, new ItemStack(product));
    }

    private static <T> void slots(IJeiRuntime active, RecipeType<T> type, String key, List<Item> required, ItemStack product) {
        var focus = active.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.OUTPUT,
                VanillaTypes.ITEM_STACK, product);
        var manager = active.getRecipeManager();
        var category = manager.getRecipeCategory(type);
        var recipe = manager.createRecipeLookup(type).limitFocus(List.of(focus)).get()
                .filter(entry -> id(key).equals(category.getRegistryName(entry))).findFirst().orElseThrow(() -> new AssertionError(key));
        var view = layout(active, type, recipe);
        var inputs = view.getSlotViews(RecipeIngredientRole.INPUT);
        for (Item item : required)
            require(inputs.stream().anyMatch(slot -> slot.getItemStacks().anyMatch(stack -> stack.is(item))),
                    key + " must show " + BuiltInRegistries.ITEM.getKey(item));
        require(!required.isEmpty() || inputs.isEmpty(), key + " should have no input");
        require(view.getSlotViews(RecipeIngredientRole.OUTPUT).stream()
                .anyMatch(slot -> slot.getItemStacks().anyMatch(stack -> ItemStack.isSameItemSameComponents(stack, product))), key + " output");
    }

    private static void structure(IJeiRuntime active, RecipeType<JeiData.Structure> type, List<JeiData.Structure> entries,
                                  String title, Map<Item, Integer> expected) {
        var recipe = entries.stream().filter(entry -> title.equals(entry.titleOverride())).findFirst()
                .orElseThrow(() -> new AssertionError(title));
        var view = layout(active, type, recipe);
        Map<Item, Integer> counts = view.getSlotViews(RecipeIngredientRole.INPUT).stream()
                .map(slot -> slot.getItemStacks().findFirst().orElseThrow())
                .collect(Collectors.toMap(ItemStack::getItem, ItemStack::getCount));
        long distinctPositions = recipe.cells().stream().map(cell -> new net.minecraft.core.BlockPos(cell.x(), cell.y(), cell.z()))
                .distinct().count();
        require(counts.equals(expected) && distinctPositions == expected.values().stream().mapToInt(Integer::intValue).sum(), title);
    }

    private static void coin(IJeiRuntime active, String key, Item base, Item product, int amount, Map<Integer, String> elements) {
        var type = MDKJeiPlugin.METEOR;
        var recipe = active.getRecipeManager().createRecipeLookup(type).get().filter(value -> value.id().equals(key))
                .findFirst().orElseThrow(() -> new AssertionError(key));
        var view = layout(active, type, recipe);
        var input = view.getSlotViews(RecipeIngredientRole.INPUT);
        require(input.size() == 27 && !recipe.swapCenters(), key + " must show three fixed panels");
        for (int slot = 0; slot < input.size(); slot++) {
            var stack = input.get(slot).getItemStacks().toList();
            Item expected = elements.containsKey(slot) ? CollectorEssenceIndustry.element(elements.get(slot)) : base;
            require(stack.size() == 1 && stack.getFirst().is(expected), key + " input at panel index " + slot);
        }
        var output = view.getSlotViews(RecipeIngredientRole.OUTPUT).getFirst().getItemStacks().toList();
        require(output.size() == 1 && output.getFirst().is(product) && output.getFirst().getCount() == amount, key + " output");
    }

    private static <T> IRecipeSlotsView layout(IJeiRuntime active, RecipeType<T> type, T recipe) {
        var manager = active.getRecipeManager();
        return manager.createRecipeLayoutDrawable(manager.getRecipeCategory(type), recipe,
                active.getJeiHelpers().getFocusFactory().getEmptyFocusGroup()).orElseThrow().getRecipeSlotsView();
    }

    private static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, name); }

    private static void require(boolean expected, String issue) {
        if (!expected) throw new AssertionError(issue);
    }

    private static void verify(IJeiRuntime active, Map<Item, List<Component>> entries,
                               Function<Item, ItemStack> stacks, List<String> missing) {
        entries.forEach((item, lines) -> verify(active, stacks.apply(item), lines, missing));
    }

    private static void verify(IJeiRuntime active, ItemStack stack, List<Component> lines, List<String> missing) {
        var focus = active.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, stack);
        String shown = active.getRecipeManager().createRecipeLookup(RecipeTypes.INFORMATION).limitFocus(List.of(focus))
                .get().map(IJeiIngredientInfoRecipe::getDescription).flatMap(List::stream)
                .map(FormattedText::getString).collect(Collectors.joining(" "));
        String normalized = normalize(shown);
        for (Component line : lines) {
            if (line.getContents() instanceof TranslatableContents translation
                    && !Language.getInstance().has(translation.getKey())) {
                missing.add(BuiltInRegistries.ITEM.getKey(stack.getItem()) + " / untranslated " + translation.getKey());
                return;
            }
            String text = line.getString();
            if (!normalized.contains(normalize(text))) {
                missing.add(BuiltInRegistries.ITEM.getKey(stack.getItem()) + " / " + text);
                return;
            }
        }
    }

    private static String normalize(String text) { return text.replaceAll("[\\s\\p{Z}]+", " ").trim(); }
}
