package com.mdk.cosmetic.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Transparent energy must not write depth over the soul and items behind it. */
final class CollectorMachineRenderTypes {
    static final RenderType SURFACE = layer("collector_exterior_gradient", true);
    static final RenderType ENERGY = layer("collector_mechanical_energy", false);
    private CollectorMachineRenderTypes() {}

    private static RenderType layer(String name, boolean writeDepth) {
        var pipeline = RenderPipeline.builder().withLocation(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", name))
                .withVertexShader("core/rendertype_lightning").withFragmentShader("core/rendertype_lightning")
                .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
                .withUniform("ModelViewMat", com.mojang.blaze3d.shaders.UniformType.MATRIX4X4)
                .withUniform("ProjMat", com.mojang.blaze3d.shaders.UniformType.MATRIX4X4)
                .withUniform("ColorModulator", com.mojang.blaze3d.shaders.UniformType.VEC4)
                .withBlend(BlendFunction.TRANSLUCENT).withCull(false).withDepthWrite(writeDepth).build();
        return RenderType.create(name, 2048, false, true, pipeline, RenderType.CompositeState.builder().createCompositeState(false));
    }
}
