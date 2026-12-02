package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** The block dispatcher gathers state before this renderer emits native render submissions. */
interface ProceduralBlockRenderer<T extends BlockEntity> extends BlockEntityRenderer<T, ProceduralBlockRenderer.State<T>> {
    final class State<T extends BlockEntity> extends BlockEntityRenderState {
        private T entity;
        private float partial;
    }

    @Override default State<T> createRenderState() {
        return new State<>();
    }

    @Override default void extractRenderState(T entity, State<T> state, float partial, Vec3 camera,
            ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partial, camera, crumbling);
        state.entity = entity;
        state.partial = partial;
    }

    @Override default void submit(State<T> state, PoseStack pose, SubmitNodeCollector queue, CameraRenderState camera) {
        try (var geometry = new DeferredGeometry(queue)) {
            render(state.entity, state.partial, pose, geometry, state.lightCoords, OverlayTexture.NO_OVERLAY, camera.pos);
        }
    }

    void render(T entity, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay, Vec3 camera);
}
