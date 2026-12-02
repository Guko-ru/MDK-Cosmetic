package com.mdk.cosmetic.client;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import org.joml.Matrix4f;

public final class RenderLevelStageEvent extends MutableEvent {
        public static final EventBus<RenderLevelStageEvent> BUS = EventBus.create(RenderLevelStageEvent.class);
    public enum Stage { AFTER_ENTITIES, AFTER_BLOCK_ENTITIES, AFTER_TRANSLUCENT_BLOCKS, AFTER_LEVEL }

    private final Stage stage;
    private final Camera camera;
    private final float partialTick;
    private final Matrix4f view;
    private final Matrix4f projection;
    private final Frustum frustum;
    private final SubmitNodeCollector submissions;
    private final CameraRenderState cameraState;

    public RenderLevelStageEvent(Stage stage, Camera camera, float partialTick, Matrix4f view, Matrix4f projection,
            Frustum frustum, SubmitNodeCollector submissions, CameraRenderState cameraState) {
        this.stage = stage;
        this.camera = camera;
        this.partialTick = partialTick;
        this.view = view;
        this.projection = projection;
        this.frustum = frustum;
        this.submissions = submissions;
        this.cameraState = cameraState;
    }

    public Stage getStage() { return stage; }
    public Camera getCamera() { return camera; }
    public float getPartialTick() { return partialTick; }
    public Matrix4f getPoseStack() { return view; }
    public Matrix4f getProjectionMatrix() { return projection; }
    public Frustum getFrustum() { return frustum; }
    public SubmitNodeCollector submissions() { return submissions; }
    public CameraRenderState cameraState() { return cameraState; }
}
