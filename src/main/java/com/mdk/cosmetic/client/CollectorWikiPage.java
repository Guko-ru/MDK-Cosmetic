package com.mdk.cosmetic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Wiki pages paint their own opaque canvas before rendering the widgets. */
abstract class CollectorWikiPage extends Screen {
    static final int WIKI_BACKGROUND = 0xFF10111A;
    static final int WIKI_ACCENT = 0xFFCFADFF;
    static final int WIKI_TEXT = 0xFFECE7F5;

    CollectorWikiPage(Component title) {
        super(title);
    }

    @Override
    public final void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // Screen.render would otherwise blur the article already drawn into the framebuffer.
    }

    static final class Action extends Button {
        private final String symbol;

        Action(int x, int y, int width, int height, Component label, OnPress press) {
            this(x, y, width, height, label, null, press);
        }

        Action(int x, int y, int width, int height, Component label, String symbol, OnPress press) {
            super(x, y, width, height, label, press, DEFAULT_NARRATION);
            this.symbol = symbol;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            boolean highlight = active && isHoveredOrFocused();
            graphics.fillGradient(x, y, x + w, y + h, highlight ? 0xFF3F2D53 : 0xFF2B223C,
                    highlight ? 0xFF251B35 : 0xFF1C172B);
            EquipmentResonanceTheme.frame(graphics, x, y, w, h, highlight ? WIKI_ACCENT : 0xFF5D4677);
            var font = Minecraft.getInstance().font;
            String label = symbol == null ? getMessage().getString() : symbol;
            float scale = Math.min(1f, Math.max(1, w - 8) / (float) Math.max(1, font.width(label)));
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(x + w / 2f, y + (h - font.lineHeight * scale) / 2f);
            pose.scale(scale, scale);
            graphics.text(font, label, -font.width(label) / 2, 0, active ? WIKI_TEXT : 0xFF746B81, false);
            pose.popMatrix();
        }
    }
}
