package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.rendertype.RenderSetup;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

public final class NativeSurveyLines {
    private static final RenderType LAYER = RenderType.create("mdkcosmetic_survey", RenderSetup.builder(
            RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath("mdkcosmetic", "survey"))
                    .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
                    .withColorTargetState(new com.mojang.renderpearl.api.pipeline.ColorTargetState(BlendFunction.TRANSLUCENT)).withCull(false).build()).createRenderSetup());

    public static void drawBox(com.mojang.blaze3d.vertex.PoseStack.Pose pose,
                               com.mojang.blaze3d.vertex.VertexConsumer vertices,
                               net.minecraft.world.phys.AABB box, float red, float green, float blue, float alpha) {
        var shape = net.minecraft.world.phys.shapes.Shapes.create(box);
        int color = net.minecraft.util.ARGB.colorFromFloat(alpha, red, green, blue);
        shape.forAllEdges((x, y, z, endX, endY, endZ) -> {
            var normal = new org.joml.Vector3f((float)(endX-x), (float)(endY-y), (float)(endZ-z)).normalize();
            vertices.addVertex(pose, (float)x, (float)y, (float)z).setColor(color)
                    .setNormal(pose, normal.x(), normal.y(), normal.z()).setLineWidth(1.0F);
            vertices.addVertex(pose, (float)endX, (float)endY, (float)endZ).setColor(color)
                    .setNormal(pose, normal.x(), normal.y(), normal.z()).setLineWidth(1.0F);
        });
    }

    private NativeSurveyLines() {}
    static RenderType layer() { return LAYER; }
}
