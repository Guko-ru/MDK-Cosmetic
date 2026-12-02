package com.mdk.cosmetic;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class CollectorMachineSpeed {
    public static final int MAX = 10;

    private CollectorMachineSpeed() {}

    public static int cost(int level) {
        return level <= 4 ? 8 << (Math.max(1, level) - 1) : 64 + 16 * (level - 4);
    }

    static int ticks(int baseTicks, int level) {
        return Math.max(1, Math.ceilDiv(baseTicks * (21 - Math.clamp(level, 1, MAX)), 20));
    }

    static boolean buy(Player player, int level) {
        if (!(player instanceof ServerPlayer actor) || actor.isSpectator() || level < 1 || level >= MAX) return false;
        if (!actor.getAbilities().instabuild) {
            int due = cost(level);
            var inventory = actor.getInventory();
            if (inventory.getNonEquipmentItems().stream().filter(s -> s.is(MDKCosmetic.POWER_ESSENCE.get()))
                    .mapToInt(ItemStack::getCount).sum() < due) return false;
            for (var stack : inventory.getNonEquipmentItems()) {
                if (due == 0) break;
                if (!stack.is(MDKCosmetic.POWER_ESSENCE.get())) continue;
                int used = Math.min(due, stack.getCount());
                stack.shrink(used);
                due -= used;
            }
            inventory.setChanged();
        }
        if (level + 1 == MAX) CollectorIndustryAchievements.award(actor, "accelerated");
        return true;
    }
}
