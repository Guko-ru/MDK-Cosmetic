package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.TriState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayerGameMode.class)
public abstract class ServerInteractionsMixin {
    @Shadow @Final protected ServerPlayer player;

    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void mdk$rightClick(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                BlockHitResult hit, CallbackInfoReturnable<InteractionResult> callback,
                                @Share("useBlock") LocalRef<TriState> useBlock) {
        var event = Events.dispatch(new Events.PlayerInteractEvent.RightClickBlock(player, hand, hit));
        if (event.isCanceled()) callback.setReturnValue(event.getCancellationResult());
        useBlock.set(event.getUseBlock());
    }

    @WrapOperation(method = "useItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;isSecondaryUseActive()Z"))
    private boolean mdk$blockUse(ServerPlayer player, Operation<Boolean> original,
                                 @Share("useBlock") LocalRef<TriState> useBlock) {
        return switch (useBlock.get()) {
            case DEFAULT -> original.call(player);
            case FALSE -> true;
            case TRUE -> false;
        };
    }

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"), cancellable = true)
    private void mdk$leftClick(BlockPos pos, ServerboundPlayerActionPacket.Action action, Direction face,
                               int maxHeight, int sequence, CallbackInfo callback) {
        var translated = switch (action) {
            case START_DESTROY_BLOCK -> Events.PlayerInteractEvent.LeftClickBlock.Action.START;
            case STOP_DESTROY_BLOCK -> Events.PlayerInteractEvent.LeftClickBlock.Action.STOP;
            case ABORT_DESTROY_BLOCK -> Events.PlayerInteractEvent.LeftClickBlock.Action.ABORT;
            default -> null;
        };
        if (translated != null && Events.dispatch(
                new Events.PlayerInteractEvent.LeftClickBlock(player, pos, face, translated)).isCanceled()) callback.cancel();
    }
}
