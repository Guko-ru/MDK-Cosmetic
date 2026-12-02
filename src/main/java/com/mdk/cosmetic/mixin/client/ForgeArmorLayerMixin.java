package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.ArmorRendering;
import com.mdk.cosmetic.client.EquipmentRenderData;
import com.mdk.cosmetic.client.ForgeArmorExtensions;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HumanoidArmorLayer.class)
public abstract class ForgeArmorLayerMixin {
    @Inject(method = "getArmorModel(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/model/HumanoidModel;)Lnet/minecraft/client/model/Model;", at = @At("RETURN"), cancellable = true)
    private void mdk$customArmor(HumanoidRenderState state, EquipmentSlot slot, ItemStack stack,
                                 HumanoidModel<?> original, CallbackInfoReturnable<Model> result) {
        var appearance = ForgeArmorExtensions.RENDERERS.get(stack.getItem());
        if (appearance == null || !(result.getReturnValue() instanceof HumanoidModel<?> context)) return;
        var actor = EquipmentRenderData.actor(state);
        var model = appearance.getGenericArmorModel(actor, stack, slot, context);
        if (actor != null) {
            float partial = ArmorRendering.partialTick();
            appearance.setupModelAnimations(actor, stack, slot, model, actor.walkAnimation.position(partial),
                    actor.walkAnimation.speed(partial), partial, state.ageInTicks, state.yRot, state.xRot);
        }
        result.setReturnValue(model);
    }
}
