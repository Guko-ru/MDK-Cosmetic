package com.mdk.cosmetic;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Shared charge for every ability of one armor tier. A charge cannot be transferred across tiers. */
public final class CollectorArmorFuel {
    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private CollectorArmorFuel() {}

    public static Item currency(int tier) {
        return switch (tier) {
            case 1 -> MDKCosmetic.POWER_ESSENCE.get();
            case 2 -> MDKCosmetic.CHARGED_POWER_ESSENCE.get();
            case 3, 4 -> MDKCosmetic.PURIFIED_COLLECTOR_COIN.get();
            default -> throw new IllegalArgumentException("Armor tier: " + tier);
        };
    }

    public static int duration(int tier) {
        return tier == 4 ? 1_200 : 2_400;
    }

    public static int remaining(Player player, int tier) {
        return tier < 1 || tier > 4 ? 0 : Math.clamp(CollectorEquipmentData.get(player, key(tier)), 0, duration(tier));
    }

    public static boolean powered(Player player, int tier) {
        return player.isAlive() && !player.isSpectator() && remaining(player, tier) > 0;
    }

    public static boolean powered(Player player, EquipmentSlot slot) {
        return powered(player, CollectorArmorTiers.tier(player, slot));
    }

    private static String key(int tier) {
        return "ArmorCharge" + tier;
    }

    static void tick(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;
        int equipped = 0;
        for (var slot : ARMOR) equipped |= 1 << CollectorArmorTiers.tier(player, slot);
        var menu = player.containerMenu instanceof CollectorEquipmentMenu open ? open : null;
        for (int tier = 4; tier >= 1; tier--) {
            if ((equipped & 1 << tier) == 0) continue;
            int previous = remaining(player, tier);
            int current = previous > 1 ? previous - 1 : consume(player, menu, currency(tier)) ? duration(tier) : 0;
            if (current != previous) CollectorEquipmentData.set(player, key(tier), current);
        }
    }

    private static boolean consume(ServerPlayer player, CollectorEquipmentMenu menu, Item item) {
        if (menu != null) return menu.consumeFuel(item);
        ItemStack stack = CollectorEquipmentData.fuel(player);
        if (!stack.is(item)) return false;
        stack.shrink(1);
        CollectorEquipmentData.setFuel(player, stack);
        return true;
    }
}
