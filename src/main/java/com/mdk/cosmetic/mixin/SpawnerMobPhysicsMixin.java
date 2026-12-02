package com.mdk.cosmetic.mixin;

import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(net.minecraft.world.entity.LivingEntity.class)
abstract class SpawnerMobPhysicsMixin {
    @Redirect(method = "aiStep", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/entity/LivingEntity;canSimulateMovement()Z"))
    private boolean mdkcosmetic$travelWithoutAi(net.minecraft.world.entity.LivingEntity entity) {
        return entity.canSimulateMovement() || !entity.level().isClientSide()
                && entity instanceof Mob mob && mob.isNoAi() && com.mdk.cosmetic.platform.PersistentData.of(mob).read("MDKSpawner",net.minecraft.core.UUIDUtil.CODEC).isPresent();
    }
}
