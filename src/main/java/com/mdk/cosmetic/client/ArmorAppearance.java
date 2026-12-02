package com.mdk.cosmetic.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

interface ArmorAppearance extends IClientItemExtensions {
    default Model<?> getGenericArmorModel(LivingEntity actor, ItemStack stack, EquipmentSlot slot,
                                         HumanoidModel<?> original) {
        return original;
    }

    default int getArmorLayerTintColor(ItemStack stack, LivingEntity actor, EquipmentClientInfo.Layer layer,
                                       int index, int fallback) {
        return fallback;
    }

    @Override
    @SuppressWarnings("unchecked")
    default Model getGenericArmorModel(ItemStack stack, EquipmentClientInfo.LayerType type, Model original) {
        if (!(original instanceof HumanoidModel<?> humanoid)) return original;
        var state = ArmorRendering.state();
        if (state != null) ((HumanoidModel<HumanoidRenderState>) humanoid).setupAnim(state);
        var actor = ArmorRendering.actor();
        var slot = ArmorRendering.slot(stack);
        var model = getGenericArmorModel(actor, stack, slot, humanoid);
        if (actor != null && state != null) {
            float partial = ArmorRendering.partialTick();
            setupModelAnimations(actor, stack, slot, model, actor.walkAnimation.position(partial),
                    actor.walkAnimation.speed(partial), partial, state.ageInTicks, state.yRot, state.xRot);
        }
        return model;
    }

    @Override
    default int getArmorLayerTintColor(ItemStack stack, EquipmentClientInfo.Layer layer, int index, int fallback) {
        int base = IClientItemExtensions.super.getArmorLayerTintColor(stack, layer, index, fallback);
        return getArmorLayerTintColor(stack, ArmorRendering.actor(), layer, index, base);
    }
}
