package com.mdk.cosmetic;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Tier identity is authoritative per slot; mixed sets never inherit another tier's powers. */
public final class CollectorArmorTiers {
    private CollectorArmorTiers() {}
    public static Item piece(int tier, EquipmentSlot slot) {
        if(tier==4)return CinderRegistry.item(slot);
        return switch (slot) {
            case HEAD -> tier == 3 ? MDKCosmetic.ARCHON_HELMET.get() : tier == 1 ? MDKCosmetic.SHARD_GUARD_HELMET.get() : MDKCosmetic.COLLECTOR_HELMET.get();
            case CHEST -> tier == 3 ? MDKCosmetic.ARCHON_CHESTPLATE.get() : tier == 1 ? MDKCosmetic.SHARD_GUARD_CHESTPLATE.get() : MDKCosmetic.COLLECTOR_CHESTPLATE.get();
            case LEGS -> tier == 3 ? MDKCosmetic.ARCHON_LEGGINGS.get() : tier == 1 ? MDKCosmetic.SHARD_GUARD_LEGGINGS.get() : MDKCosmetic.COLLECTOR_LEGGINGS.get();
            case FEET -> tier == 3 ? MDKCosmetic.ARCHON_BOOTS.get() : tier == 1 ? MDKCosmetic.SHARD_GUARD_BOOTS.get() : MDKCosmetic.COLLECTOR_BOOTS.get();
            default -> throw new IllegalArgumentException("Not an armour slot: " + slot);
        };
    }
    public static boolean matches(ItemStack stack, EquipmentSlot slot) {
        return stack.is(piece(4,slot)) || stack.is(piece(1, slot)) || stack.is(piece(2, slot)) || stack.is(piece(3,slot));
    }
    public static boolean equipped(LivingEntity entity, EquipmentSlot slot) {
        return tier(entity,slot)>=2;
    }
    public static int tier(LivingEntity entity,EquipmentSlot slot){return tier(entity.getItemBySlot(slot),slot);}
    public static int tier(ItemStack stack,EquipmentSlot slot){if(slot==EquipmentSlot.HEAD||slot==EquipmentSlot.CHEST||slot==EquipmentSlot.LEGS||slot==EquipmentSlot.FEET)if(stack.is(CinderRegistry.item(slot)))return 4;return stack.is(piece(1,slot))?1:stack.is(piece(2,slot))?2:stack.is(piece(3,slot))?3:0;}
    public static int count(LivingEntity entity,int tier){int n=0;for(var slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET})if(tier(entity,slot)==tier)n++;return n;}
    public static boolean fullSet(LivingEntity entity,int tier){return count(entity,tier)==4;}
    public static boolean fullSet(LivingEntity entity) {
        return equipped(entity, EquipmentSlot.HEAD) && equipped(entity, EquipmentSlot.CHEST)
                && equipped(entity, EquipmentSlot.LEGS) && equipped(entity, EquipmentSlot.FEET);
    }
    public static boolean isTierTwo(ItemStack stack) {
        return stack.is(MDKCosmetic.COLLECTOR_HELMET.get()) || stack.is(MDKCosmetic.COLLECTOR_CHESTPLATE.get())
                || stack.is(MDKCosmetic.COLLECTOR_LEGGINGS.get()) || stack.is(MDKCosmetic.COLLECTOR_BOOTS.get());
    }
}
