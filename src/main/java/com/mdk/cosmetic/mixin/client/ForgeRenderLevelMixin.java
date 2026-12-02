package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.RenderLevelStageEvent;
import com.mdk.cosmetic.client.RenderLevelStageEvent.Stage;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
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
public abstract class ForgeRenderLevelMixin {
    @Unique private Camera mdk$camera;
    @Unique private Matrix4f mdk$view;
    @Unique private Matrix4f mdk$projection;
    @Unique private float mdk$partialTick;
    @Unique private Frustum mdk$frustum;

    @Inject(method="renderLevel", at=@At("HEAD"))
    private void mdk$begin(GraphicsResourceAllocator buffers, DeltaTracker time, boolean outline, Camera camera,
                           Matrix4f view, Matrix4f projection, Matrix4f frustumProjection, GpuBufferSlice fog,
                           Vector4f fogColor, boolean sky, CallbackInfo info) {
        mdk$camera = camera;
        mdk$view = view;
        mdk$projection = projection;
        mdk$partialTick = time.getGameTimeDeltaPartialTick(false);
    }

    @Inject(method="prepareCullFrustum", at=@At("RETURN"))
    private void mdk$frustum(Matrix4f view, Matrix4f projection, Vec3 position, CallbackInfoReturnable<Frustum> result) {
        mdk$frustum = result.getReturnValue();
    }

    @Inject(method="submitEntities", at=@At("RETURN"))
    private void mdk$entities(PoseStack pose, LevelRenderState state, SubmitNodeCollector submissions, CallbackInfo info) {
        mdk$stage(Stage.AFTER_ENTITIES, submissions, state.cameraRenderState);
    }

    @Inject(method="submitBlockEntities", at=@At("RETURN"))
    private void mdk$blocks(PoseStack pose, LevelRenderState state, SubmitNodeStorage submissions, CallbackInfo info) {
        mdk$stage(Stage.AFTER_BLOCK_ENTITIES, submissions, state.cameraRenderState);
    }

    @WrapOperation(method = "lambda$addMainPass$1", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/blaze3d/textures/GpuSampler;)V"))
    private void mdk$translucency(ChunkSectionsToRender sections, ChunkSectionLayerGroup layer, GpuSampler sampler, Operation<Void> render) {
        render.call(sections, layer, sampler);
        if (layer == ChunkSectionLayerGroup.TRANSLUCENT) mdk$stage(Stage.AFTER_TRANSLUCENT_BLOCKS, null, null);
    }

    @Inject(method="renderLevel", at=@At("RETURN"))
    private void mdk$end(CallbackInfo info) {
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
