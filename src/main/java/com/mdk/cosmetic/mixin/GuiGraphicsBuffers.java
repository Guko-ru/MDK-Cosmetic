package com.mdk.cosmetic.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsBuffers {
    @Accessor("bufferSource")
    MultiBufferSource.BufferSource mdk$buffers();

}
