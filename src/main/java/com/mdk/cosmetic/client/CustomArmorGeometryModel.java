package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Armor composed directly from the authored geometry rather than an ordinary model part root. */
public interface CustomArmorGeometryModel {
    void renderGeometry(PoseStack pose, VertexConsumer output, int light, int overlay, int color);
}
