package com.mdk.cosmetic.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.ArmorRendering;
import com.mdk.cosmetic.client.ForgeArmorExtensions;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EquipmentLayerRenderer.class)
public abstract class ForgeEquipmentTintMixin {
    @Unique private static final ThreadLocal<ItemStack> MDK_EQUIPMENT = new ThreadLocal<>();

    @WrapMethod(method = "renderLayers(Lnet/minecraft/world/item/equipment/EquipmentModel$LayerType;Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/model/Model;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/resources/ResourceLocation;)V")
    private void mdk$withStack(EquipmentModel.LayerType type, ResourceLocation id, Model model, ItemStack stack,
                               PoseStack pose, MultiBufferSource buffers, int light, ResourceLocation texture,
                               Operation<Void> original) {
        ItemStack previous = MDK_EQUIPMENT.get();
        MDK_EQUIPMENT.set(stack);
        try {
            original.call(type, id, model, stack, pose, buffers, light, texture);
        } finally {
            if (previous == null) MDK_EQUIPMENT.remove(); else MDK_EQUIPMENT.set(previous);
        }
    }

    @Inject(method = "getColorForLayer", at = @At("RETURN"), cancellable = true)
    private static void mdk$armorTint(EquipmentModel.Layer layer, int dyedColor, CallbackInfoReturnable<Integer> result) {
        ItemStack stack = MDK_EQUIPMENT.get();
        if (stack == null) return;
        var appearance = ForgeArmorExtensions.RENDERERS.get(stack.getItem());
        if (appearance == null) return;
        int fallback = result.getReturnValueI();
        result.setReturnValue(appearance.getArmorLayerTintColor(stack, ArmorRendering.actor(), layer, 0, fallback));
    }
}
