package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.EyeClient;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Swaps only the renderer's skin copy. The Mojang skin, cape, armor and hat models are untouched. */
@Mixin(PlayerRenderer.class)
public abstract class PlayerExpressionTextureMixin {
    @Inject(method="getTextureLocation(Lnet/minecraft/client/player/AbstractClientPlayer;)Lnet/minecraft/resources/ResourceLocation;",at=@At("RETURN"),cancellable=true)
    private void mdk$eyes(AbstractClientPlayer player,CallbackInfoReturnable<ResourceLocation> result){result.setReturnValue(EyeClient.texture(player,result.getReturnValue()));}
}
