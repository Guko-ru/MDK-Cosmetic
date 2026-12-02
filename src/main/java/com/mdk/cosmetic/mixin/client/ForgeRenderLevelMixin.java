package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.RenderLevelStageEvent;
import com.mdk.cosmetic.client.RenderLevelStageEvent.Stage;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Vector4f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class ForgeRenderLevelMixin {
    @Unique private Camera mdk$camera;
    @Unique private Matrix4f mdk$view;
    @Unique private Matrix4f mdk$projection;
    @Unique private float mdk$partialTick;
    @Unique private Frustum mdk$frustum;

    @Inject(method="render", at=@At("HEAD"))
    private void mdk$begin(GraphicsResourceAllocator buffers, boolean outline, CameraRenderState camera,
                           GpuBufferSlice fog, Vector4f fogColor, boolean sky, boolean consistentDepthRequired, CallbackInfo info) {
        var client = Minecraft.getInstance();
        mdk$camera = client.gameRenderer.mainCamera();
        mdk$view = new Matrix4f(camera.viewRotationMatrix);
        mdk$projection = camera.projectionMatrix;
        mdk$partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        mdk$frustum = camera.cullFrustum;
    }

    @Inject(method="submitEntities", at=@At("RETURN"))
    private void mdk$entities(PoseStack pose, LevelRenderState state, SubmitNodeCollector submissions, CallbackInfo info) {
        mdk$stage(Stage.AFTER_ENTITIES, submissions, state.cameraRenderState);
    }

    @Inject(method="submitBlockEntities", at=@At("RETURN"))
    private void mdk$blocks(PoseStack pose, LevelRenderState state, SubmitNodeCollector submissions, CallbackInfo info) {
        mdk$stage(Stage.AFTER_BLOCK_ENTITIES, submissions, state.cameraRenderState);
    }

    @Inject(method="render", at=@At("RETURN"))
    private void mdk$end(CallbackInfo info) {
        // Custom meshes issue a separate RenderPearl pass after either native transparency path closes.
        mdk$stage(Stage.AFTER_TRANSLUCENT_BLOCKS, null, null);
        mdk$stage(Stage.AFTER_LEVEL, null, null);
        mdk$camera = null;
        mdk$view = null;
        mdk$projection = null;
        mdk$frustum = null;
    }

    @Unique private void mdk$stage(Stage stage, SubmitNodeCollector submissions, CameraRenderState cameraState) {
        if (mdk$camera == null) return;
        RenderLevelStageEvent.BUS.post(new RenderLevelStageEvent(stage, mdk$camera, mdk$partialTick,
                mdk$view, mdk$projection, mdk$frustum, submissions, cameraState));
    }
}
