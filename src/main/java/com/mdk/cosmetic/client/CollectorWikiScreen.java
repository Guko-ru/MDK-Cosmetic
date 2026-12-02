package com.mdk.cosmetic.client;



import com.google.gson.JsonArray;

import com.google.gson.JsonElement;

import com.google.gson.JsonObject;

import com.google.gson.JsonParser;

import com.mdk.cosmetic.CollectorExtractCatalog;

import com.mdk.cosmetic.MDKCosmetic;

import com.mojang.logging.LogUtils;

import java.io.IOException;

import java.io.InputStreamReader;

import java.nio.charset.StandardCharsets;

import java.util.ArrayDeque;

import java.util.ArrayList;

import java.util.Comparator;

import java.util.HashMap;

import java.util.List;

import java.util.Locale;

import java.util.Map;

import java.util.regex.Pattern;

import java.util.zip.GZIPInputStream;

import net.minecraft.client.Minecraft;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.minecraft.client.gui.components.AbstractWidget;

import net.minecraft.client.gui.components.Button;

import net.minecraft.client.gui.components.EditBox;

import net.minecraft.client.gui.components.Tooltip;

import net.minecraft.client.gui.screens.PauseScreen;

import net.minecraft.client.gui.screens.Screen;

import net.minecraft.core.registries.BuiltInRegistries;

import net.minecraft.network.chat.Component;

import net.minecraft.resources.Identifier;

import net.minecraft.util.FormattedCharSequence;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Items;

import net.minecraft.world.item.alchemy.PotionContents;

import com.mdk.cosmetic.platform.Dist;

import com.mdk.cosmetic.platform.EventPriority;

import com.mdk.cosmetic.platform.SubscribeEvent;

import com.mdk.cosmetic.platform.EventBusSubscriber;

import com.mdk.cosmetic.platform.client.ClientEvents.ScreenEvent;





/** The portable wiki data rendered with native widgets and the game's item models. */

@EventBusSubscriber(modid = MDKCosmetic.MOD_ID, value = Dist.CLIENT)

public final class CollectorWikiScreen extends CollectorWikiPage {

    private static final Pattern LINK = Pattern.compile("\\[\\[([a-z_]+:[a-z0-9_/.-]+)\\|([^\\]]+)\\]\\]");

    private static final Pattern WORD = Pattern.compile("\\S+|\\s+");

    private static final int GOLD = 0xFFF5C58D, ACCENT = 0xFFCFADFF, INK = 0xFFECE7F5, MUTED = 0xFFB7AACB,

            PANEL = 0xFF191A28, LINE = 0xFF413650;

    private static final Map<String, String> RECIPE_TYPES = Map.of(

            "crafting_shaped", "Верстак", "crafting_shapeless", "Верстак без формы", "meteor", "Метеоритный крафт",

            "smelting", "Печь", "blasting", "Плавильная печь", "smithing_transform", "Кузнечный стол",

            "stonecutting", "Камнерез", "campfire_cooking", "Костёр", "smoking", "Коптильня");



    private final Screen parent;

    private final ArrayDeque<String> history = new ArrayDeque<>();

    private final List<Row> rows = new ArrayList<>();

    private final List<NavigationEntry> navigation = new ArrayList<>();

    private final List<Click> clicks = new ArrayList<>();

    private final Map<String, JsonObject> items = new HashMap<>();

    private final Map<String, JsonObject> topics = new HashMap<>();

    private final List<Result> results = new ArrayList<>();

    private final Map<String, ItemStack> stacks = new HashMap<>();

    private final JsonObject data;

    private String page = "", query = "", heading = "";

    private List<FormattedCharSequence> headingLines = List.of();

    private boolean recipes, uses, adjustingSearch;

    private EditBox search;

    private Button clearSearch;

    private int contentX, contentWidth, articleTop, viewBottom, contentY, navigationHeight;

    private int searchWidth;

    private double scroll, navigationScroll;

    private Pane draggedPane;

    private double thumbGrab;

    private static final int SEARCH_TOP = 39, SEARCH_HEIGHT = 22, VIEW_TOP = 91;

    private static final int NAVIGATION_TOP = 57, LINE_HEIGHT = 11;



    @SubscribeEvent(priority = EventPriority.LOWEST)

    public static void onPauseInit(ScreenEvent.Init.Post event) {

        if (!(event.getScreen() instanceof PauseScreen pause) || !pause.showsPauseMenu()) return;

        var widgets = event.getListenersList().stream().filter(AbstractWidget.class::isInstance)

                .map(AbstractWidget.class::cast).filter(widget -> widget.visible).toList();

        Component title = Component.translatable("screen.mdkcosmetic.wiki");

        if (widgets.stream().anyMatch(widget -> title.equals(widget.getMessage()))) return;

        var resume = widgets.stream().filter(widget -> widget instanceof Button

                && widget.getMessage().equals(Component.translatable("menu.returnToGame"))).findFirst().orElse(null);

        if (resume == null) return;

        var rect = pausePosition(pause, widgets, resume);

        if (rect != null) {

            var button = new Action(rect.x, rect.y, rect.w, rect.h, title, rect.w < 63 ? "?" : null,

                    ignored -> Minecraft.getInstance().gui.setScreen(new CollectorWikiScreen(pause)));

            if (rect.w < 63) button.setTooltip(Tooltip.create(title));

            event.addListener(button);

        }

    }



    private static Box pausePosition(PauseScreen pause, List<AbstractWidget> widgets, AbstractWidget resume) {

        int left = resume.getX(), right = left + resume.getWidth(), height = resume.getHeight();

        int end = widgets.stream().filter(widget -> widget instanceof Button && widget.getX() < right

                && widget.getRight() > left && widget.getY() >= resume.getY()).mapToInt(AbstractWidget::getBottom)

                .max().orElse(resume.getBottom());

        Box row = new Box(left, end + 4, right - left, height);

        if (fits(row, pause, widgets)) return row;



        // Small GUI sizes or additional mod buttons may leave only one free side column.

        for (boolean after : new boolean[]{true, false}) {

            int available = after ? pause.width - right - 9 : left - 9;

            int sideWidth = Math.min(112, available);

            if (sideWidth < 63) continue;

            int x = after ? right + 5 : left - sideWidth - 5;

            for (int y = resume.getY(); y + height <= Math.min(end, pause.height - 4); y += height + 4) {

                Box side = new Box(x, y, sideWidth, height);

                if (fits(side, pause, widgets)) return side;

            }

        }

        for (int y = resume.getY() - height - 4; y >= 4; y--) {

            Box above = new Box(left, y, right - left, height);

            if (fits(above, pause, widgets)) return above;

        }

        for (int y = resume.getY() + height + 4; y + height <= pause.height - 4; y++) {

            Box between = new Box(left, y, right - left, height);

            if (fits(between, pause, widgets)) return between;

        }

        for (int x : new int[]{right + 5, left - 29}) {

            for (int y = resume.getY(); y + height <= pause.height - 4; y++) {

                Box compact = new Box(x, y, 24, height);

                if (fits(compact, pause, widgets)) return compact;

            }

        }

        return null;

    }



