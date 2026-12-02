package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorShip;
import com.mdk.cosmetic.CollectorShipMovementAccess;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class CollectorShipFloatingMixin implements CollectorShipMovementAccess {
    @Shadow private net.minecraft.world.phys.Vec3 awaitingPositionFromClient;
    @Shadow private boolean clientIsFloating;
    @Shadow private int aboveGroundTickCount;
    @Override public boolean collectorShipWaitingForTeleport(){return awaitingPositionFromClient!=null;}
    @Override public void collectorShipSupported(){clientIsFloating=false;aboveGroundTickCount=0;}
    @Shadow public net.minecraft.server.level.ServerPlayer player;
    @Inject(method="handleMovePlayer",at=@At("HEAD"))
    private void collectorWorldMovement(net.minecraft.network.protocol.game.ServerboundMovePlayerPacket packet,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo info){CollectorShip.worldMovement(player);}
    @Inject(method="teleport(Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;)V",at=@At("RETURN"))
    private void collectorTeleportFrame(net.minecraft.world.entity.PositionMoveRotation destination,
            java.util.Set<net.minecraft.world.entity.Relative> relatives,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo info){CollectorShip.teleported(player);}
    @Inject(method="noBlocksAround",at=@At("HEAD"),cancellable=true)
    private void collectorDeckSupport(Entity actor,CallbackInfoReturnable<Boolean> answer){
        if(CollectorShip.supported(actor))answer.setReturnValue(false);
    }
}
