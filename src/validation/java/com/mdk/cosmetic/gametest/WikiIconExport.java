package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorExtractCatalog;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.joml.Matrix4f;
import org.slf4j.LoggerFactory;

/** Captures the actual inventory renderer and block models into transparent PNGs for the wiki. */
@EventBusSubscriber(modid = "mdkcosmetic_validation", value = Dist.CLIENT)
public final class WikiIconExport {
    private static final int EDGE = 96;
    private static final int GUI_SCALE = 4;
    private static boolean exported;

    @SubscribeEvent
    public static void export(RenderFrameEvent.Post event) {
        String path = System.getProperty("mdkcosmetic.wikiIconDirectory");
        if (exported || path == null) return;
        Minecraft client = Minecraft.getInstance();
        if (!client.isGameLoadFinished() || client.getOverlay() != null) return;
        exported = true;
        try {
            writeIcons(client, Path.of(path));
        } catch (IOException error) {
            throw new IllegalStateException("Cannot export wiki icons", error);
        }
        client.stop();
    }

    private static void writeIcons(Minecraft client, Path destination) throws IOException {
        var bufferSource = client.renderBuffers().bufferSource();
        var target = new TextureTarget(EDGE, EDGE, true, Minecraft.ON_OSX);
        target.setClearColor(0, 0, 0, 0);
        var view = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        view.pushMatrix().identity().translate(0, 0, -11_000);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, EDGE, EDGE, 0, 1000, 21000), VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        var graphics = new GuiGraphics(client, bufferSource);
        var missing = new ArrayList<ResourceLocation>();
        int written = 0;
        try {
            for (var item : BuiltInRegistries.ITEM) {
                if (item == Items.AIR) continue;
                var id = BuiltInRegistries.ITEM.getKey(item);
                ItemStack stack = item.getDefaultInstance();
                if (capture(target, graphics, destination, id, () -> renderItem(graphics, stack))) written++;
                else missing.add(id);
            }
            for (var block : BuiltInRegistries.BLOCK) {
                var id = BuiltInRegistries.BLOCK.getKey(block);
                if (BuiltInRegistries.ITEM.containsKey(id)) continue;
                boolean modBlock = id.getNamespace().equals("mdkcosmetic");
                if (!modBlock && !id.getNamespace().equals("minecraft")) continue;
                var item = block.asItem();
                // Structure palettes also contain wall-mounted variants and decorations without their own inventory item.
                if (!modBlock && item == Items.AIR && block.defaultBlockState().getRenderShape()
                        != net.minecraft.world.level.block.RenderShape.MODEL) continue;
                boolean visible = item != Items.AIR
                        ? capture(target, graphics, destination, id, () -> renderItem(graphics, item.getDefaultInstance()))
                        : capture(target, graphics, destination, id, () -> renderBlock(client, graphics, block instanceof CropBlock crop
                                ? crop.getStateForAge(crop.getMaxAge()) : block.defaultBlockState()));
                if (visible) written++;
                else missing.add(id);
            }
            for (var id : BuiltInRegistries.POTION.keySet()) {
                var holder = BuiltInRegistries.POTION.getHolder(id).orElseThrow();
                var stack = PotionContents.createItemStack(Items.POTION, holder);
                var imageId = ResourceLocation.fromNamespaceAndPath("minecraft", "potion/" + id.getNamespace() + "/" + id.getPath());
                if (capture(target, graphics, destination, imageId, () -> renderItem(graphics, stack))) written++;
                else missing.add(imageId);
            }
            for (var blend : CollectorExtractCatalog.BLENDS) {
                var imageId = ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "potion/" + blend.liquid().id());
                if (capture(target, graphics, destination, imageId, () -> renderItem(graphics, blend.potion()))) written++;
                else missing.add(imageId);
            }
        } finally {
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            target.destroyBuffers();
            client.getMainRenderTarget().bindWrite(true);
        }
        LoggerFactory.getLogger(WikiIconExport.class).info("MDK_WIKI_ICONS_OK {} rendered; invisible: {}", written, missing);
    }

    private static boolean capture(RenderTarget target, GuiGraphics graphics, Path destination, ResourceLocation id,
                                   Runnable render) throws IOException {
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        Lighting.setupFor3DItems();
        render.run();
        graphics.flush();
        try (var image = new NativeImage(EDGE, EDGE, false)) {
            RenderSystem.bindTexture(target.getColorTextureId());
            image.downloadTexture(0, false);
            image.flipY();
            for (int y = 0; y < EDGE; y++) {
                for (int x = 0; x < EDGE; x++) {
                    if ((image.getPixelRGBA(x, y) >>> 24) == 0) continue;
                    Path path = destination.resolve(id.getNamespace()).resolve(id.getPath() + ".png");
                    Files.createDirectories(path.getParent());
                    image.writeToFile(path);
                    return true;
                }
            }
        }
        return false;
    }

    private static void renderItem(GuiGraphics graphics, ItemStack stack) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate((EDGE - 16 * GUI_SCALE) / 2f, (EDGE - 16 * GUI_SCALE) / 2f, 0);
        pose.scale(GUI_SCALE, GUI_SCALE, 1);
        graphics.renderFakeItem(stack, 0, 0);
        pose.popPose();
    }

    private static void renderBlock(Minecraft client, GuiGraphics graphics, BlockState state) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(EDGE / 2f, EDGE / 2f, 150);
        pose.scale(48, -48, 48);
        pose.mulPose(Axis.XP.rotationDegrees(30));
        pose.mulPose(Axis.YP.rotationDegrees(225));
        pose.translate(-0.5, -0.5, -0.5);
        client.getBlockRenderer().renderSingleBlock(state, pose, graphics.bufferSource(),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
