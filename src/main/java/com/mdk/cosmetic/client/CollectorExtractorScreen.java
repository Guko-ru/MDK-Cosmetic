package com.mdk.cosmetic.client;



import com.mdk.cosmetic.CollectorEssenceIndustry;

import com.mdk.cosmetic.CollectorExtractCatalog;

import com.mdk.cosmetic.CollectorExtractor;

import com.mdk.cosmetic.CollectorExtractorMenu;

import com.mdk.cosmetic.CollectorMachineSpeed;

import java.util.ArrayList;

import java.util.Comparator;

import java.util.List;

import java.util.Locale;

import java.util.Optional;

import net.minecraft.util.Util;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.minecraft.client.gui.components.EditBox;

import net.minecraft.network.chat.Component;

import net.minecraft.network.chat.MutableComponent;

import net.minecraft.world.entity.player.Inventory;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Items;





final class CollectorExtractorScreen extends CollectorAutomationScreen<CollectorExtractorMenu> {

    private static final int LIST_X = 20, LIST_Y = 124, ROW_WIDTH = 175, ROW_HEIGHT = 18, VISIBLE = 9;

    private static final int TRACK_X = 198, TRACK_HEIGHT = ROW_HEIGHT * VISIBLE;

    private static final int FILTER_X = 152, FILTER_Y = 90, FILTER_WIDTH = 51;

    private static final int READY = 0xFF96E2AD, PARTIAL = 0xFFFFBA76, MUTED = 0xFFA5BBCB, TEXT = 0xFFE7F2F8;

    private static final String[] MODES = {"mix", "bottle", "harden", "refine"};

    private static final int TAB_WIDTH = 96, TAB_SPACING = 100;

    private static final String[] STATUSES = {"stopped", "working", "structure", "source", "destination", "output", "fuel"};

    private static final String[] SLOTS = {"raw", "glass", "result", "fuel"};



    private record Entry(int id, CollectorExtractCatalog.Liquid liquid, Component name, ItemStack icon,

                         long quantity, long secondary, int coverage, int readiness) {}

    private static final Comparator<Entry> STOCK_ORDER = Comparator.comparingInt(Entry::readiness).reversed()

            .thenComparing(Comparator.comparingInt(Entry::coverage).reversed())

            .thenComparing(Comparator.comparingLong(Entry::quantity).reversed())

            .thenComparing(Comparator.comparingLong(Entry::secondary).reversed())

            .thenComparingInt(Entry::id);



    private EditBox search;

    private String query = "";

    private boolean stockedOnly, dragging;

    private double thumbGrab;

    private int offset, currentMode = -1, highlighted = -1, rawPreview = -1;

    private List<Entry> rows = List.of();

    private List<Entry> displayed = List.of();

    private int displayedOffset, displayedMode = -1;



    CollectorExtractorScreen(CollectorExtractorMenu menu, Inventory inventory, Component title) {

        super(menu, inventory, title);

    }



    private static MutableComponent label(String key, Object... args) {

        return Component.translatable("industry.mdkcosmetic." + key, args);

    }



    @Override protected void init() {

        super.init();

        search = addRenderableWidget(new EditBox(font, leftPos + 26, topPos + 96, 117, 12, label("list.search")));

        search.setBordered(false);

        search.setMaxLength(70);

        search.setHint(label("list.search"));

        search.setValue(query);

        search.setResponder(value -> {

            query = value;

            offset = 0;

            refreshRows();

        });

        refreshRows();

    }



    @Override protected void containerTick() { refreshRows(); }



