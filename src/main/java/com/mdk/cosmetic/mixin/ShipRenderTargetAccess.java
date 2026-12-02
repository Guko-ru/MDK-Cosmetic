package com.mdk.cosmetic.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets = "net.minecraft.client.renderer.RenderType$CompositeRenderType")
public interface ShipRenderTargetAccess {
    @Invoker("getRenderTarget") RenderTarget mdk$getRenderTarget();
}
