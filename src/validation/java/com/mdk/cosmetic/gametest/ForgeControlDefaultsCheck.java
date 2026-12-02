package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.client.CollectorEquipmentKeys;
import com.mdk.cosmetic.client.CollectorRadial;
import com.mdk.cosmetic.client.eyes.BodyClient;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.LoggerFactory;

/** Local validation only. The distribution contains the unmodified production JAR and no fixture classes. */
final class ForgeControlDefaultsCheck {
    private ForgeControlDefaultsCheck() {}

    static void run(Minecraft client) {
        try {
            var companionsField = CollectorRadial.class.getDeclaredField("COMPANIONS");
            companionsField.setAccessible(true);
            var companions = (KeyMapping) companionsField.get(null);
            var backpack = CollectorEquipmentKeys.BACKPACK;
            require(backpack.saveString().equals("key.keyboard.v") && backpack.isDefault(), "backpack V");
            require(companions.saveString().equals("key.keyboard.h") && companions.isDefault(), "helpers H");

            String tooltip = Component.translatable("tooltip.mdkcosmetic.backpack_equip_hint",
                    Component.keybind("key.mdkcosmetic.equipment"), Component.keybind("key.mdkcosmetic.equipped_backpack")).getString();
            require(tooltip.contains(backpack.getTranslatedKeyMessage().getString()) && !tooltip.contains("%"), "backpack tooltip binding");

            var viewCache = BodyClient.class.getDeclaredField("view");
            viewCache.setAccessible(true);
            Path file = FMLPaths.CONFIGDIR.get().resolve("mdkcosmetic/body-camera.json");
            byte[] existingPreferences = Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
            try {
                Files.createDirectories(file.getParent());
                Files.deleteIfExists(file);
                viewCache.set(null, null);
                require(!BodyClient.view().firstPersonBody(), "fresh first-person body off");
                Files.writeString(file, "{\"sway\":true,\"side\":21}");
                viewCache.set(null, null);
                require(!BodyClient.view().firstPersonBody() && BodyClient.view().side() == 21, "legacy body preferences");
                Files.writeString(file, "{\"hideFirstPersonBody\":false,\"sway\":true,\"side\":21}");
                viewCache.set(null, null);
                require(BodyClient.view().firstPersonBody() && BodyClient.view().side() == 21, "saved body opt-in");
                Files.writeString(file, "{\"hideFirstPersonBody\":true,\"sway\":false,\"side\":19}");
                viewCache.set(null, null);
                require(!BodyClient.view().firstPersonBody() && !BodyClient.view().sway()
                        && BodyClient.view().side() == 19, "saved visibility and camera choices");
            } finally {
                if (existingPreferences == null) Files.deleteIfExists(file);
                else Files.write(file, existingPreferences);
                viewCache.set(null, null);
            }
            LoggerFactory.getLogger("mdkcosmetic-test").info("FORGE42_CONTROLS_DEFAULTS_OK backpack=V helpers=H body=off saved_preferences=preserved");
        } catch (ReflectiveOperationException | IOException error) {
            throw new IllegalStateException("Unable to verify first-person body preferences and controls", error);
        }
    }

    private static void require(boolean valid, String test) {
        if (!valid) throw new AssertionError("Forge controls check failed: " + test);
    }
}
