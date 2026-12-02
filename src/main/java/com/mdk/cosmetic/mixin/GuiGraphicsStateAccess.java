package com.mdk.cosmetic.mixin;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.state.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(GuiGraphics.class)
public interface GuiGraphicsStateAccess {
    @Accessor("guiRenderState") GuiRenderState mdk$renderState();
}