    private void refreshRows() {

        int mode = menu.mode();

        if (currentMode != mode) {

            offset = 0;

            highlighted = -1;

            currentMode = mode;

        }

        String find = query.strip().toLowerCase(Locale.ROOT);

        var entries = new ArrayList<Entry>();

        var stack = menu.getSlot(CollectorExtractor.RAW).getItem();

        var local = CollectorExtractCatalog.fromItem(stack.getItem());

        if (mode == CollectorExtractor.EXTRACT) {

            for (int i = 0; i < CollectorExtractCatalog.EXTRACTS.size(); i++) {

                var liquid = CollectorExtractCatalog.EXTRACTS.get(i);

                var icon = new ItemStack(CollectorExtractCatalog.sourceItem(liquid.id()));

                long fromMemory = menu.rawStock(i);

                long count = fromMemory + (liquid.equals(local) ? Math.min(stack.getCount(), Long.MAX_VALUE - fromMemory) : 0);

                if (stockedOnly && count == 0) continue;

                var entry = new Entry(i, liquid, icon.getHoverName(), icon, count, menu.balance(liquid.id()), 0, count > 0 ? 2 : 0);

                if (matches(entry, find)) entries.add(entry);

            }

        } else {

            for (int i = 0; i < CollectorExtractCatalog.BLENDS.size(); i++) {

                var blend = CollectorExtractCatalog.BLENDS.get(i);

                var result = blend.liquid();

                var refined = CollectorExtractCatalog.refinedItem(blend.solid());

                if (mode == CollectorExtractor.REFINE && refined == Items.AIR) continue;

                var icon = new ItemStack(mode == CollectorExtractor.REFINE ? refined : CollectorEssenceIndustry.bucket(result.id()));

                long first = menu.balance(blend.first()), second = menu.balance(blend.second());

                long balance = menu.balance(result.id());

                boolean mixing = mode == CollectorExtractor.MIX;

                int cost = mixing ? CollectorExtractCatalog.MIX_INPUT : mode == CollectorExtractor.BOTTLE

                        ? CollectorExtractCatalog.BOTTLE_COST : CollectorExtractCatalog.SOLID_COST;

                long count = mixing ? Math.min(first, second) : balance;

                boolean hasGlass = menu.getSlot(CollectorExtractor.GLASS).hasItem();

                int readiness = count >= cost && (mode != CollectorExtractor.BOTTLE || hasGlass) ? 2

                        : (mixing ? Math.max(first, second) > 0 : count > 0) ? 1 : 0;

                if (stockedOnly && readiness == 0) continue;

                int coverage = mixing && readiness == 1 ? (int) (Math.min(first, cost) + Math.min(second, cost)) : 0;

                var entry = new Entry(i, result, mode == CollectorExtractor.REFINE ? icon.getHoverName() : result.name(), icon,

                        count, mixing ? Math.max(first, second) : 0, coverage, readiness);

                if (matches(entry, find) || !find.isEmpty() && (

                        matches(CollectorExtractCatalog.get(blend.first()).name(), find)

                        || matches(CollectorExtractCatalog.get(blend.second()).name(), find)

                        || matches(Component.translatable("item.mdkcosmetic.element_" + blend.solid()), find)

                        || matches(blend.effect().value().getDisplayName(), find))) entries.add(entry);

            }

        }

        entries.sort(STOCK_ORDER);

        rows = List.copyOf(entries);

        offset = Math.clamp(offset, 0, maximum());

    }



    private boolean matches(Entry entry, String query) {

        return query.isEmpty() || matches(entry.name(), query) || matches(entry.liquid().name(), query) || entry.liquid().id().contains(query);

    }



    private static boolean matches(Component name, String query) {

        return name.getString().toLowerCase(Locale.ROOT).contains(query);

    }



    private int selected() {

        if (menu.mode() != CollectorExtractor.EXTRACT) return menu.selection();

        var local = CollectorExtractCatalog.fromItem(menu.getSlot(CollectorExtractor.RAW).getItem().getItem());

        if (local != null) return CollectorExtractCatalog.index(local.id());

        return menu.linked() ? menu.rawSelection() : rawPreview;

    }



