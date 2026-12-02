package com.mdk.cosmetic.mixin;

import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(net.minecraft.world.entity.LivingEntity.class)
abstract class SpawnerMobPhysicsMixin {
    @Redirect(method = "travel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isControlledByLocalInstance()Z"))
    private boolean mdkcosmetic$travelWithoutAi(net.minecraft.world.entity.LivingEntity entity) {
        return entity.isControlledByLocalInstance() || !entity.level().isClientSide
                && entity instanceof Mob mob && mob.isNoAi() && com.mdk.cosmetic.platform.PersistentData.of(mob).hasUUID("MDKSpawner");
    }
}
