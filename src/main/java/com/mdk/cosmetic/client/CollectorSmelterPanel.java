package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorLinkMenu;
import com.mdk.cosmetic.CollectorMemorySmelter;
import java.util.Locale;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Uses native input/output slots alongside the existing memory and inventory. */
final class CollectorSmelterPanel {
    private static final int X = 304, Y = 183, W = 255, H = 111;
    private static final int SCROLL_X = 453, SCROLL_Y = 211, SCROLL_H = 68;
    private static final int OPEN_X = 438, OPEN_Y = 250, OPEN_W = 115, OPEN_H = 18;
    private static final int AUTO_Y = 271, AUTO_H = 18;
    private static final int ACTION_X = 471, ACTION_W = 79, ADD_Y = 227, UPGRADE_Y = 257;
    private static final int CLOSE_X = 532, CLOSE_Y = 188;
    private static final int INK = 0xFFF0E9FC, MUTED = 0xFFA7B7CA;

    private final CollectorLinkMenu menu;
    private final EquipmentResonanceTheme theme;
    private final int left, top;
    private final Font font = Minecraft.getInstance().font;
    private boolean draggingScrollbar;
    private int lastSeek = -1;

    CollectorSmelterPanel(CollectorLinkMenu menu, EquipmentResonanceTheme theme, int left, int top) {
        this.menu = menu;
        this.theme = theme;
        this.left = left;
        this.top = top;
    }

    boolean hitsAuto(double x,double y,int button) {
        return button == 0 && !menu.smelterOpen() && menu.isMemoryReady()
                && inside(x-left,y-top,OPEN_X,AUTO_Y,OPEN_W,AUTO_H);
    }

    void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int mx = mouseX - left, my = mouseY - top;
        double time = Util.getMillis() / 1000.0;
        if (!menu.smelterOpen()) {
            boolean active = menu.isMemoryReady();
            theme.panel(graphics, left + 438, top + 194, 115, 48);
            boolean owner = menu.isMemoryOwner();
            center(graphics,Component.translatable("memory_access.mdkcosmetic.owner_tools"),OPEN_X,201,OPEN_W,MUTED);
            button(graphics,OPEN_X,217,OPEN_W,18,owner && inside(mx,my,OPEN_X,217,OPEN_W,18),owner,time);
            center(graphics,Component.translatable("memory_access.mdkcosmetic.open"),OPEN_X,222,OPEN_W,owner ? INK : MUTED);
            button(graphics, OPEN_X, OPEN_Y, OPEN_W, OPEN_H, active && inside(mx, my, OPEN_X, OPEN_Y, OPEN_W, OPEN_H), active, time);
            center(graphics, text("title"), OPEN_X, OPEN_Y+5, OPEN_W, active ? INK : MUTED);
            button(graphics, OPEN_X, AUTO_Y, OPEN_W, AUTO_H, active && inside(mx,my,OPEN_X,AUTO_Y,OPEN_W,AUTO_H), active, time);
            center(graphics, CollectorAutocraftPanel.tr("smelt_title"), OPEN_X, AUTO_Y+6, OPEN_W, active ? INK : MUTED);
            return;
        }

        fill(graphics, X, Y, W, H, theme.tint(0xFF21182E));
        theme.panel(graphics, left + X, top + Y, W, H);
        draw(graphics, text("title"), 313, 189, 98, INK);
        draw(graphics, text("automatic"), 412, 189, 111, MUTED);
        button(graphics, CLOSE_X, CLOSE_Y, 19, 13, inside(mx, my, CLOSE_X, CLOSE_Y, 19, 13), false, time);
        center(graphics, Component.literal("×"), CLOSE_X, 191, 19, INK);
        theme.panel(graphics, left + 312, top + 202, 154, 86);
        theme.panel(graphics, left + 468, top + 202, 86, 86);
        center(graphics, text("input"), 345, 204, 39, MUTED);
        center(graphics, text("output"), 419, 204, 39, MUTED);

