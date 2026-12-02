package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class InputHooksMixin {
    @Inject(method = "tick", at = @At("RETURN"))
    private void mdk$movement(CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player != null) Events.dispatch(new ClientEvents.MovementInputUpdateEvent(player, (ClientInput) (Object) this));
    }
}

