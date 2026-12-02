package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorEquipmentActionPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Two configurable native key mappings. The backpack key works only with an equipped backpack. */
public final class CollectorEquipmentKeys {
    static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(net.minecraft.resources.Identifier.fromNamespaceAndPath("mdkcosmetic", "controls"));
    public static final KeyMapping EQUIPMENT = new KeyMapping("key.mdkcosmetic.equipment",
            InputConstants.Type.KEYBOARD,com.mojang.blaze3d.platform.InputConstants.KEY_C,CATEGORY);
    public static final KeyMapping BACKPACK = new KeyMapping("key.mdkcosmetic.equipped_backpack",
            InputConstants.Type.KEYBOARD,com.mojang.blaze3d.platform.InputConstants.KEY_V,CATEGORY);
    public static final KeyMapping SWORD_WHEEL = new KeyMapping("key.mdkcosmetic.sword_wheel",
            InputConstants.Type.KEYBOARD, com.mojang.blaze3d.platform.InputConstants.KEY_J, CATEGORY);
    private static boolean upgraded, equipmentHeld, backpackHeld;
    private CollectorEquipmentKeys() {}
    private static void upgradePreviousDefault(Minecraft mc){
        if(upgraded)return;upgraded=true;
        var marker=mc.gameDirectory.toPath().resolve("config/mdkcosmetic-keymap-v2.properties");
        if(java.nio.file.Files.exists(marker))return;
        try{
            String previous=EQUIPMENT.saveString();
            // Migrate only the previous unmodified V binding. Keep other custom bindings and modifiers.
            if(EQUIPMENT.matches(new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_V, 0, 0))&&EQUIPMENT.getKeyModifier()==net.neoforged.neoforge.client.settings.KeyModifier.NONE){
                EQUIPMENT.setKey(InputConstants.Type.KEYBOARD.getOrCreate(com.mojang.blaze3d.platform.InputConstants.KEY_C));KeyMapping.resetMapping();mc.options.save();
            }
            java.nio.file.Files.createDirectories(marker.getParent());
            java.nio.file.Files.writeString(marker,"equipment_default=c\nprevious_binding="+previous+"\n");
        }catch(java.io.IOException error){org.slf4j.LoggerFactory.getLogger("mdkcosmetic").warn("Unable to record equipment key upgrade",error);}
    }
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(EQUIPMENT);
        event.register(BACKPACK);
        event.register(SWORD_WHEEL);
    }
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        upgradePreviousDefault(mc);
        boolean equipment=EQUIPMENT.isDown(), backpack=BACKPACK.isDown();
        boolean clicked=EQUIPMENT.consumeClick(), bagClicked=BACKPACK.consumeClick();
        boolean openEquipment=(equipment||clicked)&&!equipmentHeld, openBackpack=(backpack||bagClicked)&&!backpackHeld;
        equipmentHeld=equipment;backpackHeld=backpack;
        while(EQUIPMENT.consumeClick()) {}
        while(BACKPACK.consumeClick()) {}
        if (mc.player == null || mc.gui.screen() != null || !mc.isWindowActive()) return;
        if (openEquipment) net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorEquipmentActionPayload(0));
        if (openBackpack) net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new CollectorEquipmentActionPayload(1));
    }
}
