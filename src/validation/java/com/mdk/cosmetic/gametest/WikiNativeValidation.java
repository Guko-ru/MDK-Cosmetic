package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.HelperSkills;
import com.mdk.cosmetic.client.CollectorWikiScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;

/** Verifies the packaged guide and its entry point in a real isolated client. */
final class WikiNativeValidation {
    private static int phase, ticks, frames;
    private static boolean worldRequested;
    private static CollectorWikiScreen wiki;
    private static final Set<String> meteorCells = new HashSet<>();
    private static List<Integer> skillCounts;

    private WikiNativeValidation() {}

    static void initialize() {
        if (!Boolean.getBoolean("mdkcosmetic.wikiNative")) return;
        NeoForge.EVENT_BUS.addListener(WikiNativeValidation::tick);
        NeoForge.EVENT_BUS.addListener(WikiNativeValidation::rendered);
    }

    private static void rendered(ScreenEvent.Render.Post event) {
        if (event.getScreen() == Minecraft.getInstance().screen) frames++;
    }

    private static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (client.getOverlay() != null) return;
        if (!worldRequested && client.screen != null && ++ticks > 20) {
            worldRequested = true;
            client.createWorldOpenFlows().createFreshLevel("MDK Wiki " + System.currentTimeMillis(),
                    new LevelSettings("MDK Wiki", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                            new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(0L, false, false),
                    registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                            .createWorldDimensions(), new TitleScreen());
        }
        if (phase == 0 && client.player != null && client.level != null && client.screen == null) {
            client.options.menuBackgroundBlurriness().set(10);
            client.getTutorial().setStep(TutorialSteps.NONE);
            client.getToasts().clear();
            client.options.guiScale().set(2);
            resize(client, 854, 480);
            client.setScreen(new PauseScreen(true));
            advance();
            return;
        }
        if (phase == 0 || frames < 3) return;
        switch (phase) {
            case 1 -> {
                assertSize(client, 854, 480);
                openFromPause(client);
            }
            case 2 -> {
                assertLongNavigationTitle();
                capture(client, "wiki-home-854");
                search("монеты таинств");
            }
            case 3 -> {
                openFirstResult("mdkcosmetic:charged_power_essence");
                navigateSidebar("guide:helpers");
            }
            case 4 -> {
                assertPage("guide:helpers");
                capture(client, "wiki-helper-guide-854");
                openFirstPanel(client, "Skills");
            }
            case 5 -> verifySkills(client);
            case 6 -> {
                capture(client, "wiki-skills-854");
                client.screen.onClose();
                search("structure:sacrificial");
            }
            case 7 -> openFirstResult("structure:sacrificial");
            case 8 -> openFirstPanel(client, "CollectorWikiStructureView");
            case 9 -> verifyStructure(client);
            case 10 -> {
                capture(client, "wiki-structure-layer-854");
                client.screen.onClose();
                search("mdkcosmetic:archon_chestplate");
            }
            case 11 -> openFirstResult("mdkcosmetic:archon_chestplate");
            case 12 -> {
                if (!clickFirstArticleRow()) {
                    scrollArticle(-1);
                    frames = 0;
                    return;
                }
                if (!(boolean) read(wiki, "recipes")) throw new AssertionError("Recipe disclosure did not expand");
            }
            case 13 -> {
                if (!collectMeteorCells()) {
                    frames = 0;
                    return;
                }
                capture(client, "wiki-recipes-854");
                assertIndependentScroll();
            }
            case 14 -> {
                dragScroll(true, wiki.height - 11);
            }
            case 15 -> {
                capture(client, "wiki-sidebar-bottom-854");
                navigateSidebar("@structures");
            }
            case 16 -> {
                assertPage("@structures");
                if (number(wiki, "navigationScroll").doubleValue() <= 0)
                    throw new AssertionError("Opening a navigation entry reset the sidebar position");
                dragScroll(false, wiki.height - 11);
                if (number(wiki, "scroll").doubleValue() <= 0)
                    throw new AssertionError("The article scrollbar did not drag");
                navigateSidebar("@items");
            }
            case 17 -> {
                assertPage("@items");
                wiki.mouseScrolled(20, sidebarTop() + 5, 0, 2);
            }
            case 18 -> {
                navigateSidebar("guide:advancements");
                assertPage("guide:advancements");
                resize(client, 1440, 810);
            }
            case 19 -> {
                assertSize(client, 1440, 810);
                if (number(wiki, "navigationScroll").doubleValue() <= 0)
                    throw new AssertionError("Window resize reset sidebar position");
                wiki.mouseScrolled(20, sidebarTop() + 5, 0, 100);
            }
            case 20 -> {
                navigateSidebar("guide:expedition_bosses");
            }
            case 21 -> {
                assertPage("guide:expedition_bosses");
                capture(client, "wiki-expedition-bosses-1440");
                search("анимации и камера");
            }
            case 22 -> openFirstResult("guide:body_studio");
            case 23 -> {
                capture(client, "wiki-animation-guide-1440");
                search("Цитадель Пепельного Легиона");
            }
            case 24 -> openFirstResult("structure:nether_labyrinth");
            case 25 -> openFirstPanel(client, "CollectorWikiStructureView");
            case 26 -> {
                capture(client, "wiki-expedition-citadel-1440");
                client.screen.onClose();
            }
            case 27 -> navigateSidebar("guide:helpers");
            case 28 -> openFirstPanel(client, "Skills");
            case 29 -> verifySkills(client);
            case 30 -> {
                capture(client, "wiki-skills-1440");
                client.screen.onClose();
                wiki.onClose();
                if (!(client.screen instanceof PauseScreen))
                    throw new AssertionError("Closing the wiki did not return to the pause menu");
                LoggerFactory.getLogger("mdkcosmetic-test").info(
                        "MDK_WIKI_NATIVE_OK resolutions=854x480,1440x810 independent_wheel_and_drag wrapped_titles all_sidebar_catalogs currency_search skill_branches={} recipe_cells={} layered_and_landscape_views animation_guide expedition_bosses return",
                        skillCounts, meteorCells.size());
                client.stop();
            }
            default -> { return; }
        }
        advance();
    }

