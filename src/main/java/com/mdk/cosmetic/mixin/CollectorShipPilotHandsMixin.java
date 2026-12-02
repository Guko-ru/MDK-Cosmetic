package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorShipSeat;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Steering uses hands reaching the world-space wheel, instead of the held-item swing pose. */
@Mixin(ItemInHandRenderer.class)
abstract class CollectorShipPilotHandsMixin {
    @Inject(method="renderHandsWithItems",at=@At("HEAD"),cancellable=true)
    private void collectorHandsOnHelm(float partial,PoseStack pose,MultiBufferSource.BufferSource buffers,LocalPlayer player,int light,CallbackInfo info){
        if(player.getVehicle() instanceof CollectorShipSeat||com.mdk.cosmetic.client.CollectorCannonScreen.aiming())info.cancel();
    }
}
