package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorAdmin;
import com.mdk.cosmetic.CollectorAdminCatalog;
import com.mdk.cosmetic.progression.ExpeditionAdmin;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.text.Collator;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Local search and viewport over the active server's typed catalogue. */
final class CollectorAdminCataloguePanel {
    private static final int ROW = 22, GROUP_ROW = 13;
    private static final int LEFT = 25, GROUP_WIDTH = 118, LIST = 150, TOP = 113, TRACK = 467;
    private static final int LIST_RIGHT = 463;
    private static final int CONTROL_Y = 263, CONTROL_HEIGHT = 21;
    private static final int AMOUNT_X = 287, AMOUNT_WIDTH = 36;
    private static final int READ_X = 327, READ_WIDTH = 25, COPY_WITH_READ_X = 355, COPY_WITH_READ_WIDTH = 20;
    private static final int QUIET = 0xFF9AB1C7, TEXT = 0xFFE9F5FF;
    private static final CollectorAdminCatalog.Group[] GROUPS = CollectorAdminCatalog.Group.values();
    private record Searchable(CollectorAdminCatalog.Entry entry, String label, String words) {}
    private final int[] counts = new int[GROUPS.length];

    private final EquipmentResonanceTheme theme;
    private final EditBox search, amount;
    private final Map<String, ItemStack> icons = new HashMap<>();
    private List<Searchable> rows = List.of(), visible = List.of();
    private CollectorAdminCatalog.Group group;
    private CollectorAdminCatalog.Entry selected;
    private CollectorAdmin.Probe requested;
    private Component currentValue;
    private long probeAfter;

    void observe(String target) {
        if (selected == null || selected.group() != CollectorAdminCatalog.Group.WORLD && !CollectorAdminCatalog.supportsRead(selected.group())) {
            requested = null;
            currentValue = null;
            return;
        }
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        if (requested == null || !requested.target().equals(target) || requested.group() != selected.group()
                || !requested.id().equals(selected.id())) {
            requested = new CollectorAdmin.Probe(player.containerMenu.containerId, target, selected.group(), selected.id());
            currentValue = null;
            probeAfter = CollectorAdminCatalog.supportsRead(selected.group()) ? net.minecraft.util.Util.getMillis() + 180 : 0;
        }
        if (probeAfter != 0 && net.minecraft.util.Util.getMillis() >= probeAfter) {
            probeAfter = 0;
            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(requested);
        }
    }

    void reading(CollectorAdmin.Reading value) {
        if (value.request().equals(requested)) currentValue = value.value();
    }

    private int scroll;
    private boolean loading = true, dragging;

    CollectorAdminCataloguePanel(EquipmentResonanceTheme theme) {
        this.theme = theme;
        search = field(33, 88, 430, "search", 80);
        amount = field(292, 267, AMOUNT_WIDTH-10, "amount", 10);
        search.setHint(tr("search"));
        search.setResponder(input -> { scroll = 0; filter(); });
        com.mdk.cosmetic.client.EditBoxFilter.install(amount, input -> input.chars().allMatch(ch -> ch >= '0' && ch <= '9'));
    }

    void load(List<CollectorAdminCatalog.Entry> entries) {
        var locale = Minecraft.getInstance().options.languageCode.startsWith("ru") ? Locale.forLanguageTag("ru") : Locale.ENGLISH;
        var order = Collator.getInstance(locale);
        rows = entries.stream().sorted(Comparator
                .comparing(CollectorAdminCatalog.Entry::group)
                .thenComparing(entry -> entry.label().getString(), order)
                .thenComparing(CollectorAdminCatalog.Entry::id))
                .map(entry -> new Searchable(entry, normalized(entry.label().getString()), normalized(entry.label().getString() + " " + entry.id() + " " + entry.group().id() + " " + entry.group().label().getString())))
                .toList();
        Arrays.fill(counts, 0);
        for (var row : rows) counts[row.entry.group().ordinal()]++;
        icons.clear();
        requested = null;
        loading = false;
        filter();
    }

    private static String normalized(String value) {
        return value.toLowerCase(Locale.ROOT).replace('ё', 'е').strip();
    }

    private void filter() {
        var query = normalized(search.getValue());
        var terms = query.split("\\s+");
        var matches = rows.stream().filter(row -> (group == null || group == row.entry.group())
                && Arrays.stream(terms).allMatch(row.words::contains));
        if (!query.isBlank()) matches = matches.sorted(Comparator.comparingInt(row -> relevance(row, query, terms)));
        visible = matches.toList();
        scroll = Math.clamp(scroll, 0, maximumScroll());
        if (selected != null && visible.stream().noneMatch(row -> row.entry.equals(selected))) selected = null;
    }

