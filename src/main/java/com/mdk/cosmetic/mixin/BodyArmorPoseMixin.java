package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.EquipmentRenderData;
import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mdk.cosmetic.client.eyes.FirstPersonBody;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HumanoidArmorLayer.class)
abstract class BodyArmorPoseMixin extends RenderLayer<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    protected BodyArmorPoseMixin(RenderLayerParent<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> parent) {
        super(parent);
    }

    @Inject(method = "getArmorModel", at = @At("RETURN"))
    private void mdk$copyJoints(HumanoidRenderState state, EquipmentSlot slot, CallbackInfoReturnable<HumanoidModel<?>> result) {
        if (!(EquipmentRenderData.actor(state) instanceof net.minecraft.client.player.AbstractClientPlayer)) return;
        var source = getParentModel();
        var target = result.getReturnValue();
        BodyRig.copyBend(source.rightArm, target.rightArm);
        BodyRig.copyBend(source.leftArm, target.leftArm);
        BodyRig.copyBend(source.rightLeg, target.rightLeg);
        BodyRig.copyBend(source.leftLeg, target.leftLeg);
        BodyRig.copySpine(source.body, target.body);
        if (slot == EquipmentSlot.CHEST) FirstPersonBody.maskArms(target.leftArm, target.rightArm);
    }
}
