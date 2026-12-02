package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.eyes.ArmorRenderView;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemInHandRenderer.class)
abstract class FirstPersonArmorReadMixin {
    @WrapMethod(method="renderHandsWithItems")
    private void mdk$visualArmItems(float partial, PoseStack pose, MultiBufferSource.BufferSource buffer, LocalPlayer player, int light, Operation<Void> original) {
        var previous=ArmorRenderView.begin(player);
        try { original.call(partial,pose,buffer,player,light); }
        finally { ArmorRenderView.restore(previous); }
    }
}
