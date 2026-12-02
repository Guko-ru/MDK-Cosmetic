package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.city.CityPayload;
import com.mdk.cosmetic.client.CityClient;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class CityMapsClientTest implements LegacyClientContext.Fixture {
    private static final ResourceLocation XAERO_HUD = ResourceLocation.parse("xaerohud:hud");

    @Override public void runTest(LegacyClientContext context) {
        if (!ModList.get().isLoaded("xaerominimap") || !ModList.get().isLoaded("xaeroworldmap"))
            throw new AssertionError("Install the two Xaero mods in the isolated map test directory");
        try (var world = context.worldBuilder().create()) {
            var hudFrames = new AtomicInteger();
            Consumer<RenderGuiLayerEvent.Post> listener = event -> {
                if (XAERO_HUD.equals(event.getName())) hudFrames.incrementAndGet();
            };
            context.runOnClient(client -> {
                NeoForge.EVENT_BUS.addListener(listener);
                if (java.util.Arrays.stream(client.options.keyMappings).anyMatch(
                        key -> key.getName().equals("key.mdkcosmetic.shard_city_map")))
                    throw new AssertionError("The built-in city map key must be removed");
            });
            try {
                context.waitFor(client -> hudFrames.get() > 0 && xaeroReady());
                context.runOnClient(client -> {
                    client.setScreen(newXaeroMap(client));
                    if (client.screen == null) throw new AssertionError("World map should open outside fog");
                    CityClient.receive(new CityPayload(0, client.player.blockPosition(), true, false, 0));
                    if (client.screen != null || !CityClient.mapsObscured())
                        throw new AssertionError("Entering fog must close a previously opened map");
                    client.setScreen(newXaeroMap(client));
                    if (client.screen != null) throw new AssertionError("World map must not reopen in fog");
                });
                int before = hudFrames.get();
                context.waitTicks(8);
                if (hudFrames.get() != before) throw new AssertionError("Xaero HUD must not render in fog");
                context.runOnClient(client -> {
                    CityClient.receive(new CityPayload(1, client.player.blockPosition(), true, false, 0));
                    client.setScreen(newXaeroMap(client));
                    if (client.screen == null) throw new AssertionError("World map should reopen in T1 blue fog");
                    client.setScreen(null);
                });
                context.waitFor(client -> hudFrames.get() > before);
                context.runOnClient(client -> CityClient.receive(new CityPayload(-1, BlockPos.ZERO, false, false, 0)));
                OptionalMapClientChecks.verifyInWorld(context);
            } finally {
                context.runOnClient(client -> NeoForge.EVENT_BUS.unregister(listener));
            }
        }
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_CITY_XAERO_OK: HUD and fullscreen map blocked and restored with actual Xaero mods");
    }

    private static boolean xaeroReady() {
        try {
            return Class.forName("xaero.map.WorldMapSession").getMethod("getCurrentSession").invoke(null) != null;
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static Screen newXaeroMap(Minecraft client) {
        try {
            var sessionType = Class.forName("xaero.map.WorldMapSession");
            var session = sessionType.getMethod("getCurrentSession").invoke(null);
            var processor = sessionType.getMethod("getMapProcessor").invoke(session);
            var screen = Class.forName("xaero.map.gui.GuiMap");
            return (Screen) screen.getConstructor(Screen.class, Screen.class,
                    Class.forName("xaero.map.MapProcessor"), Entity.class).newInstance(null, null, processor, client.player);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }
}

