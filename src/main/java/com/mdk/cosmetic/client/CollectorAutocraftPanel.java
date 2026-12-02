package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorAutocraft;
import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mdk.cosmetic.CollectorLinkMenu;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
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
import org.joml.Vector3f;

/** Queue editor kept inside the terminal, with memory and inventory accessible alongside it. */
public final class CollectorAutocraftPanel {
    private static final int WIDTH = 277, HEIGHT = 168;
    private static final Rect PANEL = new Rect(0, 0, WIDTH, HEIGHT);
    private static final Rect BACK = new Rect(7, 7, 20, 16), CLOSE = new Rect(249, 7, 20, 16);
    private static final Rect OPEN = new Rect(310, 271, 118, 18);
    private static final Rect CREATE = new Rect(8, 27, 145, 17);
    private static final Rect TASK_TOGGLE = new Rect(171, 27, 97, 17);
    private static final Rect NAME = new Rect(8, 26, 261, 17);
    private static final Rect TABLE = new Rect(8, 47, 77, 17), METEOR = new Rect(89, 47, 92, 17),
            MIXING = new Rect(185, 47, 84, 17);
    private static final Rect ADD = new Rect(8, 146, 128, 19), SAVE_DRAFT = new Rect(141, 146, 128, 19);
    private static final Rect SEARCH = new Rect(8, 26, 181, 18), FILTER = new Rect(194, 26, 75, 18);
    private static final Rect QUANTITY = new Rect(93, 140, 58, 20), INFINITY = new Rect(157, 140, 30, 20);
    private static final Rect SAVE_STEP = new Rect(193, 140, 76, 20);
    private static final int ROW_X = 8, ROW_W = 250, TRACK_X = 261, TRACK_W = 8;
    private static final int TASK_Y = 49, TASK_H = 25, TASK_ROWS = 4;
    private static final int TASK_PAGE_SIZE = CollectorAutocraft.TASK_PAGE;
    private static final int DRAFT_Y = 68, DRAFT_H = 23, DRAFT_ROWS = 3;
    private static final int GRID_X = 9, GRID_Y = 49, CELL = 22, GRID_ROWS = 3, GRID_COLS = 11;
    private static final int MAX_AMOUNT = CollectorAutocraft.MAX_AMOUNT;
    private static final int TITLE = 0xFFF0E9FE, MUTED = 0xFFB9B0C8, ERROR = 0xFFFF9C9A;
    private static final int TEXT_FIELD = 0xFF130E1E;

    private enum View { TASKS, DETAIL, EDIT, RECIPE }
    private enum Mode { TABLE, METEOR, MIXING }
    private record Rect(int x, int y, int w, int h) {
        boolean hit(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }
    private record RecipeKey(Identifier recipe, Identifier ingredient) {}

    private final CollectorLinkMenu menu;
    private final EquipmentResonanceTheme theme;
    private final CollectorCreativeCategories categories;
    private final Minecraft mc = Minecraft.getInstance();
    private final EditBox name, search, quantity;
    private final List<CollectorAutocraft.StepInput> draft = new ArrayList<>();
    private final List<Map<RecipeKey, CollectorAutocraft.RecipeEntry>> catalog =
            List.of(new LinkedHashMap<>(), new LinkedHashMap<>(), new LinkedHashMap<>());
    private final Map<Identifier, CollectorAutocraft.RecipeEntry> genericSmelting = new LinkedHashMap<>();
    private final LinkedHashMap<Integer, List<CollectorAutocraft.TaskView>> taskPages = new LinkedHashMap<>(4, .75F, true);
    private final Viewport list = new Viewport(TASK_Y, TASK_H, TASK_ROWS);
    private final Viewport details = new Viewport(TASK_Y, TASK_H, TASK_ROWS);
    private final Viewport editing = new Viewport(DRAFT_Y, DRAFT_H, DRAFT_ROWS);
    private final Viewport recipes = new Viewport(GRID_Y, CELL, GRID_ROWS);
    private CollectorAutocraft.Snapshot snapshot;
    private CollectorAutocraft.TaskView activeDetail;
    private List<CollectorAutocraft.RecipeEntry> filtered = List.of();
    private CollectorAutocraft.RecipeEntry selectedRecipe;
    private View view = View.TASKS;
    private Mode draftMode = Mode.TABLE;
    private boolean open, smelt, infinite, filterOpen, catalogLoading, pendingSave;
    private int originalSteps;
    private int left, top, mouseX, mouseY, ticks, nextPage, category, detailId = -1, draftId = -1;
    private int stepIndex = -1, gear = -1, gearTask = -1;
    private int editRequest = -1, pageRequest = -1, lastPageRequestTick;
    private String result = "";

    CollectorAutocraftPanel(CollectorLinkMenu menu, EquipmentResonanceTheme theme,
            CollectorCreativeCategories categories, int left, int top) {
        this.menu = menu;
        this.theme = theme;
        this.categories = categories;
        name = field(NAME, "name", CollectorAutocraft.NAME_LENGTH);
        search = field(SEARCH, "search", 64);
        quantity = field(QUANTITY, "quantity", 7);
        com.mdk.cosmetic.client.EditBoxFilter.install(quantity, value -> value.matches("[0-9]{0,7}"));
        search.setResponder(value -> {
            recipes.row = 0;
            updateFiltered();
        });
        move(left, top);
    }

    void move(int x, int y) {
        left = x + 9;
        top = y + 22;
        placeField(name, NAME);
        placeField(search, SEARCH);
        placeField(quantity, QUANTITY);
    }

    private EditBox field(Rect rect, String key, int max) {
        var box = new EditBox(mc.font, 0, 0, rect.w() - 9, 14, tr(key));
        box.setMaxLength(max);
        box.setHint(tr(key));
        box.setBordered(false);
        box.setTextColor(TITLE);
        return box;
    }

