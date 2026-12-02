package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import com.mdk.cosmetic.platform.client.VanillaGuiLayers;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class HudLayersMixin {
    @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
    private void mdk$crosshair(GuiGraphicsExtractor graphics, DeltaTracker ticks, CallbackInfo ci) {
        if (Events.dispatch(new ClientEvents.RenderGuiLayerEvent.Pre(VanillaGuiLayers.CROSSHAIR, graphics)).isCanceled()) ci.cancel();
    }

    @Inject(method = "extractHearts", at = @At("HEAD"), cancellable = true)
    private void mdk$health(GuiGraphicsExtractor graphics, Player player, int left, int top, int rowHeight, int regeneration,
            float max, int displayHealth, int health, int absorption, boolean flash, CallbackInfo ci) {
        if (Events.dispatch(new ClientEvents.RenderGuiLayerEvent.Pre(VanillaGuiLayers.PLAYER_HEALTH, graphics)).isCanceled()) ci.cancel();
    }

    @Inject(method = "extractArmor", at = @At("HEAD"), cancellable = true)
    private static void mdk$armor(GuiGraphicsExtractor graphics, Player player, int left, int top, int rows, int rowHeight, CallbackInfo ci) {
        if (Events.dispatch(new ClientEvents.RenderGuiLayerEvent.Pre(VanillaGuiLayers.ARMOR_LEVEL, graphics)).isCanceled()) ci.cancel();
    }

    @Inject(method = "extractFood", at = @At("HEAD"), cancellable = true)
    private void mdk$food(GuiGraphicsExtractor graphics, Player player, int top, int right, CallbackInfo ci) {
        if (Events.dispatch(new ClientEvents.RenderGuiLayerEvent.Pre(VanillaGuiLayers.FOOD_LEVEL, graphics)).isCanceled()) ci.cancel();
    }
}