    @Override protected void renderMachineBackground(GuiGraphicsExtractor g, float partial, int mx, int my) {

        if (currentMode != menu.mode()) refreshRows();

        theme.update(minecraft.player);

        time = Util.getMillis() / 1000D;

        theme.background(g, leftPos, topPos, W, H, time);

        text(g, title, 18, 13, 282, TEXT);

        int linked = menu.linked() ? READY : theme.tint(0xFF365065);

        fill(g, 309, 14, 314, 19, linked);

        text(g, label("tanks", menu.tankCount()), 320, 13, 82, theme.accent());

        line(g, 12, 31, 396);

        text(g, status(), 18, 38, 249, statusColor());

        if (menu.phase() != 0) {

            fill(g, 286, 39, 399, 43, theme.tint(0xFF334954));

            fill(g, 286, 39, 286 + 113 * Math.clamp(menu.progress(), 0, 1000) / 1000, 43, theme.accent());

        }



        for (int i = 0; i < MODES.length; i++) {

            int x = 12 + i * TAB_SPACING;

            boolean active = menu.mode() == i + CollectorExtractor.MIX;

            button(g, x, 54, TAB_WIDTH, 20, label("mode." + MODES[i]), active, mx, my);

            if (menu.phase() != 0 && !active) fill(g, x + 1, 55, x + 129, 73, 0x73080D15);

        }



        panel(g, 12, 82, 195, 214);

        button(g, 20, 90, 125, 18, Component.empty(), search.isFocused(), mx, my);

        button(g, FILTER_X, FILTER_Y, FILTER_WIDTH, 18, label("list.stock"), stockedOnly, mx, my);

        text(g, label(menu.mode() == CollectorExtractor.EXTRACT ? "list.raw" : "list.recipes"), 22, 113, 133, MUTED);

        text(g, Integer.toString(rows.size()), 171, 113, 24, theme.accent());

        renderRows(g, mx, my);



        panel(g, 215, 82, 193, 112);

        renderRecipe(g);

        panel(g, 215, 198, 193, 98);

        text(g, playerInventoryTitle, 231, 204, 153, MUTED);

        for (var slot : menu.slots) if (slot.isActive()) theme.slot(g, leftPos + slot.x, topPos + slot.y);

        for (int i = 0; i < SLOTS.length; i++) {

            if (menu.getSlot(i).isActive()) text(g, label("slot." + SLOTS[i]), menu.getSlot(i).x - 2, 140, 41, MUTED);

        }

        int tier = menu.speedLevel();

        button(g, 224, 175, 109, 16, label(tier == CollectorMachineSpeed.MAX ? "speed.max" : "speed.buy",

                tier + 1, CollectorMachineSpeed.cost(tier)), false, mx, my);

        button(g, 336, 175, 63, 16, label(menu.running() ? "stop" : "start"), menu.running(), mx, my);

    }



    private void renderRows(GuiGraphicsExtractor g, int mx, int my) {

        displayed = rows;

        displayedOffset = offset;

        displayedMode = menu.mode();

        int selected = selected();

        for (int i = 0; i < VISIBLE && offset + i < rows.size(); i++) {

            var entry = rows.get(offset + i);

            int y = LIST_Y + ROW_HEIGHT * i;

            boolean chosen = selected == entry.id();

            boolean hovered = inside(mx, my, LIST_X, y, ROW_WIDTH, ROW_HEIGHT);

            int indicator = readinessColor(entry.readiness());

            int background = chosen ? theme.tint(0xFF274356) : hovered ? theme.tint(0xFF202E3A) : 0x35081119;

            if (entry.readiness() > 0 && menu.mode() == CollectorExtractor.MIX)

                background = EquipmentResonanceTheme.mix(background, indicator, chosen || hovered ? .14 : .09);

            fill(g, LIST_X, y, LIST_X + ROW_WIDTH, y + ROW_HEIGHT - 1, background);

            fill(g, LIST_X + 1, y + 3, LIST_X + 3, y + ROW_HEIGHT - 4, indicator);

            if (chosen || highlighted == entry.id()) {

                EquipmentResonanceTheme.frame(g, leftPos + LIST_X, topPos + y,

                        ROW_WIDTH, ROW_HEIGHT - 1, chosen ? theme.accent() : MUTED);

            }

            g.item(entry.icon(), leftPos + LIST_X + 5, topPos + y);

            var number = rowQuantity(entry);

            int width = font.width(number);

            int end = LIST_X + ROW_WIDTH - 5;

            text(g, number, end - width, y + 5, width, indicator);

            text(g, entry.name(), LIST_X + 24, y + 5, ROW_WIDTH - 34 - width, entry.readiness() > 0 || chosen ? TEXT : MUTED);

        }

        if (rows.isEmpty()) text(g, label("list.empty"), 23, 137, 169, MUTED);

        int thumb = thumbHeight(displayed.size());

        int top = thumbTop(displayedOffset, displayed.size(), thumb);

        fill(g, TRACK_X, LIST_Y, TRACK_X + 4, LIST_Y + TRACK_HEIGHT, theme.tint(0xFF303E4B));

        if (maximum() > 0) fill(g, TRACK_X, top, TRACK_X + 4, top + thumb, theme.accent());

    }



