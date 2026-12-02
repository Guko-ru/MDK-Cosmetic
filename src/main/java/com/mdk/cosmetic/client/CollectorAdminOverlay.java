package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorAdmin;
import com.mdk.cosmetic.CollectorAdminCatalog;
import com.mdk.cosmetic.CollectorAdmin.Build;
import com.mdk.cosmetic.CollectorEquipmentMenu;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Scalable operator portal within the equipment screen. */
public final class CollectorAdminOverlay {
    static final int ENTRY_X = 374, ENTRY_Y = 292, ENTRY_W = 114, ENTRY_H = 14;
    private static final int INK = 0xFFEAF5FF, SUBTLE = 0xFF9FB2C5;
    private static final Rect CLOSE = new Rect(451,25,21,19);
    private static final Rect[] TAB_AREAS = {new Rect(120,25,78,19), new Rect(202,25,74,19),
            new Rect(280,25,74,19), new Rect(358,25,88,19)};
    private static final String[] TABS = {"quick_access", "catalogue", "commands", "game_settings"};
    private static final Rect TARGET_BOX = new Rect(93,54,233,20), SELF = new Rect(333,54,38,20);
    private static final Rect PICK = new Rect(377,54,70,20), REFRESH = new Rect(453,54,22,20);
    private static final Rect PICK_LIST = new Rect(221,81,254,174), PICK_SEARCH = new Rect(227,100,242,18);
    private static final int QUICK_VISIBLE = 8, PLAYER_VISIBLE = 6, QUICK_START = 108, PLAYER_START = 124;
    private enum Shelf {
        MEMORY("quick_memory", Build.SOUL, Build.MEMORY, Build.METEOR, Build.SPIRES),
        INDUSTRY("quick_industry", Build.INDUSTRY, Build.EXTRACTOR, Build.PLANT_PRESS, Build.WOOD_PRESS,
                Build.GENERATOR, Build.COMPRESSOR, Build.CRUSHER, Build.TANK),
        DEVICES("quick_devices", Build.CROP_FARM, Build.TREE_FARM, Build.MONITOR, Build.SACRIFICIAL, Build.SHIP_DECK, Build.PEDESTAL);

        final String key;
        final List<Build> builds;
        Shelf(String key, Build... builds) {
            this.key = key;
            this.builds = List.of(builds);
        }
    }
    private static final Shelf[] SHELVES = Shelf.values();
    private Shelf shelf = Shelf.INDUSTRY;
    private static final CollectorAdmin.Shortcut[] SHORTCUTS = CollectorAdmin.Shortcut.values();
    private static final String[] COMMANDS = {"player", "item", "helper", "quick", "build", "setting", "price", "odds",
            "inspect", "encounter", "locate"};

    private final EquipmentResonanceTheme theme;
    private EditBox target, playerSearch;
    private boolean open, selecting;
    private int tab, grantOffset, playerOffset, pointerX;
    private List<CollectorAdminCatalog.PlayerId> players = List.of();
    private List<CollectorAdminCatalog.PlayerId> matchingPlayers = List.of();
    private CollectorAdminSettingsPanel settings;
    private CollectorAdminCataloguePanel catalogue;

    CollectorAdminOverlay(EquipmentResonanceTheme theme) { this.theme = theme; }

    static Component tr(String key, Object... args) { return Component.translatable("screen.mdkcosmetic.admin." + key, args); }
    static Component catalog(String key, Object... args) { return CollectorAdminCataloguePanel.tr(key, args); }

    public static void receive(CollectorAdmin.CatalogSnapshot packet) {
        if (Minecraft.getInstance().gui.screen() instanceof CollectorEquipmentScreen screen && screen.getMenu().containerId == packet.menu())
            screen.receiveAdminCatalogue(packet);
    }
    public static void receive(CollectorAdmin.Reading packet) {
        if (Minecraft.getInstance().gui.screen() instanceof CollectorEquipmentScreen screen && screen.getMenu().containerId == packet.request().menu())
            screen.receiveAdminReading(packet);
    }
    void load(CollectorAdmin.Reading packet) {
        if (open) catalogue.reading(packet);
    }

    void load(CollectorAdmin.CatalogSnapshot packet) {
        if (!open) return;
        players = packet.players().stream().sorted(Comparator.comparing(CollectorAdminCatalog.PlayerId::name, String.CASE_INSENSITIVE_ORDER)).toList();
        filterPlayers();
        catalogue.load(packet.entries());
    }

    boolean isOpen() { return open; }

