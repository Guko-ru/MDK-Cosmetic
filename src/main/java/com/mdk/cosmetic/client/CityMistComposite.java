package com.mdk.cosmetic.client;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import org.lwjgl.system.MemoryStack;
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
import net.neoforged.fml.ModList;
import org.joml.Matrix4f;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
/** Applies gameplay mist to the scene depth before the hand and HUD. */
final class CityMistComposite {
    private static final Matrix4f INVERSE_PROJECTION = new Matrix4f();
    private static final Identifier SHADER = Identifier.fromNamespaceAndPath("mdkcosmetic", "core/city_mist");
    private static final RenderPipeline MIST_PIPELINE = RenderPipeline.builder().withLocation(SHADER)
            .withVertexShader(SHADER).withFragmentShader(SHADER).withSampler("DepthSampler")
            .withUniform("MdkMist", UniformType.UNIFORM_BUFFER).withCull(false).withDepthWrite(false)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withBlend(BlendFunction.TRANSLUCENT)
            .withVertexFormat(DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS).build();
    private static BooleanSupplier shaderPackInUse;
    private static GpuBuffer mistParameters;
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
        var camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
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
            var device = RenderSystem.getDevice();
            var encoder = device.createCommandEncoder();
            if (mistParameters == null || mistParameters.isClosed()) {
                mistParameters = device.createBuffer(() -> "MDK mist uniforms", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 112);
            }
            try (var memory = MemoryStack.stackPush()) {
                var data = Std140Builder.onStack(memory, 112)
                        .putMat4f(INVERSE_PROJECTION.set(com.mdk.cosmetic.client.WorldProjection.current(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera(),net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false))).invert())
                        .putVec4(start, end, voidSky ? 1f : 0f, day)
                        .putVec4(red, green, blue, amount)
                        .putVec4(-camera.leftVector().y(), camera.upVector().y(), -camera.forwardVector().y(), 0f)
                        .get();
                encoder.writeToBuffer(mistParameters.slice(), data);
            }
            try (var pass = encoder.createRenderPass(() -> "MDK mist", color, OptionalInt.empty())) {
                pass.setPipeline(MIST_PIPELINE);
                pass.bindTexture("DepthSampler", depth, RenderSystem.getSamplerCache().getClampToEdge(com.mojang.blaze3d.textures.FilterMode.NEAREST));
                pass.setUniform("MdkMist", mistParameters);
                pass.setVertexBuffer(0, vertexBuffer);
                pass.setIndexBuffer(indexBuffer, indices.type());
                pass.drawIndexed(0, 0, indexCount, 1);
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