    private static int relevance(Searchable row, String query, String[] terms) {
        if (row.entry.id().equals(query)) return 0;
        if (row.label.equals(query)) return 1;
        if (row.entry.id().startsWith(query) || row.label.startsWith(query)) return 2;
        return Arrays.stream(terms).allMatch(row.label::contains) ? 3 : 4;
    }

    private boolean expandedReading() {
        return group == CollectorAdminCatalog.Group.ENCOUNTER || group == CollectorAdminCatalog.Group.WORLD
                || selected != null && (selected.group() == CollectorAdminCatalog.Group.ENCOUNTER
                        || selected.group() == CollectorAdminCatalog.Group.WORLD);
    }

    private int visibleRows() { return expandedReading() ? 5 : 6; }
    private int maximumScroll() { return Math.max(0, visible.size() - visibleRows()); }

    private static EditBox field(int x, int y, int width, String name, int limit) {
        var text = new EditBox(Minecraft.getInstance().font, x, y, width, 11, tr(name));
        text.setBordered(false);
        text.setMaxLength(limit);
        text.setTextColor(TEXT);
        return text;
    }

    static Component tr(String key, Object... args) {
        return Component.translatable("screen.mdkcosmetic.admin.catalog." + key, args);
    }

    void render(GuiGraphicsExtractor g, int mx, int my, double time) {
        var font = Minecraft.getInstance().font;
        fieldBox(g, search, LEFT, 83, 450, 21);
        search.extractRenderState(g, mx, my, 0);
        if (directory()) {
            drawDirectory(g, mx, my, time);
            return;
        }
        theme.panel(g, LEFT, 110, GROUP_WIDTH, 185);
        int rowsOnScreen = visibleRows();
        theme.panel(g, LIST - 2, 110, 327, expandedReading() ? 114 : 143);
        theme.panel(g, LIST - 2, expandedReading() ? 226 : 257, 327, expandedReading() ? 64 : 33);
        button(g, LEFT+4, TOP, GROUP_WIDTH-8, 12, tr("all"), mx, my, time, group == null);
        for (int i = 0; i < GROUPS.length; i++)
            button(g, LEFT+4, TOP+(i+1)*GROUP_ROW, GROUP_WIDTH-8, 12, GROUPS[i].label(), mx, my, time, group == GROUPS[i]);
        Component hover = null;
        if (visible.isEmpty()) g.text(font, tr(loading ? "loading" : "empty"), LIST+8, TOP+10, QUIET, false);
        for (int row = 0; row < rowsOnScreen && scroll+row < visible.size(); row++) {
            var entry = visible.get(scroll+row).entry;
            int y = TOP+row*ROW;
            boolean pointed = inside(mx, my, LIST, y, LIST_RIGHT-LIST, ROW-1);
            theme.button(g, LIST, y, LIST_RIGHT-LIST, ROW-1, entry.equals(selected), pointed, time);
            var icon = icons.computeIfAbsent(entry.icon(), CollectorAdminCataloguePanel::icon);
            if (!icon.isEmpty()) g.item(icon, LIST+4, y+2);
            g.text(font, font.plainSubstrByWidth(entry.label().getString(), LIST_RIGHT-LIST-31), LIST+25, y+3, TEXT, false);
            g.text(font, font.plainSubstrByWidth(entry.group().label().getString() + " · " + entry.id(), LIST_RIGHT-LIST-31),
                    LIST+25, y+12, QUIET, false);
            if (pointed) hover = entry.label().copy().append(" · ").append(entry.id());
        }
        if (maximumScroll() > 0) {
            int track = ROW*rowsOnScreen;
            int thumb = Math.max(10, track*rowsOnScreen/visible.size());
            int y = TOP+(track-thumb)*scroll/maximumScroll();
            g.fill(TRACK, TOP, TRACK+5, TOP+track, 0xFF0B1420);
            g.fill(TRACK, y, TRACK+5, y+thumb, theme.accent());
        }
        if (selected == null) {
            g.text(font, tr("result_count", visible.size()), LIST+8, 265, QUIET, false);
        } else if (expandedReading()) {
            boolean world = selected.group() == CollectorAdminCatalog.Group.WORLD;
            g.text(font, font.plainSubstrByWidth(selected.label().getString(), 306), LIST+7, 230, TEXT, false);
            var details = font.split(currentValue == null ? tr(world ? "locate_hint" : "loading") : currentValue, 309);
            for (int i = 0; i < Math.min(3, details.size()); i++)
                g.text(font, details.get(i), LIST+7, 239+8*i, theme.accent(), false);
            g.text(font, font.plainSubstrByWidth(selected.id(), world ? 180 : 165), LIST+7, 270, QUIET, false);
            if (currentValue != null && inside(mx, my, LIST+4, 229, 310, 33))
                hover = selected.label().copy().append("\n").append(currentValue);
            var operation = ExpeditionAdmin.operation(selected.id());
            button(g, 379, 263, 89, 21, tr(world ? "locate" : operation == null ? "inspect_action" : switch (operation.action()) {
                case STATE -> "inspect_action"; case PHASE -> "set_phase"; case ATTACK -> "start_attack";
            }), mx, my, time, false);
        } else {
            int available = selected.adjustable() ? 126 : canCopyReading() ? 165 : 184;
            g.text(font, font.plainSubstrByWidth(selected.label().getString(), available), LIST+7, 264, TEXT, false);
            g.text(font, font.plainSubstrByWidth(currentValue == null ? selected.id() : currentValue.getString(), available), LIST+7, 276, currentValue == null ? QUIET : theme.accent(), false);
            if (currentValue != null && inside(mx, my, LIST+6, 261, available, 26)) hover = selected.label().copy().append("\n").append(selected.id()).append("\n").append(currentValue);
            if (selected.adjustable()) {
                fieldBox(g, amount, AMOUNT_X, CONTROL_Y, AMOUNT_WIDTH, CONTROL_HEIGHT);
                amount.extractRenderState(g, mx, my, 0);
                if (control(mx, my, AMOUNT_X, AMOUNT_WIDTH)) hover = tr("range", selected.minimum(), selected.maximum());
            }
            button(g, 379, 263, 89, 21, tr(switch (selected.group()) {
                case BUILD -> "place"; case WORLD -> "locate"; case PROPERTY -> "apply"; case ENTITY -> "spawn";
                default -> "give";
            }), mx, my, time, false);
        }
        if (selected != null) {
            var hint = drawCommandCopies(g, mx, my, time);
            if (hint != null) hover = hint;
        }
        if (hover != null) g.setTooltipForNextFrame(font, font.split(hover, 240), mx, my);
    }

