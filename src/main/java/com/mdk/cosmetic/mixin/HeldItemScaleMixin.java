package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.HeldItemScale;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemStackRenderState.class)
abstract class HeldItemScaleMixin implements HeldItemScale.ResolvedItem {
    @Shadow ItemDisplayContext displayContext;
    @Shadow public abstract boolean isEmpty();
    @Shadow private ItemStackRenderState.LayerRenderState firstLayer() { throw new AssertionError(); }
    @Unique private Item mdk$fitItem;

    @Override public void mdk$fitItem(Item item) {
        mdk$fitItem = item;
    }

    @Unique private Object mdk$modelKey(HeldLayerModelAccess layer) {
        var special = layer.mdk$getSpecialRenderer();
        if (special != null) return special;
        var quads = layer.mdk$getQuads();
        return quads == null || quads.isEmpty() ? null : quads.all().getFirst();
    }

    @WrapMethod(method = "submit")
    private void mdk$fitHand(PoseStack pose, SubmitNodeCollector buffers, int light, int overlay, int outline, Operation<Void> render) {
        float factor = isEmpty() || displayContext == null ? 1
                : HeldItemScale.factor((ItemStackRenderState)(Object)this, mdk$fitItem, displayContext,
                        mdk$modelKey((HeldLayerModelAccess) firstLayer()));
        if (factor == 1) {
            render.call(pose, buffers, light, overlay, outline);
            return;
        }
        pose.pushPose();
        try {
            pose.scale(factor, factor, factor);
            render.call(pose, buffers, light, overlay, outline);
        } finally {
            pose.popPose();
        }
    }
}
