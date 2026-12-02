package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.progression.EncounterBoss;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class ExpeditionHealthMixin {
    @Inject(method="getMaxHealth",at=@At("RETURN"),cancellable=true)
    private void mdk$expeditionHealth(CallbackInfoReturnable<Float> result) {
        if (result.getReturnValueF()<1024f) return;
        var mob=(LivingEntity)(Object)this;
        if (mob instanceof EncounterBoss || mob instanceof com.mdk.cosmetic.progression.ArenaOpponent) {
            double base=mob.getAttributeBaseValue(Attributes.MAX_HEALTH);
            if (base>1024) result.setReturnValue((float)base);
        }
    }
}