        for (int row = 0; row < CollectorLinkMenu.SMELT_VISIBLE_ROWS; row++) {
            int y = CollectorLinkMenu.SMELT_ROW_Y + row * CollectorLinkMenu.SMELT_ROW_STEP;
            int index = menu.getSmelterRow() + row;
            if (index >= menu.getFurnaceCount()) break;
            fill(graphics, 315, y - 2, 135, 20, row % 2 == 0 ? 0xFF121925 : 0xFF101723);
            int completed = Math.clamp(menu.getSmeltProgress(row) * 42 / menu.getSmeltTime(), 0, 42);
            draw(graphics, Component.literal(Integer.toString(index + 1)), 320, y + 4, 30,
                    completed > 0 ? theme.accent() : MUTED);
            if (menu.isSmelterRowLocked(row)) {
                fill(graphics,340,y+6,6,5,theme.accent());
                fill(graphics,341,y+3,4,4,theme.accent());
                fill(graphics,342,y+4,2,2,0xFF121925);
            }
            theme.slot(graphics, left + CollectorLinkMenu.SMELT_INPUT_X, top + y);
            theme.slot(graphics, left + CollectorLinkMenu.SMELT_OUTPUT_X, top + y);
            fill(graphics, 381, y + 7, 42, 3, 0xFF263546);
            if (completed > 0) fill(graphics, 381, y + 7, completed, 3, theme.accent());
        }
        int thumb = thumbHeight();
        int range = menu.getSmelterMaxRow();
        int offset = range == 0 ? 0 : (int)((long)(SCROLL_H - thumb) * menu.getSmelterRow() / range);
        fill(graphics, SCROLL_X, SCROLL_Y, 9, SCROLL_H, 0xFF080D15);
        fill(graphics, SCROLL_X + 1, SCROLL_Y + offset, 7, thumb, range > 0 ? theme.accent() : 0xFF384758);