    private boolean canCopyReading() { return CollectorAdminCatalog.supportsRead(selected.group()); }

    private Component drawCommandCopies(GuiGraphicsExtractor g, int mx, int my, double time) {
        if (!canCopyReading()) {
            button(g, 342, CONTROL_Y, 33, CONTROL_HEIGHT, tr("copy"), mx, my, time, false);
            return control(mx, my, 342, 33) ? tr("copy_action") : null;
        }
        button(g, READ_X, CONTROL_Y, READ_WIDTH, CONTROL_HEIGHT, tr("copy_read_short"), mx, my, time, false);
        button(g, COPY_WITH_READ_X, CONTROL_Y, COPY_WITH_READ_WIDTH, CONTROL_HEIGHT, tr("copy_action_short"), mx, my, time, false);
        if (control(mx, my, READ_X, READ_WIDTH)) return tr("copy_read");
        return control(mx, my, COPY_WITH_READ_X, COPY_WITH_READ_WIDTH) ? tr("copy_action") : null;
    }

    private static boolean control(double x, double y, int left, int width) {
        return inside(x, y, left, CONTROL_Y, width, CONTROL_HEIGHT);
    }

    private boolean directory() { return group == null && search.getValue().isBlank(); }

    private static final List<CollectorAdminCatalog.Group> SECTIONS = List.of(
            CollectorAdminCatalog.Group.HELPER, CollectorAdminCatalog.Group.BUILD, CollectorAdminCatalog.Group.WORLD,
            CollectorAdminCatalog.Group.PROPERTY, CollectorAdminCatalog.Group.ADVANCEMENT, CollectorAdminCatalog.Group.EFFECT,
            CollectorAdminCatalog.Group.WEAPON, CollectorAdminCatalog.Group.SPAWNER, CollectorAdminCatalog.Group.ENTITY,
            CollectorAdminCatalog.Group.ITEM, CollectorAdminCatalog.Group.RECIPE, CollectorAdminCatalog.Group.ENCHANTMENT,
            CollectorAdminCatalog.Group.ENCOUNTER);
    private static final int CELL_WIDTH = 150, CELL_HEIGHT = 36;

