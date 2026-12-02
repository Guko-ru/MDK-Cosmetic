package com.mdk.cosmetic.mixin.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RenderType.CompositeRenderType.class)
public interface ShipRenderTypeAccess {
    @Accessor("renderPipeline") RenderPipeline mdk$pipeline();
    @Accessor("state") RenderType.CompositeState mdk$state();
}