    private void placeField(EditBox box, Rect rect) {
        box.setX(left + rect.x() + 5);
        box.setY(top + rect.y() + (rect.h() - 9) / 2);
    }

    static Component tr(String key, Object... args) {
        return Component.translatable("autocraft.mdkcosmetic." + key, args);
    }

    public static void receive(CollectorAutocraft.Snapshot packet) {
        if (Minecraft.getInstance().gui.screen() instanceof CollectorLinkScreen screen) screen.receiveAutocraft(packet);
    }

    void accept(CollectorAutocraft.Snapshot state) {
        if (state.menu() != menu.containerId || !open || state.smelt() != smelt) return;
        snapshot = state;
        if (state.result().equals("removed") || state.result().equals("saved")) {
            taskPages.clear();
            pageRequest = -1;
        }
        if (state.taskPage() >= 0) {
            if (pageRequest == state.taskPage()) pageRequest = -1;
            taskPages.put(state.taskPage(), state.tasks());
            while (taskPages.size() > 3) taskPages.pollFirstEntry();
        }
        if (state.page() >= 0 && state.page() == nextPage) {
            for (var recipe : state.recipes()) {
                var mode = recipe.meteor() ? Mode.METEOR
                        : CollectorAutocraft.mixingRecipe(recipe.id()) != null ? Mode.MIXING : Mode.TABLE;
                catalog(mode).put(key(recipe), recipe);
                if (smelt) genericSmelting.putIfAbsent(recipe.id(), new CollectorAutocraft.RecipeEntry(
                        recipe.id(), false, recipe.output()));
            }
            nextPage++;
            catalogLoading = nextPage < state.pages();
            if (catalogLoading) send(0, -1, "", false, List.of(), nextPage);
            updateFiltered();
        }
        if (state.detail() != null) {
            if (view == View.DETAIL && state.detail().id() == detailId) activeDetail = state.detail();
            if (view == View.TASKS && state.detail().id() == editRequest) edit(state.detail());
        } else if (view == View.DETAIL && (activeDetail != null || state.taskTotal() == 0)) {
            // Replies to polls include the selected detail while it exists. An empty list also settles a first load.
            activeDetail = null;
            detailId = -1;
            go(View.TASKS);
        }
        if (view == View.TASKS && gear >= 0) {
            var selected = taskAt(gear);
            if (selected == null || selected.id() != gearTask) gear = -1;
        }
        if (!state.result().isEmpty()) {
            result = state.result();
            if (pendingSave && !List.of("started", "stopped", "removed").contains(result)) {
                pendingSave = false;
                if (result.equals("saved")) go(View.TASKS);
            }
        }
        list.fit(state.taskTotal());
        requestVisiblePage();
    }

    boolean isOpen() { return open; }

    boolean clickOpen(double absoluteX, double absoluteY, int button, int screenLeft, int screenTop) {
        if (button != 0 || !menu.isMemoryReady() || !OPEN.hit(absoluteX - screenLeft, absoluteY - screenTop)) return false;
        if (open && !smelt) close();
        else open(false);
        return true;
    }

    boolean toggleSmelt() {
        if (open && smelt) {
            close();
            return false;
        }
        open(true);
        return true;
    }

    private void open(boolean smelt) {
        this.smelt = smelt;
        open = true;
        snapshot = null;
        activeDetail = null;
        taskPages.clear();
        catalog.forEach(Map::clear);
        genericSmelting.clear();
        catalogLoading = true;
        list.row = 0;
        ticks = nextPage = 0;
        pageRequest = editRequest = detailId = -1;
        pendingSave = false;
        result = "";
        go(View.TASKS);
        send(0, -1, "", false, List.of(), 0);
    }

    void renderOpen(GuiGraphicsExtractor g, int mx, int my, int screenLeft, int screenTop) {
        if (!menu.isMemoryReady()) return;
        int x = screenLeft + OPEN.x(), y = screenTop + OPEN.y();
        boolean hover = OPEN.hit(mx - screenLeft, my - screenTop);
        theme.button(g, x, y, OPEN.w(), OPEN.h(), open && !smelt, hover, time());
        String label = mc.font.plainSubstrByWidth(tr("title").getString(), OPEN.w() - 8);
        g.centeredText(mc.font, label, x + OPEN.w() / 2, y + 5, TITLE);
    }

    void tick() {
        if (!open) return;
        if (!menu.isMemoryReady()) {
            close();
            return;
        }
        ticks++;
        if (catalogLoading && ticks % 40 == 0 && (snapshot == null || snapshot.ready())) send(0, -1, "", false, List.of(), nextPage);
        else if (ticks % 20 == 0) {
            int first = list.row / TASK_PAGE_SIZE;
            int last = (list.row + TASK_ROWS - 1) / TASK_PAGE_SIZE;
            int page = view == View.TASKS && taskAt(last * TASK_PAGE_SIZE) != null && ticks % 40 == 0 ? last : first;
            submit(0, -1, "", false, List.of(), -1, page);
        }
    }

    void render(GuiGraphicsExtractor g, int mx, int my, float partial) {
        mouseX = mx - left;
        mouseY = my - top;
        g.nextStratum();
        g.pose().pushMatrix();
        g.nextStratum();
        fill(g, PANEL, 0xFF100D17);
        theme.background(g, left, top, WIDTH, HEIGHT, time());
        theme.panel(g, left + 5, top + 24, WIDTH - 10, HEIGHT - 29);
        g.fill(left + 7, top + 23, left + WIDTH - 7, top + 24, theme.accent());
        if (view != View.TASKS) button(g, BACK, Component.literal("‹"), false, true);
        button(g, CLOSE, Component.literal("×"), false, true);
        var heading = switch (view) {
            case TASKS -> tr(smelt ? "smelt_title" : "title");
            case DETAIL -> tr("task_details");
            case EDIT -> tr(draftId < 0 ? "new_task" : "edit_task");
            case RECIPE -> tr(stepIndex < 0 ? "new_step" : "edit_step");
        };
        draw(g, heading, 34, 11, 209, TITLE);
        switch (view) {
            case TASKS -> drawTasks(g);
            case DETAIL -> drawDetails(g);
            case EDIT -> drawEditor(g, mx, my, partial);
            case RECIPE -> drawRecipes(g, mx, my, partial);
        }
        g.nextStratum();
        g.pose().popMatrix();
    }

