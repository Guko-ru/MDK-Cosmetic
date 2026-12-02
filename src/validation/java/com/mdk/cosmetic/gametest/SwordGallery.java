package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorSwordProgress;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

/** Checks the registered item and its four real baked overrides, including both ends and moving atlas frames. */
@EventBusSubscriber(modid = "mdkcosmetic_validation", value = Dist.CLIENT)
public final class SwordGallery {
    private static final int SIZE = 640;
    private record View(String name, float yaw, float pitch, float roll) {}
    private static final View[] VIEWS = {
            new View("face", -90, 0, 0), new View("reverse", 90, 0, 0),
            new View("edge", 0, 0, 0), new View("spine", 180, 0, 0),
            new View("tip", 90, 90, 0), new View("pommel", 90, -90, 0),
            new View("oblique", -63, 11, -24)
    };
    private static final int PHASES = 5;
    private static final int[][] hashes = new int[4][PHASES];
    private static int phase;
    private static long nextFrame;

    private SwordGallery() {}

    @SubscribeEvent
    public static void export(RenderFrameEvent.Post event) throws IOException {
        String dest = System.getProperty("mdkcosmetic.swordGallery");
        var mc = Minecraft.getInstance();
        long now = System.nanoTime();
        if (dest == null || !mc.isGameLoadFinished() || mc.getOverlay() != null || now < nextFrame || phase >= PHASES) return;
        var root = Path.of(dest);
        Files.createDirectories(root);
        var target = new TextureTarget(SIZE, SIZE, true, Minecraft.ON_OSX);
        target.setClearColor(0, 0, 0, 0);
        var viewStack = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        viewStack.pushMatrix().identity().translate(0, 0, -11000);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, SIZE, SIZE, 0, 1000, 21000), VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        try {
            var graphics = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            var distinctModels = new HashSet<BakedModel>();
            for (int tier = 1; tier <= 4; tier++) {
                var sword = CollectorSwordProgress.create(tier);
                var model = mc.getItemRenderer().getModel(sword, null, null, 0);
                if (model == mc.getModelManager().getMissingModel() || !distinctModels.add(model)) {
                    throw new IllegalStateException("Unresolved sword model T" + tier);
                }
                var vertices = vertices(model, sword);
                for (var v : VIEWS) {
                    if (phase > 0 && !v.name.equals("face")) continue;
                    String name = phase == 0 ? v.name : "pulse-" + phase;
                    int hash = capture(mc, graphics, target, sword, model, vertices, v, root.resolve("T" + tier + "-" + name + ".png"));
                    if (v.name.equals("face")) hashes[tier-1][phase] = hash;
                }
                if (phase == 0) {
                    target.clear(Minecraft.ON_OSX);
                    target.bindWrite(true);
                    var pose = graphics.pose();
                    pose.pushPose();
                    pose.scale(SIZE / 16f, SIZE / 16f, 1);
                    graphics.renderFakeItem(sword, 0, 0);
                    pose.popPose();
                    graphics.flush();
                    save(target, root.resolve("T" + tier + "-inventory.png"));
                }
            }
        } finally {
            viewStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            target.destroyBuffers();
            mc.getMainRenderTarget().bindWrite(true);
        }
        phase++;
        nextFrame = System.nanoTime() + 162_000_000L;
        if (phase == PHASES) {
            var results = new StringBuilder();
            for (int i = 0; i < hashes.length; i++) {
                long frames = java.util.Arrays.stream(hashes[i]).distinct().count();
                if (frames < 2) throw new IllegalStateException("Static blade, T" + (i+1));
                results.append("T").append(i + 1).append(" · 7 angles, inventory, ").append(frames).append(" distinct atlas samples\n");
            }
            Files.writeString(root.resolve("render-check.txt"), results);
            LoggerFactory.getLogger(SwordGallery.class).info("MDK_SWORD_GALLERY_OK {}", results);
            mc.stop();
        }
    }

    private static ArrayList<Vector3f> vertices(BakedModel model, ItemStack stack) {
        var list = new ArrayList<BakedQuad>();
        var random = RandomSource.create(42);
        for (var pass : model.getRenderPasses(stack, true)) {
            list.addAll(pass.getQuads(null, null, random));
            for (var face : Direction.values()) list.addAll(pass.getQuads(null, face, random));
        }
        var vertices = new ArrayList<Vector3f>();
        for (var quad : list) {
            if (quad.getSprite().contents().name().getPath().equals("missingno")) throw new IllegalStateException("Missing blade texture");
            var data = quad.getVertices();
            int stride = data.length / 4;
            for (int offset = 0; offset < data.length; offset += stride) {
                vertices.add(new Vector3f(Float.intBitsToFloat(data[offset]), Float.intBitsToFloat(data[offset+1]),
                        Float.intBitsToFloat(data[offset+2])).sub(.5f, .5f, .5f));
            }
        }
        if (vertices.isEmpty()) throw new IllegalStateException("No baked blade surface");
        return vertices;
    }

    private static int capture(Minecraft mc, GuiGraphics graphics, TextureTarget target, ItemStack stack, BakedModel model,
                               ArrayList<Vector3f> vertices, View view, Path path) throws IOException {
        var rotation = new org.joml.Quaternionf().rotateZ((float)Math.toRadians(view.roll))
                .rotateX((float)Math.toRadians(view.pitch)).rotateY((float)Math.toRadians(view.yaw));
        var min = new Vector3f(Float.POSITIVE_INFINITY);
        var max = new Vector3f(Float.NEGATIVE_INFINITY);
        for (var point : vertices) {
            var pos = rotation.transform(new Vector3f(point));
            min.min(pos);
            max.max(pos);
        }
        float scale = (SIZE - 56) / Math.max(max.y - min.y, max.x - min.x);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        Lighting.setupFor3DItems();
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(SIZE * .5f, SIZE * .5f, 150);
        pose.scale(scale, -scale, scale);
        pose.translate(-(min.x + max.x) / 2, -(min.y + max.y) / 2, 0);
        pose.mulPose(rotation);
        mc.getItemRenderer().render(stack, ItemDisplayContext.NONE, false, pose, graphics.bufferSource(),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
        pose.popPose();
        graphics.flush();
        return save(target, path);
    }

    private static int save(TextureTarget target, Path path) throws IOException {
        try (var image = new NativeImage(SIZE, SIZE, false)) {
            RenderSystem.bindTexture(target.getColorTextureId());
            image.downloadTexture(0, false);
            image.flipY();
            int pixels = 0, hash = 1;
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    int pixel = image.getPixelRGBA(x, y);
                    if ((pixel >>> 24) != 0) pixels++;
                    hash = 31 * hash + pixel;
                }
            }
            if (pixels < 100) throw new IllegalStateException("Invisible render " + path);
            image.writeToFile(path);
            return hash;
        }
    }
}
