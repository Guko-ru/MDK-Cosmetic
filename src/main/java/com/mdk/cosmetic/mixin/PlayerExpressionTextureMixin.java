package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.EyeClient;
import net.minecraft.client.player.AbstractClientPlayer;
import com.mdk.cosmetic.client.EquipmentRenderData;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Swaps only the renderer's skin copy. The Mojang skin, cape, armor and hat models are untouched. */
@Mixin(AvatarRenderer.class)
public abstract class PlayerExpressionTextureMixin {
    @Inject(method="getTextureLocation(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)Lnet/minecraft/resources/ResourceLocation;",at=@At("RETURN"),cancellable=true)
    private void mdk$eyes(AvatarRenderState state, CallbackInfoReturnable<ResourceLocation> result) {
        if (EquipmentRenderData.actor(state) instanceof AbstractClientPlayer player) {
            result.setReturnValue(EyeClient.texture(player, result.getReturnValue()));
        }
    }
}
