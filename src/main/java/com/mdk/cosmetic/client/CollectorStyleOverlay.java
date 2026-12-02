package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorEffectsCatalog;
import com.mdk.cosmetic.MDKCosmetic;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class CollectorStyleOverlay {
    private static final int ROWS = 6;
    private static final String[] FILTERS = {"all", "owned", "free", "paid", "achievement"};
    private static final int[] CATEGORY_COLORS = {0, 0xFF67DA91, 0xFFF29EC9, 0xFFEF7F83, 0xFFECC268};
    private final EquipmentResonanceTheme theme;
    private boolean open, weapon, off;
    private int filter, scroll, selected, previewSword;
    private float yaw = -.22F, zoom = 1;
    private boolean dragging;

    CollectorStyleOverlay(EquipmentResonanceTheme theme) { this.theme = theme; }
    boolean open() { return open; }
    void close() { open = false; dragging = false; }
    void show(boolean weapon) {
        this.weapon = weapon;
        open = true;
        filter = 0;
        scroll = 0;
        selected = 0;
        off = false;
        selectHand(false);
        CollectorStyleClient.send(0, 1);
    }

    private void selectHand(boolean off) {
        this.off = off;
        int skin = CollectorStyleClient.skin(off);
        var player = Minecraft.getInstance().player;
        var held = player == null ? ItemStack.EMPTY : off ? player.getOffhandItem() : player.getMainHandItem();
        int tier = held.is(MDKCosmetic.COLLECTOR_SWORD.get()) ? com.mdk.cosmetic.CollectorSwordProgress.tier(held) : 0;
        previewSword = skin > 0 ? skin : tier > 0 ? tier : Math.max(1, CollectorStyleClient.unlocked());
    }

    static Component tr(String key, Object... args) { return Component.translatable("screen.mdkcosmetic.style." + key, args); }

    static void button(GuiGraphics g, int x, int y, int w, int h, Component title, int accent, boolean on) {
        g.fill(x, y, x + w, y + h, on ? EquipmentResonanceTheme.mix(0xFF142031, accent, .22) : 0xFF142031);
        g.renderOutline(x, y, w, h, on ? accent : 0xFF486071);
        var font = Minecraft.getInstance().font;
        String text = font.plainSubstrByWidth(title.getString(), w - 5);
        g.drawCenteredString(font, text, x + w / 2, y + (h - 8) / 2, on ? 0xFFF8F2FF : 0xFFCEDBE9);
    }

    private List<Integer> entries() {
        return java.util.stream.IntStream.range(0, CollectorEffectsCatalog.EFFECTS.size()).filter(i -> {
            var effect = CollectorEffectsCatalog.EFFECTS.get(i);
            return filter == 0 || category(effect) == filter;
        }).boxed().toList();
    }

    private static int category(CollectorEffectsCatalog.Effect effect) {
        if (CollectorStyleClient.owned(effect.id())) return 1;
        if (effect.advancement() != null) return 4;
        return effect.price() == 0 ? 2 : 3;
    }

    void render(GuiGraphics g, int left, int top, int mx, int my) {
        if (!open) return;
        g.pose().pushMatrix();
        g.nextStratum(); g.pose().translate(left, top);
        var font = Minecraft.getInstance().font;
        double time = net.minecraft.util.Util.getMillis() / 1000D;
        int accent = theme.accent();
        g.fill(0, 0, 500, 308, 0xF5070D17);
        theme.background(g, 10, 9, 480, 290, time);
        g.renderOutline(10, 9, 480, 290, accent);
        g.drawString(font, tr(weapon ? "weapon" : "effects"), 25, 23, 0xFFF0E5FF, false);
        button(g, 457, 17, 23, 21, Component.literal("×"), accent, false);
        theme.panel(g, 24, 48, 175, 222);
        theme.panel(g, 208, 48, 267, 222);
        drawPreview(g, time);
        g.drawCenteredString(font, tr("preview"), 111, 56, 0xFFEBDEFF);
        g.drawCenteredString(font, font.plainSubstrByWidth(tr("preview_control").getString(), 163), 111, 250, 0xFFA4B8CA);
        if (weapon) drawWeapon(g, accent);
        else drawEffects(g, accent, mx - left, my - top);
        g.pose().popMatrix();
    }

    private void drawPreview(GuiGraphics g, double time) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null) return;
        int accent = theme.accent();
        for (int i = 0; i < 55; i++) {
            double angle = i * .11424 + time * .52;
            int x = 111 + (int) (Math.cos(angle) * 69);
            int y = 207 + (int) (Math.sin(angle) * 12);
            g.fill(x, y, x + 2, y + 1, EquipmentResonanceTheme.mix(0xFF152137, accent, .38));
        }
        float body = player.yBodyRot, turn = player.getYRot(), head = player.yHeadRot, oldHead = player.yHeadRotO, pitch = player.getXRot();
        var hand = off ? net.minecraft.world.InteractionHand.OFF_HAND : net.minecraft.world.InteractionHand.MAIN_HAND;
        ItemStack oldHand = player.getItemInHand(hand);
        if (weapon) {
            var stack = new ItemStack(MDKCosmetic.COLLECTOR_SWORD.get());
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt("StylePreview", previewSword));
            player.setItemInHand(hand, stack);
        }
        player.yBodyRot = 180;
        player.setYRot(180);
        player.yHeadRot = 180;
        player.yHeadRotO = 180;
        player.setXRot(0);
        try {
            com.mdk.cosmetic.client.InventoryEntityPreview.render(g, 28, 65, 194, 237, (float) (68 * zoom), new Vector3f(0, 1.12F, 0),
                    new Quaternionf().rotateZ((float) Math.PI).rotateY(yaw), new Quaternionf(), player);
        } finally {
            player.yBodyRot = body;
            player.setYRot(turn);
            player.yHeadRot = head;
            player.yHeadRotO = oldHead;
            player.setXRot(pitch);
            if (weapon) player.setItemInHand(hand, oldHand);
        }
        if (!weapon && selected >= 0) {
            var effect = CollectorEffectsCatalog.EFFECTS.get(selected);
            CollectorParticlePreview.draw(g, effect, 111, 148, time);
        }
    }

    private static Component name(CollectorEffectsCatalog.Effect effect) { return tr("effect." + effect.id()); }

    private void drawEffects(GuiGraphics g, int accent, int mx, int my) {
        var font = Minecraft.getInstance().font;
        for (int i = 0; i < FILTERS.length; i++)
            button(g, 215 + i * 50, 56, 49, 18, tr(FILTERS[i] + "_tab"), i == 0 ? accent : CATEGORY_COLORS[i], filter == i);
        var entries = entries();
        scroll = Math.clamp(scroll, 0, Math.max(0, entries.size() - ROWS));
        for (int row = 0; row < ROWS && row + scroll < entries.size(); row++) {
            int i = entries.get(row + scroll);
            var effect = CollectorEffectsCatalog.EFFECTS.get(i);
            int y = 81 + 19 * row;
            int color = CATEGORY_COLORS[category(effect)];
            button(g, 215, y, 249, 17, name(effect), color, selected == i);
            g.fill(222, y + 5, 227, y + 12, color);
            if (CollectorStyleClient.effect().equals(effect.id())) g.drawString(font, "◆", 448, y + 5, accent, false);
        }
        if (entries.isEmpty()) g.drawCenteredString(font, tr("empty"), 339, 125, 0xFF9FB5CA);
        if (selected < 0) return;
        var effect = CollectorEffectsCatalog.EFFECTS.get(selected);
        boolean owned = CollectorStyleClient.owned(effect.id());
        boolean locked = !owned && effect.advancement() != null && !CollectorStyleClient.earned(effect.id());
        g.drawString(font, name(effect), 217, 203, 0xFFF2E7FF, false);
        if (effect.price() > 0 && !owned) {
            g.renderItem(new ItemStack(effect.payment()), 420, 197);
            g.drawString(font, Integer.toString(effect.price()), 439, 203, 0xFFF1D299, false);
        }
        boolean active = CollectorStyleClient.effect().equals(effect.id());
        String label = locked ? "locked" : active ? "unequip" : owned ? "equip" : effect.price() > 0 ? "buy" : "unlock";
        button(g, 216, 222, 247, 22, tr(label), accent, !locked);
        if (effect.advancement() != null && !owned && inside(mx, my, 216, 222, 247, 22)) {
            var key = com.mdk.cosmetic.CollectorStyleNetwork.advancementTitle(effect.advancement());
            g.setTooltipForNextFrame(font, tr("requires", key), mx, my);
        }
        if (CollectorStyleClient.fundsError != 0 && net.minecraft.util.Util.getMillis() - CollectorStyleClient.fundsError < 4500) {
            g.drawCenteredString(font, tr("funds"), 339, 252, 0xFFFFA5AD);
        }
    }

    private void drawWeapon(GuiGraphics g, int accent) {
        var font = Minecraft.getInstance().font;
        button(g, 215, 17, 112, 22, tr("main_hand"), accent, !off);
        button(g, 331, 17, 112, 22, tr("off_hand"), accent, off);
        for (int tier = 1; tier <= 4; tier++) {
            boolean locked = CollectorStyleClient.unlocked() < tier;
            int x = 217 + (tier - 1) * 63;
            button(g, x, 61, 58, 38, tr("style_tier", tier), accent, previewSword == tier);
            if (locked) g.drawCenteredString(font, tr("locked"), x + 29, 104, 0xFF9AA8BB);
        }
        int y = 130;
        for (var line : font.split(tr("ability_" + previewSword, Component.keybind("key.mdkcosmetic.sword_wheel")), 237)) {
            g.drawString(font, line, 217, y, 0xFFC6D7E8, false);
            y += 11;
        }
        button(g, 216, 179, 247, 24, tr(CollectorStyleClient.unlocked() < previewSword ? "locked"
                : CollectorStyleClient.skin(off) == previewSword ? "reset_skin" : "equip"), accent,
                CollectorStyleClient.unlocked() >= previewSword);
        g.drawString(font, tr("carry"), 217, 216, 0xFFD1E1EF, false);
        for (int i = 0; i < 3; i++) button(g, 216 + i * 84, 231, 79, 24, tr("carry_" + i), accent, CollectorStyleClient.carry() == i);
    }

    private static boolean inside(double x, double y, int a, int b, int w, int h) {
        return x >= a && x < a + w && y >= b && y < b + h;
    }

    boolean click(double x, double y, int button) {
        if (button != 0) return true;
        if (inside(x, y, 457, 17, 23, 21)) close();
        else if (inside(x, y, 24, 48, 175, 222)) dragging = true;
        else if (weapon) {
            if (inside(x, y, 215, 17, 112, 22)) selectHand(false);
            if (inside(x, y, 331, 17, 112, 22)) selectHand(true);
            for (int i = 0; i < 4; i++) if (inside(x, y, 217 + i * 63, 61, 58, 38)) previewSword = i + 1;
            if (inside(x, y, 216, 179, 247, 24) && CollectorStyleClient.unlocked() >= previewSword)
                CollectorStyleClient.send(off ? 5 : 2, CollectorStyleClient.skin(off) == previewSword ? 0 : previewSword);
            for (int i = 0; i < 3; i++) if (inside(x, y, 216 + i * 84, 231, 79, 24)) CollectorStyleClient.send(3, i);
        } else {
            for (int i = 0; i < FILTERS.length; i++) if (inside(x, y, 215 + i * 50, 56, 49, 18)) {
                filter = i;
                scroll = 0;
                selected = entries().stream().findFirst().orElse(-1);
            }
            var list = entries();
            for (int row = 0; row < ROWS && row + scroll < list.size(); row++) if (inside(x, y, 215, 81 + row * 19, 249, 17)) selected = list.get(row + scroll);
            if (selected >= 0 && inside(x, y, 216, 222, 247, 22)) {
                var effect = CollectorEffectsCatalog.EFFECTS.get(selected);
                if (effect.advancement() == null || CollectorStyleClient.owned(effect.id()) || CollectorStyleClient.earned(effect.id())) {
                    CollectorStyleClient.send(1, CollectorStyleClient.effect().equals(effect.id()) ? -1 : selected);
                }
            }
        }
        return true;
    }

    boolean release() { dragging = false; return true; }
    boolean drag(double delta) { if (dragging) yaw += (float) delta * .019F; return true; }
    boolean scroll(double x, double y, double dy) {
        if (inside(x, y, 24, 48, 175, 222)) zoom = Math.clamp(zoom + (float) dy * .07F, .68F, 1.35F);
        else if (!weapon && dy != 0) scroll = Math.clamp(scroll - (dy > 0 ? 1 : -1), 0, Math.max(0, entries().size() - ROWS));
        return true;
    }
}
