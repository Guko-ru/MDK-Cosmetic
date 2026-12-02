package com.mdk.cosmetic.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

final class GuiScrollingText {
    private GuiScrollingText() {}

    static void render(GuiGraphics graphics, Font font, Component label, int x0, int y0, int x1, int y1, int color) {
        int overflow = font.width(label) - (x1 - x0);
        int offset = 0;
        if (overflow > 0) {
            double period = Math.max(3, overflow * .05) * 1000;
            double phase = Util.getMillis() / period;
            offset = (int) Math.round(overflow * (.5 - .5 * Math.cos(phase * Math.TAU)));
        }
        graphics.enableScissor(x0, y0, x1, y1);
        try {
            graphics.drawString(font, label, x0 - offset, (y0 + y1 - font.lineHeight) / 2 + 1, color, false);
        } finally {
            graphics.disableScissor();
        }
    }
}
