package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorMonitorBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One continuous, world-facing canvas across the entire linked visible rectangle. */
public final class CollectorMonitorRenderer implements BlockEntityRenderer<CollectorMonitorBlockEntity> {
    static final int PIXELS_PER_BLOCK = 128;
    private static final int EDGE = 3;
    static final int PADDING = 9;
    private static final int DEFAULT_ACCENT = 0xAC79E9;
    private static final int BACKGROUND = 0x080A10;
    private final Map<CollectorMonitorBlockEntity, CachedPage> pages = new WeakHashMap<>();

    private record CachedPage(CompoundTag frame, int width, int height, net.minecraft.locale.Language language, CollectorMonitorTextLayout.Page page) {}

    public CollectorMonitorRenderer(BlockEntityRendererProvider.Context context) {}

    public AABB getRenderBoundingBox(CollectorMonitorBlockEntity monitor) {
        var layout = monitor.renderLayout();
        if (layout == null) return new AABB(monitor.getBlockPos());
        return new AABB(layout.anchor()).minmax(new AABB(layout.tile(layout.width()-1,layout.height()-1))).inflate(.1);
    }

    @Override public boolean shouldRender(CollectorMonitorBlockEntity monitor, Vec3 camera) {
        var layout = monitor.renderLayout();
        if (layout == null) return false;
        Vec3 center = getRenderBoundingBox(monitor).getCenter();
        var facing = layout.facing();
        return center.distanceToSqr(camera) < (double)getViewDistance() * getViewDistance()
                && (camera.x - center.x) * facing.getStepX() + (camera.z - center.z) * facing.getStepZ() > .46;
    }

    @Override public int getViewDistance() { return 64; }

    @Override public void render(CollectorMonitorBlockEntity monitor, float partialTick, PoseStack pose,
            MultiBufferSource buffers,int packedLight,int packedOverlay, net.minecraft.world.phys.Vec3 camera) {
        var layout = monitor.renderLayout();
        if (layout == null) return;
        var side = layout.facing();
        int width = layout.width() * PIXELS_PER_BLOCK;
        int height = layout.height() * PIXELS_PER_BLOCK;
        float pixel = 1F / PIXELS_PER_BLOCK;
        pose.pushPose();
        pose.translate(.5 + side.getStepX() * .504,layout.height(),.5 + side.getStepZ() * .504);
        pose.mulPose(Axis.YP.rotationDegrees(-side.toYRot()));
        pose.translate(-.5,0,0);
        pose.scale(pixel,-pixel,pixel);
        renderCanvas(monitor,pose,buffers,width,height);
        pose.popPose();
    }

    private void renderCanvas(CollectorMonitorBlockEntity monitor,PoseStack pose,MultiBufferSource buffers,
            int width,int height) {
        var frame = monitor.frame();
        int accent = (frame.get("Accent") instanceof net.minecraft.nbt.NumericTag) ? frame.getIntOr("Accent", 0) & 0xFFFFFF : DEFAULT_ACCENT;
        var sheet = buffers.getBuffer(CollectorMachineRenderTypes.SURFACE);
        rectangle(pose,sheet,EDGE,EDGE,width-EDGE,height-EDGE,0,BACKGROUND);
        Font font = Minecraft.getInstance().font;
        CachedPage cached = pages.get(monitor);
        var language=net.minecraft.locale.Language.getInstance();
        if (cached == null || cached.frame() != frame || cached.width() != width || cached.height() != height || cached.language()!=language) {
            var page = CollectorMonitorTextLayout.layout(font,frame,PADDING,PADDING,
                    width-2*PADDING,height-2*PADDING,1F);
            cached = new CachedPage(frame,width,height,language,page);
            pages.put(monitor,cached);
        }
        var page = cached.page();
        if (page.parts().isEmpty() && page.surfaces().isEmpty()) return;
        rectangle(pose,sheet,EDGE,EDGE,width-EDGE,EDGE+1,.15F,0x262233);
        rectangle(pose,sheet,EDGE,EDGE,EDGE+Math.min(22,width/5),EDGE+1,.22F,accent);
        for (var surface : page.surfaces()) {
            rectangle(pose,sheet,surface.left(),surface.top(),surface.right(),surface.bottom(),.35F,surface.color());
        }
        for (var part : page.parts()) {
            if (part.icon().isEmpty()) {
                drawText(pose,buffers,font,part.text(),part.x(),part.y(),part.scale(),part.color());
            } else {
                float size = part.scale() * 16F;
                drawIcon(monitor,pose,buffers,part.icon(),part.x()+size*.5F,part.y()+size*.5F,size);
            }
        }
    }

    private static void drawText(PoseStack pose,MultiBufferSource buffers,Font font,FormattedCharSequence text,float x,float y,
            float scale,int color) {
        pose.pushPose();
        pose.translate(x,y,.7);
        pose.scale(scale,scale,1F);
        font.drawInBatch(text,0,0,0xFF000000 | color,false,pose.last().pose(),buffers,
                Font.DisplayMode.NORMAL,0,LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static void drawIcon(CollectorMonitorBlockEntity monitor,PoseStack pose,MultiBufferSource buffers,
            ItemStack item,float x,float y,float size) {
        pose.pushPose();
        pose.translate(x,y,1.15);
        pose.scale(size*.92F,-size*.92F,.5F);
        Minecraft.getInstance().getItemRenderer().renderStatic(item,ItemDisplayContext.GUI,LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,pose,buffers,monitor.getLevel(),0);
        pose.popPose();
    }

    private static void rectangle(PoseStack pose,com.mojang.blaze3d.vertex.VertexConsumer sheet,
            double x,double y,double X,double Y,double z,int color) {
        CollectorMachineMesh.quad(pose,sheet,new double[][]{{x,y,z},{x,Y,z},{X,Y,z},{X,y,z}},
                new int[]{color,color,color,color},1);
    }
}