    void open() {
        target = new EditBox(Minecraft.getInstance().font, TARGET_BOX.x+6, TARGET_BOX.y+6,
                TARGET_BOX.w-12, 10, tr("target"));
        target.setBordered(false);
        target.setMaxLength(CollectorAdmin.TARGET_LENGTH);
        target.setHint(tr("target_hint"));
        target.setTextColor(INK);
        fillSelf();
        target.setFocused(false);
        playerSearch = new EditBox(Minecraft.getInstance().font, PICK_SEARCH.x+6, PICK_SEARCH.y+5,
                PICK_SEARCH.w-12, 10, tr("player_search"));
        playerSearch.setBordered(false);
        playerSearch.setMaxLength(CollectorAdmin.TARGET_LENGTH);
        playerSearch.setHint(tr("player_search"));
        playerSearch.setTextColor(INK);
        playerSearch.setResponder(value -> { playerOffset = 0; filterPlayers(); });
        catalogue = new CollectorAdminCataloguePanel(theme);
        open = true;
        tab = grantOffset = playerOffset = 0;
        settings = null;
        players = matchingPlayers = List.of();
        refresh();
    }

    void close() {
        open = false;
        closePicker();
        if (target != null) target.setFocused(false);
    }

    private void closePicker() {
        selecting = false;
        if (playerSearch != null) playerSearch.setFocused(false);
    }

    private void filterPlayers() {
        String filter = playerSearch.getValue().strip().toLowerCase(Locale.ROOT);
        matchingPlayers = filter.isEmpty() ? players : players.stream().filter(player ->
                player.name().toLowerCase(Locale.ROOT).contains(filter) || player.uuid().toString().contains(filter))
                .sorted(Comparator.comparing(player -> !samePlayer(player, filter))).toList();
        playerOffset = Math.min(playerOffset, Math.max(0, matchingPlayers.size()-PLAYER_VISIBLE));
    }

    private static boolean samePlayer(CollectorAdminCatalog.PlayerId player, String id) {
        return player.uuid().toString().equalsIgnoreCase(id) || player.name().equalsIgnoreCase(id);
    }

    private void fillSelf() {
        var player = Minecraft.getInstance().player;
        target.setValue(player == null ? "" : player.getUUID().toString());
    }

