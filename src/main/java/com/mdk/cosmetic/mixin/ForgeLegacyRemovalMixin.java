package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mdk.cosmetic.platform.ForgeLegacyRemoval;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelChunk.class)
public abstract class ForgeLegacyRemovalMixin {
    @Shadow @Final private Level level;

    @WrapOperation(method = "setBlockState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState mdk$removal(LevelChunkSection section, int x, int y, int z, BlockState replacement,
                                  Operation<BlockState> original, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) int flags) {
        BlockState previous = original.call(section, x, y, z, replacement);
        if (!previous.is(replacement.getBlock()) && previous.getBlock() instanceof ForgeLegacyRemoval block) {
            block.mdk$onRemoval(previous, level, pos, replacement, (flags & 64) != 0);
        }
        return previous;
    }
}
