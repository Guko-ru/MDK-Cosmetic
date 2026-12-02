package com.mdk.cosmetic.client;

import com.mdk.cosmetic.mixin.client.GuiGraphicsStateAccess;
import com.mdk.cosmetic.mixin.client.GuiScissorStackAccessor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;

final class GuiClip {
    private GuiClip() {}

    static ScreenRectangle current(GuiGraphicsExtractor graphics) {
        return ((GuiScissorStackAccessor) (Object) ((GuiGraphicsStateAccess) graphics).mdk$scissor()).mdk$peek();
    }
}
