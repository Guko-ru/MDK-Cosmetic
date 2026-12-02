package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.platform.ForgePayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.ClientTickEvent;

final class ForgeClientCheck {
    private static boolean checked;
    private static boolean screenLogged;
    private static int worldTicks;
    private static boolean sent;
    private static final boolean WORLD = Boolean.getBoolean("mdkcosmetic.worldSmoke");

    private ForgeClientCheck() {}

    static void install() {
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("FORGE42_CLIENT_SMOKE_INSTALLED");
        MinecraftForge.EVENT_BUS.addListener(ForgeClientCheck::afterTick);
    }

    private static void afterTick(ClientTickEvent.Post tick) {
        var client = Minecraft.getInstance();
        if (!screenLogged && client.screen != null && client.getOverlay() == null) {
            screenLogged = true;
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info(
                    "FORGE42_CLIENT_SCREEN {}", client.screen.getClass().getName());
        }
        if (checked) {
            if (WORLD) checkWorld(client);
            return;
        }
        if (!(client.screen instanceof TitleScreen) || client.getOverlay() != null) return;
        ForgeControlDefaultsCheck.run(client);
        checked = true;
        var missing = client.getModelManager().getMissingModel();
        var items = BuiltInRegistries.ITEM.entrySet().stream()
                .filter(entry -> entry.getKey().location().getNamespace().equals(MDKCosmetic.MOD_ID)).toList();
        if (items.size() != 557) throw new AssertionError("Expected 557 registered MDK items, found " + items.size());
        for (var entry : items) {
            var item = client.getItemRenderer().getModel(new ItemStack(entry.getValue()), null, null, 0);
            if (item == missing) throw new AssertionError("Missing MDK model: " + entry.getKey().location());
        }
        var article = ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "wiki/catalog.json.gz");
        if (client.getResourceManager().getResource(article).isEmpty()) {
            throw new AssertionError("In-game wiki catalogue missing");
        }
        org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("FORGE42_CLIENT_SMOKE_OK models={}", items.size());
        if (!WORLD) {
            client.stop();
        } else {
            client.execute(() -> client.createWorldOpenFlows().createFreshLevel("forge42-" + System.currentTimeMillis(),
                    new LevelSettings("MDK Forge native smoke", GameType.CREATIVE, false, Difficulty.NORMAL,
                            true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(27L, false, false),
                    registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                            .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                    new TitleScreen()));
        }
    }

    private static void checkWorld(Minecraft client) {
        if (++worldTicks > 2400) throw new AssertionError("Forge client/server smoke timed out");
        if (client.level == null || client.player == null || client.getConnection() == null || client.screen != null) return;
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
            client.stop();
        }
    }
}
