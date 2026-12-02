package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.ArmorRendering;
import com.mdk.cosmetic.client.EquipmentRenderData;
import com.mdk.cosmetic.client.ForgeArmorExtensions;
import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HumanoidArmorLayer.class)
public abstract class ForgeArmorLayerMixin extends RenderLayer<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    protected ForgeArmorLayerMixin(RenderLayerParent<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> parent) {
        super(parent);
    }

    @Inject(method = "getArmorModel(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/model/HumanoidModel;)Lnet/minecraft/client/model/Model;", at = @At("RETURN"), cancellable = true)
    @SuppressWarnings("unchecked")
    private void mdk$customArmor(HumanoidRenderState state, EquipmentSlot slot, ItemStack stack,
                                 HumanoidModel<?> original, CallbackInfoReturnable<Model> result) {
        var appearance = ForgeArmorExtensions.RENDERERS.get(stack.getItem());
        var actor = EquipmentRenderData.actor(state);
        var parent = getParentModel();
        if (appearance == null) {
            if (actor instanceof net.minecraft.client.player.AbstractClientPlayer
                    && result.getReturnValue() instanceof HumanoidModel<?> context) {
                ((HumanoidModel<HumanoidRenderState>) context).setupAnim(state);
                BodyRig.copyBend(parent.rightArm, context.rightArm);
                BodyRig.copyBend(parent.leftArm, context.leftArm);
                BodyRig.copyBend(parent.rightLeg, context.rightLeg);
                BodyRig.copyBend(parent.leftLeg, context.leftLeg);
                BodyRig.copySpine(parent.body, context.body);
                if (slot == EquipmentSlot.CHEST) FirstPersonBody.maskArms(context.leftArm, context.rightArm);
            }
            return;
        }
        if (slot == EquipmentSlot.CHEST) FirstPersonBody.maskArms(parent.leftArm, parent.rightArm);
        var model = appearance.getGenericArmorModel(actor, stack, slot, parent);
        if (actor != null) {
            float partial = ArmorRendering.partialTick();
            appearance.setupModelAnimations(actor, stack, slot, model, actor.walkAnimation.position(partial),
                    actor.walkAnimation.speed(partial), partial, state.ageInTicks, state.yRot, state.xRot);
        }
        result.setReturnValue(model);
    }
}