    private static boolean fits(Box box, Screen screen, List<AbstractWidget> widgets) {

        if (box.x < 4 || box.y < 4 || box.x + box.w > screen.width - 4 || box.y + box.h > screen.height - 4) return false;

        return widgets.stream().noneMatch(widget -> box.x - 2 < widget.getRight()

                && box.x + box.w + 2 > widget.getX() && box.y - 2 < widget.getBottom()

                && box.y + box.h + 2 > widget.getY());

    }



    private CollectorWikiScreen(Screen parent) {

        super(Component.translatable("screen.mdkcosmetic.wiki"));

        this.parent = parent;

        data = load();

        registerTopics("guide", list(data, "guides"));

        registerTopics("structure", list(data, "structures"));

        for (JsonElement entry : list(data, "entries")) {

            var item = entry.getAsJsonObject();

            addItem(string(item, "id"), item);

        }

        if (data.has("vanilla")) for (var entry : data.getAsJsonObject("vanilla").entrySet())

            addItem(entry.getKey(), entry.getValue().getAsJsonObject());

    }



    private static JsonObject load() {

        try (var raw = CollectorWikiScreen.class.getResourceAsStream("/assets/mdkcosmetic/wiki/catalog.json.gz")) {

            if (raw != null) {

                try (var reader = new InputStreamReader(new GZIPInputStream(raw), StandardCharsets.UTF_8)) {

                    return JsonParser.parseReader(reader).getAsJsonObject();

                }

            }

        } catch (IOException | RuntimeException error) {

            LogUtils.getLogger().warn("Unable to read the MDK Cosmetic wiki", error);

        }

        return new JsonObject();

    }



    private void registerTopics(String category, JsonArray entries) {

        for (JsonElement entry : entries) {

            var topic = entry.getAsJsonObject();

            String id = category + ":" + string(topic, "id");

            topics.put(id, topic);

            results.add(new Result(id, string(topic, "title"), normalized(string(topic, "summary") + " " + string(topic, "intro")), "", 2));

        }

    }



    private void addItem(String id, JsonObject item) {

        items.put(id, item);

        var searchable = new StringBuilder();

        for (JsonElement note : list(item, "notes")) searchable.append(LINK.matcher(string(note.getAsJsonObject(), "text")).replaceAll("$2")).append(' ');

        for (JsonElement recipe : list(item, "recipes"))

            for (JsonElement slot : list(recipe.getAsJsonObject(), "slots"))

                for (JsonElement option : slot.getAsJsonArray())

                    searchable.append(string(option.getAsJsonObject(), "name")).append(' ');

        var aliases = new StringBuilder();

        for (JsonElement alias : list(item, "aliases")) aliases.append(alias.getAsString()).append('|');

        results.add(new Result(id, string(item, "title"), normalized(searchable.toString()), normalized(aliases.toString()),

                id.startsWith("minecraft:") ? 5 : 8));

    }



    @Override

    protected void init() {

        contentX = Math.min(176, Math.max(108, width / 3));

        contentWidth = Math.max(80, width - contentX - 20);

        viewBottom = height - 10;

        draggedPane = null;

        clicks.clear();

        layoutNavigation();

        addNavigationAction(10, 22, "←", "previous", "Предыдущая страница", this::goBack);

        addNavigationAction(36, 22, "⌂", "home", "На главную", () -> navigate(""));

        addRenderableWidget(new Action(width - 65, 9, 55, 20, Component.translatable("gui.back"), button -> onClose()));



        searchWidth = Math.min(290, contentWidth);

        int textWidth = searchWidth - (searchWidth >= 152 ? 62 : 43);

        Component searchLabel = Component.translatable("screen.mdkcosmetic.wiki.search");

        search = addRenderableWidget(new EditBox(font, contentX + 21, SEARCH_TOP + 7, textWidth, 11, searchLabel));

        search.setBordered(false);

        search.setTextColor(INK);

        search.setHint(Component.literal(clip(searchLabel.getString(), textWidth)).withColor(MUTED & 0xFFFFFF));

        search.setMaxLength(100);

        search.setValue(query);

        Component clearLabel = wikiLabel("clear", "Очистить поиск");

        clearSearch = addRenderableWidget(new Action(contentX + searchWidth - 19, SEARCH_TOP + 3, 16, 16, clearLabel, "×", button -> {

                    search.setValue("");

                    focusSearch();

                }));

        clearSearch.setTooltip(Tooltip.create(clearLabel));

        clearSearch.visible = !query.isEmpty();

        search.setResponder(value -> {

            if (adjustingSearch) return;

            query = value;

            clearSearch.visible = !query.isEmpty();

            scroll = 0;

            layout();

        });

        layout();

    }



    private static Component wikiLabel(String key, String fallback) {

        return Component.translatableWithFallback("screen.mdkcosmetic.wiki." + key, fallback);

    }



    private void addNavigationAction(int x, int width, String symbol, String key, String fallback, Runnable action) {

        var label = wikiLabel(key, fallback);

        var button = addRenderableWidget(new Action(x, 9, width, 20, label, symbol, ignored -> action.run()));

        button.setTooltip(Tooltip.create(label));

    }



    private void focusSearch() {

        setFocused(search);

        search.setFocused(true);

    }