    private static void advance() {
        frames = 0;
        phase++;
    }

    private static void capture(Minecraft client, String name) {
        var folder = client.gameDirectory.toPath().resolve("screenshots");
        try (var image = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
            Files.createDirectories(folder);
            image.writeToFile(folder.resolve(name + ".png"));
        } catch (IOException error) {
            throw new AssertionError("Could not capture the wiki UI", error);
        }
    }

    private static void resize(Minecraft client, int width, int height) {
        GLFW.glfwSetWindowSize(client.getWindow().getWindow(), width, height);
    }

    private static void assertSize(Minecraft client, int width, int height) {
        int actualWidth = client.getWindow().getWidth(), actualHeight = client.getWindow().getHeight();
        if (actualWidth != width || actualHeight != height)
            throw new AssertionError("Wrong framebuffer size: " + actualWidth + "×" + actualHeight);
    }

    static void reviewRunicCatalog(com.mdk.cosmetic.gametest.legacy.LegacyClientContext context) {
        context.runOnClient(client->client.setScreen(new PauseScreen(true)));
        context.waitTicks(3);
        context.runOnClient(WikiNativeValidation::openFromPause);
        for(int tier=1;tier<=4;tier++){
            int target=tier;
            context.runOnClient(client->search(Component.translatable("item.mdkcosmetic.rune_t"+target).getString()));
            boolean[] opened={false};
            for(int frame=0;frame<80 && !opened[0];frame++){
                context.waitTick();
                context.runOnClient(client->opened[0]=clickFirstArticleRow());
            }
            if(!opened[0])throw new AssertionError("No rendered search result for rune "+target);
            context.runOnClient(client->assertPage("mdkcosmetic:rune_t"+target));
        }
        context.runOnClient(client->{for(var key:List.of("guide:pedestal_skills","guide:archon_court","guide:void_arena","structure:void_arena")){
            try {
                var open=CollectorWikiScreen.class.getDeclaredMethod("navigate",String.class);
                open.setAccessible(true);open.invoke(wiki,key);
            } catch(ReflectiveOperationException e){throw new AssertionError(e);}
            assertPage(key);
            if(((List<?>)read(wiki,"rows")).isEmpty())throw new AssertionError("Empty guide "+key);
        }
        client.setScreen(null);});
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_RUNIC_NATIVE_OK four rune articles, pedestal, court and arena");
    }

    static void reviewFieldTables(com.mdk.cosmetic.gametest.legacy.LegacyClientContext context) {
        context.runOnClient(client->{
            client.options.guiScale().set(2);
            client.resizeDisplay();
            client.setScreen(new PauseScreen(true));
        });
        context.waitTicks(3);
        context.runOnClient(WikiNativeValidation::openFromPause);
        for (String[] target : List.of(new String[]{"Добыча с существ","guide:mob_loot","wiki41-loot"},
                new String[]{"Где искать цветы и деревья","guide:botany_habitats","wiki41-habitats"})) {
            context.runOnClient(client->search(target[0]));
            boolean[] opened={false};
            for(int frame=0;frame<80 && !opened[0];frame++){
                context.waitTick();
                context.runOnClient(client->opened[0]=clickFirstArticleRow());
            }
            if(!opened[0])throw new AssertionError("Missing wiki article: "+target[0]);
            context.runOnClient(client->{
                assertPage(target[1]);
                if(((List<?>)read(wiki,"rows")).size()<20)throw new AssertionError("Missing table rows for "+target[1]);
            });
            context.waitTicks(3);
            context.takeScreenshot(target[2]);
        }
        context.runOnClient(client->client.setScreen(null));
    }

