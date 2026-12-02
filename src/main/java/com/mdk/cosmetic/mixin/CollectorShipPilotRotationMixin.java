package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.CollectorShipPlayerAnimation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import com.mdk.cosmetic.client.EquipmentRenderData;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import org.spongepowered.asm.mixin.Mixin;

/** Looking over a shoulder does not turn the pilot's body and hands away from the wheel. */
@Mixin(AvatarRenderer.class)
abstract class CollectorShipPilotRotationMixin {
    @WrapMethod(method="setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V")
    private void collectorFaceHelm(AvatarRenderState state, PoseStack pose, float bodyYaw, float scale, Operation<Void> original) {
        Float facing = EquipmentRenderData.actor(state) instanceof AbstractClientPlayer player ? CollectorShipPlayerAnimation.bodyYaw(player) : null;
        original.call(state, pose, facing == null ? bodyYaw : facing, scale);
    }
}