    @Override

    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {

        g.fill(0, 0, width, height, WIKI_BACKGROUND);

        g.fillGradient(0, 0, width, 33, 0xFF231B33, 0xFF171623);

        g.fill(8, 32, width - 8, 33, LINE);

        g.text(font, clip(title.getString(), width - 139), 68, 15, INK, false);

        g.fill(8, 38, contentX - 8, viewBottom, PANEL);

        g.fill(contentX - 9, 38, contentX - 8, viewBottom, LINE);

        drawSearch(g, mouseX, mouseY);

        g.fill(contentX, articleTop - 7, width - 11, articleTop - 6, LINE);

        int headingY = 70;

        for (var line : headingLines) {

            g.text(font, line, contentX, headingY, INK, false);

            headingY += LINE_HEIGHT;

        }

        clicks.clear();

        drawNavigation(g, mouseX, mouseY);

        g.enableScissor(contentX, articleTop, width - 11, viewBottom);

        int y = articleTop - (int) scroll;

        for (Row row : rows) {

            if (y + row.height > articleTop && y < viewBottom) row.paint.draw(g, y, mouseX, mouseY);

            y += row.height;

        }

        g.disableScissor();

        drawScrollbar(g, Pane.ARTICLE, mouseX, mouseY);

        super.extractRenderState(g, mouseX, mouseY, tick);

    }



    private void drawSearch(GuiGraphicsExtractor g, int mouseX, int mouseY) {

        int x = contentX, y = SEARCH_TOP;

        boolean hovered = inside(mouseX, mouseY, x, y, searchWidth, SEARCH_HEIGHT);

        int edge = search.isFocused() ? ACCENT : hovered ? 0xFF776187 : LINE;

        g.fill(x, y, x + searchWidth, y + SEARCH_HEIGHT, 0xFF191624);

        EquipmentResonanceTheme.frame(g, x, y, searchWidth, SEARCH_HEIGHT, edge);

        // The native edit box still handles selection, paste and cursor movement.

        int glyph = search.isFocused() ? ACCENT : MUTED;

        g.outline(x + 7, y + 6, 7, 7, glyph);

        g.fill(x + 13, y + 12, x + 15, y + 14, glyph);

        g.fill(x + 15, y + 14, x + 16, y + 15, glyph);

        if (query.isEmpty() && searchWidth >= 152) {

            int key = x + searchWidth - 39;

            g.fill(key, y + 5, key + 33, y + 17, 0xFF282034);

            g.centeredText(font, "Ctrl+F", key + 17, y + 7, MUTED);

        }

    }



    private void layoutNavigation() {

        navigation.clear();

        navigationHeight = 0;

        for (JsonElement entry : list(data, "guides")) {

            var topic = entry.getAsJsonObject();

            addNavigation(string(topic, "title"), "guide:" + string(topic, "id"));

        }

        addNavigation("Все конструкции", "@structures");

        addNavigation("Все предметы", "@items");

        setScroll(Pane.NAVIGATION, navigationScroll);

    }



    private void addNavigation(String title, String id) {

        var lines = font.split(Component.literal(title), contentX - 34);

        int height = lines.size() * LINE_HEIGHT + 8;

        navigation.add(new NavigationEntry(id, lines, height));

        navigationHeight += height;

    }



    private void drawNavigation(GuiGraphicsExtractor g, int mx, int my) {

        int right = contentX - 18;

        boolean home = page.isEmpty() && query.isBlank();

        if (home || inside(mx, my, 10, 40, right - 10, 13)) g.fill(10, 40, right, 53, 0xFF302640);

        g.text(font, "Руководства", 14, 43, home ? ACCENT : MUTED, false);

        clicks.add(new Click(10, 40, right - 10, 13, () -> navigate("")));

        g.fill(13, 53, right, 54, LINE);

        g.enableScissor(10, NAVIGATION_TOP, right, viewBottom);

        int y = NAVIGATION_TOP - (int) navigationScroll;

        for (var entry : navigation) {

            int top = Math.max(y, NAVIGATION_TOP);

            int bottom = Math.min(y + entry.height - 2, viewBottom);

            if (top < bottom) {

                boolean selected = page.equals(entry.id) && query.isBlank();

                boolean hover = inside(mx, my, 10, top, right - 10, bottom - top);

                if (selected || hover) g.fill(10, top, right, bottom, 0xFF302640);

                if (selected) g.fill(10, top, 12, bottom, ACCENT);

                int lineY = y + 4;

                for (var line : entry.lines) {

                    g.text(font, line, 15, lineY, selected ? ACCENT : INK, false);

                    lineY += LINE_HEIGHT;

                }

                clicks.add(new Click(10, top, right - 10, bottom - top, () -> navigate(entry.id)));

            }

            y += entry.height;

        }

        g.disableScissor();

        drawScrollbar(g, Pane.NAVIGATION, mx, my);

    }



    private void drawScrollbar(GuiGraphicsExtractor g, Pane pane, int mouseX, int mouseY) {

        var bar = scrollbar(pane);

        if (bar == null) return;

        g.fill(bar.x, bar.top, bar.x + 3, viewBottom, LINE);

        int color = draggedPane == pane || bar.hovered(mouseX, mouseY) ? INK : ACCENT;

        g.fill(bar.x, bar.thumbTop, bar.x + 3, bar.thumbTop + bar.thumbHeight, color);

    }



    private Scrollbar scrollbar(Pane pane) {

        int top = pane == Pane.NAVIGATION ? NAVIGATION_TOP : articleTop;

        int total = pane == Pane.NAVIGATION ? navigationHeight : contentY;

        int visible = viewBottom - top;

        int max = total - visible;

        if (max <= 0 || visible <= 12) return null;

        int thumbHeight = Math.max(12, visible * visible / total);

        int thumbTop = top + (int) Math.round((visible - thumbHeight) * scroll(pane) / max);

        return new Scrollbar(pane == Pane.NAVIGATION ? contentX - 14 : width - 15, top, visible,

                thumbTop, thumbHeight, max);

    }



    private double scroll(Pane pane) { return pane == Pane.NAVIGATION ? navigationScroll : scroll; }



    private void setScroll(Pane pane, double value) {

        int max = pane == Pane.NAVIGATION ? navigationHeight - viewBottom + NAVIGATION_TOP

                : contentY - viewBottom + articleTop;

        double position = Math.clamp(value, 0, Math.max(0, max));

        if (position == scroll(pane)) return;

        if (pane == Pane.NAVIGATION) {

            navigationScroll = position;

            clicks.removeIf(hit -> hit.x < contentX);

        } else {

            scroll = position;

            clearArticleClicks();

        }

    }