    private String rowQuantity(Entry entry) {

        if (menu.mode() == CollectorExtractor.MIX) return compact(entry.quantity() / CollectorExtractCatalog.MIX_INPUT) + "×";

        if (menu.mode() == CollectorExtractor.EXTRACT) return compact(entry.quantity()) + "×";

        return compact(entry.quantity());

    }



    private void renderRecipe(GuiGraphicsExtractor g) {

        int selection = selected();

        if (menu.mode() == CollectorExtractor.EXTRACT) {

            if (selection < 0 || selection >= CollectorExtractCatalog.EXTRACTS.size()) {

                text(g, label("raw.guide"), 224, 94, 170, TEXT);

                text(g, label("raw.yield", CollectorExtractCatalog.YIELD), 224, 112, 170, MUTED);

                return;

            }

            var liquid = CollectorExtractCatalog.EXTRACTS.get(selection);

            g.item(new ItemStack(CollectorExtractCatalog.sourceItem(liquid.id())), leftPos + 223, topPos + 89);

            text(g, liquid.name(), 243, 93, 151, TEXT);

            text(g, label("raw.yield", CollectorExtractCatalog.YIELD), 224, 113, 170, MUTED);

            text(g, label("amount", menu.balance(liquid.id())), 224, 126, 170, MUTED);

            return;

        }

        var blend = CollectorExtractCatalog.BLENDS.get(selection);

        g.item(new ItemStack(CollectorEssenceIndustry.bucket(blend.liquid().id())), leftPos + 223, topPos + 89);

        text(g, blend.liquid().name(), 243, 93, 151, TEXT);

        if (menu.mode() == CollectorExtractor.MIX) {

            input(g, blend.first(), CollectorExtractCatalog.MIX_INPUT, 106);

            input(g, blend.second(), CollectorExtractCatalog.MIX_INPUT, 117);

            text(g, label("yield", CollectorExtractCatalog.MIX_OUTPUT), 224, 128, 172, MUTED);

        } else {

            int cost = menu.mode() == CollectorExtractor.BOTTLE ? CollectorExtractCatalog.BOTTLE_COST : CollectorExtractCatalog.SOLID_COST;

            input(g, blend.liquid().id(), cost, 110);

            var output = menu.mode() == CollectorExtractor.BOTTLE ? label("effect", blend.effect().value().getDisplayName(), blend.seconds())

                    : menu.mode() == CollectorExtractor.REFINE ? CollectorExtractCatalog.refinedItem(blend.solid()).getDefaultInstance().getHoverName()

                    : Component.translatable("item.mdkcosmetic.element_" + blend.solid());

            text(g, output, 224, 124, 171, MUTED);

        }

    }



    private void input(GuiGraphicsExtractor g, String id, int cost, int y) {

        var liquid = CollectorExtractCatalog.get(id);

        long balance = menu.balance(id);

        var amount = label("list.portion", compact(balance), cost);

        int numberWidth = font.width(amount);

        fill(g, 226, y + 2, 232, y + 8, 0xFF000000 | liquid.color());

        text(g, liquid.name(), 236, y, 153 - numberWidth, TEXT);

        text(g, amount, 397 - numberWidth, y, numberWidth, balance >= cost ? READY : PARTIAL);

    }



