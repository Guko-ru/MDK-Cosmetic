package com.mdk.cosmetic;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import java.util.List;

public final class RunicProgression {
    private RunicProgression() {}
    public static Item rune(int tier) {
        return switch(tier) {
            case 1 -> MDKCosmetic.RUNE_T1.get();
            case 2 -> MDKCosmetic.RUNE_T2.get();
            case 3 -> MDKCosmetic.RUNE_T3.get();
            case 4 -> MDKCosmetic.RUNE_T4.get();
            default -> throw new IllegalArgumentException("Invalid rune tier " + tier);
        };
    }
    public static int required(int nextRank) {
        return nextRank <= 25 ? 1 : nextRank <= 50 ? 2 : nextRank <= 100 ? 3 : 4;
    }
    public static ItemStack payment(int rank) { return new ItemStack(rune(required(rank))); }

    /** All costs refer to distinct items. Check all of them before spending any. */
    static boolean pay(Player player, List<ItemStack> costs) {
        var inv = player.getInventory();
        for (var cost : costs) if (inv.countItem(cost.getItem()) < cost.getCount()) return false;
        for (var cost : costs) {
            int remaining = cost.getCount();
            for (int i = 0; remaining > 0 && i < inv.getContainerSize(); i++) {
                var slot = inv.getItem(i);
                if (!slot.is(cost.getItem())) continue;
                int taken = Math.min(remaining, slot.getCount());
                inv.removeItem(i, taken);
                remaining -= taken;
            }
        }
        inv.setChanged();
        return true;
    }
    public static ItemStack tool(int tier) {
        var stack=new ItemStack(MDKCosmetic.COLLECTOR_PICKAXE.get());
        PedestalSkills.setCalibration(stack,tier);
        return stack;
    }
    static void prepareKit(ItemStack stack, int tier) {
        int ranks = tier == 4 ? 200 : PedestalSkills.cap(tier);
        if (PedestalSkills.isTool(stack)) PedestalSkills.setCalibration(stack, tier);
        for (var skill : PedestalSkills.branches(stack))
            if (skill.minTier() <= tier) PedestalSkills.setLevel(stack, skill, ranks);
        if (CollectorWeaponUpgrades.accepts(stack)) for (var branch : CollectorWeaponUpgrades.Branch.values())
            CollectorWeaponUpgrades.setLevel(stack, branch, ranks);
    }
}
