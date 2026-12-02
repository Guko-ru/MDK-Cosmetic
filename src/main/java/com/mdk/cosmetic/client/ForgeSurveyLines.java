package com.mdk.cosmetic.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

final class ForgeSurveyLines {
    private static final RenderType LAYER = RenderType.create("mdkcosmetic_survey", 1536, false, false,
            RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
                    .withLocation(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "survey"))
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false)
                    .withBlend(BlendFunction.TRANSLUCENT).withCull(false).build(),
            RenderType.CompositeState.builder().createCompositeState(false));

    private ForgeSurveyLines() {}
    static RenderType layer() { return LAYER; }
}
