package com.mdk.cosmetic.platform;

import java.util.AbstractList;
import java.util.List;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public final class LivingEquipmentItems {
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
    private LivingEquipmentItems() {}
    public static List<ItemStack> items(LivingEntity actor) {
        return new AbstractList<>() {
            @Override public ItemStack get(int index) { return actor.getItemBySlot(ARMOR[index]); }
            @Override public int size() { return ARMOR.length; }
            @Override public ItemStack set(int index, ItemStack stack) {
                ItemStack previous = get(index);
                actor.setItemSlot(ARMOR[index], stack);
                return previous;
            }
        };
    }
}
