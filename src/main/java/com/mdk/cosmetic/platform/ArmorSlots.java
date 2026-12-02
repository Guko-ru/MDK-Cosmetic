package com.mdk.cosmetic.platform;

import java.util.List;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public final class ArmorSlots {
    private static final List<EquipmentSlot> IN_ORDER = List.of(EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD);
    private ArmorSlots() {}
    public static List<ItemStack> of(LivingEntity entity) { return IN_ORDER.stream().map(entity::getItemBySlot).toList(); }
}
