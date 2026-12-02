package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.DualCombatClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Minecraft.class)
abstract class DualCombatMiningMixin {
    // MinecraftForge fires the same click event for each held mining tick as for the initial attack.
    // Run the vanilla release path to clear progress without generating another combo input.
    @ModifyVariable(method = "continueAttack", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean mdk$continueMining(boolean held) {
        return held && !DualCombatClient.controlsAttack((Minecraft)(Object)this);
    }
}
