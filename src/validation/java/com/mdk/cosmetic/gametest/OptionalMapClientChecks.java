package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.city.CityPayload;
import com.mdk.cosmetic.client.CityClient;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.neoforged.fml.ModList;

final class OptionalMapClientChecks {
    private static final String JOURNEYMAP = "journeymap.client.JourneymapClient";
    private static final String JOURNEYMAP_SCREEN = "journeymap.client.ui.fullscreen.Fullscreen";
    private static final String JOURNEYMAP_ABOUT = "journeymap.client.ui.dialog.about.AboutScreen";
    private static final String JOURNEYMAP_UI = "journeymap.client.ui.UIManager";
    private static final String JOURNEYMAP_HUD = "journeymap.client.event.handlers.HudOverlayHandler";
    private static final String FTB_SCREEN = "dev.ftb.mods.ftbchunks.client.gui.LargeMapScreen";
    private static final String FTB_CLAIMS = "dev.ftb.mods.ftbchunks.client.gui.ChunkScreen";
    private static final String FTB_HUD = "dev.ftb.mods.ftbchunks.client.FTBChunksClient";
    private static final String FTB_WRAPPER = "dev.ftb.mods.ftblibrary.ui.ScreenWrapper";
    private static final CityPayload CLEAR = new CityPayload(-1, BlockPos.ZERO, false, false, 0);

    private OptionalMapClientChecks() {}

    static void verifyInWorld(LegacyClientContext context) {
        if (ModList.get().isLoaded("journeymap")) {
            context.waitFor(client -> Boolean.TRUE.equals(invoke(JOURNEYMAP, "isMapping", instance(JOURNEYMAP, "getInstance"))));
            context.runOnClient(client -> {
                verifyHudMixin(JOURNEYMAP_HUD, "hideJourneyMapInFog");
                // The first map open can be replaced by JourneyMap's About screen.
                Object ui = instanceField(JOURNEYMAP_UI, "INSTANCE");
                Consumer<Minecraft> open = game -> invoke(JOURNEYMAP_UI, "getOrOpenFullscreenMap", ui);
                open.accept(client);
                String screen = currentScreenName(client);
                require(JOURNEYMAP_ABOUT.equals(screen) || JOURNEYMAP_SCREEN.equals(screen),
                        "Unexpected JourneyMap screen during first open: " + screen);
                client.setScreen(null);
                verifyScreen(client, JOURNEYMAP_SCREEN, open);
                CityClient.receive(new CityPayload(0, client.player.blockPosition(), true, false, 0));
                invoke(JOURNEYMAP_HUD, "onRenderOverlay", instance(JOURNEYMAP_HUD, "getInstance"),
                        new Class<?>[]{GuiGraphics.class}, new Object[]{null});
                CityClient.receive(CLEAR);
            });
            log("JourneyMap");
        }
        if (ModList.get().isLoaded("ftbchunks")) {
            context.waitFor(client -> ((Optional<?>) invoke(
                    "dev.ftb.mods.ftbchunks.client.map.MapDimension", "getCurrent", null)).isPresent());
            context.runOnClient(client -> {
                verifyHudMixin(FTB_HUD, "hideFtbChunksInFog");
                verifyScreen(client, FTB_SCREEN, game -> invoke(FTB_SCREEN, "openMap", null));
                verifyScreen(client, FTB_CLAIMS, game -> invoke(FTB_CLAIMS, "openChunkScreen", null));
                CityClient.receive(new CityPayload(0, client.player.blockPosition(), true, false, 0));
                invoke(FTB_HUD, "renderHud", instanceField(FTB_HUD, "INSTANCE"),
                        new Class<?>[]{GuiGraphics.class, DeltaTracker.class}, new Object[]{null, null});
                CityClient.receive(CLEAR);
            });
            log("FTB Chunks");
        }
    }

    private static void verifyScreen(Minecraft client, String screenName, Consumer<Minecraft> open) {
        BlockPos center = client.player.blockPosition();
        CityClient.receive(CLEAR);
        open.accept(client);
        require(screenName.equals(currentScreenName(client)), screenName + " should open outside fog, got " + currentScreenName(client));

        CityClient.receive(new CityPayload(0, center, true, false, 0));
        require(client.screen == null, screenName + " should close when red fog appears, got " + currentScreenName(client));
        open.accept(client);
        require(client.screen == null, screenName + " must stay closed in red fog, got " + currentScreenName(client));

        CityClient.receive(new CityPayload(1, center, true, false, 0));
        open.accept(client);
        require(screenName.equals(currentScreenName(client)), screenName + " should open in blue fog, got " + currentScreenName(client));
        client.setScreen(null);
        CityClient.receive(CLEAR);
    }

    private static void verifyHudMixin(String className, String handlerName) {
        try {
            require(Arrays.stream(Class.forName(className).getDeclaredMethods())
                    .anyMatch(method -> method.getName().endsWith(handlerName)), className + " fog mixin was not applied");
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static String currentScreenName(Minecraft client) {
        Screen screen = client.screen;
        if (screen == null) return "none";
        String name = screen.getClass().getName();
        if (FTB_WRAPPER.equals(name)) return invoke(FTB_WRAPPER, "getGui", screen).getClass().getName();
        return name;
    }

    private static Object instance(String type, String method) {
        return invoke(type, method, null);
    }

    private static Object instanceField(String type, String field) {
        try {
            return Class.forName(type).getField(field).get(null);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static Object invoke(String type, String method, Object receiver) {
        return invoke(type, method, receiver, new Class<?>[0], new Object[0]);
    }

    private static Object invoke(String type, String method, Object receiver, Class<?>[] params, Object[] args) {
        try {
            return Class.forName(type).getMethod(method, params).invoke(receiver, args);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(type + "#" + method, error);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void log(String name) {
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info(
                "MDK_CITY_OPTIONAL_MAP_OK: {} fullscreen screen and HUD fog hooks verified", name);
    }
}
