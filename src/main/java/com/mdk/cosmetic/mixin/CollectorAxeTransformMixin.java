package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorBotany;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.component.BlockTransformers;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockTransformer.class)
abstract class CollectorAxeTransformMixin {
    @Inject(method = "transformBlock", at = @At("HEAD"), cancellable = true)
    private void mdk$nativeStrip(UseOnContext context, CallbackInfoReturnable<InteractionResult> callback) {
        var axe = context.getItemInHand().get(DataComponents.BLOCK_TRANSFORMER);
        if (axe == null || !axe.is(BlockTransformers.AXE) || axe.value() != (Object) this) return;
        var stripped = CollectorBotany.stripWood(context);
        if (stripped != InteractionResult.PASS) callback.setReturnValue(stripped);
    }
}