    private void drawTasks(GuiGraphicsExtractor g) {
        int total = taskTotal();
        button(g, CREATE, tr("create"), false, canCreate());
        if (smelt) draw(g, tr("furnaces_used", smeltUsed(), furnaceCount()), 161, 32, 104, MUTED);
        else draw(g, tr("task_total", total), 161, 32, 104, MUTED);
        if (!ready() || total == 0) {
            center(g, tr(snapshot == null ? "loading" : !ready() ? "memory_needed" : "no_tasks"), 92, MUTED);
        }
        list.fit(total);
        for (int row = 0; row < TASK_ROWS; row++) {
            int index = list.row + row;
            if (index >= total) break;
            var task = taskAt(index);
            int y = TASK_Y + row * TASK_H;
            var rect = new Rect(ROW_X, y, ROW_W, TASK_H - 3);
            card(g, rect);
            if (task == null) {
                draw(g, tr("loading"), 15, y + 7, ROW_W - 12, MUTED);
                continue;
            }
            draw(g, Component.literal(task.name()), 15, y + 3, 158, TITLE);
            draw(g, tr(smelt ? "smelt_title" : modeKey(mode(task))), 15, y + 13, 156, MUTED);
            draw(g, status(task.status()), 179, y + 8, 57, statusColor(task.status()));
            button(g, gearAt(y), Component.literal("⚙"), gear == index, true);
        }
        scrollbar(g, list);
        drawResult(g);
        var task = hoveredTask();
        if (gear >= 0) drawGear(g, list, gear, total);
        else if (CREATE.hit(mouseX, mouseY) && ready()) {
            if (!smelt) tooltip(g, List.of(taskPrice()));
            else if (!canCreate()) tooltip(g, List.of(tr("result.furnace_limit")));
        } else if (task != null) tooltip(g, List.of(Component.literal(task.name()), status(task.status())));
    }

    private CollectorAutocraft.TaskView hoveredTask() {
        return taskAt(list.index(mouseX, mouseY));
    }

    private void drawDetails(GuiGraphicsExtractor g) {
        var task = activeDetail;
        if (task == null) {
            center(g, tr("loading"), 92, MUTED);
            return;
        }
        draw(g, Component.literal(task.name()), 10, 31, 152, TITLE);
        var mode = mode(task);
        button(g, TASK_TOGGLE, tr(task.running() ? "stop" : "start"), task.running(),
                task.running() || modeReady(mode));
        var steps = task.steps();
        details.fit(steps.size());
        for (int row = 0; row < TASK_ROWS; row++) {
            int index = details.row + row;
            if (index >= steps.size()) break;
            var step = steps.get(index);
            int y = TASK_Y + row * TASK_H;
            card(g, new Rect(ROW_X, y, ROW_W, TASK_H - 3));
            item(g, recipe(mode, step.recipe(), step.ingredient()), 13, y + 3);
            draw(g, recipeName(mode, step.recipe(), step.ingredient()), 36, y + 3, 133, TITLE);
            draw(g, smelt && step.furnace() >= 0 ? tr("furnace_number", step.furnace() + 1)
                    : tr("step_number", index + 1), 36, y + 13, 128, MUTED);
            draw(g, status(step.status()), 174, y + 3, 80, statusColor(step.status()));
            draw(g, tr("progress", step.completed(), step.amount() == 0 ? "∞" : step.amount()), 174, y + 13, 80, MUTED);
        }
        scrollbar(g, details);
        drawResult(g);
        if (TASK_TOGGLE.hit(mouseX, mouseY) && !modeReady(mode) && !task.running())
            tooltip(g, List.of(tr(modeKey(mode) + "_locked")));
        int index = details.index(mouseX, mouseY);
        if (index >= 0 && index < steps.size()) {
            var step = steps.get(index);
            var lines = new ArrayList<>(List.of(recipeName(mode, step.recipe(), step.ingredient()), status(step.status())));
            if (smelt && step.furnace() >= 0) lines.add(tr("furnace_number", step.furnace() + 1));
            if (step.status().equals("furnace_busy")) lines.add(tr("furnace_busy_hint"));
            addMissing(lines, step.missing());
            for (var fluid : step.missingFluids()) {
                if (fluid.liquidIndex() >= 0 && fluid.liquidIndex() < CollectorExtractCatalog.LIQUIDS.size())
                    lines.add(tr("fluid_shortage", CollectorExtractCatalog.LIQUIDS.get(fluid.liquidIndex()).name(), fluid.millibuckets()));
            }
            tooltip(g, lines);
        }
    }

