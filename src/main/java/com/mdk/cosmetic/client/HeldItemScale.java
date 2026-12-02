package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorSwordItem;
import com.mdk.cosmetic.CollectorMultitoolItem;
import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import com.mdk.cosmetic.platform.client.ClientEvents.IClientItemExtensions;
import org.joml.Vector3f;

/** Fits held mod items to the ordinary hand scale even when the inventory mesh is a custom armor render. */
public final class HeldItemScale {
    private static final Map<BakedModel, Map<Item, Bounds>> CACHE = new WeakHashMap<>();

    private HeldItemScale() {}

    public static void apply(ItemStack stack, ItemDisplayContext view, PoseStack pose, BakedModel model) {
        if (!(view.firstPerson() || view == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || view == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)) return;
        var item = stack.getItem();
        if (item instanceof CollectorSwordItem || item instanceof CollectorMultitoolItem
                || !BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(MDKCosmetic.MOD_ID)) return;
        var byItem = CACHE.computeIfAbsent(model, unused -> new IdentityHashMap<>());
        var bounds = byItem.get(item);
        if (bounds == null) {
            bounds = measure(stack, view, model);
            if (!bounds.valid()) return;
            byItem.put(item, bounds);
        }
        var authored = model.getTransforms().getTransform(view).scale;
        float span = bounds.span(authored);
        if (span < 1e-5f) return;
        // Vanilla block display contexts and generated inventory items have distinct hand scales.
        float target = item instanceof BlockItem ? (view.firstPerson() ? .40f : .375f)
                : (view.firstPerson() ? .61f : .49f);
        float factor = target / span;
        pose.scale(factor, factor, factor);
    }

    private static Bounds measure(ItemStack stack, ItemDisplayContext view, BakedModel model) {
        var bounds = new Bounds();
        var extension = IClientItemExtensions.of(stack);
        var renderer = extension == null ? null : extension.getCustomRenderer();
        if (model.isCustomRenderer() && renderer != null) {
            renderer.renderByItem(stack, view, new PoseStack(),
                    type -> new MeasuringVertices(bounds), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        } else {
            var random = RandomSource.create(42);
            for (var face : Direction.values()) {
                random.setSeed(42);
                for (var quad : model.getQuads(null, face, random)) bounds.add(quad);
            }
            random.setSeed(42);
            for (var quad : model.getQuads(null, null, random)) bounds.add(quad);
        }
        return bounds;
    }

    private static final class Bounds {
        final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY), max = new Vector3f(Float.NEGATIVE_INFINITY);
        void add(float x, float y, float z) {
            min.set(Math.min(x,min.x), Math.min(y,min.y), Math.min(z,min.z));
            max.set(Math.max(x,max.x), Math.max(y,max.y), Math.max(z,max.z));
        }
        void add(BakedQuad quad) {
            var data = quad.getVertices();
            for (int i=0; i<data.length; i+=data.length/4)
                add(Float.intBitsToFloat(data[i]), Float.intBitsToFloat(data[i+1]), Float.intBitsToFloat(data[i+2]));
        }
        boolean valid() { return Float.isFinite(min.x) && max.distanceSquared(min) > 1e-8f; }
        float span(Vector3f scale) {
            return Math.max((max.x-min.x)*Math.abs(scale.x),
                    Math.max((max.y-min.y)*Math.abs(scale.y),(max.z-min.z)*Math.abs(scale.z)));
        }
    }

    private record MeasuringVertices(Bounds bounds) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x,float y,float z) { bounds.add(x,y,z); return this; }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) { return this; }
        @Override public VertexConsumer setUv(float u,float v) { return this; }
        @Override public VertexConsumer setUv1(int u,int v) { return this; }
        @Override public VertexConsumer setUv2(int u,int v) { return this; }
        @Override public VertexConsumer setNormal(float x,float y,float z) { return this; }
    }
}