    private void clearArticleClicks() { clicks.removeIf(hit -> hit.x >= contentX); }



    private boolean beginScroll(double x, double y, Pane pane) {

        var bar = scrollbar(pane);

        if (bar == null || !bar.hovered(x, y)) return false;

        draggedPane = pane;

        thumbGrab = y >= bar.thumbTop && y < bar.thumbTop + bar.thumbHeight

                ? y - bar.thumbTop : bar.thumbHeight / 2.0;

        dragScrollbar(y);

        return true;

    }



    private void dragScrollbar(double y) {

        var bar = scrollbar(draggedPane);

        if (bar != null)

            setScroll(draggedPane, (y - bar.top - thumbGrab) * bar.maxScroll / (bar.height - bar.thumbHeight));

    }



    private void layout() {

        clearArticleClicks();

        rows.clear();

        contentY = 0;

        if (!query.isBlank()) {

            heading = "Результаты поиска";

            var matches = results.stream().map(result -> new Ranked(result, result.score(normalized(query))))

                    .filter(result -> result.score > 0)

                    .sorted(Comparator.comparingInt(Ranked::score).reversed().thenComparing(result -> result.result.title)).toList();

            paragraph("Найдено: " + matches.size(), MUTED);

            for (Ranked result : matches) entry(result.result.title, result.result.id);

        } else if (page.equals("@structures") || page.equals("@items") || page.startsWith("@section:")) {

            boolean structures = page.equals("@structures");

            String section = page.replace("@section:", "");

            heading = structures ? "Конструкции" : "Предметы и блоки";

            var matching = results.stream().filter(result -> structures ? result.id.startsWith("structure:")

                    : items.containsKey(result.id) && !result.id.startsWith("minecraft:")

                    && (page.equals("@items") || section.equals(string(items.get(result.id), "section"))))

                    .sorted(Comparator.comparing(Result::title)).toList();

            for (Result result : matching) entry(result.title, result.id);

        } else if (topics.containsKey(page)) {

            renderTopic(topics.get(page));

        } else if (items.containsKey(page)) {

            renderItemArticle(items.get(page));

        } else {

            heading = "Вики MDK Cosmetic";

            paragraph(data.size() == 0 ? "Каталог не найден в ресурсах мода." :

                    "Откройте руководство, найдите предмет по названию или посмотрите послойную сборку конструкции.", MUTED);

            for (JsonElement guide : list(data, "guides")) {

                var value = guide.getAsJsonObject();

                entry(string(value, "title"), "guide:" + string(value, "id"));

            }

            entry("Все конструкции", "@structures");

            entry("Все предметы и блоки", "@items");

            for (JsonElement section : list(data, "sections")) {

                var pair = section.getAsJsonArray();

                entry(pair.get(1).getAsString(), "@section:" + pair.get(0).getAsString());

            }

        }

        headingLines = font.split(Component.literal(heading), contentWidth);

        articleTop = VIEW_TOP + Math.max(0, headingLines.size() - 1) * LINE_HEIGHT;

        setScroll(Pane.ARTICLE, scroll);

    }



    private void renderTopic(JsonObject topic) {

        heading = string(topic, "title");

        if (page.startsWith("structure:") && (topic.has("boxes") || !list(topic, "layers").isEmpty()))

            button("Открыть 3D-схему", () -> minecraft.gui.setScreen(new CollectorWikiStructureView(this, topic)));

        if (page.equals("guide:helpers") && data.has("helpers"))

            button("Открыть дерево навыков", () -> minecraft.gui.setScreen(new Skills(this, data.getAsJsonObject("helpers"))));

        if (page.equals("guide:wheels") && data.has("helpers")) {

            var helperData = data.getAsJsonObject("helpers");

            button("Демонстрация колеса помощников", () -> minecraft.gui.setScreen(new Wheel(this, list(helperData, "wheel"), 25)));

            var combat = list(helperData, "sword");

            button("Демонстрация боевого колеса", () -> minecraft.gui.setScreen(new Wheel(this, combat, combat.size())));

        }

        paragraph(string(topic, "intro") + string(topic, "summary"), MUTED);

        for (JsonElement section : list(topic, "steps")) {

            var part = section.getAsJsonArray();

            String title = part.get(0).getAsString();

            paragraph(title, ACCENT);

            if (topic.has("tables") && topic.getAsJsonObject("tables").has(title)) {

                topicTable(topic.getAsJsonObject("tables").getAsJsonObject(title));

            } else {

                for (JsonElement line : part.get(1).getAsJsonArray()) paragraph(line.getAsString(), INK);

            }

        }

        for (JsonElement related : list(topic, "items")) {

            String id = related.getAsString();

            entry(title(id), id);

        }

    }



    private void topicTable(JsonObject table) {

        var headers = list(table, "headers");

        int columns = headers.size();

        if (columns == 0) return;

        if (contentWidth >= columns * 81) tableRow(headers, true);

        for (var row : list(table, "rows")) {

            if (contentWidth >= columns * 81) tableRow(row.getAsJsonArray(), false);

            else {

                var cells = row.getAsJsonArray();

                paragraph(cells.get(0).getAsString(), ACCENT);

                for (int col = 1; col < cells.size(); col++) {

                    paragraph(headers.get(col).getAsString() + " · " + cells.get(col).getAsString(), INK);

                }

            }

        }

        add(5, (g, y, mx, my) -> {});

    }



    private void tableRow(JsonArray cells, boolean header) {

        var columns = new ArrayList<List<List<Fragment>>>();

        int height = 0;

        int cellWidth = contentWidth / cells.size();

        for (var cell : cells) {

            var lines = fragments(cell.getAsString(), cellWidth - 8);

            height = Math.max(height, lines.size() * 13 + 8);

            columns.add(lines);

        }

        int rowHeight = height;

        add(height, (g, y, mx, my) -> {

            g.fill(contentX, y, contentX + contentWidth, y + rowHeight - 1, header ? LINE : PANEL);

            for (int column = 0; column < columns.size(); column++) {

                int x = contentX + column * cellWidth + 4;

                if (column > 0) g.fill(x - 4, y, x - 3, y + rowHeight - 1, LINE);

                var lines = columns.get(column);

                for (int i = 0; i < lines.size(); i++) {

                    drawFragments(g, lines.get(i), x, y + 4 + i * 13, header ? ACCENT : INK);

                }

            }

        });

    }



