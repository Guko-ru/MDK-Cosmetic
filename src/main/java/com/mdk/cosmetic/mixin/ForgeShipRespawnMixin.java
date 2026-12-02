package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorShip;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class ForgeShipRespawnMixin {
    @Inject(method = "findRespawnPositionAndUseSpawnBlock", at = @At("HEAD"), cancellable = true)
    private void mdk$shipSpawn(boolean alive, TeleportTransition.PostTeleportTransition transition,
                              CallbackInfoReturnable<TeleportTransition> callback) {
        var target = CollectorShip.boundReturn((ServerPlayer) (Object) this);
        if (target != null) callback.setReturnValue(target);
    }
}
