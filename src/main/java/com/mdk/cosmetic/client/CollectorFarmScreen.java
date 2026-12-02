package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorFarmMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

final class CollectorFarmScreen extends CollectorAutomationScreen<CollectorFarmMenu> {
    private static final int SLIDER_X = 231, SLIDER_Y = 85, SLIDER_WIDTH = 160;
    private boolean sizing;
    private int requestedSize;

    CollectorFarmScreen(CollectorFarmMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private static Component label(String key, Object... arguments) {
        return Component.translatable("farm.mdkcosmetic." + key, arguments);
    }

    @Override protected Component headerBadge() { return label(menu.trees() ? "tree_header" : "crop_header"); }

    @Override protected void renderMachineBackground(GuiGraphicsExtractor graphics, float partialTick, int mouseX, int mouseY) {
        int status = menu.workStatus();
        header(graphics, label("status_" + status), status == 3 || status == 4 ? 0xFF9BE5BA : 0xFFFFC992);
        panel(graphics, 12, 53, 192, 51);
        panel(graphics, 12, 109, 192, 38);
        panel(graphics, 12, 151, 192, 42);
        panel(graphics, 214, 53, 194, 140);
        panel(graphics, 214, 199, 194, 97);
        inventory(graphics);
        text(graphics, label("filter"), 26, 62, 162, theme.accent());
        text(graphics, label("seeds"), 26, 111, 162, 0xFFABBFCE);
        text(graphics, label("harvest"), 26, 153, 162, 0xFFABBFCE);

        int size = sizing ? requestedSize : menu.size();
        text(graphics, label("coverage", size, size), 231, 64, 161, theme.accent());
        int sliderX = leftPos + SLIDER_X, sliderY = topPos + SLIDER_Y;
        int range = menu.maxSize() - menu.minSize();
        int fill = Math.round(SLIDER_WIDTH * Mth.clamp((size - menu.minSize()) / (float) range, 0F, 1F));
        graphics.fill(sliderX, sliderY, sliderX + SLIDER_WIDTH, sliderY + 3, theme.tint(0xFF37536A));
        graphics.fill(sliderX, sliderY, sliderX + fill, sliderY + 3, theme.accent());
        graphics.fill(sliderX + fill - 2, sliderY - 3, sliderX + fill + 3, sliderY + 6, theme.accent());
        text(graphics, Integer.toString(menu.minSize()), 231, 96, 18, 0xFFA6B8CB);
        text(graphics, Integer.toString(menu.maxSize()), 381, 96, 14, 0xFFA6B8CB);
        button(graphics, 228, 112, 165, 20, label(menu.enabled() ? "pause" : "start"), menu.enabled(), mouseX, mouseY);
        text(graphics, label("memory_" + menu.memoryStatus()), 231, 141, 163,
                menu.memoryStatus() == 1 ? 0xFF9BE5BA : 0xFFA8BECE);
        if (menu.linked()) button(graphics, 228, 159, 165, 19, label("unlink"), false, mouseX, mouseY);
        if (menu.queued() > 0) text(graphics, label("queued", menu.queued()), 231, 184, 164, 0xFF9FB6C8);
        text(graphics, label("controls"), 231, 212, 164, theme.accent());
        drawWrapped(graphics, label(menu.trees() ? "tree_filter_hint" : "crop_filter_hint"), 231, 228);
        drawWrapped(graphics, label("bind_hint"), 231, 257);
    }

    private void drawWrapped(GuiGraphicsExtractor graphics, Component component, int x, int y) {
        int height = y;
        for (var line : font.split(component, 161)) {
            graphics.text(font, line, leftPos + x, topPos + height, 0xFFB7C8D5, false);
            height += 9;
        }
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partial) {}
    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        double x = mouseX / scale, y = mouseY / scale;
        if (!inside(x, y, 27, 77, 9 * 18 - 2, 16) || !menu.getCarried().isEmpty()) return;
        int index = ((int) x - leftPos - 27) / 18;
        if (!menu.getSlot(index).hasItem())
            graphics.setTooltipForNextFrame(font, label(menu.trees() ? "tree_filter_hint" : "crop_filter_hint"), mouseX, mouseY);
    }

    @Override protected boolean control(double mouseX, double mouseY) {
        if (inside(mouseX, mouseY, SLIDER_X - 5, SLIDER_Y - 7, SLIDER_WIDTH + 10, 17)) {
            sizing = true;
            setSize(mouseX);
            return true;
        }
        if (inside(mouseX, mouseY, 228, 112, 165, 20)) {
            send(0);
            return true;
        }
        if (menu.linked() && inside(mouseX, mouseY, 228, 159, 165, 19)) {
            send(1);
            return true;
        }
        return false;
    }

    private void setSize(double mouseX) {
        double fraction = Mth.clamp((mouseX - leftPos - SLIDER_X) / SLIDER_WIDTH, 0D, 1D);
        requestedSize = menu.minSize() + (int) Math.round(fraction * (menu.maxSize() - menu.minSize()));
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();
        if (button == 0 && sizing) {
            setSize(x / scale);
            return true;
        }
        return super.mouseDragged(mdkMouse, dx, dy);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();
        if (button == 0 && sizing) {
            sizing = false;
            if (requestedSize != menu.size()) send(100 + requestedSize);
            return true;
        }
        return super.mouseReleased(mdkMouse);
    }
}
