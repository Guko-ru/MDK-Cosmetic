package com.mdk.cosmetic.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** Transparent energy must not write depth over the soul and items behind it. */
final class CollectorMachineRenderTypes {
    static final RenderType SURFACE = layer("collector_exterior_gradient", true);
    static final RenderType ENERGY = layer("collector_mechanical_energy", false);
    private CollectorMachineRenderTypes() {}

    private static RenderType layer(String name, boolean writeDepth) {
        var pipeline = RenderPipeline.builder(net.minecraft.client.renderer.RenderPipelines.MATRICES_PROJECTION_SNIPPET).withLocation(Identifier.fromNamespaceAndPath("mdkcosmetic", name))
                .withVertexShader("core/rendertype_lightning").withFragmentShader("core/rendertype_lightning")
                .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
                .withBlend(BlendFunction.TRANSLUCENT).withCull(false).withDepthWrite(writeDepth).build();
        return RenderType.create(name, net.minecraft.client.renderer.rendertype.RenderSetup.builder(pipeline).bufferSize(2048).sortOnUpload().createRenderSetup());
    }
}