    private static void openFromPause(Minecraft client) {
        if (!(client.screen instanceof PauseScreen pause)) throw new AssertionError("Pause menu did not open");
        String entry = Component.translatable("screen.mdkcosmetic.wiki").getString();
        Button button = pause.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(widget -> entry.equals(widget.getMessage().getString())).findFirst().orElseThrow();
        if (button.getX() < 0 || button.getY() < 0 || button.getRight() > pause.width || button.getBottom() > pause.height
                || pause.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                .anyMatch(other -> other != button && other.visible && other.getX() < button.getRight()
                        && other.getRight() > button.getX() && other.getY() < button.getBottom()
                        && other.getBottom() > button.getY()))
            throw new AssertionError("The wiki entry is outside the pause menu or overlaps another button");
        capture(client, "wiki-pause-854");
        if (!pause.mouseClicked(button.getX() + button.getWidth() / 2.0, button.getY() + button.getHeight() / 2.0, 0)
                || !(client.screen instanceof CollectorWikiScreen opened))
            throw new AssertionError("Wiki button did not open the guide");
        wiki = opened;
    }

    private static Object read(Object subject, String name) {
        try {
            var field = subject.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(subject);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static Number number(Object subject, String name) { return (Number) read(subject, name); }
    private static int contentX() { return number(wiki, "contentX").intValue(); }
    private static int articleTop() { return number(wiki, "articleTop").intValue(); }
    private static int sidebarTop() { return 57; }

    private static void assertPage(String expected) {
        var actual = read(wiki, "page");
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    private static void search(String value) {
        var box = wiki.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                .findFirst().orElseThrow();
        box.setValue(value);
    }

    private static void navigateSidebar(String id) {
        int y = sidebarTop() - number(wiki, "navigationScroll").intValue();
        var entries = (List<?>) read(wiki, "navigation");
        for (var entry : entries) {
            int height = number(entry, "height").intValue();
            if (id.equals(read(entry, "id"))) {
                int start = Math.max(sidebarTop(), y), end = Math.min(wiki.height - 10, y + height - 2);
                if (start >= end || !wiki.mouseClicked(20, (start + end) / 2.0, 0))
                    throw new AssertionError("Navigation entry is not clickable: " + id + " at y=" + y);
                assertPage(id);
                return;
            }
            y += height;
        }
        throw new AssertionError("Navigation entry missing: " + id);
    }

    private static void assertLongNavigationTitle() {
        for (var entry : (List<?>) read(wiki, "navigation")) {
            if (!"guide:expedition_bosses".equals(read(entry, "id"))) continue;
            if (((List<?>) read(entry, "lines")).size() < 2)
                throw new AssertionError("The long expedition title was not wrapped in the compact sidebar");
            return;
        }
        throw new AssertionError("The expedition boss guide is missing from the sidebar");
    }

    private static void openFirstResult(String expected) {
        if (!clickFirstArticleRow()) throw new AssertionError("No clickable search result for " + expected);
        assertPage(expected);
    }

    private static boolean clickFirstArticleRow() {
        int fullWidth = number(wiki, "contentWidth").intValue();
        for (var hit : (List<?>) read(wiki, "clicks")) {
            int x = number(hit, "x").intValue(), y = number(hit, "y").intValue();
            if (x == contentX() && number(hit, "w").intValue() == fullWidth)
                return wiki.mouseClicked(x + 10, y + number(hit, "h").intValue() / 2.0, 0);
        }
        return false;
    }

    private static void openFirstPanel(Minecraft client, String name) {
        if (client.screen != wiki || !clickFirstArticleRow() || client.screen == null
                || !client.screen.getClass().getSimpleName().equals(name))
            throw new AssertionError("Wiki viewport did not open: " + name + " from " + read(wiki, "page"));
    }

    private static void verifySkills(Minecraft client) {
        var screen = client.screen;
        var view = read(screen, "view");
        var trees = (List<?>) read(view, "trees");
        skillCounts = trees.stream().map(tree -> ((List<?>) read(tree, "skills")).size()).toList();
        if (!skillCounts.equals(IntStream.range(0, 4).map(HelperSkills::total).boxed().toList()))
            throw new AssertionError("Native tree is missing live skills: " + skillCounts);
        if (!screen.mouseClicked(screen.width - 20, 40, 0) || number(view, "branch").intValue() != 3)
            throw new AssertionError("Could not switch helper branches");
        double initialZoom = number(view, "scale").doubleValue();
        var map = read(view, "map");
        int x = number(map, "x").intValue() + 25, y = number(map, "y").intValue() + 25;
        if (!screen.mouseScrolled(x, y, 0, 2) || number(view, "scale").doubleValue() <= initialZoom)
            throw new AssertionError("The skill map did not zoom");
        double beforePan = number(view, "panX").doubleValue();
        if (!screen.mouseClicked(x, y, 0) || !screen.mouseDragged(x + 18, y + 9, 0, 18, 9)
                || !screen.mouseReleased(x + 18, y + 9, 0) || number(view, "panX").doubleValue() == beforePan)
            throw new AssertionError("The skill map did not pan");
    }

    private static void verifyStructure(Minecraft client) {
        var screen = client.screen;
        var mode = (Button) read(screen, "mode");
        if (!screen.mouseClicked(mode.getX() + mode.getWidth() / 2.0, mode.getY() + mode.getHeight() / 2.0, 0)
                || number(screen, "layer").intValue() != 1 || ((List<?>) read(screen, "boxes")).isEmpty())
            throw new AssertionError("Structure viewport did not show the first construction layer");
        double yaw = number(screen, "yaw").doubleValue();
        double zoom = number(screen, "zoom").doubleValue();
        double x = screen.width / 2.0, y = screen.height / 2.0;
        if (!screen.mouseClicked(x, y, 0) || !screen.mouseDragged(x + 24, y, 0, 24, 0)
                || !screen.mouseReleased(x + 24, y, 0) || yaw == number(screen, "yaw").doubleValue()
                || !screen.mouseScrolled(x, y, 0, 1) || zoom == number(screen, "zoom").doubleValue())
            throw new AssertionError("Structure viewport did not rotate or zoom");
    }

    private static boolean collectMeteorCells() {
        int top = articleTop(), scroll = number(wiki, "scroll").intValue(), x = contentX();
        for (var hit : (List<?>) read(wiki, "clicks")) {
            int left = number(hit, "x").intValue(), y = number(hit, "y").intValue();
            if (number(hit, "w").intValue() == 30 && number(hit, "h").intValue() == 30
                    && left >= x && left <= x + 62 && (left - x) % 31 == 0) {
                meteorCells.add((left - x) + "/" + (y - top + scroll));
            }
        }
        if (meteorCells.size() == 27) return true;
        if (meteorCells.size() > 27) throw new AssertionError("More than 27 clickable meteor cells");
        scrollArticle(-1);
        return false;
    }

    private static void scrollArticle(double delta) {
        double before = number(wiki, "scroll").doubleValue();
        if (!wiki.mouseScrolled(contentX() + 15, articleTop() + 5, 0, delta)
                || before == number(wiki, "scroll").doubleValue())
            throw new AssertionError("No further article scroll at phase " + phase + ", recipe cells=" + meteorCells.size());
    }

    private static void assertIndependentScroll() {
        double paneBefore = number(wiki, "scroll").doubleValue();
        double menuBefore = number(wiki, "navigationScroll").doubleValue();
        if (!wiki.mouseScrolled(20, sidebarTop() + 5, 0, -1)
                || menuBefore >= number(wiki, "navigationScroll").doubleValue()
                || paneBefore != number(wiki, "scroll").doubleValue())
            throw new AssertionError("Sidebar wheel moved the wrong pane");
        double menuAfter = number(wiki, "navigationScroll").doubleValue();
        scrollArticle(1);
        if (menuAfter != number(wiki, "navigationScroll").doubleValue())
            throw new AssertionError("Article wheel moved the sidebar");
        if (wiki.mouseScrolled(24, 22, 0, -1)) throw new AssertionError("The toolbar captured a pane scroll");
    }

    private static void dragScroll(boolean sidebar, int destination) {
        int x = sidebar ? contentX() - 13 : wiki.width - 14;
        int start = (sidebar ? sidebarTop() : articleTop()) + 3;
        if (!wiki.mouseClicked(x, start, 0) || !wiki.mouseDragged(x, destination, 0, 0, destination - start)
                || !wiki.mouseReleased(x, destination, 0))
            throw new AssertionError("Cannot drag " + (sidebar ? "sidebar" : "article") + " scrollbar");
    }
}
