package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;

final class BoxOutlines {
    private BoxOutlines() {}

    static void render(PoseStack pose, VertexConsumer vertices, AABB bounds, float r, float g, float b, float a) {
        ShapeRenderer.renderShape(pose, vertices, Shapes.create(bounds), 0, 0, 0, ARGB.colorFromFloat(a, r, g, b), 1.5F);
    }

    static void render(PoseStack pose, VertexConsumer vertices, double x0, double y0, double z0,
                       double x1, double y1, double z1, float r, float g, float b, float a) {
        render(pose, vertices, new AABB(x0, y0, z0, x1, y1, z1), r, g, b, a);
    }
}
