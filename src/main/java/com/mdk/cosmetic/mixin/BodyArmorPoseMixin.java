package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.EquipmentRenderData;
import com.mdk.cosmetic.client.eyes.BodyRig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class BodyArmorPoseMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void mdk$copyJoints(HumanoidRenderState state, CallbackInfo info) {
        var target = (HumanoidModel<?>) (Object) this;
        if (target instanceof PlayerModel || !(state instanceof AvatarRenderState avatar)
                || !(EquipmentRenderData.actor(state) instanceof AbstractClientPlayer player)) return;
        var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getPlayerRenderer(player);
        if (renderer == null) return;
        PlayerModel model = renderer.getModel();
        model.setupAnim(avatar);
        BodyRig.copyBend(model.rightArm, target.rightArm);
        BodyRig.copyBend(model.leftArm, target.leftArm);
        BodyRig.copyBend(model.rightLeg, target.rightLeg);
        BodyRig.copyBend(model.leftLeg, target.leftLeg);
        BodyRig.copySpine(model.body, target.body);
    }
}
