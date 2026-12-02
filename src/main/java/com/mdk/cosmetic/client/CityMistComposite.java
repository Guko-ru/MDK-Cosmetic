package com.mdk.cosmetic.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.fabricmc.loader.api.FabricLoader;
import com.mdk.cosmetic.platform.client.ClientEvents.RenderLevelStageEvent;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import net.minecraft.client.renderer.MappableRingBuffer;
import org.joml.Matrix4f;

/** Applies gameplay mist to the scene depth before the hand and HUD. */
final class CityMistComposite {
    private static final Matrix4f INVERSE_PROJECTION = new Matrix4f();
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("mdkcosmetic", "core/city_mist");
    private static final RenderPipeline MIST_PIPELINE = RenderPipeline.builder().withLocation(SHADER)
            .withVertexShader(SHADER).withFragmentShader(SHADER).withSampler("DepthSampler")
            .withUniform("MistSettings", UniformType.UNIFORM_BUFFER).withCull(false).withDepthWrite(false)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withBlend(BlendFunction.TRANSLUCENT)
            .withVertexFormat(DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS).build();
    private static MappableRingBuffer settings;
    private static BooleanSupplier shaderPackInUse;
    private CityMistComposite() {}

    static void render(RenderLevelStageEvent event, float amount, float near, float far,
                       float red, float green, float blue, boolean voidSky) {
        if (amount <= 0 || !irisShadersActive()) return;
        var minecraft = Minecraft.getInstance();
        var main = minecraft.getMainRenderTarget();
        var color = main.getColorTextureView();
        var depth = main.getDepthTextureView();
        if (color == null || depth == null) return;

        float distance = Math.max(24, minecraft.options.getEffectiveRenderDistance() * 16);
        float end = Mth.lerp(amount, distance, Math.min(distance, far));
        float start = Math.min(end - .25f, Mth.lerp(amount, distance * .70f, near));
        float day = minecraft.level == null ? 1f : Mth.clamp(minecraft.level.getSkyDarken(), 0f, 1f);
        var camera = event.getCamera();
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        if (settings == null) {
            settings = new MappableRingBuffer(() -> "MDK gameplay mist",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, 128);
        }
        try (var mapped = encoder.mapBuffer(settings.currentBuffer(), false, true)) {
            Std140Builder.intoBuffer(mapped.data())
                    .putMat4f(INVERSE_PROJECTION.set(event.getProjectionMatrix()).invert())
                    .putVec2(start, end)
                    .putVec4(red, green, blue, amount)
                    .putVec3(-camera.leftVector().y(), camera.upVector().y(), -camera.forwardVector().y())
                    .putVec2(voidSky ? 1f : 0f, day);
        }

        var vertices = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        vertices.addVertex(-1, -1, 0);
        vertices.addVertex(1, -1, 0);
        vertices.addVertex(1, 1, 0);
        vertices.addVertex(-1, 1, 0);
        try (var mesh = vertices.buildOrThrow()) {
            int indexCount = mesh.drawState().indexCount();
            var vertexBuffer = DefaultVertexFormat.POSITION.uploadImmediateVertexBuffer(mesh.vertexBuffer());
            var indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
            var indexBuffer = indices.getBuffer(indexCount);
            // Sample depth while only the color texture is attached to the pass.
            try (var pass = encoder.createRenderPass(() -> "MDK gameplay mist", color, OptionalInt.empty())) {
                pass.setPipeline(MIST_PIPELINE);
                pass.bindTexture("DepthSampler", depth, RenderSystem.getSamplerCache().getClampToEdge(com.mojang.blaze3d.textures.FilterMode.NEAREST));
                pass.setUniform("MistSettings", settings.currentBuffer());
                pass.setVertexBuffer(0, vertexBuffer);
                pass.setIndexBuffer(indexBuffer, indices.type());
                pass.drawIndexed(0, 0, indexCount, 1);
            } finally {
                settings.rotate();
            }
        }
    }

    private static boolean irisShadersActive() {

        if (shaderPackInUse == null) shaderPackInUse = bindIris();

        return shaderPackInUse.getAsBoolean();

    }



    private static BooleanSupplier bindIris() {

        if (!FabricLoader.getInstance().isModLoaded("iris")) return () -> false;

        try {

            var api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");

            Object instance = api.getMethod("getInstance").invoke(null);

            var inUse = api.getMethod("isShaderPackInUse");

            return () -> {

                try {

                    return (boolean) inUse.invoke(instance);

                } catch (ReflectiveOperationException ex) {

                    shaderPackInUse = () -> false;

                    LogUtils.getLogger().warn("Could not query shader pack status for Shard City mist", ex);

                    return false;

                }

            };

        } catch (ReflectiveOperationException | LinkageError ex) {

            LogUtils.getLogger().warn("Could not initialize Iris integration for Shard City mist", ex);

            return () -> false;

        }

    }

}

