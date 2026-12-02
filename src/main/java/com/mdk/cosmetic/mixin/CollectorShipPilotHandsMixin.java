package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorShipSeat;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Steering uses hands reaching the world-space wheel, instead of the held-item swing pose. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class CollectorShipPilotHandsMixin {
    @Inject(method="submitHandsWithItems",at=@At("HEAD"),cancellable=true)
    private void collectorHandsOnHelm(float partial, PoseStack pose, SubmitNodeCollector buffers,
            PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState heldItems, CallbackInfo info) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.getVehicle() instanceof CollectorShipSeat
                || com.mdk.cosmetic.client.CollectorCannonScreen.aiming()) info.cancel();
    }
}
