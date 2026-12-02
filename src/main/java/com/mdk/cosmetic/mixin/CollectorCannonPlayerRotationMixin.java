package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.CollectorCannonPlayerAnimation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(PlayerRenderer.class)
abstract class CollectorCannonPlayerRotationMixin {
    @WrapMethod(method="setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V")
    private void collectorGunFacing(AbstractClientPlayer player,PoseStack pose,float age,float bodyYaw,float partial,float scale,Operation<Void> original){
        var facing=CollectorCannonPlayerAnimation.yaw(player);original.call(player,pose,age,facing==null?bodyYaw:facing,partial,scale);
    }
}
