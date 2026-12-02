package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** The preview, equipped model and inventory all use Minecraft's baked item geometry. */
public final class CollectorBackpackDesign {
    private static final WeakHashMap<LivingEntity, EquipmentResonanceTheme> THEMES = new WeakHashMap<>();
    private static final WeakHashMap<ItemStack,Integer> COLORS = new WeakHashMap<>();
    private static ItemStack previewStack;
    private static int previewSkin = 1;

    private CollectorBackpackDesign() {}

    public static float model(ItemStack stack, LivingEntity wearer) {
        var owner = wearer == null ? Minecraft.getInstance().player : wearer;
        if (owner != null) {
            var theme = THEMES.computeIfAbsent(owner, unused -> new EquipmentResonanceTheme(true));
            theme.update(owner);
            COLORS.put(stack, theme.hasArmor() ? theme.dominantColor() : 0x6ee9fc);
        }
        if (stack == previewStack) return previewSkin;
        return owner == null ? 1 : CollectorEquipmentVisuals.skin(owner.getUUID());
    }

    static int tint(ItemStack stack, int index) {
        return index == 0 ? 0xff000000 | COLORS.getOrDefault(stack, 0x6ee9fc) : 0xffffffff;
    }

    static void preview(GuiGraphicsExtractor graphics, int x, int y, int skin) {
        previewSkin = skin;
        if (previewStack == null) previewStack = new ItemStack(MDKCosmetic.COLLECTOR_BACKPACK_BASIC.get());
        graphics.item(previewStack, x, y);
    }
}
