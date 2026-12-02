package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.FabricHooks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Player.class)
public abstract class SweepHooksMixin {
    @WrapMethod(method = "actuallyHurt")
    private void mdk$actualPlayerDamage(ServerLevel level, DamageSource source, float amount, Operation<Void> original) {
        var player = (Player) (Object) this;
        FabricHooks.applyDamage(player, source, amount, value -> original.call(level, source, (float) value));
    }

    /** Second assignment to the vanilla sweep flag, reached only after every sweep requirement passed. */
    @ModifyVariable(method = "attack", at = @At(value = "STORE", ordinal = 1), index = 11)
    private boolean mdk$allowSweep(boolean sweeping, Entity target) {
        var player = (Player) (Object) this;
        return Events.dispatch(new Events.SweepAttackEvent(player, target, sweeping)).isSweeping();
    }
}
