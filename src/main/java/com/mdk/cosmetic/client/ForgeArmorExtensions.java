package com.mdk.cosmetic.client;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public final class ForgeArmorExtensions {
    public static final Map<Item, Appearance> RENDERERS = new IdentityHashMap<>();
    private ForgeArmorExtensions() {}

    public interface Appearance extends IClientItemExtensions {
        default Model getGenericArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> context) {
            return context;
        }
        default int getDefaultDyeColor(ItemStack stack) { return 0xFFA06540; }
        default int getArmorLayerTintColor(ItemStack stack, LivingEntity entity, EquipmentClientInfo.Layer layer, int index, int fallback) {
            return fallback;
        }
        default void setupModelAnimations(LivingEntity entity, ItemStack stack, EquipmentSlot slot, Model target,
                                          float limb, float amount, float partial, float age, float yaw, float pitch) {}
    }

    public static final class Registration {
        public void registerItem(Appearance appearance, Item... items) {
            for (Item item : items) RENDERERS.put(item, appearance);
        }
    }
}
