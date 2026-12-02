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
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;
import org.joml.Matrix4f;

/** Applies gameplay mist to the scene depth before the hand and HUD. */
final class CityMistComposite {
    private static final Matrix4f INVERSE_PROJECTION = new Matrix4f();
    private static final ResourceLocation SHADER = ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "core/city_mist");
    private static final RenderPipeline MIST_PIPELINE = RenderPipeline.builder().withLocation(SHADER)
            .withVertexShader(SHADER).withFragmentShader(SHADER).withSampler("DepthSampler")
            .withUniform("InverseProjection", UniformType.MATRIX4X4).withUniform("MistRange", UniformType.VEC2)
            .withUniform("MistColor", UniformType.VEC4).withUniform("WorldUp", UniformType.VEC3)
            .withUniform("SkyLight", UniformType.VEC2).withCull(false).withDepthWrite(false)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withBlend(BlendFunction.TRANSLUCENT)
            .withVertexFormat(DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS).build();
    private static BooleanSupplier shaderPackInUse;
    private CityMistComposite() {}

    static void render(RenderLevelStageEvent event, float amount, float near, float far,
                       float red, float green, float blue, boolean voidSky) {
        if (amount <= 0 || !irisShadersActive()) return;
        var minecraft = Minecraft.getInstance();
        var main = minecraft.getMainRenderTarget();
        var color = main.getColorTexture();
        var depth = main.getDepthTexture();
        if (color == null || depth == null) return;

        float distance = Math.max(24, minecraft.options.getEffectiveRenderDistance() * 16);
        float end = Mth.lerp(amount, distance, Math.min(distance, far));
        float start = Math.min(end - .25f, Mth.lerp(amount, distance * .70f, near));
        float day = minecraft.level == null ? 1f : Mth.clamp(minecraft.level.getSkyDarken(1f), 0f, 1f);
        var camera = event.getCamera();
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
            try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(color, OptionalInt.empty())) {
                pass.setPipeline(MIST_PIPELINE);
                pass.bindSampler("DepthSampler", depth);
                pass.setUniform("InverseProjection", INVERSE_PROJECTION.set(event.getProjectionMatrix()).invert());
                pass.setUniform("MistRange", start, end);
                pass.setUniform("MistColor", red, green, blue, amount);
                pass.setUniform("WorldUp", -camera.getLeftVector().y(), camera.getUpVector().y(), -camera.getLookVector().y());
                pass.setUniform("SkyLight", voidSky ? 1f : 0f, day);
                pass.setVertexBuffer(0, vertexBuffer);
                pass.setIndexBuffer(indexBuffer, indices.type());
                pass.drawIndexed(0, indexCount);
            }
        }
    }

    private static boolean irisShadersActive() {

        if (shaderPackInUse == null) shaderPackInUse = bindIris();

        return shaderPackInUse.getAsBoolean();

    }



    private static BooleanSupplier bindIris() {

        if (!ModList.get().isLoaded("iris")) return () -> false;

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