    private void drawEditor(GuiGraphicsExtractor g, int mx, int my, float partial) {
        field(g, NAME, name, mx, my, partial);
        if (smelt) {
            draw(g, tr("furnaces_used", reservedInDraft(), furnaceCount()), 10, 51, 105, TITLE);
            draw(g, tr("one_furnace_per_step"), 118, 51, 148, MUTED);
        } else {
            button(g, TABLE, tr("table"), draftMode == Mode.TABLE, !pendingSave);
            button(g, METEOR, tr("meteor"), draftMode == Mode.METEOR, !pendingSave && modeReady(Mode.METEOR));
            button(g, MIXING, tr("mixing"), draftMode == Mode.MIXING, !pendingSave && modeReady(Mode.MIXING));
        }
        editing.fit(draft.size());
        for (int row = 0; row < DRAFT_ROWS; row++) {
            int index = editing.row + row;
            if (index >= draft.size()) break;
            var step = draft.get(index);
            int y = DRAFT_Y + row * DRAFT_H;
            card(g, new Rect(ROW_X, y, ROW_W, DRAFT_H - 3));
            item(g, recipe(draftMode, step.recipe(), step.ingredient()), 13, y + 2);
            draw(g, recipeName(draftMode, step.recipe(), step.ingredient()), 34, y + 6, 121, TITLE);
            draw(g, Component.literal(amount(step.amount())), 157, y + 6, 32, MUTED);
            button(g, new Rect(195, y + 2, 14, 16), Component.literal("↑"), false, index > 0);
            button(g, new Rect(211, y + 2, 14, 16), Component.literal("↓"), false, index < draft.size() - 1);
            button(g, gearAt(y), Component.literal("⚙"), gear == index, true);
        }
        if (draft.isEmpty()) center(g, tr("no_steps"), 90, MUTED);
        scrollbar(g, editing);
        button(g, ADD, tr("add_step"), false, canAdd());
        button(g, SAVE_DRAFT, tr("save"), false, canSave());
        if (!result.isEmpty()) draw(g, tr("result." + result), 9, 136, 257, result.equals("saved") ? MUTED : ERROR);
        else if (!smelt && draftId < 0) draw(g, taskPrice(), 9, 136, 257, 0xFFFFD689);
        if (gear >= 0) drawGear(g, editing, gear, draft.size());
        else if (smelt && ADD.hit(mouseX, mouseY) && reservedInDraft() >= furnaceCount())
            tooltip(g, List.of(tr("result.furnace_limit")));
        else if (!smelt && draftId < 0 && SAVE_DRAFT.hit(mouseX, mouseY))
            tooltip(g, List.of(taskPrice()));
        else if (!smelt) {
            var hovered = modeAt(mouseX, mouseY);
            if (hovered == null && (ADD.hit(mouseX, mouseY) || SAVE_DRAFT.hit(mouseX, mouseY))) hovered = draftMode;
            if (hovered != null && !modeReady(hovered)) tooltip(g, List.of(tr(modeKey(hovered) + "_locked")));
            else if (hovered != null && hovered != draftMode && !draft.isEmpty()) tooltip(g, List.of(tr("type_locked")));
        }
    }

    private void drawRecipes(GuiGraphicsExtractor g, int mx, int my, float partial) {
        field(g, SEARCH, search, mx, my, partial);
        button(g, FILTER, CollectorStorePanel.tr("filter"), filterOpen || category != 0, draftMode == Mode.TABLE);
        recipes.fit(gridRows());
        for (int i = 0; i < GRID_ROWS * GRID_COLS; i++) {
            int index = recipes.row * GRID_COLS + i;
            if (index >= filtered.size()) break;
            var recipe = filtered.get(index);
            int x = GRID_X + i % GRID_COLS * CELL, y = GRID_Y + i / GRID_COLS * CELL;
            var rect = new Rect(x, y, CELL - 2, CELL - 2);
            boolean active = recipe == selectedRecipe;
            int border = active ? theme.accent() : EquipmentResonanceTheme.mix(0xFF344055, theme.accent(), .25);
            fill(g, rect, active ? 0xFF5A3F70 : rect.hit(mouseX, mouseY) ? 0xFF3B2D50 : 0xFF171324);
            g.outline(left + x, top + y, rect.w(), rect.h(), border);
            if (smelt && !recipe.input().isEmpty()) itemStack(g, recipe.input(), x + 2, y + 2);
            else item(g, recipe, x + 2, y + 2);
        }
        if (filtered.isEmpty()) center(g, tr(catalogLoading ? "loading_recipes" : "no_recipes"), 76, MUTED);
        scrollbar(g, recipes);
        if (selectedRecipe == null) draw(g, tr("pick_recipe"), 10, 123, 251, MUTED);
        else if (smelt && !selectedRecipe.input().isEmpty()) {
            draw(g, tr("smelt_conversion", selectedRecipe.input().getHoverName(), selectedRecipe.output().getHoverName()),
                    10, 121, 255, TITLE);
        } else {
            draw(g, selectedRecipe.output().getHoverName(), 10, 120, 153, TITLE);
            draw(g, tr("recipe_batch", selectedRecipe.output().getCount()), 164, 120, 105, MUTED);
        }
        draw(g, tr("quantity"), 10, 146, 79, MUTED);
        if (infinite) {
            fill(g, QUANTITY, TEXT_FIELD);
            draw(g, Component.literal("∞"), QUANTITY.x() + 24, QUANTITY.y() + 6, 25, MUTED);
        } else field(g, QUANTITY, quantity, mx, my, partial);
        button(g, INFINITY, Component.literal("∞"), infinite, selectedRecipe != null);
        button(g, SAVE_STEP, tr("save"), false, validAmount());
        if (filterOpen) drawCategoryPopup(g);
        else {
            var hovered = recipeAt(mouseX, mouseY);
            if (hovered != null) {
                var label = smelt && !hovered.input().isEmpty()
                        ? tr("smelt_conversion", hovered.input().getHoverName(), hovered.output().getHoverName())
                        : hovered.output().getHoverName();
                var blend = CollectorAutocraft.mixingRecipe(hovered.id());
                if (blend == null) tooltip(g, List.of(label, tr("recipe_batch", hovered.output().getCount()),
                        Component.literal(hovered.id().toString())));
                else tooltip(g, List.of(label,
                        tr("fluid_input", CollectorExtractCatalog.get(blend.first()).name(), CollectorExtractCatalog.MIX_INPUT),
                        tr("fluid_input", CollectorExtractCatalog.get(blend.second()).name(), CollectorExtractCatalog.MIX_INPUT)));
            } else if (INFINITY.hit(mouseX, mouseY)) tooltip(g, List.of(tr(smelt ? "smelt_continuous_hint" : "continuous_hint")));
            else if (SAVE_STEP.hit(mouseX, mouseY) && selectedRecipe != null && !validAmount())
                tooltip(g, List.of(tr("amount_invalid", selectedRecipe.output().getCount(), MAX_AMOUNT)));
        }
    }