    @Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partial) {}
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {

        super.extractRenderState(g, mx, my, partial);

        double x = mx / scale, y = my / scale;

        var entry = at(x, y);

        if (entry != null) {

            g.setTooltipForNextFrame(font, tooltip(entry), Optional.empty(), mx, my);

        } else if (inside(x, y, FILTER_X, FILTER_Y, FILTER_WIDTH, 18)) {

            g.setTooltipForNextFrame(font, label("list.stock_hint"), mx, my);

        } else if (inside(x, y, 306, 7, 96, 20)) {

            g.setTooltipForNextFrame(font, List.of(label(menu.linked() ? "storage.linked" : "storage.local"),

                    label("storage.help")), Optional.empty(), mx, my);

        } else if (inside(x, y, 12, 33, 396, 16)) {

            g.setTooltipForNextFrame(font, status(), mx, my);

        } else if (menu.getSlot(CollectorExtractor.FUEL).isActive()

                && inside(x, y, menu.getSlot(CollectorExtractor.FUEL).x, 153, 16, 16)) {

            g.setTooltipForNextFrame(font, label("fuel.hint", menu.fuelTicks() / 20), mx, my);

        } else if (menu.phase() != 0 && inside(x, y, 12, 54, 396, 20)) {

            g.setTooltipForNextFrame(font, label("list.batch_locked"), mx, my);

        }

    }



    private List<Component> tooltip(Entry entry) {

        var lines = new ArrayList<Component>();

        lines.add(entry.name());

        if (menu.mode() == CollectorExtractor.EXTRACT) {

            lines.add(label("list.raw_count", entry.quantity()));

            lines.add(label("amount", entry.secondary()));

            if (!menu.linked()) lines.add(label("storage.help"));

        } else if (menu.mode() == CollectorExtractor.MIX) {

            String key = switch (entry.readiness()) {

                case 2 -> "list.ready";

                case 1 -> "list.partial";

                default -> "list.none";

            };

            lines.add(label(key).withColor(readinessColor(entry.readiness()) & 0xFFFFFF));

            var blend = CollectorExtractCatalog.BLENDS.get(entry.id());

            for (var id : List.of(blend.first(), blend.second()))

                lines.add(label("list.ingredient", CollectorExtractCatalog.get(id).name(), menu.balance(id), CollectorExtractCatalog.MIX_INPUT));

        } else lines.add(label("amount", entry.quantity()));

        if (menu.phase() != 0) lines.add(label("list.batch_locked"));

        return lines;

    }



    private Component status() {

        if (menu.running() && menu.status() == CollectorExtractor.WORKING && menu.phase() != 0)

            return label("phase." + menu.phase());

        return label("status." + STATUSES[Math.clamp(menu.status(), 0, STATUSES.length - 1)]);

    }



    private int statusColor() {

        return menu.status() == CollectorExtractor.WORKING ? READY : menu.running() ? PARTIAL : MUTED;

    }



    @Override protected boolean control(double x, double y) {

        if (search.isFocused() && !inside(x, y, 20, 90, 125, 18)) setFocused(null);

        for (int i = 0; i < MODES.length; i++) if (inside(x, y, 12 + i * TAB_SPACING, 54, TAB_WIDTH, 20)) {

            if (menu.phase() == 0) send(i + CollectorExtractor.MIX);

            return true;

        }

        if (inside(x, y, 224, 175, 109, 16)) {

            if (menu.speedLevel() < CollectorMachineSpeed.MAX) send(9);

            return true;

        }

        if (inside(x, y, 336, 175, 63, 16)) { send(CollectorExtractorMenu.TOGGLE); return true; }

        if (inside(x, y, FILTER_X, FILTER_Y, FILTER_WIDTH, 18)) {

            stockedOnly = !stockedOnly;

            offset = 0;

            refreshRows();

            return true;

        }

        if (maximum() > 0 && inside(x, y, TRACK_X - 1, LIST_Y, 8, TRACK_HEIGHT)) {

            int thumb = thumbHeight(displayed.size());

            double at = y - topPos - thumbTop(displayedOffset, displayed.size(), thumb);

            thumbGrab = at >= 0 && at < thumb ? at : thumb / 2D;

            dragging = true;

            drag(y);

            return true;

        }

        var entry = at(x, y);

        if (entry == null) return false;

        if (displayedMode == menu.mode()) choose(entry.id());

        return true;

    }



    private void choose(int id) {

        highlighted = id;

        if (menu.phase() != 0) return;

        if (menu.mode() == CollectorExtractor.EXTRACT) {

            rawPreview = id;

            if (menu.linked()) send(CollectorExtractorMenu.RAW + id);

        } else send(CollectorExtractorMenu.CHOOSE + id);

    }



    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent mdkKey) {
        int key = mdkKey.key(), scancode = mdkKey.keycode(), modifiers = mdkKey.modifiers();

        if (!search.isFocused() && !rows.isEmpty()) {

            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_UP || key == com.mojang.blaze3d.platform.InputConstants.KEY_DOWN) {

                int id = highlighted < 0 ? selected() : highlighted;

                int index = -1;

                for (int i = 0; i < rows.size(); i++) if (rows.get(i).id() == id) { index = i; break; }

                int next = index < 0 ? offset : Math.clamp(index + (key == com.mojang.blaze3d.platform.InputConstants.KEY_UP ? -1 : 1), 0, rows.size() - 1);

                highlighted = rows.get(next).id();

                if (next < offset) offset = next;

                if (next >= offset + VISIBLE) offset = next - VISIBLE + 1;

                return true;

            }

            if ((key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) && highlighted >= 0

                    && rows.stream().anyMatch(entry -> entry.id() == highlighted)) {

                choose(highlighted);

                return true;

            }

        }

        return super.keyPressed(mdkKey);

    }



    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {

        if (!inside(x / scale, y / scale, 12, 82, 195, 214)) return super.mouseScrolled(x, y, horizontal, vertical);

        offset = Math.clamp(offset - (int) Math.signum(vertical) * 3, 0, maximum());

        return true;

    }



    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();

        if (button == 0 && dragging) { drag(y / scale); return true; }

        return super.mouseDragged(mdkMouse, dx, dy);

    }



    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();

        if (button == 0 && dragging) { dragging = false; return true; }

        return super.mouseReleased(mdkMouse);

    }



    private Entry at(double x, double y) {

        if (!inside(x, y, LIST_X, LIST_Y, ROW_WIDTH, TRACK_HEIGHT)) return null;

        int row = displayedOffset + (int) ((y - topPos - LIST_Y) / ROW_HEIGHT);

        return row < displayed.size() ? displayed.get(row) : null;

    }



    private int maximum() { return Math.max(0, rows.size() - VISIBLE); }



    private static int thumbHeight(int size) {

        return Math.min(TRACK_HEIGHT, Math.max(20, TRACK_HEIGHT * VISIBLE / Math.max(1, size)));

    }



    private static int thumbTop(int offset, int size, int thumb) {

        return LIST_Y + offset * (TRACK_HEIGHT - thumb) / Math.max(1, size - VISIBLE);

    }



    private void drag(double y) {

        double fraction = (y - topPos - LIST_Y - thumbGrab) / Math.max(1, TRACK_HEIGHT - thumbHeight(rows.size()));

        offset = (int) Math.round(Math.clamp(fraction, 0, 1) * maximum());

    }



    private static int readinessColor(int readiness) {

        return readiness == 2 ? READY : readiness == 1 ? PARTIAL : MUTED;

    }



    private void fill(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {

        g.fill(leftPos + x1, topPos + y1, leftPos + x2, topPos + y2, color);

    }



    private static String compact(long count) {

        if (count < 10000) return Long.toString(count);

        var units = new String[]{"k", "M", "G", "T", "P", "E"};

        int unit = -1;

        for (; unit + 1 < units.length && count >= 1000; unit++) count /= 1000;

        return count + units[unit];

    }

}