    private void renderItemArticle(JsonObject item) {

        heading = string(item, "title");

        entry(heading, page, false);

        paragraph(page, MUTED);

        for (JsonElement element : list(item, "notes")) {

            var note = element.getAsJsonObject();

            paragraph(string(note, "text"), note.get("warning").getAsBoolean() ? GOLD : INK);

        }

        for (JsonElement loot : list(item, "loot")) paragraph(loot.getAsString(), MUTED);

        for (JsonElement structure : list(data, "structures")) {

            var topic = structure.getAsJsonObject();

            if (list(topic, "items").contains(new com.google.gson.JsonPrimitive(page)))

                entry(string(topic, "title"), "structure:" + string(topic, "id"));

        }

        industry();

        var recipeList = list(item, "recipes");

        if (!recipeList.isEmpty()) {

            button((recipes ? "Свернуть" : "Раскрыть") + " рецепты · " + recipeList.size(), () -> {

                recipes = !recipes;

                layout();

            });

            if (recipes) for (JsonElement recipe : recipeList) recipe(recipe.getAsJsonObject(), page);

        }

        if (items.containsKey(page)) {

            String ingredient = page;

            var related = results.stream().filter(result -> !result.id.equals(ingredient) && items.containsKey(result.id))

                    .filter(result -> usesIngredient(items.get(result.id), ingredient)).sorted(Comparator.comparing(Result::title)).toList();

            if (!related.isEmpty()) {

                button("Используется в рецептах · " + related.size(), () -> { uses = !uses; layout(); });

                if (uses) for (Result result : related) entry(result.title, result.id);

            }

        }

    }



    private static boolean usesIngredient(JsonObject item, String id) {

        for (JsonElement value : list(item, "recipes"))

            for (JsonElement slot : list(value.getAsJsonObject(), "slots"))

                for (JsonElement option : slot.getAsJsonArray()) if (id.equals(string(option.getAsJsonObject(), "id"))) return true;

        return false;

    }



    private void industry() {

        if (!data.has("industry")) return;

        var industry = data.getAsJsonObject("industry");

        var liquids = new HashMap<String, JsonObject>();

        for (JsonElement entry : list(industry, "liquids")) {

            var liquid = entry.getAsJsonObject();

            String id = string(liquid, "id"), source = string(liquid, "source"), bucket = string(liquid, "bucket");

            liquids.put(id, liquid);

            var inputs = new ArrayList<String>();

            for (var input : list(liquid, "inputs")) inputs.add(input.getAsString());

            if (page.equals(source) || page.equals(bucket) || inputs.contains(page)) {

                paragraph(string(liquid, "name"), ACCENT);

                if (!inputs.isEmpty()) paragraph("Рудный компрессор · " + String.join(", ", inputs.stream()

                        .map(input -> "[[" + input + "|" + title(input) + "]]").toList()) + " · " + string(industry, "extract") + " мБ за предмет.", INK);

                else if (!source.isEmpty()) paragraph("[[" + source + "|" + title(source) + "]] · " + string(industry, "extract") + " мБ за предмет.", INK);

            }

        }

        for (JsonElement entry : list(industry, "blends")) {

            var blend = entry.getAsJsonObject();

            var liquid = liquids.get(string(blend, "id"));

            String resource = string(blend, "refinesTo");

            if (liquid == null || !page.equals(string(blend, "solid")) && !page.equals(string(liquid, "bucket"))

                    && !page.equals(resource)) continue;

            var first = liquids.get(string(blend, "first"));

            var second = liquids.get(string(blend, "second"));

            String solid = string(blend, "solid");

            paragraph("Смешивание · " + liquidLink(first) + " + " + liquidLink(second) + " по " + string(industry, "mixInput")

                    + " мБ, выход " + string(industry, "mixOutput") + " мБ.", INK);

            paragraph("Отверждение · " + string(industry, "harden") + " мБ для [[" + solid + "|" + title(solid) + "]].", INK);

            if (!resource.isEmpty())

                paragraph("Ресурсы · " + string(industry, "harden") + " мБ для [[" + resource + "|" + title(resource) + "]].", INK);

            CollectorExtractCatalog.BLENDS.stream().filter(value -> value.liquid().id().equals(string(blend, "id"))).findFirst()

                    .ifPresent(value -> {

                        ItemStack potion = value.potion();

                        add(21, (g, y, mx, my) -> {

                            g.item(potion, contentX + 1, y);

                            g.text(font, clip(potion.getHoverName().getString(), contentWidth - 22), contentX + 22, y + 4, INK, false);

                        });

                    });

            paragraph("Розлив · " + string(industry, "bottle") + " мБ и [[minecraft:glass_bottle|пустая бутылочка]]. "

                    + string(blend, "effect") + ", " + string(blend, "seconds") + " с.", INK);

        }

    }



    private static String liquidLink(JsonObject liquid) {

        return liquid == null ? "?" : "[[" + string(liquid, "bucket") + "|" + string(liquid, "name") + "]]";

    }



    private void recipe(JsonObject recipe, String product) {

        String kind = string(recipe, "kind");

        int columns = recipe.get("columns").getAsInt();

        var slots = list(recipe, "slots");

        paragraph(RECIPE_TYPES.getOrDefault(kind, kind) + " · " + string(recipe, "count") + " шт.", ACCENT);

        if (kind.equals("meteor")) {

            String[] labels = {"Левая панель", "Задняя панель", "Правая панель"};

            for (int panel = 0; panel < labels.length; panel++) drawGrid(slots, panel * 9, 9, 3, true, labels[panel]);

            if (recipe.has("swap") && recipe.get("swap").getAsBoolean()) paragraph("Центральные ингредиенты взаимозаменяемы.", MUTED);

        } else {

            boolean craft = kind.startsWith("crafting_");

            drawGrid(slots, 0, slots.size(), columns, craft, "");

        }

        add(32, (g, y, mx, my) -> {

            drawScaledItem(g, stacks.computeIfAbsent(product, CollectorWikiScreen::stack), contentX + 1, y + 1, 26);

            g.text(font, clip("Результат · " + title(product) + " ×" + string(recipe, "count"), contentWidth - 31),

                    contentX + 31, y + 10, INK, false);

        });

        var offered = new java.util.HashSet<JsonArray>();

        for (JsonElement slot : slots) if (slot.getAsJsonArray().size() > 1 && offered.add(slot.getAsJsonArray())) {

            var options = slot.getAsJsonArray();

            String first = string(options.get(0).getAsJsonObject(), "id");

            button("Варианты для «" + title(first) + "» · " + options.size(), () ->

                    minecraft.gui.setScreen(new Ingredients(this, options)));

        }

    }



