package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mdk.cosmetic.platform.LegacyBlockRemoval;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelChunk.class)
public abstract class LegacyBlockRemovalMixin {
    @WrapOperation(method = "setBlockState",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;hasBlockEntity()Z", ordinal = 0))
    private boolean mdk$removeUsingCurrentBlockEntity(BlockState previous, Operation<Boolean> original,
            @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true, ordinal = 0) BlockState replacement,
            @Local(argsOnly = true, ordinal = 0) int flags) {
        if ((flags & Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS) == 0 && previous.getBlock() instanceof LegacyBlockRemoval handler) {
            handler.mdk$onBlockRemoved(previous, ((LevelChunk) (Object) this).getLevel(), pos, replacement,
                    (flags & Block.UPDATE_MOVE_BY_PISTON) != 0);
        }
        return original.call(previous);
    }
}
