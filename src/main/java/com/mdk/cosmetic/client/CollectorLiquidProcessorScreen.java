package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorLiquidProcessor;
import com.mdk.cosmetic.CollectorMachineSpeed;
import com.mdk.cosmetic.CollectorLiquidProcessorMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class CollectorLiquidProcessorScreen extends AbstractContainerScreen<CollectorLiquidProcessorMenu> {
    private static final String[] STATES = {"stopped", "working", "structure", "source", "destination", "output", "fuel"};

    CollectorLiquidProcessorScreen(CollectorLiquidProcessorMenu menu, Inventory player, Component title) {
        super(menu, player, title, 222, 211);
    }
    private static Component tr(String id, Object... args) { return Component.translatable("industry.mdkcosmetic." + id, args); }
    private int accent() { return menu.wood() ? 0xFFF1B86F : 0xFFA5ECAF; }
    @Override public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partial) {
        renderMachineBackground(graphics, partial, mouseX, mouseY);
        super.extractContents(graphics, mouseX, mouseY, partial);
    }

    private void renderMachineBackground(GuiGraphicsExtractor g, float partial, int mx, int my) {
        int x = leftPos, y = topPos, accent = accent();
        g.fillGradient(x, y, x + imageWidth, y + imageHeight, menu.wood() ? 0xFF38271D : 0xFF243522, 0xFF141622);
        g.outline(x, y, imageWidth, imageHeight, menu.wood() ? 0xFFAD7950 : 0xFF5F9869);
        g.fill(x + 10, y + 23, x + 212, y + 24, accent);
        g.centeredText(font, title, x + 111, y + 10, accent);
        g.text(font, tr("press." + (menu.wood() ? "wood_size" : "plant_size")), x + 13, y + 28, 0xFFC8D7DD, false);
        int tier = menu.speedLevel();
        g.fill(x + 107, y + 37, x + 212, y + 52, inside(mx, my, 107, 37, 105, 15) ? 0xFF455854 : 0xFF263634);
        g.outline(x + 107, y + 37, 105, 15, accent);
        g.centeredText(font, tr(tier == CollectorMachineSpeed.MAX ? "speed.max" : "speed.buy",
                tier + 1, CollectorMachineSpeed.cost(tier)), x + 159, y + 40, accent);
        g.text(font, tr("tanks", menu.tanks()), x + 13, y + 42, 0xFFC8D7DD, false);
        g.centeredText(font, tr(menu.wood() ? "press.logs" : "press.flowers"), x + 82, y + 54, accent);
        if (!menu.powered()) g.centeredText(font, tr("slot.fuel"), x + 143, y + 54, accent);
        else g.centeredText(font, tr("press.linked_power"), x + 154, y + 70, 0xFF82E8AC);
        for (var slot : menu.slots) if (slot.isActive()) {
            g.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, 0xFF39454D);
            g.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, 0xFF131B20);
        }
        var raw = CollectorExtractCatalog.fromItem(menu.getSlot(CollectorLiquidProcessor.RAW).getItem().getItem());
        if (raw != null) g.centeredText(font, tr("press.result", raw.name(), CollectorExtractCatalog.YIELD), x + 111, y + 84, accent);
        var state = tr(menu.status() == CollectorLiquidProcessor.STRUCTURE ? "press.structure"
                : "status." + STATES[Math.clamp(menu.status(), 0, STATES.length - 1)]);
        g.text(font, font.plainSubstrByWidth(state.getString(), 128), x + 13, y + 100, 0xFFE0EBED, false);
        boolean hover = inside(mx, my, 150, 94, 62, 17);
        g.fill(x + 150, y + 94, x + 212, y + 111, hover ? 0xFF455854 : 0xFF263634);
        g.outline(x + 150, y + 94, 62, 17, accent);
        g.centeredText(font, tr(menu.running() ? "stop" : "start"), x + 181, y + 99, 0xFFF1F4F2);
        g.text(font, playerInventoryTitle, x + 30, y + 117, 0xFFC8D7DD, false);
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g, int mx, int my) {}
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        super.extractRenderState(g, mx, my, partial);
        extractTooltip(g, mx, my);
        if (!menu.powered() && inside(mx, my, 135, 64, 16, 16) && !menu.getSlot(CollectorLiquidProcessor.FUEL).hasItem()) {
            g.setTooltipForNextFrame(font, tr("fuel.hint", menu.fuelTicks() / 20), mx, my);
        }
    }
    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble) {
        double mx = mdkMouse.x(), my = mdkMouse.y(); int button = mdkMouse.button();
        if (button == 0 && inside(mx, my, 107, 37, 105, 15) && minecraft.gameMode != null) {
            if (menu.speedLevel() < CollectorMachineSpeed.MAX) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1);
            return true;
        }
        if (button == 0 && inside(mx, my, 150, 94, 62, 17) && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
            return true;
        }
        return super.mouseClicked(mdkMouse, mdkDouble);
    }
    private boolean inside(double mx, double my, int x, int y, int width, int height) {
        return mx >= leftPos + x && my >= topPos + y && mx < leftPos + x + width && my < topPos + y + height;
    }
}
