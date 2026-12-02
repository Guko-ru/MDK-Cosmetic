package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mdk.cosmetic.combat.DualFinishers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ToolAction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
abstract class ForgeDualSweepMixin {
    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;canPerformAction(Lnet/minecraftforge/common/ToolAction;)Z"))
    private boolean mdk$vanillaSweep(ItemStack weapon, ToolAction action, Operation<Boolean> original,
                                    @Local(argsOnly = true) Entity target) {
        return !DualFinishers.suppressSweep((Player) (Object) this, target) && original.call(weapon, action);
    }
}
