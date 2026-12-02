package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorHelperEntities;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class PhantomSpectateInteractionMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = {"handleUseItem", "handleUseItemOn", "handleInteract", "handleAttack", "handlePlayerAction"},
            at = @At(value = "INVOKE", shift = At.Shift.AFTER,
                    target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"),
            cancellable = true)
    private void mdkcosmetic$blockSpectralInteractions(CallbackInfo callback) {
        if (CollectorHelperEntities.phantomSpectating(player)) callback.cancel();
    }
}
