package com.mdk.cosmetic.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderType;

/** The translucent energy keeps depth writes off so it cannot hide items inside the machine. */
abstract class CollectorMachineRenderTypes extends RenderType {
    private CollectorMachineRenderTypes() { super("collector_mechanical_energy", 2048, false, true, () -> {}, () -> {}); }

    static final RenderType SURFACE = surface("collector_exterior_gradient", true);
    static final RenderType ENERGY = surface("collector_mechanical_energy", false);

    private static RenderType surface(String name, boolean depthWrite) {
        var pipeline = RenderPipeline.builder(RenderPipelines.MATRICES_COLOR_FOG_SNIPPET)
                .withLocation(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "pipeline/" + name))
                .withVertexShader("core/rendertype_lightning").withFragmentShader("core/rendertype_lightning")
                .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
                .withBlend(BlendFunction.TRANSLUCENT).withCull(false).withDepthWrite(depthWrite).build();
        return create(name, 2048, false, true, pipeline, CompositeState.builder().createCompositeState(false));
    }
}
