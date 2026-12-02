package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

public final class RenderStagePoses {
    private RenderStagePoses() {}

    @SuppressWarnings("removal")
    public static PoseStack poses(RenderLevelStageEvent event) {
        var stack = new PoseStack();
        stack.mulPose(event.getModelViewMatrix());
        return stack;
    }
}
