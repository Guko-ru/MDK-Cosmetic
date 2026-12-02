package com.mdk.cosmetic.client;

import net.minecraft.client.renderer.rendertype.RenderSetup;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** Transparent energy must not write depth over the soul and items behind it. */
final class CollectorMachineRenderTypes {
    static final RenderType SURFACE = layer("collector_exterior_gradient", true);
    static final RenderType ENERGY = layer("collector_mechanical_energy", false);
    private CollectorMachineRenderTypes() {}

    private static RenderType layer(String name, boolean writeDepth) {
        var pipeline = RenderPipeline.builder(net.minecraft.client.renderer.RenderPipelines.MATRICES_FOG_SNIPPET).withLocation(Identifier.fromNamespaceAndPath("mdkcosmetic", name))
                .withVertexShader("core/rendertype_lightning").withFragmentShader("core/rendertype_lightning")
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR).withPrimitiveTopology(com.mojang.blaze3d.PrimitiveTopology.QUADS)
                .withColorTargetState(new com.mojang.blaze3d.pipeline.ColorTargetState(BlendFunction.TRANSLUCENT)).withCull(false).withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, writeDepth)).build();
        return RenderType.create(name, RenderSetup.builder(pipeline).sortOnUpload().createRenderSetup());
    }
}
