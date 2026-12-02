package com.mdk.cosmetic.mixin.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import net.minecraft.client.gui.navigation.ScreenRectangle;

@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsStateAccess {
    @Accessor("guiRenderState")
    GuiRenderState mdk$state();
    @Accessor("scissorStack") GuiGraphicsExtractor.ScissorStack mdk$scissor();
}
