package com.mdk.cosmetic.client;

import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import com.mdk.cosmetic.platform.client.ClientEvents.RenderGuiLayerEvent;
import com.mdk.cosmetic.platform.client.ClientEvents.ScreenEvent;
import com.mdk.cosmetic.platform.Events;

/** Suppress optional map UI for this player without changing any map mod's settings. */
final class CityMapCompatibility {
    private static final Set<ResourceLocation> MAP_LAYERS = Set.of(ResourceLocation.parse("xaerohud:hud"));
    private static final Set<String> MAP_SCREENS = Set.of(
            "xaero.map.gui.GuiMap",
            "journeymap.client.ui.fullscreen.Fullscreen",
            "dev.ftb.mods.ftbchunks.client.gui.LargeMapScreen",
            "dev.ftb.mods.ftbchunks.client.gui.ChunkScreen");
    private static final String FTB_SCREEN_WRAPPER = "dev.ftb.mods.ftblibrary.ui.ScreenWrapper";

    private CityMapCompatibility() {}

    static void register() {
        Events.BUS.addListener(CityMapCompatibility::onLayer);
        Events.BUS.addListener(CityMapCompatibility::onOpening);
    }

    private static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (CityClient.mapsObscured() && MAP_LAYERS.contains(event.getName())) event.setCanceled(true);
    }

    private static void onOpening(ScreenEvent.Opening event) {
        if (CityClient.mapsObscured() && isMapScreen(event.getNewScreen())) event.setCanceled(true);
    }

    static void closeOpenMap(Minecraft minecraft) {
        if (CityClient.mapsObscured() && isMapScreen(minecraft.screen)) minecraft.setScreen(null);
    }

    private static boolean isMapScreen(Screen screen) {
        if (screen == null) return false;
        for (Class<?> type = screen.getClass(); type != null; type = type.getSuperclass()) {
            if (FTB_SCREEN_WRAPPER.equals(type.getName())) {
                // FTB Library places its own BaseScreen in a vanilla Screen wrapper.
                try {
                    Object wrapped = type.getMethod("getGui").invoke(screen);
                    return wrapped != null && isMapScreenType(wrapped.getClass());
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    return false;
                }
            }
        }
        return isMapScreenType(screen.getClass());
    }

    private static boolean isMapScreenType(Class<?> screenType) {
        for (Class<?> type = screenType; type != null; type = type.getSuperclass()) {
            if (MAP_SCREENS.contains(type.getName())) return true;
        }
        return false;
    }
}
