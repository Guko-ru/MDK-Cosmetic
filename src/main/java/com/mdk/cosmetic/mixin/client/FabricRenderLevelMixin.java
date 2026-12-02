package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents.RenderLevelStageEvent;
import com.mdk.cosmetic.platform.client.ClientEvents.RenderLevelStageEvent.Stage;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelRenderer.class)
public abstract class FabricRenderLevelMixin {
    @Unique private Camera mdk$camera;
    @Unique private Matrix4f mdk$view;
    @Unique private Matrix4f mdk$projection;
    @Unique private DeltaTracker mdk$time;
    @Unique private Frustum mdk$frustum;

    @Inject(method="render", at=@At("HEAD"))
    private void mdk$begin(GraphicsResourceAllocator buffers, boolean outline, CameraRenderState camera,
                           GpuBufferSlice fog, Vector4f fogColor, boolean sky, boolean debug, CallbackInfo info) {
        mdk$camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera();
        mdk$view = new Matrix4f(camera.viewRotationMatrix);
        mdk$projection = camera.projectionMatrix;
        mdk$time = net.minecraft.client.Minecraft.getInstance().getDeltaTracker();
        mdk$frustum = camera.cullFrustum;
    }

    @Inject(method="submitEntities", at=@At("RETURN"))
    private void mdk$entities(PoseStack pose, LevelRenderState state, SubmitNodeCollector submissions, CallbackInfo info) {
        mdk$stage(Stage.AFTER_ENTITIES, pose, submissions, state.cameraRenderState);
    }

    @Inject(method="submitBlockEntities", at=@At("RETURN"))
    private void mdk$blocks(PoseStack pose, LevelRenderState state, SubmitNodeCollector submissions, CallbackInfo info) {
        mdk$stage(Stage.AFTER_BLOCK_ENTITIES, pose, submissions, state.cameraRenderState);
        mdk$stage(Stage.AFTER_TRANSLUCENT_BLOCKS, pose, submissions, state.cameraRenderState);
    }

    @Inject(method="render", at=@At("RETURN"))
    private void mdk$end(CallbackInfo info) {
        mdk$stage(Stage.AFTER_LEVEL, new PoseStack(), null, null);
        mdk$camera = null;
        mdk$view = null;
        mdk$projection = null;
        mdk$frustum = null;
    }

    @Unique private void mdk$stage(Stage stage, PoseStack pose, SubmitNodeCollector submissions, CameraRenderState cameraState) {
        if (mdk$camera == null) return;
        Events.dispatch(new RenderLevelStageEvent(stage, mdk$camera, mdk$time, pose,
                mdk$frustum, mdk$projection, mdk$view, submissions, cameraState));
    }
}
