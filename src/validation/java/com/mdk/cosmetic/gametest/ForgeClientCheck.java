package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.platform.ForgePayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.ClientTickEvent;

final class ForgeClientCheck {
    private static boolean started;
    private static boolean checked;
    private static boolean screenLogged;
    private static int worldTicks;
    private static boolean sent;
    private static int wikiFrames;
    private static final boolean WORLD = Boolean.getBoolean("mdkcosmetic.worldSmoke");

    private ForgeClientCheck() {}

    static void install() {
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("FORGE42_CLIENT_SMOKE_INSTALLED");
        ClientTickEvent.Post.BUS.addListener(ForgeClientCheck::afterTick);
    }

    private static void afterTick(ClientTickEvent.Post tick) {
        var client = Minecraft.getInstance();
        if (!screenLogged && client.gui.screen() != null && client.gui.overlay() == null) {
            screenLogged = true;
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info(
                    "FORGE42_CLIENT_SCREEN {}", client.gui.screen().getClass().getName());
        }
        if (!started) {
            if (!(client.gui.screen() instanceof TitleScreen) || client.gui.overlay() != null) return;
            started = true;
            client.execute(() -> client.createWorldOpenFlows().createFreshLevel("forge42-" + System.currentTimeMillis(),
                    new LevelSettings("MDK Forge native smoke", GameType.CREATIVE,
                            LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                    new WorldOptions(27L, false, false),
                    registries -> registries.lookupOrThrow(Registries.WORLD_PRESET)
                            .getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                    new TitleScreen()));
            return;
        }
        if (client.level == null || client.player == null) return;
        if (!checked) {
            checkModels(client);
            ForgeControlDefaultsCheck.run(client);
            checked = true;
            if (!WORLD) client.stop();
        }
        if (WORLD) checkWorld(client);
    }

    private static void checkModels(Minecraft client) {
        var items = BuiltInRegistries.ITEM.entrySet().stream()
                .filter(entry -> entry.getKey().identifier().getNamespace().equals(MDKCosmetic.MOD_ID)).toList();
        if (items.size() != 557) throw new AssertionError("Expected 557 registered MDK items, found " + items.size());
        var missing = client.getModelManager().getItemModel(Identifier.withDefaultNamespace("mdk_validation_missing"));
        for (var entry : items) {
            var id = entry.getKey().identifier();
            if (client.getModelManager().getItemModel(id) == missing) throw new AssertionError("Missing MDK model: " + id);
            var render = new net.minecraft.client.renderer.item.ItemStackRenderState();
            client.getItemModelResolver().updateForTopItem(render, new ItemStack(entry.getValue()),
                    net.minecraft.world.item.ItemDisplayContext.GUI, null, null, 0);
            if (render.isEmpty()) throw new AssertionError("Empty model for " + id);
            if (java.util.Set.of("collector_backpack_link_key", "collector_memory", "collector_soul", "collector_sword",
                    "charged_power_essence", "power_essence", "purified_collector_coin").contains(id.getPath())) {
                var particle = render.pickParticleMaterial(net.minecraft.util.RandomSource.create(42));
                if (particle == null || particle.sprite().contents().name().getPath().equals("missingno")) {
                    throw new AssertionError("Missing Forge OBJ geometry for " + id);
                }
            }
        }
        var article = Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "wiki/catalog.json.gz");
        if (client.getResourceManager().getResource(article).isEmpty()) {
            throw new AssertionError("In-game wiki catalogue missing");
        }
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("FORGE42_CLIENT_SMOKE_OK models={}", items.size());
    }

    private static void checkWorld(Minecraft client) {
        if (Boolean.getBoolean("mdkcosmetic.captureBody")) { ForgeBodyVisualCheck.tick(client); return; }
        if (++worldTicks > 2400) throw new AssertionError("Forge client/server smoke timed out");
        if (client.gui.screen() instanceof com.mdk.cosmetic.client.CollectorWikiScreen) {
            if (++wikiFrames == 8) {
                org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("FORGE42_CLIENT_WIKI_SCREEN_OK");
                client.stop();
            }
            return;
        }
        if (client.level == null || client.player == null || client.getConnection() == null || client.gui.screen() != null) return;
        int desired = BodyNetwork.ALL | BodyNetwork.armorBit(EquipmentSlot.HEAD);
        if (!sent) {
            sent = true;
            if (!ForgePayloads.available(client.getConnection().getConnection(), BodyNetwork.Update.TYPE)) {
                throw new AssertionError("Missing Forge body configuration channel in local connection");
            }
            ForgePayloads.sendToServer(new BodyNetwork.Update(desired));
        } else if (BodyClient.flags(client.player) == desired) {
            if (!BodyClient.hidesArmor(client.player, EquipmentSlot.HEAD)
                    || BodyClient.hidesArmor(client.player, EquipmentSlot.CHEST)) {
                throw new AssertionError("The reply did not preserve per-slot armor flags");
            }
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("FORGE42_CLIENT_SERVER_PAYLOAD_OK");
            client.gui.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true));
            var wiki = client.gui.screen().children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                    .map(net.minecraft.client.gui.components.Button.class::cast)
                    .filter(button -> button.getMessage().equals(net.minecraft.network.chat.Component.translatable("screen.mdkcosmetic.wiki")))
                    .findFirst().orElseThrow(() -> new AssertionError("In-game wiki button is absent from the Minecraft pause menu"));
            wiki.onPress(new net.minecraft.client.input.MouseButtonEvent(wiki.getX() + 1, wiki.getY() + 1,
                    new net.minecraft.client.input.MouseButtonInfo(0, 0)));
        }
    }
}
