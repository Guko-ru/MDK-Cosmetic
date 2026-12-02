package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

final class ForgeSurveyLines extends RenderStateShard {
    private ForgeSurveyLines() {
        super("mdkcosmetic_survey", () -> {}, () -> {});
    }

    static RenderType layer() {
        return RenderType.create("mdkcosmetic_survey", DefaultVertexFormat.POSITION_COLOR_NORMAL,
                VertexFormat.Mode.LINES, 1536, false, false, RenderType.CompositeState.builder()
                        .setShaderState(RENDERTYPE_LINES_SHADER).setDepthTestState(NO_DEPTH_TEST)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    }
}
