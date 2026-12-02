package com.mdk.cosmetic.jei;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.CollectorOffers;
import com.mdk.cosmetic.CollectorMemoryStructure;
import com.mdk.cosmetic.CollectorFarm;
import com.mdk.cosmetic.CollectorGeology;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;

/** JEI-only representations of the actual workstation mechanics. */
public final class JeiData {
    private JeiData() {}
    public record Processing(ItemStack input, ItemStack result, String note) {}
    public record Trade(ItemStack coins, ItemStack product, int stress) {}
    public record BackpackUpgrade(ItemStack backpack, ItemStack shards, ItemStack coin, ItemStack result) {}
    public record Layer(boolean upgrade, int layer, List<ItemStack> blocks) {
        public int size() { return upgrade ? 5 : 3; }
    }

    public record Cell(int x, int y, int z, ItemStack item, boolean original) {}
    public record Structure(boolean upgrade, boolean finalTier, List<Cell> cells, String titleOverride) {
        public Structure(boolean upgrade, boolean finalTier, List<Cell> cells) {
            this(upgrade, finalTier, cells, null);
        }
        public int size() { return upgrade ? 5 : 3; }
    }

    public static Structure farm(boolean trees) {
        var cells = new ArrayList<Cell>();
        for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            if (CollectorFarm.coreCell(x, y, z)) {
                cells.add(new Cell(x, y, z, new ItemStack(trees ? CollectorFarm.TREE_ITEM.get() : CollectorFarm.CROP_ITEM.get()), false));
            } else if (CollectorFarm.casingCell(x, y, z)) {
                cells.add(new Cell(x, y, z, new ItemStack(CollectorFarm.CASING_ITEM.get()), false));
            }
        }
        return new Structure(false, false, List.copyOf(cells), trees ? "farm_tree_title" : "farm_crop_title");
    }
    public static Structure industry(boolean extractor) {
        var cells = new ArrayList<Cell>();
        if (extractor) {
            for (int y = 0; y < 5; y++) for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++) {
                if (!com.mdk.cosmetic.CollectorExtractor.shell(x, y, z)) continue;
                var item = x == 0 && z == 0 && y == 4
                        ? com.mdk.cosmetic.CollectorEssenceIndustry.EXTRACTOR_ITEM.get()
                        : com.mdk.cosmetic.CollectorEssenceIndustry.CASING_ITEM.get();
                cells.add(new Cell(x, y - 2, z, new ItemStack(item), false));
            }
        } else {
            for (int z = -1; z <= 1; z++) for (int x = 0; x <= 1; x++)
                cells.add(new Cell(x, 0, z, new ItemStack(com.mdk.cosmetic.CollectorEssenceIndustry.TANK_ITEM.get()), false));
        }
        return new Structure(extractor, false, List.copyOf(cells), extractor ? "industry_extractor_title" : "industry_tank_title");
    }
    public static Structure press(boolean wood) {
        var cells = new ArrayList<Cell>();
        int back = wood ? 3 : 2;
        var core = wood ? com.mdk.cosmetic.CollectorEssenceIndustry.WOOD_PRESS_ITEM : com.mdk.cosmetic.CollectorEssenceIndustry.PLANT_PRESS_ITEM;
        var casing = wood ? com.mdk.cosmetic.CollectorEssenceIndustry.WOOD_PRESS_CASING_ITEM : com.mdk.cosmetic.CollectorEssenceIndustry.PLANT_PRESS_CASING_ITEM;
        for (int y = 0; y <= 2; y++) for (int z = 0; z <= back; z++) for (int x = -1; x <= 1; x++) {
            if (!com.mdk.cosmetic.CollectorLiquidProcessor.shell(x, y, z, wood)) continue;
            var item = x == 0 && y == 0 && z == 0 ? core.get() : casing.get();
            cells.add(new Cell(x, y - 1, z - 1, new ItemStack(item), false));
        }
        return new Structure(wood, false, List.copyOf(cells), wood ? "industry_wood_press_title" : "industry_plant_press_title");
    }

    public static Structure geology(boolean compressor) {
        return geology(compressor ? CollectorGeology.COMPRESSOR_ITEM.get() : CollectorGeology.GENERATOR_ITEM.get(),
                compressor ? "geology_structure_compressor" : "geology_structure_generator");
    }

    public static Structure crusher() {
        return geology(CollectorGeology.CRUSHER_ITEM.get(), "geology_structure_crusher");
    }

    private static Structure geology(net.minecraft.world.item.Item controller, String title) {
        var cells = new ArrayList<Cell>();
        for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            if (CollectorFarm.coreCell(x, y, z)) cells.add(new Cell(x, y, z, new ItemStack(controller), false));
            else if (CollectorFarm.casingCell(x, y, z))
                cells.add(new Cell(x, y, z, new ItemStack(CollectorGeology.CASING_ITEM.get()), false));
        }
        return new Structure(false, false, List.copyOf(cells), title);
    }
    /** Coordinates come from the exact same placement rules as CollectorMemoryStructure. */
    public static Structure structure(boolean upgrade) { return structure(upgrade ? 1 : 0); }

    /** Tier 0 = Collector 3x3, tier 1 = Memory 5x5, tier 2 = final VOID shell.
     * Mirrors CollectorVoidPortalController.hasFinalShell: three side walls,
     * y=-1..1, x/z=+/-2, front (z=-2) excluded, corner pillars already exist. */
    public static Structure structure(int tier) {
        boolean upgrade = tier > 0;
        boolean finalTier = tier == 2;
        List<Cell> cells=new ArrayList<>();
        int radius=upgrade?2:1;
        for (int y=-radius;y<=radius;y++) for (int z=-radius;z<=radius;z++) for (int x=-radius;x<=radius;x++) {
            ItemStack block=ItemStack.EMPTY;
            boolean original=Math.abs(x)<=1 && Math.abs(y)<=1 && Math.abs(z)<=1;
            if (original) {
                if(x==0 && y==0 && z==0) block=new ItemStack(MDKCosmetic.COLLECTOR_SOUL_STORAGE_ITEM.get());
                else if(x==0 && y==0 && z==-1) block=new ItemStack(MDKCosmetic.COLLECTOR_LINK_ITEM.get());
                else block=new ItemStack(MDKCosmetic.COLLECTOR_CASING_ITEM.get());
            } else if(upgrade) {
                if (x==0 && y==-2 && z==0) block=new ItemStack(MDKCosmetic.COLLECTOR_MEMORY_CORE_ITEM.get());
                else if (CollectorMemoryStructure.isCasing(x,y,z)) block=new ItemStack(MDKCosmetic.COLLECTOR_MEMORY_CASING_ITEM.get());
            }
            if (finalTier && block.isEmpty() && y >= -1 && y <= 1
                    && (x == -2 || x == 2 || z == 2)
                    && !(Math.abs(x) == 2 && Math.abs(z) == 2)) {
                block = new ItemStack(MDKCosmetic.COLLECTOR_METEOR_BLOCK_ITEM.get());
            }
            if (!block.isEmpty()) cells.add(new Cell(x,y,z,block,original || (finalTier && !block.is(MDKCosmetic.COLLECTOR_METEOR_BLOCK_ITEM.get()))));
        }
        return new Structure(upgrade,finalTier,List.copyOf(cells));
    }

    public static List<BackpackUpgrade> backpackUpgrades() {
        return List.of(new BackpackUpgrade(
            new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_BASIC.get()),
            new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),32),
            new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get()),
            new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get())));
    }
    public static List<Processing> processing() {
        return List.of(new Processing(new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get()),
                        new ItemStack(MDKCosmetic.POWER_ESSENCE.get(),com.mdk.cosmetic.EssenceWorktableBlockEntity.SHARD_PAYOUT),
                        "1 coin -> 64 shards"),new Processing(new ItemStack(MDKCosmetic.PURIFIED_COLLECTOR_COIN.get()),
                new ItemStack(MDKCosmetic.CHARGED_POWER_ESSENCE.get(),com.mdk.cosmetic.EssenceWorktableBlockEntity.PAYOUT),
                "1 purified coin -> 16 coins"));
    }
    public static List<Trade> trades() {
        List<Trade> result = new ArrayList<>();
        for (int i = 0; i < CollectorOffers.COUNT; i++) {
            if(!CollectorOffers.purchasable(i))continue;
            result.add(new Trade(new ItemStack(CollectorOffers.currency(i), CollectorOffers.cost(i)),
                    CollectorOffers.preview(i), CollectorOffers.stress(i)));
        }
        return List.copyOf(result);
    }
    /** Layers are bottom-up. Facing front: near side is z=-1, controller in middle height. */
    public static List<Layer> layers(boolean upgrade) {
        List<Layer> result = new ArrayList<>();
        int radius = upgrade ? 2 : 1;
        for (int y = -radius; y <= radius; y++) {
            List<ItemStack> slots = new ArrayList<>();
            for (int z=-radius; z<=radius; z++) for (int x=-radius; x<=radius; x++) {
                ItemStack block = ItemStack.EMPTY;
                if (Math.abs(x)<=1 && Math.abs(y)<=1 && Math.abs(z)<=1) {
                    if (x==0 && y==0 && z==0) block = new ItemStack(MDKCosmetic.COLLECTOR_SOUL_STORAGE_ITEM.get());
                    else if (x==0 && y==0 && z==-1) block = new ItemStack(MDKCosmetic.COLLECTOR_LINK_ITEM.get());
                    else block = new ItemStack(MDKCosmetic.COLLECTOR_CASING_ITEM.get());
                } else if (upgrade) {
                    if (x==0 && y==-2 && z==0) block = new ItemStack(MDKCosmetic.COLLECTOR_MEMORY_CORE_ITEM.get());
                    else if (CollectorMemoryStructure.isCasing(x,y,z)) block = new ItemStack(MDKCosmetic.COLLECTOR_MEMORY_CASING_ITEM.get());
                }
                slots.add(block);
            }
            result.add(new Layer(upgrade, y+radius+1, List.copyOf(slots)));
        }
        return List.copyOf(result);
    }
}
