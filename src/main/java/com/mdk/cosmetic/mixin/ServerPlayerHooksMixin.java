package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.Events;
import java.util.OptionalInt;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerHooksMixin {
    @Inject(method = "openMenu", at = @At("RETURN"))
    private void mdk$open(MenuProvider menuProvider, CallbackInfoReturnable<OptionalInt> callback) {
        var player = (ServerPlayer) (Object) this;
        if (callback.getReturnValue().isPresent()) {
            Events.dispatch(new Events.PlayerContainerEvent.Open(player, player.containerMenu));
        }
    }

    @Inject(method = "doCloseContainer", at = @At("HEAD"))
    private void mdk$close(CallbackInfo callback) {
        var player = (ServerPlayer) (Object) this;
        if (player.containerMenu != player.inventoryMenu) {
            Events.dispatch(new Events.PlayerContainerEvent.Close(player, player.containerMenu));
        }
    }

    @Inject(method = "changeDimension", at = @At("HEAD"), cancellable = true)
    private void mdk$travel(DimensionTransition transition, CallbackInfoReturnable<Entity> callback) {
        var player = (ServerPlayer) (Object) this;
        if (Events.dispatch(new Events.EntityTravelToDimensionEvent(player, transition.newLevel().dimension())).isCanceled()) {
            callback.setReturnValue(null);
        }
    }

    @Inject(method = "findRespawnPositionAndUseSpawnBlock", at = @At("RETURN"), cancellable = true)
    private void mdk$respawn(boolean alive, DimensionTransition.PostDimensionTransition after,
                             CallbackInfoReturnable<DimensionTransition> callback) {
        var player = (ServerPlayer) (Object) this;
        var event = Events.dispatch(new Events.PlayerRespawnPositionEvent(player, callback.getReturnValue()));
        callback.setReturnValue(event.getDimensionTransition());
    }
}
