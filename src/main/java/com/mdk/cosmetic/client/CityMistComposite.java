package com.mdk.cosmetic.client;

import com.mdk.cosmetic.platform.client.ClientEvents.RenderLevelStageEvent;
import com.mojang.blaze3d.buffers.BufferType;
import com.mojang.blaze3d.buffers.BufferUsage;
import com.mojang.blaze3d.buffers.GpuBuffer;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Projects the gameplay fog over the world depth when a shader pack supplies its own atmospheric fog. */
final class CityMistComposite {
    private static final Matrix4f INVERSE_PROJECTION = new Matrix4f();
    private static final ResourceLocation SHADER = ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "core/city_mist");
    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "pipeline/city_mist"))
            .withVertexShader(SHADER).withFragmentShader(SHADER)
            .withSampler("DepthSampler")
            .withUniform("InverseProjection", UniformType.MATRIX4X4)
            .withUniform("MistRange", UniformType.VEC2)
            .withUniform("MistColor", UniformType.VEC4)
            .withUniform("WorldUp", UniformType.VEC3)
            .withUniform("SkyLight", UniformType.VEC2)
            .withBlend(BlendFunction.TRANSLUCENT).withDepthWrite(false).withCull(false)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withVertexFormat(DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS).build();
    private static BooleanSupplier shaderPackInUse;
    private static GpuBuffer fullscreen;

    private CityMistComposite() {}

    static void render(RenderLevelStageEvent event, float amount, float near, float far,
                       float red, float green, float blue, boolean voidSky) {
        if (amount <= 0 || !irisShadersActive()) return;
        var mc = Minecraft.getInstance();
        var target = mc.getMainRenderTarget();
        var color = target.getColorTexture();
        var depth = target.getDepthTexture();
        if (color == null || depth == null) return;
        if (fullscreen == null || fullscreen.isClosed()) {
            var vertices = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            vertices.addVertex(-1, -1, 0);
            vertices.addVertex(1, -1, 0);
            vertices.addVertex(1, 1, 0);
            vertices.addVertex(-1, 1, 0);
            try (var mesh = vertices.buildOrThrow()) {
                fullscreen = RenderSystem.getDevice().createBuffer(() -> "MDK mist quad", BufferType.VERTICES,
                        BufferUsage.STATIC_WRITE, mesh.vertexBuffer());
            }
        }

        float distance = Math.max(24, mc.options.getEffectiveRenderDistance() * 16);
        float end = Mth.lerp(amount, distance, Math.min(distance, far));
        float start = Math.min(end - .25f, Mth.lerp(amount, distance * .70f, near));
        float day = mc.level == null ? 1f : Mth.clamp(mc.level.getSkyDarken(1f), 0f, 1f);
        var camera = event.getCamera();
        var indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(color, OptionalInt.empty())) {
            pass.setPipeline(PIPELINE);
            pass.bindSampler("DepthSampler", depth);
            pass.setUniform("InverseProjection", INVERSE_PROJECTION.set(event.getProjectionMatrix()).invert());
            pass.setUniform("MistRange", start, end);
            pass.setUniform("MistColor", red, green, blue, amount);
            pass.setUniform("WorldUp", -camera.getLeftVector().y(), camera.getUpVector().y(), -camera.getLookVector().y());
            pass.setUniform("SkyLight", voidSky ? 1f : 0f, day);
            pass.setVertexBuffer(0, fullscreen);
            pass.setIndexBuffer(indices.getBuffer(6), indices.type());
            pass.drawIndexed(0, 6);
        }
    }

    private static boolean irisShadersActive() {
        if (shaderPackInUse == null) shaderPackInUse = bindIris();
        return shaderPackInUse.getAsBoolean();
    }

    private static BooleanSupplier bindIris() {
        if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("iris")) return () -> false;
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
