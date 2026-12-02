package com.mdk.cosmetic.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiGraphics.class)
public interface GuiGraphicsBuffers {
    @Accessor("bufferSource")
    MultiBufferSource.BufferSource mdk$buffers();

    static MultiBufferSource.BufferSource of(GuiGraphics graphics) {
        return ((GuiGraphicsBuffers) graphics).mdk$buffers();
    }
}