    private void drawCategoryPopup(GuiGraphicsExtractor g) {
        raised(g);
        int x = 82, y = 44, w = 186;
        var rect = new Rect(x, y, w, CollectorCreativeCategories.COUNT * 14 + 4);
        fill(g, rect, 0xFF1B1525);
        g.outline(left + x, top + y, w, rect.h(), theme.accent());
        for (int i = 0; i < CollectorCreativeCategories.COUNT; i++)
            button(g, categoryRow(i), CollectorStorePanel.tr("cat" + i), category == i, true);
        lower(g);
    }

    private Rect categoryRow(int index) { return new Rect(84, 46 + 14 * index, 182, 14); }

    private void drawGear(GuiGraphicsExtractor g, Viewport scrolling, int index, int size) {
        if (!gearVisible(scrolling, index, size)) return;
        raised(g);
        var edit = gearChoice(scrolling, 0);
        var remove = gearChoice(scrolling, 1);
        var outer = new Rect(edit.x() - 2, edit.y() - 2, edit.w() + 4, edit.h() + remove.h() + 4);
        fill(g, outer, 0xFF1B1525);
        g.outline(left + outer.x(), top + outer.y(), outer.w(), outer.h(), theme.accent());
        button(g, edit, tr("edit"), false, true);
        button(g, remove, tr("delete"), false, true);
        lower(g);
    }

    private boolean gearVisible(Viewport v, int index, int size) {
        return index >= v.row && index < Math.min(v.row + v.visible, size);
    }

    private Rect gearChoice(Viewport v, int choice) {
        int y = Math.min(v.y + (gear - v.row) * v.height + 17, HEIGHT - 36);
        return new Rect(140, y + choice * 15, 115, 15);
    }

    private Rect gearAt(int y) { return new Rect(229, y + 2, 25, 16); }

    boolean click(double mx, double my, int button) {
        double x = mx - left, y = my - top;
        if (!PANEL.hit(x, y)) {
            clearFocus();
            gear = -1;
            filterOpen = false;
            return false;
        }
        if (button != 0) return true;
        if (CLOSE.hit(x, y)) {
            close();
            return true;
        }
        if (view != View.TASKS && BACK.hit(x, y)) {
            back();
            return true;
        }
        clearFocus();
        switch (view) {
            case TASKS -> clickTasks(x, y);
            case DETAIL -> clickDetails(x, y);
            case EDIT -> clickEditor(mx, my, x, y);
            case RECIPE -> clickRecipes(mx, my, x, y);
        }
        return true;
    }

    private void clickTasks(double x, double y) {
        if (gear >= 0) {
            var task = taskAt(gear);
            if (task != null && gearVisible(list, gear, taskTotal())) {
                if (gearChoice(list, 0).hit(x, y)) {
                    editRequest = task.id();
                    send(0, -1, "", false, List.of(), -1);
                }
                else if (gearChoice(list, 1).hit(x, y)) send(4, task.id());
            }
            gear = -1;
            return;
        }
        if (CREATE.hit(x, y) && canCreate()) edit(null);
        else if (!list.click(x, y, taskTotal())) {
            int index = list.index(x, y);
            var task = taskAt(index);
            if (task == null) return;
            int yy = TASK_Y + (index - list.row) * TASK_H;
            if (gearAt(yy).hit(x, y)) {
                gear = index;
                gearTask = task.id();
            } else {
                detailId = task.id();
                activeDetail = null;
                result = "";
                details.row = 0;
                go(View.DETAIL);
                send(0, -1, "", false, List.of(), -1);
            }
        } else requestVisiblePage();
    }

    private void clickDetails(double x, double y) {
        var task = activeDetail;
        if (task == null) return;
        if (TASK_TOGGLE.hit(x, y) && (task.running() || modeReady(mode(task)))) send(task.running() ? 3 : 2, task.id());
        else details.click(x, y, task.steps().size());
    }

    private void clickEditor(double mx, double my, double x, double y) {
        if (pendingSave) return;
        if (gear >= 0) {
            if (gearVisible(editing, gear, draft.size())) {
                if (gearChoice(editing, 0).hit(x, y) && modeReady(draftMode)) pick(gear);
                else if (gearChoice(editing, 1).hit(x, y)) draft.remove(gear);
            }
            gear = -1;
            return;
        }
        var selectedMode = smelt ? null : modeAt(x, y);
        if (NAME.hit(x, y)) focus(name, mx, my);
        else if (selectedMode != null && modeReady(selectedMode) && draft.isEmpty()) draftMode = selectedMode;
        else if (ADD.hit(x, y) && canAdd()) pick(-1);
        else if (SAVE_DRAFT.hit(x, y) && canSave()) {
            pendingSave = true;
            result = "";
            send(1, draftId, name.getValue().strip(), draftMode == Mode.METEOR, List.copyOf(draft), -1);
        } else if (!editing.click(x, y, draft.size())) {
            int index = editing.index(x, y);
            if (index < 0 || index >= draft.size()) return;
            int yy = DRAFT_Y + (index - editing.row) * DRAFT_H;
            if (gearAt(yy).hit(x, y)) gear = index;
            else if (new Rect(195, yy + 2, 14, 16).hit(x, y) && index > 0) java.util.Collections.swap(draft, index, index - 1);
            else if (new Rect(211, yy + 2, 14, 16).hit(x, y) && index + 1 < draft.size()) java.util.Collections.swap(draft, index, index + 1);
        }
    }

