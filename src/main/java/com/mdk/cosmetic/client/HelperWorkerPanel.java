package com.mdk.cosmetic.client;

import com.mdk.cosmetic.HelperWorker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

public final class HelperWorkerPanel {
    public static final int LOGGING = HelperWorker.LOGGING, MINING = HelperWorker.MINING;
    private static final String[] MINERALS = {"stone", "iron", "gold", "lapis", "redstone", "diamond"};
    private static final String[] FOREST = {"logs", "leaves", "hives"};
    private static final net.minecraft.world.item.Item[] MINERAL_ICONS = {
        Items.STONE, Items.IRON_ORE, Items.GOLD_ORE, Items.LAPIS_ORE, Items.REDSTONE_ORE, Items.DIAMOND_ORE
    };
    private static final net.minecraft.world.item.Item[] FOREST_ICONS = {Items.OAK_LOG, Items.OAK_LEAVES, Items.BEE_NEST};
    private static final HelperWorker.Status[] STATUSES = {HelperWorker.Status.EMPTY, HelperWorker.Status.EMPTY};
    private final EquipmentResonanceTheme theme;
    private boolean open;
    private int mode;

    HelperWorkerPanel(EquipmentResonanceTheme theme) { this.theme = theme; }

    public static void receive(HelperWorker.Status status) {
        if (status.mode() == MINING || status.mode() == LOGGING) STATUSES[status.mode()] = status;
    }

    static void reset() {
        STATUSES[LOGGING] = HelperWorker.Status.EMPTY;
        STATUSES[MINING] = HelperWorker.Status.EMPTY;
    }

    static BlockPos workTarget() {
        for (var state : STATUSES) if (state.running() && state.working()) return state.target();
        return null;
    }

    void open(int mode) {
        if (mode != MINING && mode != LOGGING) return;
        this.mode = mode;
        open = true;
        send(HelperWorker.REQUEST);
    }

    boolean isOpen() { return open; }
    void close() { open = false; }

