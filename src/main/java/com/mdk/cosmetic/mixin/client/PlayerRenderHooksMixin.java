package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
public abstract class PlayerRenderHooksMixin {
    private static final String RENDER = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FF"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Inject(method = RENDER, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/entity/player/PlayerRenderer;setModelProperties(Lnet/minecraft/client/player/AbstractClientPlayer;)V",
            shift = At.Shift.AFTER))
    private void mdk$beginPlayer(AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, CallbackInfo ci) {
        Events.dispatch(new ClientEvents.RenderPlayerEvent.Pre(player, (PlayerRenderer) (Object) this));
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void mdk$endPlayer(AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, CallbackInfo ci) {
        Events.dispatch(new ClientEvents.RenderPlayerEvent.Post(player, (PlayerRenderer) (Object) this));
    }
}

