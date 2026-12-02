package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.CollectorShipPlayerAnimation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;

/** Looking over a shoulder does not turn the pilot's body and hands away from the wheel. */
@Mixin(PlayerRenderer.class)
abstract class CollectorShipPilotRotationMixin {
    @WrapMethod(method="setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V")
    private void collectorFaceHelm(AbstractClientPlayer player,PoseStack pose,float age,float bodyYaw,float partial,float scale,Operation<Void> original){
        var fixed=CollectorShipPlayerAnimation.bodyYaw(player);
        original.call(player,pose,age,fixed==null ? bodyYaw : fixed,partial,scale);
    }
}
