package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.Events;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public abstract class PlacedBlockMixin {
    @Inject(method = "placeBlock", at = @At("HEAD"), cancellable = true)
    private void mdk$place(BlockPlaceContext context, BlockState state, CallbackInfoReturnable<Boolean> callback) {
        var level = context.getLevel();
        if (!level.isClientSide() && Events.dispatch(
                new Events.BlockEvent.EntityPlaceEvent(level, context.getClickedPos())).isCanceled()) {
            callback.setReturnValue(false);
        }
    }
}
