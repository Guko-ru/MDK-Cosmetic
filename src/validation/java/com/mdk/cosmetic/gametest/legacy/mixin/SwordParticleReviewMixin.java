package com.mdk.cosmetic.gametest.legacy.mixin;

import com.mdk.cosmetic.gametest.SwordTierViews;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
abstract class SwordParticleReviewMixin {
    @Inject(method = "createParticle", at = @At("RETURN"))
    private void mdk$observeSwordParticle(ParticleOptions type, double x, double y, double z,
            double dx, double dy, double dz, CallbackInfoReturnable<Particle> result) {
        if (result.getReturnValue() != null) {
            SwordTierViews.onParticle(type, x, y, z);
            com.mdk.cosmetic.gametest.EquipmentViewsLanTest.observeSmoke(type, x, y, z);
        }
    }
}
