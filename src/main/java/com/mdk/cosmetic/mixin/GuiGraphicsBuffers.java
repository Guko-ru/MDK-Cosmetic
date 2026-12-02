package com.mdk.cosmetic.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.mdk.cosmetic.client.DeferredGeometry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsBuffers {
    @Accessor("bufferSource")
    DeferredGeometry mdk$buffers();

}
