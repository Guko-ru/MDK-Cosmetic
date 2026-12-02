package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.DualCombatClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import com.mdk.cosmetic.client.EquipmentRenderData;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
abstract class DualSpinMixin {
    @Inject(method="setupRotations(Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",at=@At("TAIL"))
    private void mdk$spin(PlayerRenderState state, PoseStack poses, float yaw, float scale, CallbackInfo ci) {
        if (!(EquipmentRenderData.actor(state) instanceof AbstractClientPlayer p)) return;
        float partial = ((EquipmentRenderData) (net.minecraft.client.renderer.entity.state.LivingEntityRenderState) state).mdk$getPartialTick();
        float angle=DualCombatClient.spin(p,partial);
        if (angle!=0) poses.mulPose(Axis.YP.rotationDegrees(angle));
    }
}
