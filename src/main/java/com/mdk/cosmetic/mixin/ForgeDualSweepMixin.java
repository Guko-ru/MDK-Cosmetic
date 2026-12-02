package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mdk.cosmetic.combat.DualFinishers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class ForgeDualSweepMixin {
    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;isSweepAttack(ZZZ)Z"))
    private boolean mdk$vanillaSweep(Player player, boolean charged, boolean critical, boolean sprintAttack,
                                    Operation<Boolean> original,
                                    @Local(argsOnly = true) Entity target) {
        return !DualFinishers.suppressSweep(player, target) && original.call(player, charged, critical, sprintAttack);
    }
}