    private static String groupIcon(CollectorAdminCatalog.Group section) {
        return switch (section) {
            case ITEM -> "mdkcosmetic:power_essence";
            case HELPER -> "mdkcosmetic:collector_backpack_link_key";
            case EFFECT -> "minecraft:amethyst_shard";
            case ADVANCEMENT -> "minecraft:gold_block";
            case RECIPE -> "minecraft:crafting_table";
            case WEAPON -> "mdkcosmetic:collector_sword";
            case SPAWNER -> "mdkcosmetic:collector_spawner";
            case PROPERTY -> "minecraft:comparator";
            case ENCHANTMENT -> "minecraft:enchanted_book";
            case BUILD -> "mdkcosmetic:collector_extractor";
            case WORLD -> "minecraft:filled_map";
            case ENTITY -> "mdkcosmetic:ash_colossus_spawn_egg";
            case ENCOUNTER -> "mdkcosmetic:rift_archon_spawn_egg";
        };
    }

    private void drawDirectory(GuiGraphicsExtractor g, int mx, int my, double time) {
        if (loading) { g.text(Minecraft.getInstance().font, tr("loading"), LEFT+3, TOP, QUIET, false); return; }
        var font = Minecraft.getInstance().font;
        for (int i = 0; i < SECTIONS.size(); i++) {
            var section = SECTIONS.get(i);
            int x = LEFT + i % 3 * CELL_WIDTH, y = TOP + i / 3 * CELL_HEIGHT;
            theme.button(g, x, y, CELL_WIDTH - 4, CELL_HEIGHT - 4, false,
                    inside(mx, my, x, y, CELL_WIDTH - 4, CELL_HEIGHT - 4), time);
            var stack = icons.computeIfAbsent(groupIcon(section), CollectorAdminCataloguePanel::icon);
            if (!stack.isEmpty()) g.item(stack, x+7, y+11);
            var lines = font.split(section.label(), CELL_WIDTH-36);
            for (int line = 0; line < Math.min(2, lines.size()); line++)
                g.text(font, lines.get(line), x+29, y+5+10*line, TEXT, false);
            g.text(font, tr("result_count", counts[section.ordinal()]), x+29, y+23, QUIET, false);
        }
    }

    private void selectGroup(CollectorAdminCatalog.Group next) {
        group = next;
        selected = null;
        scroll = 0;
        filter();
    }

