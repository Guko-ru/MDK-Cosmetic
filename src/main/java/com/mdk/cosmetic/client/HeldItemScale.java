package com.mdk.cosmetic.client;
import com.mdk.cosmetic.CollectorMultitoolItem;
import com.mdk.cosmetic.CollectorSwordItem;
import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.List;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.joml.Vector3f;
/** Measures the resolved hand mesh, including special equipment renders and selected skins. */
public final class HeldItemScale {
    private static final Map<Item, Map<ItemDisplayContext, Float>> CACHE = new IdentityHashMap<>();
    private static boolean measuring;
    private HeldItemScale() {}
    /** Set by the item resolver each time it populates a reusable render state. */
    public interface ResolvedItem {
        void mdk$fitItem(net.minecraft.world.item.ItemStack stack);
    }
    public static float factor(ItemStackRenderState state, Item item, ItemDisplayContext view, Item geometry) {
        if (measuring || item == null || geometry == null || item instanceof CollectorSwordItem || item instanceof CollectorMultitoolItem
                || !BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(MDKCosmetic.MOD_ID)
                || !(view.firstPerson() || view == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || view == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)) {
            return 1;
        }
        return CACHE.computeIfAbsent(geometry, unused -> new EnumMap<>(ItemDisplayContext.class))
                .computeIfAbsent(view, unused -> measure(state, item, view));
    }
    private static float measure(ItemStackRenderState state, Item item, ItemDisplayContext view) {
        var bounds = new MeasuringVertices();
        measuring = true;
        try {
            var queue = new Measurement(bounds);
            state.submit(new PoseStack(), queue, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    EntityRenderState.NO_OUTLINE);
        } finally {
            measuring = false;
        }
        float span = bounds.span();
        if (!Float.isFinite(span) || span < 1e-5f) span = (float) state.getModelBoundingBox().getSize();
        if (!Float.isFinite(span) || span < 1e-5f) return 1;
        float target = item instanceof BlockItem ? (view.firstPerson() ? .40f : .375f)
                : (view.firstPerson() ? .61f : .49f);
        return target / span;
    }
    private static final class Measurement extends SubmitNodeStorage {
        private final MeasuringVertices vertices;
        Measurement(MeasuringVertices vertices) { this.vertices = vertices; }
        @Override public void submitItem(PoseStack pose, ItemDisplayContext display, int light, int overlay, int outline,
                int[] tints, List<BakedQuad> quads, ItemStackRenderState.FoilType foil) {
            for (var quad : quads) {
                for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
                    var at = quad.position(i);
                    vertices.addVertex(pose.last(), at.x(), at.y(), at.z());
                }
            }
        }
        @Override public void submitCustomGeometry(PoseStack pose, RenderType type,
                SubmitNodeCollector.CustomGeometryRenderer geometry) {
            geometry.render(pose.last(), vertices);
        }
    }
    private static final class MeasuringVertices implements VertexConsumer {
        private final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        private final Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        private float span() {
            return Math.max(max.x-min.x, Math.max(max.y-min.y, max.z-min.z));
        }
        @Override public VertexConsumer setLineWidth(float width) { return this; }
        @Override public VertexConsumer addVertex(float x, float y, float z) {
            min.set(Math.min(x,min.x), Math.min(y,min.y), Math.min(z,min.z));
            max.set(Math.max(x,max.x), Math.max(y,max.y), Math.max(z,max.z));
            return this;
        }
        @Override public VertexConsumer setColor(int color) { return this; }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) { return this; }
        @Override public VertexConsumer setUv(float u,float v) { return this; }
        @Override public VertexConsumer setUv1(int u,int v) { return this; }
        @Override public VertexConsumer setUv2(int u,int v) { return this; }
        @Override public VertexConsumer setNormal(float x,float y,float z) { return this; }
    }
}