    private void drawGrid(JsonArray slots, int start, int count, int recipeWidth, boolean full, String label) {

        int columns = full ? 3 : recipeWidth;

        int cells = full ? 9 : count;

        int step = Math.min(31, contentWidth / columns);

        int edge = step - 1;

        if (!label.isEmpty()) paragraph(label, MUTED);

        add((cells + columns - 1) / columns * step + 5, (g, y, mx, my) -> {

            for (int i = 0; i < cells; i++) {

                int row = i / columns, column = i % columns;

                int x = contentX + column * step, top = y + row * step;

                g.fill(x, top, x + edge, top + edge, LINE);

                g.fill(x + 1, top + 1, x + edge - 1, top + edge - 1, PANEL);

                int slot = row * recipeWidth + column;

                if (column >= recipeWidth || slot >= count || start + slot >= slots.size()) continue;

                var choices = slots.get(start + slot).getAsJsonArray();

                if (choices.isEmpty()) continue;

                var option = choices.get(0).getAsJsonObject();

                String id = string(option, "id");

                drawScaledItem(g, optionStack(option), x + 2, top + 2, edge - 4);

                int labelX = columns * step + 4;

                if (inside(mx, my, x, top, edge, edge) && my >= articleTop && my < viewBottom && labelX < contentWidth)

                    g.text(font, clip(string(option, "name"), contentWidth - labelX), contentX + labelX, top + 8, INK, false);

                bodyClick(x, top, edge, edge, () -> {

                    if (choices.size() == 1) navigate(id);

                    else minecraft.gui.setScreen(new Ingredients(this, choices));

                });

            }

        });

    }



    private void paragraph(String value, int color) {

        for (var line : fragments(value, contentWidth)) {

            add(13, (g, y, mx, my) -> drawFragments(g, line, contentX, y, color));

        }

        add(5, (g, y, mx, my) -> {});

    }



    private List<List<Fragment>> fragments(String value, int width) {

        List<List<Fragment>> lines = new ArrayList<>();

        lines.add(new ArrayList<>());

        var matcher = LINK.matcher(value);

        int previous = 0;

        for (; matcher.find(); previous = matcher.end()) {

            wrapFragments(value.substring(previous, matcher.start()), null, lines, width);

            wrapFragments(matcher.group(2), matcher.group(1), lines, width);

        }

        wrapFragments(value.substring(previous), null, lines, width);

        return lines;

    }



    private void drawFragments(GuiGraphicsExtractor g, List<Fragment> line, int x, int y, int color) {

        for (Fragment fragment : line) {

            if (fragment.icon) drawStack(g, fragment.target, x + fragment.x, y - 3);

            int offset = fragment.icon ? 17 : 0;

            g.text(font, fragment.text, x + fragment.x + offset, y, fragment.target == null ? color : ACCENT, false);

            if (fragment.target != null)

                bodyClick(x + fragment.x, y - 2, fragment.width, 12, () -> navigate(fragment.target));

        }

    }



    private void wrapFragments(String value, String target, List<List<Fragment>> lines, int width) {

        var words = WORD.matcher(value);

        boolean icon = target != null && items.containsKey(target);

        while (words.find()) {

            var line = lines.getLast();

            String text = words.group();

            if (line.isEmpty() && text.isBlank()) continue;

            Fragment last = line.isEmpty() ? null : line.getLast();

            int x = last == null ? 0 : last.x + last.width;

            int w = font.width(text) + (icon ? 17 : 0);

            if (x + w > width && x > 0) {

                line = new ArrayList<>();

                lines.add(line);

                if (text.isBlank()) continue;

                x = 0;

            }

            line.add(new Fragment(text, target, x, w, icon));

            icon = false;

        }

    }



    private void entry(String label, String id) { entry(label, id, true); }



    private void entry(String label, String id, boolean clickable) {

        boolean hasIcon = items.containsKey(id);

        int x = contentX + (hasIcon ? 25 : 4);

        var lines = font.split(Component.literal(label), contentX + contentWidth - x - 3);

        int height = Math.max(20, lines.size() * LINE_HEIGHT + 8);

        add(height + 2, (g, y, mx, my) -> {

            if (clickable) g.fill(contentX, y, contentX + contentWidth, y + height,

                    my >= articleTop && my < viewBottom && inside(mx, my, contentX, y, contentWidth, height) ? LINE : PANEL);

            if (hasIcon) drawStack(g, id, contentX + 4, y + (height - 16) / 2);

            int lineY = y + 5;

            for (var line : lines) {

                g.text(font, line, x, lineY, INK, false);

                lineY += LINE_HEIGHT;

            }

            if (clickable) bodyClick(contentX, y, contentWidth, height, () -> navigate(id));

        });

    }



    private void button(String label, Runnable action) {

        add(25, (g, y, mx, my) -> {

            g.fill(contentX, y, contentX + contentWidth, y + 20, inside(mx, my, contentX, y, contentWidth, 20) ? LINE : PANEL);

            g.text(font, clip(label, contentWidth - 12), contentX + 6, y + 6, ACCENT, false);

            bodyClick(contentX, y, contentWidth, 20, action);

        });

    }



    private void bodyClick(int x, int y, int w, int h, Runnable action) {

        int start = Math.max(y, articleTop), end = Math.min(y + h, viewBottom);

        if (start < end) clicks.add(new Click(x, start, w, end - start, action));

    }



    private void add(int height, Paint paint) {

        rows.add(new Row(height, paint));

        contentY += height;

    }



    private void drawStack(GuiGraphicsExtractor g, String id, int x, int y) {

        var stack = stacks.computeIfAbsent(id, CollectorWikiScreen::stack);

        if (!stack.isEmpty()) g.item(stack, x, y);

    }



    private void drawOption(GuiGraphicsExtractor g, JsonObject option, int x, int y) {

        g.item(optionStack(option), x, y);

    }



