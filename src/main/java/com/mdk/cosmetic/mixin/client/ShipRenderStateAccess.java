package com.mdk.cosmetic.mixin.client;

import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderSetup.class)
public interface ShipRenderStateAccess {
    @Accessor("outputTarget") OutputTarget mdk$output();
    @Accessor("textureTransform") TextureTransform mdk$texture();
    @Accessor("layeringTransform") LayeringTransform mdk$layering();
}
