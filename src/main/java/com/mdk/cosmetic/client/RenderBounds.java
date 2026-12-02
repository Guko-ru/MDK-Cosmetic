package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;

/** Uses the native line pipeline for the existing block-selection outlines. */
public final class RenderBounds {
    private RenderBounds() {}

    public static void wire(PoseStack pose, VertexConsumer out, AABB bounds,
                            float red, float green, float blue, float alpha) {
        CollectorSurveyLines.drawBox(pose.last(), out, bounds, red, green, blue, alpha);
    }
}

