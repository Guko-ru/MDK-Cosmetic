package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ItemLike;

/** The matcher and JEI use the same three ordered panels. */
public final class CollectorMeteorRecipes {
    private CollectorMeteorRecipes() {}

    public record Match(String id, ItemStack output) {}

    public record Cell(List<ItemStack> examples) {
        public boolean accepts(ItemStack stack) {
            if (stack.isEmpty()) return false;
            return examples.stream().anyMatch(example -> stack.is(example.getItem())
                    && (!example.has(DataComponents.POTION_CONTENTS)
                        || example.get(DataComponents.POTION_CONTENTS).equals(stack.get(DataComponents.POTION_CONTENTS))));
        }
    }

    public record Recipe(String id, ItemStack output, List<Cell> cells, boolean swapCenters) {
        private boolean matches(List<ItemStack> slots) {
            var centers = new HashSet<>();
            for (int i = 0; i < cells.size(); i++) {
                if (swapCenters && i % 9 == 4) {
                    centers.add(slots.get(i).getItem());
                } else if (!cells.get(i).accepts(slots.get(i))) {
                    return false;
                }
            }
            return !swapCenters || centers.equals(java.util.Set.of(
                    cells.get(4).examples().getFirst().getItem(),
                    cells.get(13).examples().getFirst().getItem(),
                    cells.get(22).examples().getFirst().getItem()));
        }
    }

    public static List<Recipe> recipes() {
        return Catalog.ALL;
    }

    public static Match match(List<ItemStack> slots) {
        if (slots.size() != 27 || slots.stream().anyMatch(ItemStack::isEmpty)) return null;
        for (Recipe recipe : recipes()) {
            if (recipe.matches(slots)) return new Match(recipe.id(), PedestalSkills.crafted(recipe.output(), slots));
        }
        return null;
    }

    private static final class Catalog {
        private static final List<Recipe> ALL = create();

