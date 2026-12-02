package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.eyes.ArmorRenderView;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class FirstPersonArmorReadMixin {
    @WrapMethod(method="submitHandsWithItems")
    private void mdk$visualArmItems(float partial, PoseStack pose, SubmitNodeCollector buffer, PlayerRenderState state, FirstPersonHandsAndItemsRenderState hands, Operation<Void> original) {
        var previous=ArmorRenderView.begin(Minecraft.getInstance().player);
        try { original.call(partial,pose,buffer,state,hands); }
        finally { ArmorRenderView.restore(previous); }
    }
}
