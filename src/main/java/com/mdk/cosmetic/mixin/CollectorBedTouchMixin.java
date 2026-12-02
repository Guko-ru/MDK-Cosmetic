package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorInteractionMotion;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractBedBlock.class)
abstract class CollectorBedTouchMixin {
    @Inject(method = "useWithoutItem", at = @At("RETURN"))
    private void mdk$touchBed(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit,
                             CallbackInfoReturnable<InteractionResult> result) {
        if (player instanceof ServerPlayer actor && result.getReturnValue().consumesAction()
                && level.getBlockState(pos).getBlock() instanceof BedBlock) CollectorInteractionMotion.confirmedBedTouch(actor);
    }
}
