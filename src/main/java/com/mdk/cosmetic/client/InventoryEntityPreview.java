package com.mdk.cosmetic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class InventoryEntityPreview {
    private InventoryEntityPreview() {}

    public static void render(GuiGraphics graphics, int x0, int y0, int x1, int y1, float scale,
                       Vector3f translation, Quaternionf rotation, Quaternionf lighting, LivingEntity actor) {
        var state = Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(actor, 1F);
        graphics.submitEntityRenderState(state, scale, translation, rotation, lighting, x0, y0, x1, y1);
    }
}