        private static List<Recipe> create() {
            var recipes = new ArrayList<Recipe>();
            Cell eye = item(Items.ENDER_EYE);
            recipes.add(recipe("stable_wayfinder", CollectorDevices.STABLE.get(), true,
                    panel(eye, item(CollectorDevices.X.get())), panel(eye, item(CollectorDevices.Y.get())),
                    panel(eye, item(CollectorDevices.Z.get()))));

            Cell diamond = item(Items.DIAMOND_BLOCK);
            Cell gold = item(Items.GOLD_INGOT);
            Cell shard = item(MDKCosmetic.POWER_ESSENCE.get());
            Cell coin = item(MDKCosmetic.CHARGED_POWER_ESSENCE.get());
            Cell purified = item(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get());
            recipes.add(recipe("mystery_coin_mint", new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(), 4),
                    false, verticalPanel(shard, element("sunamber"), element("windglass"), shard),
                    verticalPanel(shard, element("ferroseed"), element("dusk_cinder"), element("auric_bloom")),
                    verticalPanel(shard, element("amber_coal"), element("spark_resin"), shard)));
            recipes.add(recipe("purified_coin_mint", MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(), false,
                    verticalPanel(coin, element("frostglass"), element("ghost_jade"), coin),
                    verticalPanel(coin, element("lapidary"), element("diamond_matrix"), coin),
                    verticalPanel(coin, element("abyssal_flux"), element("netherite_matrix"), coin)));
            addMechanisms(recipes, purified);
            recipes.add(recipe("collector_multitool",MDKCosmetic.COLLECTOR_PICKAXE.get(),false,panel(coin,item(Items.NETHERITE_SHOVEL)),
                    panel(coin,item(Items.NETHERITE_PICKAXE)),panel(coin,item(Items.NETHERITE_AXE))));
            var goldenApples=panel(item(Items.GOLDEN_APPLE),item(Items.GOLDEN_APPLE));
            recipes.add(recipe("greed_orb",MDKCosmetic.GREED_ORB.get(),false,goldenApples,panel(shard,item(Items.ENCHANTED_GOLDEN_APPLE)),goldenApples));
            recipes.add(recipe("productivity_orb",MDKCosmetic.PRODUCTIVITY_ORB.get(),false,goldenApples,panel(item(Items.DIAMOND),item(Items.ENCHANTED_GOLDEN_APPLE)),goldenApples));
            Cell ingot = item(Items.NETHERITE_INGOT);
            Cell netherite = item(Items.NETHERITE_BLOCK);
            var pedestalSides = panel(item(Items.POLISHED_BLACKSTONE), coin);
            recipes.add(mechanism(CollectorWeaponPedestal.ITEM.get(), 1, pedestalSides,
                    List.of(shard, element("hemalite"), shard, item(Items.CRYING_OBSIDIAN), item(Items.ANVIL),
                            item(Items.CRYING_OBSIDIAN), shard, element("frostglass"), shard), pedestalSides));
            var sacrificeSide = panel(purified, item(Items.CRYING_OBSIDIAN));
            recipes.add(mechanism(CollectorSacrificialFrame.ITEM.get(), 1, sacrificeSide,
                    replace(panel(netherite, item(Items.NETHER_STAR)), 7, element("dusk_cinder")), sacrificeSide));
            Cell iron = item(Items.IRON_BLOCK);
            Cell ocean = item(Items.HEART_OF_THE_SEA);
            Cell apple = item(Items.ENCHANTED_GOLDEN_APPLE);
            Cell soul = item(MDKCosmetic.COLLECTOR_SOUL.get());
            Cell wayfinder = item(CollectorDevices.STABLE.get());
            var swordSide = panel(ingot, item(Items.HEART_OF_THE_SEA));
            var swordRecipe = recipe("sword_t1", MDKCosmetic.COLLECTOR_SWORD.get(), false, swordSide,
                    List.of(shard, item(Items.DIAMOND_BLOCK), shard, coin, item(Items.DIAMOND_SWORD), coin, shard, ingot, shard), swordSide);
            recipes.add(new Recipe(swordRecipe.id(), CollectorSwordProgress.create(), swordRecipe.cells(), false));
            for (EquipmentSlot part : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                var vanilla = switch (part) {
                    case HEAD -> Items.DIAMOND_HELMET;
                    case CHEST -> Items.DIAMOND_CHESTPLATE;
                    case LEGS -> Items.DIAMOND_LEGGINGS;
                    case FEET -> Items.DIAMOND_BOOTS;
                    default -> throw new IllegalArgumentException(part.toString());
                };
                var t1 = CollectorArmorTiers.piece(1, part);
                var t2 = CollectorArmorTiers.piece(2, part);
                var t3 = CollectorArmorTiers.piece(3, part);
                String slot = part.getSerializedName();
                var goldPanel = panel(gold, ocean);
                recipes.add(recipe("t1_" + slot, t1, false, goldPanel,
                        List.of(diamond, diamond, diamond, diamond, item(vanilla), diamond, shard, shard, shard), goldPanel));

                Cell top = switch (part) {
                    case HEAD -> potion(Potions.NIGHT_VISION, Potions.LONG_NIGHT_VISION);
                    case CHEST -> item(Items.ELYTRA);
                    case LEGS -> potion(Potions.SWIFTNESS, Potions.LONG_SWIFTNESS, Potions.STRONG_SWIFTNESS);
                    case FEET -> potion(Potions.LEAPING, Potions.LONG_LEAPING, Potions.STRONG_LEAPING);
                    default -> throw new IllegalArgumentException(part.toString());
                };
                var t2Side = switch (part) {
                    case CHEST -> panel(coin, netherite);
                    case FEET -> panel(coin, item(Items.SLIME_BLOCK));
                    default -> panel(coin, coin);
                };
                Cell surround = part == EquipmentSlot.CHEST ? coin : ingot;
                Cell t2Element = element(switch (part) {
                    case HEAD -> "frostglass";
                    case CHEST -> "hemalite";
                    case LEGS -> "zephyrite";
                    case FEET -> "aurorite";
                    default -> throw new IllegalArgumentException(part.toString());
                });
                recipes.add(recipe("t2_" + slot, t2, false, t2Side,
                        List.of(top, top, top, surround, item(t1), surround, surround, t2Element, surround), t2Side));

                var t3Side = panel(purified, part == EquipmentSlot.CHEST ? netherite : purified);
                var t3Center = switch (part) {
                    case HEAD -> List.of(apple, apple, apple, purified, item(t2), purified, ingot, netherite, ingot);
                    case CHEST -> List.of(item(Items.LIGHTNING_ROD.weathering().unaffected()), item(Items.CLOCK), item(Items.LIGHTNING_ROD.weathering().unaffected()),
                            netherite, item(t2), netherite, purified, purified, purified);
                    default -> List.of(netherite, item(part == EquipmentSlot.LEGS ? Items.RABBIT_FOOT : Items.NETHER_STAR), netherite,
                            diamond, item(t2), diamond, iron, iron, iron);
                };
                Cell t3Element = element(switch (part) {
                    case HEAD -> "emberstone";
                    case CHEST -> "sunamber";
                    case LEGS -> "violet_prism";
                    case FEET -> "windglass";
                    default -> throw new IllegalArgumentException(part.toString());
                });
                recipes.add(recipe("t3_" + slot, t3, false, t3Side, replace(t3Center, 8, t3Element), t3Side));
                recipes.add(recipe("cinder_" + slot, CinderRegistry.item(part), true,
                        verticalPanel(netherite, soul, item(t1), wayfinder), verticalPanel(netherite, soul, item(t2), wayfinder),
                        verticalPanel(netherite, soul, item(t3), wayfinder)));
            }
            return List.copyOf(recipes);
        }
    }

    /** Two material panels flank the working parts. The purified coin powers the middle panel. */
    private static void addMechanisms(List<Recipe> recipes, Cell purified) {
        Cell iron = item(Items.IRON_INGOT);
        Cell copper = item(Items.COPPER_INGOT);
        Cell oak = item(Items.DARK_OAK_PLANKS);
        Cell redstone = item(Items.REDSTONE);
        Cell chain = item(Items.IRON_CHAIN);
        Cell glass = item(Items.TINTED_GLASS);
        Cell casing = item(MDKCosmetic.COLLECTOR_MEMORY_CASING.get());

        recipes.add(mechanism(CollectorShip.CONTROL_ITEM.get(), 1,
                panel(copper, item(Items.REPEATER)),
                verticalPanel(iron, item(Items.COMPASS), purified, element("oasis_calcite")),
                panel(redstone, item(Items.COMPARATOR))));
        recipes.add(mechanism(CollectorShip.HELM_ITEM.get(), 1,
                panel(oak, item(Items.DARK_OAK_LOG)),
                verticalPanel(iron, item(Items.COMPASS), purified, casing),
                panel(oak, item(Items.LEVER))));
        recipes.add(mechanism(CollectorShipLadder.ITEM.get(), 1,
                panel(item(Items.STRING), item(Items.LADDER)),
                verticalPanel(iron, chain, purified, element("moon_resin")),
                panel(item(Items.STICK), item(Items.LADDER))));
        recipes.add(mechanism(CollectorShipCannon.ITEM.get(), 1,
                panel(iron, item(Items.DISPENSER)),
                verticalPanel(item(Items.IRON_BLOCK), item(Items.BARREL), purified, casing),
                replace(panel(oak, item(Items.PISTON)), 8, element("cinder_resin"))));
        recipes.add(mechanism(CollectorShipHarpoon.ITEM.get(), 1,
                replace(panel(chain, item(Items.TRIPWIRE_HOOK)), 8, element("flint_glass")),
                verticalPanel(iron, item(Items.IRON_BLOCK), purified, item(Items.BARREL)),
                panel(oak, item(Items.STICKY_PISTON))));
        recipes.add(mechanism(CollectorShipView.ITEM.get(), 1,
                panel(glass, item(Items.SPYGLASS)),
                verticalPanel(iron, item(Items.ENDER_EYE), purified, element("ghost_jade")),
                panel(copper, item(Items.OBSERVER))));
        recipes.add(mechanism(CollectorMonitorRegistry.ITEM.get(), 2,
                panel(glass, item(Items.GLOW_INK_SAC)),
                verticalPanel(iron, item(Items.REDSTONE_LAMP), purified, element("tidepearl")),
                panel(redstone, item(Items.COMPARATOR))));

        var busLeft = panel(copper, item(Items.QUARTZ));
        var busRight = panel(redstone, item(Items.COMPARATOR));
        recipes.add(mechanism(CollectorAutomationRegistry.EXPORT.get(), 1, busLeft,
                verticalPanel(iron, item(Items.DROPPER), purified, casing), busRight));
        recipes.add(mechanism(CollectorAutomationRegistry.IMPORT.get(), 1, busLeft,
                verticalPanel(iron, item(Items.HOPPER), purified, casing), busRight));
        recipes.add(mechanism(CollectorEssenceIndustry.PIPE_ITEM.get(), 24,
                panel(copper, item(Items.HOPPER)), verticalPanel(glass, item(Items.COPPER_BLOCK.weathering().unaffected()), element("dune_glass"), chain),
                panel(iron, item(Items.COMPARATOR))));
    }

    private static Cell element(String id) { return item(CollectorEssenceIndustry.element(id)); }
    private static List<Cell> replace(List<Cell> panel, int index, Cell cell) {
        var result = new ArrayList<>(panel);
        result.set(index, cell);
        return result;
    }

    private static Recipe mechanism(ItemLike output, int count, List<Cell> left, List<Cell> rear, List<Cell> right) {
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(output.asItem()).getPath();
        return recipe(id, new ItemStack(output, count), false, left, rear, right);
    }

    private static Cell item(net.minecraft.world.level.ItemLike item) {
        return new Cell(List.of(new ItemStack(item)));
    }

    @SafeVarargs
    private static Cell potion(Holder<Potion>... potions) {
        List<ItemStack> examples = new ArrayList<>();
        for (Holder<Potion> potion : potions) examples.add(PotionContents.createItemStack(Items.POTION, potion));
        return new Cell(List.copyOf(examples));
    }

    private static List<Cell> panel(Cell filling, Cell center) {
        var panel = new ArrayList<>(Collections.nCopies(9, filling));
        panel.set(4, center);
        return panel;
    }

    private static List<Cell> verticalPanel(Cell filling, Cell top, Cell center, Cell bottom) {
        return List.of(filling, top, filling, filling, center, filling, filling, bottom, filling);
    }

    private static Recipe recipe(String id, net.minecraft.world.level.ItemLike output, boolean swapCenters,
            List<Cell> left, List<Cell> rear, List<Cell> right) {
        return recipe(id, new ItemStack(output), swapCenters, left, rear, right);
    }

    private static Recipe recipe(String id, ItemStack output, boolean swapCenters,
            List<Cell> left, List<Cell> rear, List<Cell> right) {
        var cells = new ArrayList<Cell>(27);
        cells.addAll(left);
        cells.addAll(rear);
        cells.addAll(right);
        return new Recipe(id, output, List.copyOf(cells), swapCenters);
    }
}