    private void clickRecipes(double mx, double my, double x, double y) {
        if (filterOpen) {
            for (int i = 0; i < CollectorCreativeCategories.COUNT; i++) if (categoryRow(i).hit(x, y)) {
                category = i;
                recipes.row = 0;
                updateFiltered();
                break;
            }
            filterOpen = false;
        } else if (SEARCH.hit(x, y)) focus(search, mx, my);
        else if (FILTER.hit(x, y) && draftMode == Mode.TABLE) filterOpen = true;
        else if (INFINITY.hit(x, y) && selectedRecipe != null) infinite = !infinite;
        else if (QUANTITY.hit(x, y) && !infinite) focus(quantity, mx, my);
        else if (SAVE_STEP.hit(x, y) && validAmount()) {
            var step = new CollectorAutocraft.StepInput(selectedRecipe.id(), infinite ? 0 : typedAmount(),
                    key(selectedRecipe).ingredient());
            if (stepIndex < 0) draft.add(step);
            else draft.set(stepIndex, step);
            go(View.EDIT);
            if (stepIndex < 0) editing.row = Math.max(0, draft.size() - DRAFT_ROWS);
        } else if (!recipes.click(x, y, gridRows())) {
            var selected = recipeAt(x, y);
            if (selected != null && selected != selectedRecipe) {
                selectedRecipe = selected;
                int count = selected.output().getCount();
                if (typedAmount() <= 0 || typedAmount() % count != 0) quantity.setValue(Integer.toString(count));
            }
        }
    }

    private void focus(EditBox box, double mx, double my) {
        box.setFocused(true);
        box.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(mx, my, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
    }

    private void edit(CollectorAutocraft.TaskView original) {
        editRequest = -1;
        draftId = original == null ? -1 : original.id();
        draftMode = original == null ? Mode.TABLE : mode(original);
        originalSteps = original == null ? 0 : original.steps().size();
        draft.clear();
        if (original != null) for (var step : original.steps())
            draft.add(new CollectorAutocraft.StepInput(step.recipe(), step.amount(), step.ingredient()));
        name.setValue(original == null ? "" : original.name());
        editing.row = 0;
        result = "";
        go(View.EDIT);
    }

    private void pick(int index) {
        stepIndex = index;
        var step = index < 0 ? null : draft.get(index);
        selectedRecipe = step == null ? null : recipe(draftMode, step.recipe(), step.ingredient());
        infinite = step != null && step.amount() == 0;
        quantity.setValue(step == null || infinite ? "1" : Integer.toString(step.amount()));
        category = 0;
        recipes.row = 0;
        search.setValue("");
        updateFiltered();
        go(View.RECIPE);
    }

    private void go(View destination) {
        view = destination;
        gear = -1;
        filterOpen = false;
        clearFocus();
        release();
    }

    private void back() {
        if (filterOpen) filterOpen = false;
        else if (gear >= 0) gear = -1;
        else if (view == View.RECIPE) go(View.EDIT);
        else if (view != View.TASKS && !pendingSave) go(View.TASKS);
        else if (view == View.TASKS) close();
    }

    private void close() {
        open = false;
        pendingSave = false;
        editRequest = detailId = -1;
        go(View.TASKS);
    }

    boolean scroll(double mx, double my, double amount) {
        if (!PANEL.hit(mx - left, my - top)) return false;
        if (!filterOpen && gear < 0) current().scroll(amount);
        requestVisiblePage();
        return true;
    }

    boolean drag(double my, int button) {
        if (button != 0 || !current().drag(my - top)) return false;
        requestVisiblePage();
        return true;
    }

    boolean release() {
        boolean wasDragging = list.dragging || details.dragging || editing.dragging || recipes.dragging;
        list.dragging = details.dragging = editing.dragging = recipes.dragging = false;
        return wasDragging;
    }

    boolean covers(double mx, double my) { return open && PANEL.hit(mx - left, my - top); }

    boolean key(int key, int scan, int mods) {
        if (!open) return false;
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            var focused = focused();
            if (focused != null) focused.setFocused(false);
            else back();
            return true;
        }
        var box = focused();
        if (box == null) return false;
        box.keyPressed(new net.minecraft.client.input.KeyEvent(key, scan, mods));
        return true;
    }

    boolean type(char code, int mods) {
        var box = open ? focused() : null;
        if (box == null) return false;
        box.charTyped(new net.minecraft.client.input.CharacterEvent(code));
        return true;
    }

    void clearFocus() { for (var box : List.of(name, search, quantity)) box.setFocused(false); }

    private EditBox focused() {
        for (var box : List.of(name, search, quantity)) if (box.isFocused()) return box;
        return null;
    }

    private Viewport current() {
        return switch (view) {
            case TASKS -> list;
            case DETAIL -> details;
            case EDIT -> editing;
            case RECIPE -> recipes;
        };
    }

    private boolean ready() { return snapshot != null && snapshot.ready(); }
    private static Mode mode(CollectorAutocraft.TaskView task) {
        return task.meteor() ? Mode.METEOR : task.mixing() ? Mode.MIXING : Mode.TABLE;
    }
    private static String modeKey(Mode mode) { return mode.name().toLowerCase(Locale.ROOT); }
    private static Mode modeAt(double x,double y) {
        if (TABLE.hit(x, y)) return Mode.TABLE;
        if (METEOR.hit(x, y)) return Mode.METEOR;
        return MIXING.hit(x, y) ? Mode.MIXING : null;
    }
    private boolean modeReady(Mode mode) {
        return mode == Mode.TABLE || ready() && (mode == Mode.METEOR ? snapshot.meteor() : snapshot.mixingReady());
    }
    private int furnaceCount() { return snapshot == null ? menu.getFurnaceCount() : snapshot.furnaceCount(); }
    private int smeltUsed() { return snapshot == null ? 0 : snapshot.smeltUsed(); }
    private int reservedInDraft() { return Math.max(0, smeltUsed() - originalSteps) + draft.size(); }
    private boolean canCreate() { return ready() && (!smelt || smeltUsed() < furnaceCount()); }
    private boolean canAdd() { return !pendingSave && draft.size() < CollectorAutocraft.MAX_STEPS && modeReady(draftMode)
            && (!smelt || reservedInDraft() < furnaceCount()); }
    private boolean canSave() { return !pendingSave && ready() && modeReady(draftMode)
            && !name.getValue().strip().isEmpty() && !draft.isEmpty() && (!smelt || reservedInDraft() <= furnaceCount()); }
    private int taskTotal() { return snapshot == null ? 0 : snapshot.taskTotal(); }

