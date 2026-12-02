package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.ARGB;

/** Records already-transformed procedural vertices for the deferred feature renderer. */
public final class DeferredGeometry implements AutoCloseable {
    public static net.minecraft.client.renderer.SubmitNodeCollector worldQueue() {
        var renderer = net.minecraft.client.Minecraft.getInstance().levelRenderer;
        return ((com.mdk.cosmetic.mixin.client.LevelSubmitNodesAccess) renderer).mdk$submitNodes();
    }

    private final SubmitNodeCollector queue;
    private final Map<RenderType, Vertices> layers = new LinkedHashMap<>();
    private record FoilDraw(RenderType layer, Vertices vertices) {}
    private final java.util.List<FoilDraw> foil = new java.util.ArrayList<>();

    public DeferredGeometry(SubmitNodeCollector queue) {
        this.queue = queue;
    }

    public SubmitNodeCollector queue() {
        return queue;
    }

    public VertexConsumer getBuffer(RenderType layer) {
        return layers.computeIfAbsent(layer, ignored -> new Vertices());
    }

    public VertexConsumer foil(RenderType layer, boolean glint) {
        if (!glint) return getBuffer(layer);
        var vertices = new Vertices();
        foil.add(new FoilDraw(layer, vertices));
        return vertices;
    }

    public void flush(RenderType layer) {
        var vertices = layers.remove(layer);
        if (vertices != null && !vertices.data.isEmpty()) {
            queue.submitCustomGeometry(new PoseStack(), layer, (pose, target) -> vertices.writeTo(target));
        }
    }

    @Override public void close() {
        var identity = new PoseStack();
        layers.forEach((layer, vertices) -> {
            if (!vertices.data.isEmpty()) {
                queue.submitCustomGeometry(identity, layer, (pose, target) -> vertices.writeTo(target));
            }
        });
        for (var draw : foil) {
            if (draw.vertices.data.isEmpty()) continue;
            queue.submitCustomGeometry(identity, draw.layer, (pose, target) -> draw.vertices.writeTo(target));
        }
    }

    public static void submit(OrderedSubmitNodeCollector queue, RenderType layer, Consumer<VertexConsumer> draw) {
        var vertices = new Vertices();
        draw.accept(vertices);
        if (!vertices.data.isEmpty()) {
            queue.submitCustomGeometry(new PoseStack(), layer, (pose, target) -> vertices.writeTo(target));
        }
    }

    private static final class Vertices implements VertexConsumer {
        private static final int STRIDE = 15;
        private static final int COLOR = 1;
        private static final int TEXTURE = 2;
        private static final int OVERLAY = 4;
        private static final int LIGHT = 8;
        private static final int NORMAL = 16;
        private static final int LINE_WIDTH = 32;
        private static final int SECONDARY_UV = 64;

        private final IntArrayList data = new IntArrayList(STRIDE * 24);
        private int start;

        @Override public VertexConsumer addVertex(float x, float y, float z) {
            start = data.size();
            data.add(Float.floatToRawIntBits(x));
            data.add(Float.floatToRawIntBits(y));
            data.add(Float.floatToRawIntBits(z));
            data.size(start + STRIDE);
            return this;
        }

        @Override public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return setColor(ARGB.color(alpha, red, green, blue));
        }

        @Override public VertexConsumer setColor(int color) {
            data.set(start + 3, color);
            mark(COLOR);
            return this;
        }

        @Override public VertexConsumer setUv(float u, float v) {
            data.set(start + 4, Float.floatToRawIntBits(u));
            data.set(start + 5, Float.floatToRawIntBits(v));
            mark(TEXTURE);
            return this;
        }

        @Override public VertexConsumer setUv1(int u, int v) {
            data.set(start + 6, u | v << 16);
            mark(OVERLAY);
            return this;
        }

        @Override public VertexConsumer setUv2(int u, int v) {
            data.set(start + 7, u | v << 16);
            mark(LIGHT);
            return this;
        }

        @Override public VertexConsumer setNormal(float x, float y, float z) {
            data.set(start + 8, Float.floatToRawIntBits(x));
            data.set(start + 9, Float.floatToRawIntBits(y));
            data.set(start + 10, Float.floatToRawIntBits(z));
            mark(NORMAL);
            return this;
        }

        @Override public VertexConsumer setLineWidth(float width) {
            data.set(start + 12, Float.floatToRawIntBits(width));
            mark(LINE_WIDTH);
            return this;
        }

        @Override public VertexConsumer setUv3(float u, float v) {
            data.set(start + 13, Float.floatToRawIntBits(u));
            data.set(start + 14, Float.floatToRawIntBits(v));
            mark(SECONDARY_UV);
            return this;
        }

        private void mark(int flag) {
            data.set(start + 11, data.getInt(start + 11) | flag);
        }

        private float coordinate(int index) {
            return Float.intBitsToFloat(data.getInt(index));
        }

        private void writeTo(VertexConsumer target) {
            for (int i = 0; i < data.size(); i += STRIDE) {
                target.addVertex(coordinate(i), coordinate(i + 1), coordinate(i + 2));
                int flags = data.getInt(i + 11);
                if ((flags & COLOR) != 0) target.setColor(data.getInt(i + 3));
                if ((flags & TEXTURE) != 0) target.setUv(coordinate(i + 4), coordinate(i + 5));
                if ((flags & SECONDARY_UV) != 0) target.setUv3(coordinate(i + 13), coordinate(i + 14));
                if ((flags & OVERLAY) != 0) target.setOverlay(data.getInt(i + 6));
                if ((flags & LIGHT) != 0) target.setLight(data.getInt(i + 7));
                if ((flags & LINE_WIDTH) != 0) target.setLineWidth(coordinate(i + 12));
                if ((flags & NORMAL) != 0) target.setNormal(coordinate(i + 8), coordinate(i + 9), coordinate(i + 10));
            }
        }
    }
}
