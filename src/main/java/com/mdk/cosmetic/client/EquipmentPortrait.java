package com.mdk.cosmetic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class EquipmentPortrait {
    private EquipmentPortrait() {}

    public static void render(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, float scale,
                              Vector3f offset, Quaternionf rotation, Quaternionf camera, LivingEntity entity) {
        var appearance = Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(entity, 1.0f);
        graphics.entity(appearance, scale, offset, rotation, camera, left, top, right, bottom);
    }
}
