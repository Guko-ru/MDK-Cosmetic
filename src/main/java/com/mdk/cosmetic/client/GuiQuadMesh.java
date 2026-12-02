package com.mdk.cosmetic.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix3x2f;

/** A batch of colored quads rendered with the current GUI transform and clipping. */
final class GuiQuadMesh {
    private final List<Point> points = new ArrayList<>();
    private float minX = Float.POSITIVE_INFINITY;
    private float minY = Float.POSITIVE_INFINITY;
    private float maxX = Float.NEGATIVE_INFINITY;
    private float maxY = Float.NEGATIVE_INFINITY;

    void vertex(float x, float y, int color) {
        points.add(new Point(x, y, color));
        minX = Math.min(minX, x);
        minY = Math.min(minY, y);
        maxX = Math.max(maxX, x);
        maxY = Math.max(maxY, y);
    }

    void submit(GuiGraphicsExtractor graphics) {
        if (points.isEmpty()) return;
        var pose = new Matrix3x2f(graphics.pose());
        int x = (int)Math.floor(minX);
        int y = (int)Math.floor(minY);
        var bounds = new ScreenRectangle(x, y, (int)Math.ceil(maxX) - x, (int)Math.ceil(maxY) - y)
                .transformMaxBounds(pose);
        var clip = ((com.mdk.cosmetic.mixin.client.GuiScissorStackAccessor) (Object) graphics.getScissorStack()).mdk$peek();
        if (clip != null) bounds = bounds.intersection(clip);
        if (bounds != null) graphics.getRenderState().addGuiElement(new State(pose, List.copyOf(points), clip, bounds));
    }

    private record Point(float x, float y, int color) {}

    private record State(Matrix3x2f pose, List<Point> points, ScreenRectangle scissorArea, ScreenRectangle bounds)
            implements GuiElementRenderState {
        @Override public RenderPipeline pipeline() { return RenderPipelines.GUI; }
        @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
        @Override public void buildVertices(VertexConsumer vertices) {
            for (var point : points) vertices.addVertexWith2DPose(pose, point.x, point.y).setColor(point.color);
        }
    }
}
