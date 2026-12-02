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
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(Player.class)
public abstract class SweepHooksMixin {
    @WrapMethod(method = "actuallyHurt")
    private void mdk$actualPlayerDamage(ServerLevel level, DamageSource source, float amount, Operation<Void> original) {
        var player = (Player) (Object) this;
        FabricHooks.applyDamage(player, source, amount, value -> original.call(level, source, (float) value));
    }

    @WrapOperation(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;isSweepAttack(ZZZ)Z"))
    private boolean mdk$allowSweep(Player player, boolean charged, boolean critical, boolean sprinting,
                                   Operation<Boolean> original, Entity target) {
        boolean sweeping = original.call(player, charged, critical, sprinting);
        return sweeping && Events.dispatch(new Events.SweepAttackEvent(player, target, true)).isSweeping();
    }
}