    private void send(int operation) {
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new HelperWorker.Control(mode, operation));
    }

    static Component tr(String key, Object... args) {
        return Component.translatable("screen.mdkcosmetic.worker." + key, args);
    }

    void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        var mc = Minecraft.getInstance();
        var font = mc.font;
        var state = STATUSES[mode];
        var skills = CollectorHelpersClient.local();
        var names = mode == MINING ? MINERALS : FOREST;
        var icons = mode == MINING ? MINERAL_ICONS : FOREST_ICONS;
        int accent = theme.accent();
        bold(g, tr(mode == MINING ? "miner" : "logger"), 24, 49, accent);
        g.text(font, tr("fortune", HelperWorker.fortune(skills, mode)), 278, 50, 0xFFD4C6E9, false);
        g.text(font, tr("efficiency", HelperWorker.efficiency(skills, mode)), 364, 50, 0xFFD4C6E9, false);
        theme.panel(g, 22, 67, 217, 193);
        theme.panel(g, 247, 67, 229, 193);
        bold(g, tr("materials"), 33, 77, 0xFFE8DEF6);
        Component tooltip = null;
        for (int material = 0; material < names.length; material++) {
            int y = 95 + material * 22;
            boolean available = HelperWorker.unlocked(skills, mode, material);
            boolean selected = available && (state.materials() & (1 << material)) != 0;
            button(g, 32, y, 196, 19, tr(names[material]), selected);
            g.item(new ItemStack(icons[material]), 37, y + 1);
            if (HelperWorker.silkUnlocked(skills, mode, material) && state.silk())
                g.text(font, "✦", 210, y + 5, 0xFFADE7EE, false);
            if (!available) g.text(font, "×", 211, y + 5, 0xFFB39CAA, false);
            if (!available && hit(mouseX, mouseY, 32, y, 196, 19))
                tooltip = tr("locked");
            if (mode == LOGGING && material == 2 && !state.silk() && available && hit(mouseX, mouseY, 32, y, 196, 19))
                tooltip = tr("hives_need_silk");
        }
        bold(g, tr("area"), 257, 77, 0xFFE8DEF6);
        button(g, 257, 95, 102, 21, tr("nearby"), !state.area());
        button(g, 363, 95, 103, 21, tr("choose_area"), state.area());
        if (state.area()) {
            clipped(g, tr("corner", 1, state.first().toShortString()), 260, 126, 201, 0xFFD4C6E9);
            clipped(g, tr("corner", 2, state.second().toShortString()), 260, 140, 201, 0xFFD4C6E9);
        } else {
            button(g, 257, 121, 24, 20, Component.literal("−"), state.radius() > HelperWorker.MIN_RADIUS);
            g.centeredText(font, tr("radius", state.radius()), 361, 127, 0xFFD4C6E9);
            button(g, 442, 121, 24, 20, Component.literal("+"), state.radius() < HelperWorker.MAX_RADIUS);
        }
        button(g, 257, 154, 209, 21, tr(state.silk() ? "silk_on" : "silk_off"), state.silk());
        g.textWithWordWrap(font, tr("silk_hint"), 259, 184, 201, 0xFFA8BBCB);
        if (state.working()) clipped(g, tr("target", state.target().toShortString()), 260, 216, 200, 0xFFADDFE8);
        clipped(g, tr("collected", state.harvested()), 260, 235, 200, 0xFFDACBF0);
        button(g, 24, 267, 121, 22, tr(state.running() ? "pause" : "start"), state.running());
        clipped(g, tr(state.reason()), 154, 274, 202, state.running() ? 0xFFADE7EE : 0xFFC4B8D6);
        button(g, 365, 267, 108, 22, tr("back"), false);
        if (tooltip != null) g.setTooltipForNextFrame(font, tooltip, mouseX, mouseY);
    }

    boolean click(double x, double y) {
        var state = STATUSES[mode];
        var skills = CollectorHelpersClient.local();
        if (hit(x, y, 365, 267, 108, 22)) {
            close();
        } else if (hit(x, y, 24, 267, 121, 22)) {
            send(HelperWorker.TOGGLE);
        } else if (hit(x, y, 257, 95, 102, 21)) {
            send(HelperWorker.NEARBY);
        } else if (hit(x, y, 363, 95, 103, 21)) {
            send(HelperWorker.MARK);
            var player = Minecraft.getInstance().player;
            if (player != null) player.closeContainer();
        } else if (!state.area() && hit(x, y, 257, 121, 24, 20)) {
            send(HelperWorker.SMALLER);
        } else if (!state.area() && hit(x, y, 442, 121, 24, 20)) {
            send(HelperWorker.LARGER);
        } else if (hit(x, y, 257, 154, 209, 21)) {
            send(HelperWorker.SILK);
        } else {
            int rows = mode == MINING ? MINERALS.length : FOREST.length;
            for (int material = 0; material < rows; material++) {
                if (HelperWorker.unlocked(skills, mode, material) && hit(x, y, 32, 95 + material * 22, 196, 19)) {
                    send(HelperWorker.FILTER + material);
                    break;
                }
            }
        }
        return true;
    }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, Component label, boolean active) {
        CollectorStyleOverlay.button(g, x, y, w, h, label, theme.accent(), active);
    }

    private static boolean hit(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private static void bold(GuiGraphicsExtractor g, Component label, int x, int y, int color) {
        g.text(Minecraft.getInstance().font, label.copy().withStyle(net.minecraft.ChatFormatting.BOLD), x, y, color, false);
    }

    private static void clipped(GuiGraphicsExtractor g, Component label, int x, int y, int width, int color) {
        var font = Minecraft.getInstance().font;
        g.text(font, font.plainSubstrByWidth(label.getString(), width), x, y, color, false);
    }
}
