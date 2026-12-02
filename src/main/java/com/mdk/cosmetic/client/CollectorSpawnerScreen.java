package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorSpawnerCatalog;
import com.mdk.cosmetic.CollectorSpawnerMenu;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class CollectorSpawnerScreen extends CollectorAutomationScreen<CollectorSpawnerMenu> {
    private static final int FIRST_CARD = 53, STEP = 30, SHOWN = 4;
    private final List<CollectorSpawnerCatalog.Entry> entries = CollectorSpawnerCatalog.entries();
    private int selected, offset, drag = -1, edit = -1, pending = -1, pendingValue;
    private boolean mix, offering;
    private EditBox search;
    private List<Integer> filtered = List.of();
    private String number = "";

    public CollectorSpawnerScreen(CollectorSpawnerMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); }

    private static Component label(String key, Object... args) { return Component.translatable("screen.mdkcosmetic.spawner." + key, args); }
    @Override protected Component headerBadge() { return label("profile", menu.count(), CollectorSpawnerCatalog.SECONDS[menu.value(1)]); }

    @Override protected void init() {
        super.init();
        String query = search == null ? "" : search.getValue();
        search = addRenderableWidget(new EditBox(font, leftPos + 23, topPos + 53, 171, 17, label("search")));
        search.setMaxLength(40);
        search.setHint(label("search"));
        search.setValue(query);
        search.setResponder(value -> filter());
        filter();
    }

    private void filter() {
        String query = search.getValue().toLowerCase(java.util.Locale.ROOT).strip();
        filtered = java.util.stream.IntStream.range(0, entries.size()).filter(i ->
                entries.get(i).type().getDescription().getString().toLowerCase(java.util.Locale.ROOT).contains(query)
                        || entries.get(i).id().getPath().contains(query)).boxed().toList();
        offset = 0;
        if (!filtered.isEmpty() && !filtered.contains(selected)) {
            selected = filtered.getFirst();
            offering = false;
        }
    }

        @Override protected void renderMachineBackground(GuiGraphicsExtractor g, float partial, int mx, int my) {
        header(g, menu.running() ? label("next", (menu.remaining() + 19) / 20)
                : label(menu.enabled() ? "waiting" : "disabled"), 0xFFAFA1D3);
        panel(g, 12, 49, 192, 143);
        panel(g, 211, 49, 197, 247);
        inventory(g);
        for (int row = 0; row < SHOWN && row + offset < filtered.size(); row++) {
            int id = filtered.get(row + offset), y = 73 + row * 17;
            var entry = entries.get(id);
            button(g, 23, y, 171, 16, Component.empty(), id == selected, mx, my);
            g.item(new ItemStack(entry.icon()), leftPos + 26, topPos + y);
            text(g, entry.type().getDescription(), 48, y + 4, 117, menu.owned(id) ? 0xFFF0E9FF : 0xFFA7A3B4);
            text(g, menu.owned(id) ? "✓" : "◆", 177, y + 4, 10, menu.owned(id) ? 0xFF83E7C8 : 0xFF9D7CB3);
        }
        if (filtered.isEmpty()) text(g, label("empty"), 26, 85, 158, 0xFFABA0BC);
        if (filtered.size() > SHOWN) {
            int thumb = Math.max(8, 67 * SHOWN / filtered.size());
            int at = 74 + (67 - thumb) * offset / (filtered.size() - SHOWN);
            g.fill(leftPos + 197, topPos + 74, leftPos + 200, topPos + 141, 0xFF292139);
            g.fill(leftPos + 197, topPos + at, leftPos + 200, topPos + at + thumb, 0xFFAB81CE);
        }
        var entry = entries.get(selected);
        if (offering && !menu.owned(selected)) {
            line(g, 24, 144, 168);
            text(g, label("offering"), 25, 147, 144, theme.accent());
            g.item(new ItemStack(entry.currency()), leftPos + 26, topPos + 157);
            text(g, "×" + entry.price(), 45, 161, 24, 0xFFF0D1A4);
            if (entry.offeringCount() > 0) {
                text(g, "+", 73, 161, 10, 0xFFAFA1D3);
                g.item(new ItemStack(entry.drop()), leftPos + 86, topPos + 157);
                text(g, "×" + entry.offeringCount(), 105, 161, 27, 0xFFDDCAE9);
            }
            text(g, label("wallet"), 134, 161, 39, 0xFFB8A8CF);
            button(g, 23, 175, 171, 14, label("confirm"), true, mx, my);
        } else {
            button(g, 23, 149, 143, 20, label(menu.owned(selected) ? "spawn" : "unlock"), true, mx, my);
            text(g, entry.type().getDescription(), 26, 177, 139, 0xFFD7BDEA);
        }
        if (mix) drawMix(g, mx, my);
        else for (int index = 0; index < 7; index++) drawCard(g, index, mx, my);
        button(g, 218, 266, 51, 22, label(menu.enabled() ? "off" : "on"), menu.enabled(), mx, my);
        button(g, 272, 266, 61, 22, label("bounds"), menu.borders(), mx, my);
        button(g, 336, 266, 65, 22, label("symbiosis"), mix || menu.symbiosis(), mx, my);
        if (menu.error() != 0) text(g, label("error_" + menu.error()), 211, 298, 194, 0xFFFF969B);
    }

    private void drawCard(GuiGraphicsExtractor g, int index, int mx, int my) {
        int y = FIRST_CARD + index * STEP;
        boolean available = menu.available(index);
        button(g, 218, y, 183, 27, Component.empty(), available, mx, my);
        text(g, label(CollectorSpawnerCatalog.UPGRADES[index]), 224, y + (available ? 3 : 9), available ? 108 : 117,
                available ? 0xFFDFC8F2 : 0xFF82748F);
        if (!available) {
            int color = 0xFFC5A3DC;
            g.outline(leftPos + 345, topPos + y + 6, 6, 7, color);
            g.fill(leftPos + 343, topPos + y + 11, leftPos + 353, topPos + y + 19, color);
            g.fill(leftPos + 347, topPos + y + 13, leftPos + 349, topPos + y + 17, 0xFF262034);
            drawPrice(g, new CollectorSpawnerCatalog.Price(5, 0), 365, y + 5);
            return;
        }
        int bought = menu.purchased(index), max = CollectorSpawnerCatalog.max(index);
        if (bought < max) {
            drawPrice(g, CollectorSpawnerCatalog.price(index, bought), 365, y + 5);
            text(g, "+", 353, y + 9, 9, theme.accent());
        }
        if (index < 3) {
            int value = pending == index ? pendingValue : menu.value(index);
            drawSlider(g, y + 18, value, menu.purchased(index));
            button(g, 318, y + 12, 29, 13, Component.literal(edit == index ? number + "_" : Integer.toString(display(index, value))), true, mx, my);
        } else if (bought > 0) {
            button(g, 335, y + 4, 60, 19, label(menu.value(index) > 0 ? "yes" : "no"), menu.value(index) > 0, mx, my);
        }
    }

    private void drawPrice(GuiGraphicsExtractor g, CollectorSpawnerCatalog.Price price, int x, int y) {
        g.item(new ItemStack(price.currency()), leftPos + x, topPos + y);
        text(g, Integer.toString(price.amount()), x + 17, y + 5, 18, 0xFFF0D1A4);
    }

    private void drawSlider(GuiGraphicsExtractor g, int y, int value, int max) {
        int x = 226 + Math.round(82F * value / Math.max(1, max));
        g.fill(leftPos + 226, topPos + y, leftPos + 309, topPos + y + 2, 0xFF51465F);
        g.fill(leftPos + 226, topPos + y, leftPos + x + 1, topPos + y + 2, theme.accent());
        g.fill(leftPos + x - 2, topPos + y - 2, leftPos + x + 3, topPos + y + 4, 0xFFE4C5FF);
    }

    private void drawMix(GuiGraphicsExtractor g, int mx, int my) {
        text(g, label("mix_title"), 224, 60, 163, theme.accent());
        text(g, label("mix_total", menu.portion(0) + menu.portion(1) + menu.portion(2), menu.count()),
                224, 76, 163, 0xFFBDABC8);
        for (int slot = 0; slot < 3; slot++) {
            int y = 91 + slot * 48, id = menu.species(slot);
            button(g, 218, y, 183, 42, Component.empty(), id >= 0, mx, my);
            text(g, id >= 0 ? entries.get(id).type().getDescription() : label("mix_assign"),
                    226, y + 6, 128, 0xFFE9D8F5);
            button(g, 359, y + 3, 35, 15, Component.literal(id == selected ? "−" : "←"), id == selected, mx, my);
            int amount = pending == slot + 7 ? pendingValue : menu.portion(slot);
            drawSlider(g, y + 29, amount, menu.count());
            text(g, Integer.toString(amount), 320, y + 25, 26, 0xFFE9D8F5);
        }
        button(g, 219, 240, 179, 19, label(menu.symbiosis() ? "mix_stop" : "mix_start"), menu.symbiosis(), mx, my);
    }

    @Override protected boolean control(double x, double y) {
        if (inside(x, y, 23, 53, 171, 17)) return false;
        search.setFocused(false);
        if (edit >= 0) commit();
        for (int row = 0; row < SHOWN && row + offset < filtered.size(); row++) {
            if (!inside(x, y, 23, 73 + row * 17, 171, 16)) continue;
            selected = filtered.get(row + offset);
            offering = false;
            return true;
        }
        if (inside(x, y, 23, 149, 143, 20) && (!offering || menu.owned(selected))) {
            if (menu.owned(selected)) send(CollectorSpawnerMenu.SELECT + selected);
            else offering = true;
            return true;
        }
        if (offering && !menu.owned(selected) && inside(x, y, 23, 175, 171, 14)) { send(CollectorSpawnerMenu.UNLOCK + selected); return true; }
        if (inside(x, y, 218, 266, 51, 22)) { send(CollectorSpawnerMenu.TOGGLE); return true; }
        if (inside(x, y, 272, 266, 61, 22)) { send(CollectorSpawnerMenu.BORDERS); return true; }
        if (inside(x, y, 336, 266, 65, 22)) { mix = !mix; return true; }
        if (mix) {
            for (int slot = 0; slot < 3; slot++) {
                int row = 91 + slot * 48;
                if (inside(x, y, 350, row, 49, 21)) {
                    int id = menu.species(slot) == selected ? -1 : selected;
                    if (id < 0 || menu.owned(id)) send(CollectorSpawnerMenu.MIX + 256 * slot + id + 1);
                    return true;
                }
                if (inside(x, y, 222, row + 21, 92, 17)) {
                    if (menu.species(slot) >= 0) startDrag(slot + 7, x);
                    return true;
                }
            }
            if (inside(x, y, 219, 240, 179, 19)) { send(CollectorSpawnerMenu.SYM_TOGGLE); return true; }
        } else {
            for (int index = 0; index < 7; index++) {
                int row = FIRST_CARD + index * STEP;
                if (!inside(x, y, 218, row, 183, 27)) continue;
                if (!menu.available(index) || menu.purchased(index) < CollectorSpawnerCatalog.max(index) && x - leftPos >= 350) {
                    send(CollectorSpawnerMenu.BUY + index);
                } else if (index < 3 && inside(x, y, 318, row + 12, 29, 13)) {
                    edit = index;
                    number = "";
                } else if (index < 3 && inside(x, y, 222, row + 11, 91, 15)) {
                    startDrag(index, x);
                } else if (index >= 3 && menu.purchased(index) > 0) {
                    send(CollectorSpawnerMenu.TUNE + index * 16 + (menu.value(index) == 0 ? 1 : 0));
                }
                return true;
            }
        }
        return false;
    }

    private static int display(int index, int value) {
        return index == 1 ? CollectorSpawnerCatalog.SECONDS[value] : index == 2 || index == 0 ? 4 + value : value;
    }

    private void startDrag(int index, double x) { drag = index; updateDrag(x); }

    private void updateDrag(double x) {
        int max = drag >= 7 ? menu.count() : menu.purchased(drag);
        pending = drag;
        pendingValue = Math.clamp((int) Math.round((x - leftPos - 226) * max / 82), 0, max);
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();
        if (drag < 0) return super.mouseDragged(mdkMouse, dx, dy);
        updateDrag(x / scale);
        return true;
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();
        if (drag < 0) return super.mouseReleased(mdkMouse);
        int code = drag >= 7 ? CollectorSpawnerMenu.PORTION + (drag - 7) * 16 : CollectorSpawnerMenu.TUNE + drag * 16;
        send(code + pendingValue);
        drag = pending = -1;
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (inside(x / scale, y / scale, 18, 70, 178, 74)) {
            offset = Math.clamp(offset - (int) Math.signum(dy), 0, Math.max(0, filtered.size() - SHOWN));
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override public boolean charTyped(net.minecraft.client.input.CharacterEvent mdkCharacter) {
        char ch = (char) mdkCharacter.codepoint(); int modifiers = 0;
        if (edit < 0) return super.charTyped(mdkCharacter);
        if (ch >= '0' && ch <= '9' && number.length() < 2) number += ch;
        return true;
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent mdkKey) {
        int key = mdkKey.key(), scan = mdkKey.scancode(), mods = mdkKey.modifiers();
        if (edit >= 0) {
            if (key == 257 || key == 335) commit();
            else if (key == 256) edit = -1;
            else if (key == 259 && !number.isEmpty()) number = number.substring(0, number.length() - 1);
            return true;
        }
        if (search.isFocused() && key != 256 && (search.keyPressed(mdkKey) || key == 69)) return true;
        return super.keyPressed(mdkKey);
    }

    private void commit() {
        if (!number.isEmpty()) {
            int desired = Integer.parseInt(number), index = edit;
            int level = 0, best = Integer.MAX_VALUE;
            for (int i = 0; i <= menu.purchased(index); i++) {
                int distance = Math.abs(display(index, i) - desired);
                if (distance < best) { best = distance; level = i; }
            }
            send(CollectorSpawnerMenu.TUNE + edit * 16 + level);
        }
        edit = -1;
    }
}