    private ItemStack optionStack(JsonObject option) {

        String potion = string(option, "potion");

        if (potion.isEmpty()) return stacks.computeIfAbsent(string(option, "id"), CollectorWikiScreen::stack);

        return stacks.computeIfAbsent("potion/" + potion, ignored -> BuiltInRegistries.POTION

                .get(Identifier.parse(potion)).map(value -> PotionContents.createItemStack(Items.POTION, value))

                .orElse(new ItemStack(Items.POTION)));

    }



    private static void drawScaledItem(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int size) {

        float scale = size / 16f;

        var pose = g.pose();

        pose.pushMatrix();

        pose.translate(x, y);

        pose.scale(scale, scale);

        g.item(stack, 0, 0);

        pose.popMatrix();

    }



    static ItemStack stack(String id) {

        if (id.equals("mdkcosmetic:collector_essence_tank_glass")) id = "mdkcosmetic:collector_essence_tank";

        var location = Identifier.tryParse(id);

        return location == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.getValue(location));

    }



    private String title(String id) { return items.containsKey(id) ? string(items.get(id), "title") : id; }

    private String clip(String value, int requested) { return font.plainSubstrByWidth(value, Math.max(0, requested)); }



    private void navigate(String id) {

        if (!page.equals(id)) history.push(page);

        display(id);

    }



    private void display(String id) {

        page = id;

        query = "";

        adjustingSearch = true;

        search.setValue("");

        adjustingSearch = false;

        clearSearch.visible = false;

        setFocused(null);

        scroll = 0;

        recipes = uses = false;

        layout();

    }



    private void goBack() {

        if (!query.isBlank()) display(page);

        else if (!history.isEmpty()) display(history.pop());

        else if (!page.isEmpty()) display("");

        else onClose();

    }



    @Override

    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();

        if (button == 0 && (beginScroll(x, y, Pane.NAVIGATION) || beginScroll(x, y, Pane.ARTICLE))) return true;

        if (clearSearch.mouseClicked(mdkMouse, mdkDouble)) return true;

        if (super.mouseClicked(mdkMouse, mdkDouble)) return true;

        if (button == 0 && inside(x, y, contentX, SEARCH_TOP, searchWidth, SEARCH_HEIGHT)) {

            focusSearch();

            return true;

        }

        if (button == 0) for (Click hit : List.copyOf(clicks)) if (inside(x, y, hit.x, hit.y, hit.w, hit.h)) {

            hit.run.run();

            return true;

        }

        return false;

    }



    @Override

    public boolean mouseScrolled(double x, double y, double dx, double dy) {

        if (dy != 0) {

            if (inside(x, y, 8, NAVIGATION_TOP, contentX - 16, viewBottom - NAVIGATION_TOP)) {

                setScroll(Pane.NAVIGATION, navigationScroll - dy * 32);

                return true;

            }

            if (inside(x, y, contentX, articleTop, width - contentX - 8, viewBottom - articleTop)) {

                setScroll(Pane.ARTICLE, scroll - dy * 40);

                return true;

            }

        }

        return super.mouseScrolled(x, y, dx, dy);

    }



    @Override

    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();

        if (button == 0 && draggedPane != null) {

            dragScrollbar(y);

            return true;

        }

        return super.mouseDragged(mdkMouse, dx, dy);

    }



    @Override

    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();

        if (button == 0 && draggedPane != null) {

            draggedPane = null;

            return true;

        }

        return super.mouseReleased(mdkMouse);

    }



    @Override

    public boolean keyPressed(net.minecraft.client.input.KeyEvent mdkKey) {
        int key = mdkKey.key(), scan = mdkKey.keycode(), modifiers = mdkKey.modifiers();

        if ((key == com.mojang.blaze3d.platform.InputConstants.KEY_F && mdkKey.hasControlDown()) || (key == com.mojang.blaze3d.platform.InputConstants.KEY_SLASH && !search.isFocused())) {

            focusSearch();

            return true;

        }

        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE && (search.isFocused() || !query.isBlank())) {

            if (!query.isEmpty()) search.setValue("");

            setFocused(null);

            return true;

        }

        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT && mdkKey.hasAltDown()) {

            goBack();

            return true;

        }

        return super.keyPressed(mdkKey);

    }



    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override public boolean isPauseScreen() { return false; }



    private static boolean inside(double x, double y, int left, int top, int w, int h) {

        return x >= left && x < left + w && y >= top && y < top + h;

    }



    static JsonArray list(JsonObject object, String key) {

        return object.has(key) && object.get(key).isJsonArray() ? object.getAsJsonArray(key) : new JsonArray();

    }



    static String string(JsonObject object, String key) {

        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";

    }



    private static String normalized(String value) { return value.toLowerCase(Locale.ROOT).replace('ё', 'е').strip(); }



    private record Result(String id, String title, String body, String aliases, int priority) {

        int score(String query) {

            String name = normalized(title);

            if (name.equals(query) || id.equals(query) || List.of(aliases.split("\\|")).contains(query)) return 500 + priority;

            if (name.startsWith(query) || id.startsWith(query)) return 400 + priority;

            if (name.contains(query) || aliases.contains(query) || id.contains(query)) return 350 + priority;

            for (String token : query.split("\\s+")) if (!(name + " " + aliases + " " + body).contains(token)) return 0;

            return priority;

        }

    }

    private record Ranked(Result result, int score) {}

    private enum Pane { NAVIGATION, ARTICLE }

    private record NavigationEntry(String id, List<FormattedCharSequence> lines, int height) {}

    private record Scrollbar(int x, int top, int height, int thumbTop, int thumbHeight, int maxScroll) {

        boolean hovered(double mouseX, double mouseY) { return inside(mouseX, mouseY, x - 2, top, 7, height); }

    }

    private record Box(int x, int y, int w, int h) {}

    private record Fragment(String text, String target, int x, int width, boolean icon) {}

    private record Row(int height, Paint paint) {}

    private record Click(int x, int y, int w, int h, Runnable run) {}

    @FunctionalInterface private interface Paint { void draw(GuiGraphicsExtractor g, int y, int mx, int my); }



    private static final class Ingredients extends CollectorWikiPage {

        private final CollectorWikiScreen parent;

        private final JsonArray entries;

        private int first;



        Ingredients(CollectorWikiScreen parent, JsonArray entries) {

            super(Component.literal("Допустимые ингредиенты"));

            this.parent = parent;

            this.entries = entries;

        }



        @Override protected void init() {

            addRenderableWidget(new Action(width - 62, 7, 52, 20, Component.translatable("gui.back"), button -> onClose()));

        }



        @Override

        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {

            g.fill(0, 0, width, height, WIKI_BACKGROUND);

            g.text(font, parent.clip(title.getString(), width - 82), 14, 13, INK, false);

            for (int i = first; i < entries.size() && y(i) + 20 < height; i++) {

                yRow(g, entries.get(i).getAsJsonObject(), y(i), my);

            }

            super.extractRenderState(g, mx, my, partial);

        }



        private void yRow(GuiGraphicsExtractor g, JsonObject option, int y, int mouseY) {

            g.fill(14, y, width - 14, y + 20, mouseY >= y && mouseY < y + 20 ? LINE : PANEL);

            parent.drawOption(g, option, 20, y + 2);

            g.text(font, parent.clip(string(option, "name"), width - 64), 43, y + 6, INK, false);

        }



        private int y(int index) { return 31 + (index - first) * 21; }

        @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {

            first = Math.clamp(first - (int) Math.signum(dy), 0, Math.max(0, entries.size() - (height - 51) / 21));

            return true;

        }

        @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int button = mdkMouse.button();

            if (super.mouseClicked(mdkMouse, mdkDouble)) return true;

            int index = (int) ((y - 31) / 21) + first;

            if (button == 0 && x >= 14 && x < width - 14 && y >= 31 && y < height - 5 && index < entries.size()) {

                minecraft.gui.setScreen(parent);

                parent.navigate(string(entries.get(index).getAsJsonObject(), "id"));

                return true;

            }

            return false;

        }

        @Override public void onClose() { minecraft.gui.setScreen(parent); }

        @Override public boolean isPauseScreen() { return false; }

    }



    private static final class Skills extends CollectorWikiPage {

        private final Screen parent;

        private final CollectorWikiSkillView view;

        Skills(CollectorWikiScreen parent, JsonObject data) {

            super(Component.literal("Навыки помощников"));

            this.parent = parent;

            this.view = new CollectorWikiSkillView(data, id -> {

                minecraft.gui.setScreen(parent);

                parent.navigate(id);

            });

        }

        @Override protected void init() {

            addRenderableWidget(new Action(width - 62, 7, 52, 20, Component.translatable("gui.back"), button -> onClose()));

        }

        @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {

            g.fill(0, 0, width, height, WIKI_BACKGROUND);

            g.text(font, title, 10, 13, INK, false);

            view.render(g, font, 8, 32, width - 16, height - 40, mx, my);

            super.extractRenderState(g, mx, my, partial);

        }

        @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent mdkMouse, boolean mdkDouble) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button(); return super.mouseClicked(mdkMouse, mdkDouble) || view.click(x, y, b); }

        @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent mdkMouse, double dx, double dy) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button(); return view.drag(x, y, b, dx, dy); }

        @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent mdkMouse) {
        double x = mdkMouse.x(), y = mdkMouse.y(); int b = mdkMouse.button(); return super.mouseReleased(mdkMouse) || view.release(); }

        @Override public boolean mouseScrolled(double x, double y, double dx, double dy) { return view.scroll(x, y, dy); }

        @Override public void onClose() { minecraft.gui.setScreen(parent); }

        @Override public boolean isPauseScreen() { return false; }

    }



    private static final class Wheel extends CollectorWikiPage {

        private final Screen parent;

        private final JsonArray entries;

        private final int outside;

        private int selected = -1;

        Wheel(Screen parent, JsonArray entries, int outside) {

            super(Component.literal("Круговое меню"));

            this.parent = parent;

            this.entries = entries;

            this.outside = outside;

        }

        @Override protected void init() {

            addRenderableWidget(new Action(width - 62, 7, 52, 20, Component.translatable("gui.back"), button -> onClose()));

        }

        @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {

            g.fill(0, 0, width, height, WIKI_BACKGROUND);

            g.text(font, title, 10, 13, INK, false);

            int cx = width / 2, cy = (height - 28) / 2;

            int radius = Math.max(35, Math.min(Math.min(width - 24, height - 100) / 2, 104));

            int hovered = -1;

            for (int i = 0; i < entries.size(); i++) {

                var entry = entries.get(i).getAsJsonObject();

                boolean inner = i >= outside;

                int ring = inner ? entries.size() - outside : outside;

                double a = Math.PI * 2 * (inner ? i - outside : i) / ring - Math.PI / 2;

                int r = inner ? radius * 5 / 9 : radius;

                int x = cx + (int) (Math.cos(a) * r), y = cy + (int) (Math.sin(a) * r);

                boolean active = inside(mx, my, x - 8, y - 8, 16, 16);

                if (active) hovered = i;

                int color = 0xFF000000 | Integer.parseInt(string(entry, "color").substring(1), 16);

                g.fill(x - 7, y - 7, x + 8, y + 8, active ? INK : color);

                g.fill(x - 6, y - 6, x + 7, y + 7, PANEL);

                var stack = stack(string(entry, "item"));

                if (!stack.isEmpty()) g.item(stack, x - 8, y - 8);

                else if (!entry.has("skill")) g.centeredText(font, Integer.toString(i + 1), x, y - 4, MUTED);

                else {

                    int branch = switch (string(entry, "branch")) {

                        case "mimic" -> 1;

                        case "guardian" -> 2;

                        case "phantom" -> 3;

                        default -> 0;

                    };

                    HelperSkillIcons.draw(g, branch, entry.get("skill").getAsInt(), x - 6, y - 6, 12);

                }

            }

            if (hovered >= 0) selected = hovered;

            if (selected >= 0) {

                var entry = entries.get(selected).getAsJsonObject();

                g.centeredText(font, string(entry, "name"), cx, height - 54, INK);

                var lines = font.split(Component.literal(string(entry, "description")), width - 24);

                for (int i = 0; i < Math.min(3, lines.size()); i++)

                    g.text(font, lines.get(i), 12, height - 39 + i * 10, MUTED, false);

            }

            super.extractRenderState(g, mx, my, partial);

        }

        @Override public void onClose() { minecraft.gui.setScreen(parent); }

        @Override public boolean isPauseScreen() { return false; }

    }

}

