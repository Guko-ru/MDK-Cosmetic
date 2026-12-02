package com.mdk.cosmetic.client;

import com.mdk.cosmetic.CollectorMultitoolItem;
import com.mdk.cosmetic.CollectorSwordItem;
import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Vector3f;

/** Measures the resolved hand mesh, including special equipment renders and selected skins. */
public final class HeldItemScale {
    private static final Map<Object, Map<Item, Map<ItemDisplayContext, Float>>> CACHE = new WeakHashMap<>();
    private static boolean measuring;

    private HeldItemScale() {}

    /** Set by the item resolver each time it populates a reusable render state. */
    public interface ResolvedItem {
        void mdk$fitItem(Item item);
    }

    public static float factor(ItemStackRenderState state, Item item, ItemDisplayContext view, Object model) {
        if (measuring || item == null || model == null || item instanceof CollectorSwordItem || item instanceof CollectorMultitoolItem
                || !BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(MDKCosmetic.MOD_ID)
                || !(view.firstPerson() || view == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || view == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)) {
            return 1;
        }
        return CACHE.computeIfAbsent(model, unused -> new IdentityHashMap<>())
                .computeIfAbsent(item, unused -> new EnumMap<>(ItemDisplayContext.class))
                .computeIfAbsent(view, unused -> measure(state, item, view));
    }

    private static float measure(ItemStackRenderState state, Item item, ItemDisplayContext view) {
        var bounds = new Bounds();
        measuring = true;
        try {
            state.visitExtents(bounds::accept);
        } finally {
            measuring = false;
        }
        float span = bounds.span();
        if (!Float.isFinite(span) || span < 1e-5f) return 1;
        float target = item instanceof BlockItem ? (view.firstPerson() ? .40f : .375f)
                : (view.firstPerson() ? .61f : .49f);
        return target / span;
    }

    private static final class Bounds {
        private final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        private final Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);

        private float span() {
            return Math.max(max.x-min.x, Math.max(max.y-min.y, max.z-min.z));
        }

        void accept(org.joml.Vector3fc point) {
            float x = point.x(), y = point.y(), z = point.z();
            min.set(Math.min(x,min.x), Math.min(y,min.y), Math.min(z,min.z));
            max.set(Math.max(x,max.x), Math.max(y,max.y), Math.max(z,max.z));
        }
    }
}