    private Component taskPrice() {
        var item = CollectorAutocraft.taskCurrency(snapshot == null ? 0 : snapshot.boughtTasks());
        return tr("task_price", CollectorAutocraft.taskPrice(), new ItemStack(item).getHoverName());
    }

    private CollectorAutocraft.TaskView taskAt(int index) {
        if (index < 0 || index >= taskTotal()) return null;
        var page = taskPages.get(index / TASK_PAGE_SIZE);
        int row = index % TASK_PAGE_SIZE;
        return page == null || row >= page.size() ? null : page.get(row);
    }

    private void requestVisiblePage() {
        if (view != View.TASKS || !ready()) return;
        int first = list.row / TASK_PAGE_SIZE;
        int last = Math.max(list.row, Math.min(taskTotal() - 1, list.row + TASK_ROWS - 1)) / TASK_PAGE_SIZE;
        for (int page = first; page <= last; page++) {
            if (taskPages.containsKey(page) || pageRequest == page && ticks - lastPageRequestTick < 20) continue;
            pageRequest = page;
            lastPageRequestTick = ticks;
            submit(0, -1, "", false, List.of(), -1, page);
            break;
        }
    }

    private void send(int action, int task) {
        result = "";
        send(action, task, "", false, List.of(), -1);
    }

    private void send(int action, int task, String title, boolean meteor, List<CollectorAutocraft.StepInput> steps, int page) {
        submit(action, task, title, meteor, steps, page, list.row / TASK_PAGE_SIZE);
    }

    private void submit(int action, int task, String title, boolean meteor, List<CollectorAutocraft.StepInput> steps, int page, int taskPage) {
        int detail = view == View.DETAIL ? detailId : view == View.TASKS ? editRequest : -1;
        if (action != 0) taskPages.clear();
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorAutocraft.Request(menu.containerId, action, task, title, meteor, steps,
                page, smelt, taskPage, detail, action == 1 && draftMode == Mode.MIXING));
    }

    private static RecipeKey key(CollectorAutocraft.RecipeEntry entry) {
        return new RecipeKey(entry.id(), entry.input().isEmpty() ? null : BuiltInRegistries.ITEM.getKey(entry.input().getItem()));
    }

    private Map<RecipeKey, CollectorAutocraft.RecipeEntry> catalog(Mode mode) { return catalog.get(mode.ordinal()); }

    private CollectorAutocraft.RecipeEntry recipe(Mode mode, Identifier id, Identifier ingredient) {
        if (smelt && ingredient == null) return genericSmelting.get(id);
        return catalog(mode).get(new RecipeKey(id, ingredient));
    }

    private Component recipeName(Mode mode, Identifier id, Identifier ingredient) {
        var entry = recipe(mode, id, ingredient);
        if (entry == null) return Component.literal(ingredient == null ? id.toString() : ingredient + " → " + id);
        if (smelt && !entry.input().isEmpty())
            return tr("smelt_conversion", entry.input().getHoverName(), entry.output().getHoverName());
        return entry.output().getHoverName();
    }

    private void updateFiltered() {
        String term = search.getValue().strip().toLowerCase(Locale.ROOT);
        int mask = draftMode != Mode.TABLE || category == 0 ? 0 : 1 << (category - 1);
        filtered = catalog(draftMode).values().stream().filter(entry -> matchesRecipe(entry, term, mask))
                .sorted(Comparator.comparing((CollectorAutocraft.RecipeEntry entry) -> iconStack(entry).getHoverName().getString(),
                        String.CASE_INSENSITIVE_ORDER).thenComparing(CollectorAutocraft.RecipeEntry::id)).toList();
        recipes.fit(gridRows());
        if (selectedRecipe == null && stepIndex >= 0 && stepIndex < draft.size()) {
            var step = draft.get(stepIndex);
            selectedRecipe = recipe(draftMode, step.recipe(), step.ingredient());
        }
    }

    private boolean matchesRecipe(CollectorAutocraft.RecipeEntry entry, String term, int mask) {
        var stack = iconStack(entry);
        if (categories.matches(stack, term, mask) || categories.matches(entry.output(), term, mask)) return true;
        return !term.isEmpty() && entry.id().toString().contains(term)
                && (categories.matches(stack, "", mask) || categories.matches(entry.output(), "", mask));
    }

    private ItemStack iconStack(CollectorAutocraft.RecipeEntry entry) {
        return smelt && !entry.input().isEmpty() ? entry.input() : entry.output();
    }

    private int gridRows() { return (filtered.size() + GRID_COLS - 1) / GRID_COLS; }

    private CollectorAutocraft.RecipeEntry recipeAt(double x, double y) {
        if (!new Rect(GRID_X, GRID_Y, GRID_COLS * CELL, GRID_ROWS * CELL).hit(x, y)) return null;
        int index = (recipes.row + (int)(y - GRID_Y) / CELL) * GRID_COLS + (int)(x - GRID_X) / CELL;
        return index < filtered.size() ? filtered.get(index) : null;
    }

    private int typedAmount() {
        String value = quantity.getValue();
        return value.isEmpty() ? 0 : Integer.parseInt(value);
    }

    private boolean validAmount() {
        if (selectedRecipe == null) return false;
        int value = typedAmount();
        return infinite || value > 0 && value <= MAX_AMOUNT && value % selectedRecipe.output().getCount() == 0;
    }

    private static String amount(int amount) { return amount == 0 ? "∞" : "×" + amount; }
    private static Component status(String key) { return tr("status." + key); }