    private void refresh() {
        var player = Minecraft.getInstance().player;
        if (player != null) net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorAdmin.CatalogRequest(player.containerMenu.containerId));
    }

    void render(GuiGraphicsExtractor g, int left, int top, int mouseX, int mouseY) {
        int x = mouseX-left, y = mouseY-top;
        pointerX = x;
        double time = Util.getMillis()/1000.0;
        var font = Minecraft.getInstance().font;
        g.nextStratum();
        g.pose().pushMatrix();
        g.nextStratum(); g.pose().translate(left, top);
        g.fill(0, 0, CollectorEquipmentMenu.WIDTH, CollectorEquipmentMenu.HEIGHT, 0xF0070D17);
        theme.background(g, 10, 10, 480, 288, time);
        g.outline(10, 10, 480, 288, theme.accent());
        g.text(font, font.plainSubstrByWidth(tr("title").getString(), 88), 25, 30, INK, false);
        g.fill(25, 48, 472, 49, EquipmentResonanceTheme.mix(0xFF213344, theme.accent(), .25));
        button(g, CLOSE, Component.literal("×"), x, y, time, false);
        for (int i = 0; i < TABS.length; i++) button(g, TAB_AREAS[i], tr(TABS[i]), x, y, time, i == tab);
        if (tab == 3) settings.render(g, x, y, time);
        else {
            g.text(font, tr("target"), 29, 60, SUBTLE, false);
            g.fill(TARGET_BOX.x, TARGET_BOX.y, TARGET_BOX.x+TARGET_BOX.w, TARGET_BOX.y+TARGET_BOX.h, 0xFF101824);
            g.outline(TARGET_BOX.x, TARGET_BOX.y, TARGET_BOX.w, TARGET_BOX.h,
                    target.isFocused() ? theme.accent() : 0xFF425365);
            target.extractRenderState(g, x, y, 0);
            button(g, SELF, tr("self"), x, y, time, false);
            button(g, PICK, tr("players"), x, y, time, selecting);
            button(g, REFRESH, Component.literal("↻"), x, y, time, false);
            switch (tab) {
                case 0 -> quick(g, x, y, time);
                case 1 -> {
                    catalogue.observe(target.getValue().strip());
                    catalogue.render(g, x, y, time);
                }
                case 2 -> commands(g, x, y, time);
            }
            if (selecting) players(g, x, y, time);
            else if (TARGET_BOX.contains(x, y)) {
                var id = target.getValue().strip();
                players.stream().filter(player -> samePlayer(player, id)).findFirst()
                        .ifPresent(player -> g.setTooltipForNextFrame(font, Component.literal(player.name() + " · " + player.uuid()), x, y));
            } else if (REFRESH.contains(x, y)) g.setTooltipForNextFrame(font, tr("refresh_catalogue"), x, y);
        }
        g.nextStratum();
        g.pose().popMatrix();
    }

    private void quick(GuiGraphicsExtractor g, int x, int y, double time) {
        var font = Minecraft.getInstance().font;
        theme.panel(g, 25, 82, 223, 191);
        theme.panel(g, 252, 82, 223, 191);
        for (int i = 0; i < SHELVES.length; i++)
            button(g, shelfButton(i), tr(SHELVES[i].key), x, y, time, shelf == SHELVES[i]);
        g.text(font, tr("progression"), 262, 91, INK, false);
        for (int i = 0; i < QUICK_VISIBLE; i++) {
            if (i < shelf.builds.size())
                button(g, quickRow(true, i), shelf.builds.get(i).label(), x, y, time, false);
            if (grantOffset+i < SHORTCUTS.length)
                button(g, quickRow(false, i), SHORTCUTS[grantOffset+i].label(), x, y, time, false);
        }
        drawTrack(g, 464, QUICK_START, 144, grantOffset, QUICK_VISIBLE, SHORTCUTS.length-QUICK_VISIBLE);
        g.text(font, font.plainSubstrByWidth(tr("placement").getString(), 431), 31, 280, SUBTLE, false);
    }

    private void drawTrack(GuiGraphicsExtractor g, int x, int top, int height, int offset, int visible, int max) {
        if (max <= 0) return;
        int thumb = Math.max(12, height * visible / (visible + max));
        int position = top + (height-thumb)*offset/max;
        g.fill(x, top, x+5, top+height, 0xFF0B1420);
        g.fill(x, position, x+5, position+thumb, theme.accent());
    }

    private void players(GuiGraphicsExtractor g, int x, int y, double time) {
        var font = Minecraft.getInstance().font;
        g.pose().pushMatrix();
        g.nextStratum();
        g.fill(PICK_LIST.x, PICK_LIST.y, PICK_LIST.x+PICK_LIST.w, PICK_LIST.y+PICK_LIST.h, 0xFF101827);
        g.outline(PICK_LIST.x, PICK_LIST.y, PICK_LIST.w, PICK_LIST.h, theme.accent());
        g.text(font, tr("online_players"), 229, 86, INK, false);
        g.fill(PICK_SEARCH.x, PICK_SEARCH.y, PICK_SEARCH.x+PICK_SEARCH.w, PICK_SEARCH.y+PICK_SEARCH.h, 0xFF0C1420);
        g.outline(PICK_SEARCH.x, PICK_SEARCH.y, PICK_SEARCH.w, PICK_SEARCH.h,
                playerSearch.isFocused() ? theme.accent() : 0xFF425365);
        playerSearch.extractRenderState(g, x, y, 0);
        if (matchingPlayers.isEmpty())
            g.text(font, tr(players.isEmpty() ? "no_players" : "player_search_empty"), 229, PLAYER_START+3, SUBTLE, false);
        Component hover = null;
        String recipient = target.getValue().strip();
        for (int i = 0; i < PLAYER_VISIBLE && i+playerOffset < matchingPlayers.size(); i++) {
            var player = matchingPlayers.get(playerOffset+i);
            var rect = playerRow(i);
            boolean active = samePlayer(player, recipient);
            theme.button(g, rect.x, rect.y, rect.w, rect.h, active, rect.contains(x,y), time);
            g.text(font, font.plainSubstrByWidth(player.name(), rect.w-8), rect.x+4, rect.y+1, INK, false);
            drawPlayerId(g, player.uuid().toString(), rect);
            var copy = playerCopy(i);
            button(g, copy, Component.literal("ID"), x, y, time, false);
            if (copy.contains(x, y)) hover = tr("copy_player_id");
            else if (rect.contains(x, y)) hover = Component.literal(player.name() + " · " + player.uuid());
        }
        drawTrack(g, 465, PLAYER_START, PLAYER_VISIBLE * 20, playerOffset, PLAYER_VISIBLE, matchingPlayers.size()-PLAYER_VISIBLE);
        if (hover != null) g.setTooltipForNextFrame(font, hover, x, y);
        g.pose().popMatrix();
    }

    private static void drawPlayerId(GuiGraphicsExtractor g, String id, Rect rect) {
        var font = Minecraft.getInstance().font;
        float scale = Math.min(1, (rect.w - 8F) / font.width(id));
        g.pose().pushMatrix();
        g.pose().translate(rect.x + 4,rect.y + 10);
        g.pose().scale(scale,scale);
        g.text(font, id, 0, 0, SUBTLE, false);
        g.pose().popMatrix();
    }

    private void commands(GuiGraphicsExtractor g, int x, int y, double time) {
        var font = Minecraft.getInstance().font;
        theme.panel(g, 25, 82, 450, 206);
        g.text(font, tr("command_hint"), 35, 91, SUBTLE, false);
        for (int i = 0; i < COMMANDS.length; i++) {
            String key = COMMANDS[i];
            var rect = commandRow(i);
            theme.button(g, rect.x, rect.y, rect.w, rect.h, false, rect.contains(x,y), time);
            g.text(font, font.plainSubstrByWidth(tr("command_" + key).getString(), 154), rect.x+5, rect.y+3, INK, false);
            g.text(font, font.plainSubstrByWidth(example(key), 258), rect.x+163, rect.y+3, SUBTLE, false);
            if (rect.contains(x,y)) g.setTooltipForNextFrame(font, font.split(Component.literal(example(key)), 320), x, y);
        }
    }

    private String example(String name) {
        String actor = com.mojang.brigadier.arguments.StringArgumentType.escapeIfRequired(
                target.getValue().isBlank() ? "@s" : target.getValue().strip());
        return "/mdkadmin " + switch (name) {
            case "player" -> "player " + actor;
            case "item" -> "give " + actor + " item \"mdkcosmetic:power_essence\" 64";
            case "helper" -> "give " + actor + " helper \"guardian/0\"";
            case "quick" -> "quick " + actor + " kit_4";
            case "build" -> "build generator";
            case "setting" -> "setting ship.maximum_blocks 600";
            case "price" -> "price \"collector_pickaxe\" coin 32";
            case "odds" -> "odds \"collector_pickaxe\" 0.05";
            case "inspect" -> "inspect " + actor + " property experience";
            case "encounter" -> "encounter " + actor + " \"ash_colossus/state\"";
            case "locate" -> "locate \"mdkcosmetic:nether_labyrinth\"";
            default -> throw new IllegalArgumentException(name);
        };
    }

    private void button(GuiGraphicsExtractor g, Rect area, Component label, int mx, int my, double time, boolean active) {
        theme.button(g, area.x, area.y, area.w, area.h, active, area.contains(mx,my), time);
        var font = Minecraft.getInstance().font;
        String text = label.getString();
        float scale = Math.min(1F, (area.w-10F)/Math.max(1, font.width(text)));
        g.pose().pushMatrix();
        g.pose().translate(area.x+5, area.y+(area.h-8*scale)/2F);
        g.pose().scale(scale,scale);
        g.text(font, text, 0, 0, INK, false);
        g.pose().popMatrix();
    }

    boolean click(double x, double y, int button, int menuId) {
        if (button != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return true;
        if (CLOSE.contains(x,y)) { close(); return true; }
        for (int i = 0; i < TAB_AREAS.length; i++) if (TAB_AREAS[i].contains(x,y)) {
            closePicker();
            unfocus();
            tab = i;
            if (tab == 3 && settings == null) settings = CollectorAdminSettingsPanel.open(theme);
            return true;
        }
        if (tab == 3) return settings.click(x,y,button);
        if (PICK.contains(x,y)) {
            if (selecting) closePicker();
            else {
                selecting = true;
                playerSearch.setFocused(true);
            }
            unfocus();
            return true;
        }
        if (selecting) return clickPlayer(x, y, button);
        target.setFocused(TARGET_BOX.contains(x,y));
        if (target.isFocused()) {
            catalogue.unfocus();
            target.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(button, 0)), false);
            return true;
        }
        if (SELF.contains(x,y)) { fillSelf(); return true; }
        if (REFRESH.contains(x,y)) { refresh(); return true; }
        String recipient = target.getValue().strip();
        if (tab == 1) return catalogue.click(x,y,button,menuId,recipient);
        if (tab == 2) {
            for (int i = 0; i < COMMANDS.length; i++) if (commandRow(i).contains(x,y))
                Minecraft.getInstance().keyboardHandler.setClipboard(example(COMMANDS[i]));
            return true;
        }
        for (int i = 0; i < SHELVES.length; i++) {
            if (shelfButton(i).contains(x, y)) {
                shelf = SHELVES[i];
                return true;
            }
        }
        if (moveQuickTrack(x, y)) return true;
        for (int i = 0; i < QUICK_VISIBLE; i++) {
            if (i < shelf.builds.size() && quickRow(true,i).contains(x,y)) {
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorAdmin.Grant(menuId, "", CollectorAdminCatalog.Group.BUILD,
                        shelf.builds.get(i).id(), 1));
                return true;
            }
            if (grantOffset+i < SHORTCUTS.length && quickRow(false,i).contains(x,y)) {
                net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorAdmin.Action(menuId, SHORTCUTS[grantOffset+i].action(), recipient));
                return true;
            }
        }
        return true;
    }

    private boolean clickPlayer(double x, double y, int button) {
        if (PICK_SEARCH.contains(x, y)) {
            playerSearch.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(button, 0)), false);
            return true;
        }
        for (int i = 0; i < PLAYER_VISIBLE && i+playerOffset < matchingPlayers.size(); i++) {
            var player = matchingPlayers.get(i+playerOffset);
            if (playerCopy(i).contains(x, y)) {
                Minecraft.getInstance().keyboardHandler.setClipboard(player.uuid().toString());
                return true;
            }
            if (playerRow(i).contains(x, y)) {
                choosePlayer(player);
                return true;
            }
        }
        if (!PICK_LIST.contains(x, y)) closePicker();
        return true;
    }

    private void choosePlayer(CollectorAdminCatalog.PlayerId player) {
        target.setValue(player.uuid().toString());
        closePicker();
    }

    private void unfocus() {
        target.setFocused(false);
        catalogue.unfocus();
    }
    boolean key(int key, int scan, int modifiers) {
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            if (selecting) closePicker(); else close();
        } else if (selecting) {
            boolean enter = key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER;
            if (enter && !matchingPlayers.isEmpty()) {
                var first = matchingPlayers.getFirst();
                if (matchingPlayers.size() == 1 || samePlayer(first, playerSearch.getValue().strip())) choosePlayer(first);
            } else playerSearch.keyPressed(new net.minecraft.client.input.KeyEvent(key, scan, modifiers));
        } else if (tab == 3) return settings.key(key,scan,modifiers);
        else if (target.isFocused()) {
            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_TAB) target.setFocused(false);
            else target.keyPressed(new net.minecraft.client.input.KeyEvent(key,scan,modifiers));
        } else if (tab == 1) return catalogue.key(key,scan,modifiers);
        else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_TAB) target.setFocused(true);
        return true;
    }
    boolean type(char c, int modifiers) {
        if (selecting) playerSearch.charTyped(new net.minecraft.client.input.CharacterEvent(c));
        else if (tab == 3) return settings.type(c,modifiers);
        else if (target.isFocused()) target.charTyped(new net.minecraft.client.input.CharacterEvent(c));
        else if (tab == 1) catalogue.type(c,modifiers);
        return true;
    }
    boolean scroll(double dy) {
        int step = (int)Math.signum(dy)*2;
        if (selecting) playerOffset = Math.clamp(playerOffset-step, 0, Math.max(0, matchingPlayers.size()-PLAYER_VISIBLE));
        else if (tab == 3) return settings.scroll(dy);
        else if (tab == 1) return catalogue.scroll(dy);
        else if (tab == 0) {
            if (pointerX >= 250) grantOffset = Math.clamp(grantOffset-step, 0, SHORTCUTS.length-QUICK_VISIBLE);
        }
        return true;
    }
    boolean drag(double y) {
        if (tab == 3) return settings.drag(y);
        if (tab == 1 && !selecting) return catalogue.drag(y);
        return true;
    }
    boolean release() {
        if (tab == 3) return settings.release();
        if (tab == 1) return catalogue.release();
        return true;
    }

    private boolean moveQuickTrack(double x, double y) {
        if (y < QUICK_START || y >= QUICK_START+144) return false;
        double relative = (y-QUICK_START)/143D;
        if (x >= 463 && x < 474) grantOffset = (int)Math.round(relative*(SHORTCUTS.length-QUICK_VISIBLE));
        else return false;
        return true;
    }

    private static Rect shelfButton(int index) { return new Rect(30 + 72 * index, 85, 69, 17); }
    private static Rect quickRow(boolean structure, int index) { return new Rect(structure ? 33 : 260, QUICK_START+index*18, 200, 16); }
    private static Rect playerRow(int index) { return new Rect(226,PLAYER_START+index*20,213,19); }
    private static Rect playerCopy(int index) { return new Rect(441,PLAYER_START+index*20,22,19); }
    private static Rect commandRow(int index) { return new Rect(33,106+index*16,433,14); }
    private record Rect(int x, int y, int w, int h) {
        boolean contains(double px, double py) { return px >= x && px < x+w && py >= y && py < y+h; }
    }
}
