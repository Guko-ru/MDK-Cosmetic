package com.mdk.cosmetic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Submits the already posed entity through the native inventory preview pipeline. */
public final class GuiEntityPreview {
    private GuiEntityPreview() {}

    public static void draw(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, float scale,
                            Vector3f pivot, Quaternionf rotation, Quaternionf camera, LivingEntity entity) {
        var state = Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(entity, 1.0f);
        graphics.entity(state, scale, pivot, rotation, camera, left, top, right, bottom);
    }
}