    private static int statusColor(String key) {
        return switch (key) {
            case "working" -> 0xFF9FE9B4;
            case "waiting", "no_space", "furnace_busy", "mixer_busy" -> 0xFFFFD689;
            case "unavailable", "no_connection", "invalid" -> ERROR;
            default -> MUTED;
        };
    }

    private void addMissing(List<Component> lines, List<ItemStack> missing) {
        for (int i = 0; i < Math.min(6, missing.size()); i++) {
            var stack = missing.get(i);
            lines.add(tr("missing", stack.getHoverName(), stack.getCount()));
        }
        if (missing.size() > 6) lines.add(tr("more_missing", missing.size() - 6));
    }

    private void drawResult(GuiGraphicsExtractor g) {
        if (!result.isEmpty()) draw(g, tr("result." + result), 9, 151, 257, MUTED);
        else if (view == View.TASKS) draw(g, tr("task_hint"), 9, 151, 257, MUTED);
    }

    private void draw(GuiGraphicsExtractor g, Component text, int x, int y, int width, int color) {
        g.text(mc.font, mc.font.plainSubstrByWidth(text.getString(), width), left + x, top + y, color, false);
    }

    private void center(GuiGraphicsExtractor g, Component text, int y, int color) {
        g.centeredText(mc.font, mc.font.plainSubstrByWidth(text.getString(), WIDTH - 20), left + WIDTH / 2, top + y, color);
    }

    private void fill(GuiGraphicsExtractor g, Rect rect, int color) {
        g.fill(left + rect.x(), top + rect.y(), left + rect.x() + rect.w(), top + rect.y() + rect.h(), color);
    }

    private void card(GuiGraphicsExtractor g, Rect rect) {
        int color = rect.hit(mouseX, mouseY) ? 0xFF342540 : 0xFF1A1725;
        fill(g, rect, color);
        g.outline(left + rect.x(), top + rect.y(), rect.w(), rect.h(), EquipmentResonanceTheme.mix(0xFF354454, theme.accent(), .26));
    }

    private void button(GuiGraphicsExtractor g, Rect rect, Component name, boolean active, boolean enabled) {
        int x = left + rect.x(), y = top + rect.y();
        if (enabled) theme.button(g, x, y, rect.w(), rect.h(), active, rect.hit(mouseX, mouseY), time());
        else {
            fill(g, rect, active ? 0xFF373140 : 0xFF22212A);
            g.outline(x, y, rect.w(), rect.h(), 0xFF4B4453);
        }
        String label = mc.font.plainSubstrByWidth(name.getString(), rect.w() - 4);
        g.centeredText(mc.font, label, x + rect.w() / 2, y + (rect.h() - 8) / 2, enabled ? TITLE : 0xFF8B8295);
    }

    private void field(GuiGraphicsExtractor g, Rect rect, EditBox box, int mx, int my, float partial) {
        fill(g, rect, TEXT_FIELD);
        g.outline(left + rect.x(), top + rect.y(), rect.w(), rect.h(), box.isFocused() ? theme.accent() : 0xFF62526C);
        box.extractRenderState(g, mx, my, partial);
    }

    private void scrollbar(GuiGraphicsExtractor g, Viewport v) {
        fill(g, new Rect(TRACK_X, v.y, TRACK_W, v.viewport()), 0xFF100B18);
        fill(g, new Rect(TRACK_X + 1, v.y + v.offset(), TRACK_W - 2, v.thumb()),
                v.max() == 0 ? 0xFF40394D : theme.accent());
    }

    private void item(GuiGraphicsExtractor g, CollectorAutocraft.RecipeEntry entry, int x, int y) {
        if (entry == null) return;
        itemStack(g, entry.output(), x, y);
    }

    private void itemStack(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        int xx = left + x, yy = top + y;
        g.enableScissor(xx, yy, xx + 16, yy + 16);
        g.item(stack, xx, yy);
        g.disableScissor();
        g.itemDecorations(mc.font, stack, xx, yy);
    }

    private void tooltip(GuiGraphicsExtractor g, List<Component> lines) {
        g.setComponentTooltipForNextFrame(mc.font, lines, left + mouseX, top + mouseY);
    }

    private static void raised(GuiGraphicsExtractor g) {
        g.nextStratum();
        g.pose().pushMatrix();
        g.nextStratum();
    }

    private static void lower(GuiGraphicsExtractor g) {
        g.nextStratum();
        g.pose().popMatrix();
    }

    private static double time() { return net.minecraft.util.Util.getMillis() / 1_000.0; }

    /** Shared track and wheel behavior for tasks, steps, and recipe results. */
    private static final class Viewport {
        final int y, height, visible;
        int row, count;
        boolean dragging;

        Viewport(int y, int height, int visible) {
            this.y = y;
            this.height = height;
            this.visible = visible;
        }

        int viewport() { return height * visible; }
        int max() { return Math.max(0, count - visible); }
        int thumb() { return Math.max(9, viewport() * visible / Math.max(visible, count)); }
        int offset() { return max() == 0 ? 0 : (int)((long)(viewport() - thumb()) * row / max()); }

        void fit(int size) {
            count = size;
            row = Math.clamp(row, 0, max());
        }

        int index(double x, double y) {
            if (!new Rect(ROW_X, this.y, ROW_W, viewport()).hit(x, y)) return -1;
            return row + (int)(y - this.y) / height;
        }

        void scroll(double delta) { row = Math.clamp(row - (int)Math.signum(delta), 0, max()); }

        boolean click(double x, double y, int size) {
            fit(size);
            if (!new Rect(TRACK_X - 1, this.y, TRACK_W + 2, viewport()).hit(x, y)) return false;
            dragging = max() > 0;
            drag(y);
            return true;
        }

        boolean drag(double mouseY) {
            if (!dragging) return false;
            double ratio = (mouseY - y - thumb() / 2.0) / Math.max(1, viewport() - thumb());
            row = (int)Math.round(max() * Math.clamp(ratio, 0, 1));
            return true;
        }
    }
}
