package com.mdk.cosmetic.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.fabricmc.loader.api.FabricLoader;
import com.mdk.cosmetic.platform.client.ClientEvents.RegisterShadersEvent;
import com.mdk.cosmetic.platform.client.ClientEvents.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Shader packs may calculate their own atmospheric fog. This adds only gameplay mist before the player's hand and HUD. */
final class CityMistComposite {
    private static final Matrix4f INVERSE_PROJECTION = new Matrix4f();
    private static ShaderInstance shader;
    private static int colorFramebuffer;
    private static int attachedColor = -1;
    private static boolean framebufferComplete;
    private static boolean loggedPass;
    private static BooleanSupplier shaderPackInUse;

    private CityMistComposite() {}

    static void register(RegisterShadersEvent event) {
        var id = ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "city_mist");
        shader = null;
        try {
            event.registerShader(id, DefaultVertexFormat.POSITION,
                    loaded -> shader = loaded);
        } catch (IOException ex) {
            LogUtils.getLogger().warn("Could not load Shard City mist shader", ex);
        }
    }

    static void render(RenderLevelStageEvent event, float amount, float near, float far,
                       float red, float green, float blue, boolean voidSky) {
        if (shader == null || amount <= 0 || !irisShadersActive()) return;
        var mc = Minecraft.getInstance();
        var main = mc.getMainRenderTarget();
        int color = main.getColorTextureId();
        int depth = main.getDepthTextureId();
        if (color < 1 || depth < 1) return;
        if (colorFramebuffer == 0) colorFramebuffer = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, colorFramebuffer);
        // Avoid sampling a depth attachment of the draw framebuffer. Some shaders also
        // replace depth with a depth-stencil format that cannot be blitted to vanilla depth.
        if (attachedColor != color) {
            attachedColor = color;
            GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, color, 0);
            framebufferComplete = GlStateManager.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
            if (!framebufferComplete) LogUtils.getLogger().warn("Could not bind the color framebuffer for Shard City mist");
        }
        if (!framebufferComplete) {
            main.bindWrite(false);
            return;
        }
        shader.setSampler("DepthSampler", depth);
        shader.safeGetUniform("InverseProjection").set(INVERSE_PROJECTION.set(event.getProjectionMatrix()).invert());
        float distance = Math.max(24, mc.options.getEffectiveRenderDistance() * 16);
        float end = Mth.lerp(amount, distance, Math.min(distance, far));
        float start = Math.min(end - .25f, Mth.lerp(amount, distance * .70f, near));
        shader.safeGetUniform("MistRange").set(start, end);
        shader.safeGetUniform("MistColor").set(red, green, blue, amount);
        var camera = event.getCamera();
        shader.safeGetUniform("WorldUp").set(-camera.getLeftVector().y(), camera.getUpVector().y(), -camera.getLookVector().y());
        float day = mc.level == null ? 1f : Mth.clamp(mc.level.getSkyDarken(1f), 0f, 1f);
        shader.safeGetUniform("SkyLight").set(voidSky ? 1f : 0f, day);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        try {
            RenderSystem.setShader(() -> shader);
            var vertices = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            vertices.addVertex(-1, -1, 0);
            vertices.addVertex(1, -1, 0);
            vertices.addVertex(1, 1, 0);
            vertices.addVertex(-1, 1, 0);
            BufferUploader.drawWithShader(vertices.buildOrThrow());
            if (!loggedPass) {
                loggedPass = true;
                LogUtils.getLogger().debug("Applied gameplay mist with Iris to color texture {} using world depth texture {}", color, depth);
            }
        } finally {
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            main.bindWrite(false);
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
