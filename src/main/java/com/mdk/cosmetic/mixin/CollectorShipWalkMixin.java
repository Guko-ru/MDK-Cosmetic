package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorShipRenderer;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class CollectorShipWalkMixin {
    @Inject(method="tick",at=@At("HEAD"))
    private void collectorPhysicsTick(CallbackInfo info){CollectorShipRenderer.beginPlayerTick();}
    @Inject(method="tick",at=@At("TAIL"))
    private void collectorPhysicsEnd(CallbackInfo info){CollectorShipRenderer.endPlayerTick();}
    @Redirect(method="sendPosition",at=@At(value="INVOKE",target="Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void collectorDeckMovement(ClientPacketListener connection,Packet<?> packet){
        var self=(LocalPlayer)(Object)this;
        if(packet instanceof ServerboundMovePlayerPacket){
            CollectorShipRenderer.endPlayerTick();
            if(CollectorShipRenderer.stamp(self)!=null)return;
        }
        connection.send(packet);
    }
    @Inject(method="sendPosition",at=@At("TAIL"))
    private void collectorLocalMovement(CallbackInfo info){CollectorShipRenderer.sendPlayerMovement();}
}