        center(graphics, text("level", menu.getSmelterLevel()), ACTION_X, 206, ACTION_W, INK);
        String duration = String.format(Locale.ROOT, "%.2f", menu.getSmeltTime() / 20.0);
        if (Minecraft.getInstance().options.languageCode.startsWith("ru")) duration = duration.replace('.', ',');
        center(graphics, text("speed", duration), ACTION_X, 216, ACTION_W, MUTED);
        var furnacePrice = CollectorMemorySmelter.furnacePrice(menu.getFurnaceCount());
        var levelPrice = CollectorMemorySmelter.levelPrice(menu.getSmelterLevel());
        purchase(graphics, text("add"), furnacePrice, ADD_Y, mx, my, time);
        purchase(graphics, levelPrice == null ? text("max") : text("upgrade"), levelPrice, UPGRADE_Y, mx, my, time);
    }

    private void purchase(GuiGraphicsExtractor graphics, Component label, CollectorMemorySmelter.Price price,
            int y, int mx, int my, double time) {
        button(graphics, ACTION_X, y, ACTION_W, 17, price != null && inside(mx, my, ACTION_X, y, ACTION_W, 28), false, time);
        center(graphics, label, ACTION_X, y + 4, ACTION_W, price == null ? MUTED : INK);
        if (price == null) return;
        String count = "×" + price.count();
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(left + ACTION_X + 20, top + y + 17);
        pose.scale(0.66F, 0.66F);
        graphics.fakeItem(new ItemStack(price.currency()), 0, 0);
        pose.popMatrix();
        draw(graphics, Component.literal(count), ACTION_X + 34, y + 18, 41, 0xFFFFDA92);
    }

    void tooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int x = mouseX - left, y = mouseY - top;
        if (!menu.smelterOpen()) {
            if (!menu.isMemoryReady() && inside(x, y, OPEN_X, OPEN_Y, OPEN_W, OPEN_H))
                graphics.setTooltipForNextFrame(font, text("locked"), mouseX, mouseY);
            return;
        }
        CollectorMemorySmelter.Price price = null;
        if (inside(x, y, ACTION_X, ADD_Y, ACTION_W, 28)) price = CollectorMemorySmelter.furnacePrice(menu.getFurnaceCount());
        else if (inside(x, y, ACTION_X, UPGRADE_Y, ACTION_W, 28)) price = CollectorMemorySmelter.levelPrice(menu.getSmelterLevel());
        if (price != null) graphics.setTooltipForNextFrame(font, text("cost", price.count(),
                new ItemStack(price.currency()).getHoverName()), mouseX, mouseY);
        for (int row=0;row<CollectorLinkMenu.SMELT_VISIBLE_ROWS;row++) {
            int slotY = CollectorLinkMenu.SMELT_ROW_Y + row * CollectorLinkMenu.SMELT_ROW_STEP;
            if (inside(x,y,333,slotY,18,16) && menu.isSmelterRowLocked(row))
                graphics.setTooltipForNextFrame(font,text("locked_by_job"),mouseX,mouseY);
        }
    }

    boolean click(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        double x = mouseX - left, y = mouseY - top;
        if (!menu.smelterOpen()) {
            if (!inside(x, y, OPEN_X, OPEN_Y, OPEN_W, OPEN_H)) return false;
            if (menu.isMemoryReady()) send(CollectorLinkMenu.SMELT_TOGGLE);
            return true;
        }
        if (inside(x, y, CLOSE_X, CLOSE_Y, 19, 13)) {
            send(CollectorLinkMenu.SMELT_TOGGLE);
            return true;
        }
        if (inside(x, y, SCROLL_X, SCROLL_Y, 11, SCROLL_H)) {
            draggingScrollbar = true;
            seek(y);
            return true;
        }
        if (inside(x, y, ACTION_X, ADD_Y, ACTION_W, 17)) {
            send(CollectorLinkMenu.SMELT_ADD);
            return true;
        }
        if (inside(x, y, ACTION_X, UPGRADE_Y, ACTION_W, 17)) {
            if (menu.getSmelterLevel() < CollectorMemorySmelter.MAX_LEVEL) send(CollectorLinkMenu.SMELT_UPGRADE);
            return true;
        }
        return false;
    }

    boolean scroll(double mouseX, double mouseY, double delta) {
        if (!menu.smelterOpen() || !inside(mouseX - left, mouseY - top, X, Y, W, H)) return false;
        if (menu.getSmelterMaxRow() > 0 && delta != 0)
            send(delta > 0 ? CollectorLinkMenu.SMELT_SCROLL_UP : CollectorLinkMenu.SMELT_SCROLL_DOWN);
        return true;
    }

    boolean drag(double mouseY, int button) {
        if (!draggingScrollbar || button != 0 || !menu.smelterOpen()) return false;
        seek(mouseY - top);
        return true;
    }

    void release() {
        draggingScrollbar = false;
        lastSeek = -1;
    }

    private int thumbHeight() {
        return (int)Math.clamp((long)SCROLL_H * CollectorLinkMenu.SMELT_VISIBLE_ROWS / menu.getFurnaceCount(), 12, SCROLL_H);
    }

    private void seek(double y) {
        if (menu.getSmelterMaxRow() == 0) return;
        int thumb = thumbHeight();
        double ratio = Math.clamp((y - SCROLL_Y - thumb / 2.0) / Math.max(1, SCROLL_H - thumb), 0, 1);
        int step = (int)Math.round(ratio * 1000);
        if (step == lastSeek) return;
        lastSeek = step;
        send(CollectorLinkMenu.SMELT_SEEK + step);
    }

    private void send(int action) {
        var game = Minecraft.getInstance().gameMode;
        if (game != null) game.handleInventoryButtonClick(menu.containerId, action);
    }

    private void button(GuiGraphicsExtractor graphics, int x, int y, int width, int height, boolean hover, boolean active, double time) {
        theme.button(graphics, left + x, top + y, width, height, active, hover, time);
    }

    private void center(GuiGraphicsExtractor graphics, Component component, int x, int y, int width, int color) {
        int textWidth=font.width(component);
        float scale=Math.min(1F,(width-4F)/Math.max(1,textWidth));
        graphics.pose().pushMatrix();
        graphics.pose().translate(left+x+(width-textWidth*scale)*.5F, top+y+(1-scale)*4);
        graphics.pose().scale(scale, scale);
        graphics.text(font,component,0,0,color,false);
        graphics.pose().popMatrix();
    }

    private void draw(GuiGraphicsExtractor graphics, Component component, int x, int y, int width, int color) {
        graphics.text(font, font.plainSubstrByWidth(component.getString(), width), left + x, top + y, color, false);
    }

    private void fill(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(left + x, top + y, left + x + width, top + y + height, color);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("screen.mdkcosmetic.smelter." + key, args);
    }

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }
}
