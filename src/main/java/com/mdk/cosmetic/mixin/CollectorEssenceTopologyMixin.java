package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorEssenceNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
abstract class CollectorEssenceTopologyMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void collectorEssenceBlockChanged(BlockPos pos, BlockState state, boolean moved,
            CallbackInfoReturnable<BlockState> result) {
        var previous = result.getReturnValue();
        if (previous != null) CollectorEssenceNetwork.blockChanged(((LevelChunk) (Object) this).getLevel(), pos, previous, state);
    }

    @Inject(method = "setBlockEntity", at = @At("RETURN"))
    private void collectorEssenceBlockEntityInstalled(BlockEntity entity, CallbackInfo callback) {
        CollectorEssenceNetwork.blockEntityChanged(((LevelChunk) (Object) this).getLevel(), entity);
    }

    @Inject(method = "removeBlockEntity", at = @At("HEAD"))
    private void collectorEssenceBlockEntityRemoved(BlockPos pos, CallbackInfo callback) {
        var chunk = (LevelChunk) (Object) this;
        CollectorEssenceNetwork.blockEntityChanged(chunk.getLevel(), chunk.getBlockEntities().get(pos));
    }
}
