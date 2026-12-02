package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.ArmorRendering;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(HumanoidArmorLayer.class)
public abstract class ArmorLayerActorMixin {
    @WrapMethod(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V")
    private void mdk$context(PoseStack pose, MultiBufferSource buffers, int light, HumanoidRenderState state,
                             float yaw, float pitch, Operation<Void> original) {
        var previous = ArmorRendering.set(state);
        try {
            original.call(pose, buffers, light, state, yaw, pitch);
        } finally {
            ArmorRendering.set(previous);
        }
    }
}
