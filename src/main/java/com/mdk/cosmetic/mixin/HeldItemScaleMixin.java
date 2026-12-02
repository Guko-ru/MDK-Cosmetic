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
    @Unique private Item mdk$fitItem;
    @Unique private Item mdk$geometry;

    @Override public void mdk$fitItem(net.minecraft.world.item.ItemStack stack) {
        mdk$fitItem = stack.getItem();
        var skin = com.mdk.cosmetic.MysteryBlocks.skin(stack);
        mdk$geometry = skin == null ? mdk$fitItem : skin.asItem();
    }

    @WrapMethod(method = "submit")
    private void mdk$fitHand(PoseStack pose, SubmitNodeCollector queue, int light, int overlay, int outline,
            Operation<Void> render) {
        float factor = isEmpty() || displayContext == null ? 1
                : HeldItemScale.factor((ItemStackRenderState)(Object)this, mdk$fitItem, displayContext,
                        mdk$geometry);
        if (factor == 1) {
            render.call(pose, queue, light, overlay, outline);
            return;
        }
        pose.pushPose();
        try {
            pose.scale(factor, factor, factor);
            render.call(pose, queue, light, overlay, outline);
        } finally {
            pose.popPose();
        }
    }
}
