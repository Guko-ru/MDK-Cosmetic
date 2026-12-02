package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CapeLayer.class)
abstract class BodyCapeLayerMixin extends RenderLayer<PlayerRenderState, PlayerModel> {
    protected BodyCapeLayerMixin(RenderLayerParent<PlayerRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/PlayerRenderState;FF)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
    private void mdk$followBack(PoseStack pose, MultiBufferSource buffers, int light, PlayerRenderState actor,
                                float yaw, float pitch, CallbackInfo ci) {
        BodyRig.carryCape(getParentModel(), pose);
    }
}
