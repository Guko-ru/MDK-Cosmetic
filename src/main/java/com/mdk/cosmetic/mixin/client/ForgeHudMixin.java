package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.ForgeGuiEvent;
import com.mdk.cosmetic.client.ForgeGuiLayers;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class ForgeHudMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void mdk$renderHud(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo callback) {
        ForgeGuiEvent.Post.BUS.post(new ForgeGuiEvent.Post(graphics, delta));
    }

    @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
    private void mdk$crosshair(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo callback) {
        mdk$draw(ForgeGuiLayers.CROSSHAIR, graphics, callback);
    }

    @Inject(method = "extractArmor", at = @At("HEAD"), cancellable = true)
    private static void mdk$armor(GuiGraphicsExtractor graphics, Player player, int h, int rows, int edge, int y,
                                  CallbackInfo callback) {
        mdk$draw(ForgeGuiLayers.ARMOR_LEVEL, graphics, callback);
    }

    @Inject(method = "extractHearts", at = @At("HEAD"), cancellable = true)
    private void mdk$hearts(GuiGraphicsExtractor graphics, Player player, int x, int y, int spacing, int regen,
                           float max, int initial, int current, int absorption, boolean blink,
                           CallbackInfo callback) {
        mdk$draw(ForgeGuiLayers.PLAYER_HEALTH, graphics, callback);
    }

    @Inject(method = "extractFood", at = @At("HEAD"), cancellable = true)
    private void mdk$food(GuiGraphicsExtractor graphics, Player player, int x, int y, CallbackInfo callback) {
        mdk$draw(ForgeGuiLayers.FOOD_LEVEL, graphics, callback);
    }

    private static void mdk$draw(Identifier name, GuiGraphicsExtractor graphics, CallbackInfo callback) {
        if (ForgeGuiEvent.Layer.BUS.post(new ForgeGuiEvent.Layer(name, graphics))) callback.cancel();
    }
}
