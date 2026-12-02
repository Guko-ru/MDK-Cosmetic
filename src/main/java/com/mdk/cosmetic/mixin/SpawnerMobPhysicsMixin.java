package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(net.minecraft.world.entity.LivingEntity.class)
abstract class SpawnerMobPhysicsMixin {
    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/entity/LivingEntity;isEffectiveAi()Z"))
    private boolean mdkcosmetic$travelWithoutAi(boolean activeAi) {
        return activeAi || (Object)this instanceof Mob mob && !mob.level().isClientSide()
                && mob.isNoAi() && mob.getPersistentData().read("MDKSpawner", net.minecraft.core.UUIDUtil.CODEC).isPresent();
    }
}
