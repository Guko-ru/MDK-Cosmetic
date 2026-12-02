package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.RenderLevelStageEvent;
import com.mdk.cosmetic.client.RenderLevelStageEvent.Stage;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.common.MinecraftForge;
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

    @Inject(method="renderLevel", at=@At("HEAD"))
    private void mdk$begin(GraphicsResourceAllocator buffers, DeltaTracker time, boolean outline, Camera camera,
                           GameRenderer renderer, LightTexture light, Matrix4f view, Matrix4f projection, CallbackInfo info) {
        mdk$camera = camera;
        mdk$view = view;
        mdk$projection = projection;
        mdk$partialTick = time.getGameTimeDeltaPartialTick(false);
    }

    @Inject(method="renderEntities", at=@At("RETURN"))
    private void mdk$entities(CallbackInfo info) { mdk$stage(Stage.AFTER_ENTITIES); }

    @Inject(method="renderBlockEntities", at=@At("RETURN"))
    private void mdk$blocks(CallbackInfoReturnable<Boolean> result) { mdk$stage(Stage.AFTER_BLOCK_ENTITIES); }

    @Inject(method="renderSectionLayer", at=@At("RETURN"))
    private void mdk$translucency(RenderType layer, double x, double y, double z, Matrix4f view, Matrix4f projection, CallbackInfo info) {
        if (layer == RenderType.translucent()) mdk$stage(Stage.AFTER_TRANSLUCENT_BLOCKS);
    }

    @Inject(method="renderLevel", at=@At("RETURN"))
    private void mdk$end(CallbackInfo info) {
        mdk$stage(Stage.AFTER_LEVEL);
        mdk$camera = null;
        mdk$view = null;
        mdk$projection = null;
    }

    @Unique private void mdk$stage(Stage stage) {
        if (mdk$camera == null) return;
        LevelRenderer renderer = (LevelRenderer) (Object) this;
        MinecraftForge.EVENT_BUS.post(new RenderLevelStageEvent(stage, mdk$camera, mdk$partialTick,
                mdk$view, mdk$projection, renderer.getFrustum()));
    }
}