    private static ItemStack icon(String key) {
        var id = key.isEmpty() ? null : Identifier.tryParse(key);
        return id == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    boolean click(double x, double y, int button, int menu, String target) {
        search.setFocused(inside(x, y, LEFT, 83, 450, 21));
        amount.setFocused(selected != null && selected.adjustable() && control(x, y, AMOUNT_X, AMOUNT_WIDTH));
        if (search.isFocused()) return search.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(button, 0)), false);
        if (amount.isFocused()) return amount.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y, new net.minecraft.client.input.MouseButtonInfo(button, 0)), false);
        if (directory()) {
            if (!loading && inside(x, y, LEFT, TOP, 3*CELL_WIDTH, ((SECTIONS.size()+2)/3)*CELL_HEIGHT)) {
                int column = (int) (x-LEFT) / CELL_WIDTH, row = (int) (y-TOP) / CELL_HEIGHT;
                int index = row*3+column;
                if (index < SECTIONS.size() && inside(x, y, LEFT + column*CELL_WIDTH, TOP + row*CELL_HEIGHT, CELL_WIDTH-4, CELL_HEIGHT-4))
                    selectGroup(SECTIONS.get(index));
            }
            return true;
        }
        if (inside(x, y, LEFT+4, TOP, GROUP_WIDTH-8, (GROUPS.length+1)*GROUP_ROW)) {
            int row = (int) (y-TOP)/GROUP_ROW;
            selectGroup(row == 0 ? null : GROUPS[row-1]);
        } else if (inside(x, y, TRACK, TOP, 8, visibleRows()*ROW) && maximumScroll() > 0) {
            dragging = true;
            seek(y);
        } else if (inside(x, y, LIST, TOP, LIST_RIGHT-LIST, visibleRows()*ROW)) {
            int index = scroll + (int) (y-TOP)/ROW;
            if (index < visible.size()) {
                selected = visible.get(index).entry;
                scroll = Math.min(scroll, maximumScroll());
                amount.setValue(Integer.toString(selected.initial()));
            }
        } else if (selected != null) {
            boolean read = canCopyReading();
            if (read && control(x, y, READ_X, READ_WIDTH)) {
                Minecraft.getInstance().keyboardHandler.setClipboard("/mdkadmin inspect " + quotedTarget(target)
                        + " " + selected.group().id() + " " + StringArgumentType.escapeIfRequired(selected.id()));
            } else if (read ? control(x, y, COPY_WITH_READ_X, COPY_WITH_READ_WIDTH) : control(x, y, 342, 33)) {
                Minecraft.getInstance().keyboardHandler.setClipboard(command(target));
            } else if (control(x, y, 379, 89)) {
                int value = value();
                if (value >= selected.minimum() && value <= selected.maximum()) {
                    observe(target);
                    probeAfter = 0;
                    net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorAdmin.Grant(menu, target, selected.group(), selected.id(), value));
                }
            }
        }
        return true;
    }

    private int value() {
        if (!selected.adjustable()) return selected.initial();
        try { return Integer.parseInt(amount.getValue()); }
        catch (NumberFormatException invalid) { return -1; }
    }

    private static String quotedTarget(String target) {
        return StringArgumentType.escapeIfRequired(target.isBlank() ? "@s" : target);
    }

    private String command(String target) {
        return switch (selected.group()) {
            case WORLD -> ExpeditionAdmin.locateCommand(selected.id());
            case BUILD -> "/mdkadmin build " + selected.id();
            case ENCOUNTER -> "/mdkadmin encounter " + quotedTarget(target) + " "
                    + StringArgumentType.escapeIfRequired(selected.id());
            default -> "/mdkadmin give " + quotedTarget(target) + " " + selected.group().id() + " "
                    + StringArgumentType.escapeIfRequired(selected.id()) + (selected.adjustable() ? " " + Math.max(selected.minimum(), value()) : "");
        };
    }

    boolean key(int key, int scan, int modifiers) {
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_TAB) {
            boolean value = selected != null && selected.adjustable() && search.isFocused();
            amount.setFocused(value);
            search.setFocused(!value);
        } else if (search.isFocused()) search.keyPressed(new net.minecraft.client.input.KeyEvent(key, scan, modifiers));
        else if (amount.isFocused()) amount.keyPressed(new net.minecraft.client.input.KeyEvent(key, scan, modifiers));
        return true;
    }
    boolean type(char c, int modifiers) {
        if (search.isFocused()) search.charTyped(new net.minecraft.client.input.CharacterEvent(c));
        else if (amount.isFocused()) amount.charTyped(new net.minecraft.client.input.CharacterEvent(c));
        return true;
    }
    void unfocus() { search.setFocused(false); amount.setFocused(false); }
    boolean scroll(double dy) { scroll = Math.clamp(scroll-(int)Math.signum(dy)*3, 0, maximumScroll()); return true; }
    boolean drag(double y) { if (dragging) seek(y); return true; }
    boolean release() { dragging = false; return true; }
    private void seek(double y) { scroll = (int) Math.round(Math.clamp((y-TOP)/(ROW*visibleRows()-1), 0, 1)*maximumScroll()); }

    private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, Component label, int mx, int my, double time, boolean active) {
        theme.button(g, x, y, w, h, active, inside(mx, my, x, y, w, h), time);
        var font = Minecraft.getInstance().font;
        String text = label.getString();
        float scale = Math.min(1F, (w-7F)/Math.max(1, font.width(text)));
        g.pose().pushMatrix();
        g.pose().translate(x+(w-font.width(text)*scale)/2F, y+(h-8*scale)/2F);
        g.pose().scale(scale,scale);
        g.text(font, text, 0, 0, TEXT, false);
        g.pose().popMatrix();
    }
    private void fieldBox(GuiGraphicsExtractor g, EditBox field, int x, int y, int width, int height) {
        g.fill(x, y, x+width, y+height, 0xFF101B2A);
        g.outline(x, y, width, height, field.isFocused() ? theme.accent() : 0xFF3B5871);
    }
    private static boolean inside(double x, double y, int minX, int minY, int w, int h) {
        return x >= minX && x < minX+w && y >= minY && y < minY+h;
    }
}
