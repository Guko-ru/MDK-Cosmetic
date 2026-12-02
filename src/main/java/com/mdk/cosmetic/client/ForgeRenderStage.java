package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mdk.cosmetic.client.RenderLevelStageEvent;

public final class ForgeRenderStage {
    private ForgeRenderStage() {}

    @SuppressWarnings("removal")
    public static PoseStack poses(RenderLevelStageEvent event) {
        var stack = new PoseStack();
        stack.mulPose(event.getPoseStack());
        return stack;
    }
}
