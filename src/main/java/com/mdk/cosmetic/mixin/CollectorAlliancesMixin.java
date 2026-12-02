package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorSoulEntity;
import com.mdk.cosmetic.progression.ArenaHerald;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.warden.Warden;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class CollectorAlliancesMixin {
    @Inject(method = "isAlliedTo(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
    private void mdk$alliance(Entity other, CallbackInfoReturnable<Boolean> result) {
        var self = (Entity) (Object) this;
        if (self instanceof CollectorSoulEntity && other instanceof Warden) result.setReturnValue(true);
        if (self instanceof ArenaHerald herald) {
            Boolean answer = herald.arenaAlliance(other);
            if (answer != null) result.setReturnValue(answer);
        }
    }
}
