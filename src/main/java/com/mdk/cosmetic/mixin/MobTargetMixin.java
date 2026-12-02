package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.EventHooks;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
public abstract class MobTargetMixin implements EventHooks.SpawnState {
    @Unique private boolean mdk$spawnCanceled;

    @Override public boolean mdk$spawnCanceled() { return mdk$spawnCanceled; }
    @Override public void mdk$spawnCanceled(boolean canceled) { this.mdk$spawnCanceled = canceled; }
    @WrapMethod(method = "setTarget")
    private void mdk$target(LivingEntity target, Operation<Void> original) {
        var self = (Mob) (Object) this;
        var event = Events.dispatch(new Events.LivingChangeTargetEvent(self, target));
        if (!event.isCanceled()) original.call(event.getNewAboutToBeSetTarget());
    }

    @Inject(method = "checkDespawn", at = @At("HEAD"), cancellable = true)
    private void mdk$despawn(CallbackInfo callback) {
        var self = (Mob) (Object) this;
        var event = Events.dispatch(new Events.MobDespawnEvent(self));
        if (event.getResult() == Events.MobDespawnEvent.Result.DENY) callback.cancel();
        if (event.getResult() == Events.MobDespawnEvent.Result.ALLOW) {
            self.discard();
            callback.cancel();
        }
    }

    @Inject(method = "convertTo(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/entity/ConversionParams;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/world/entity/ConversionParams$AfterConversion;)Lnet/minecraft/world/entity/Mob;", at = @At("HEAD"), cancellable = true)
    private <T extends Mob> void mdk$conversion(EntityType<T> replacement, ConversionParams params, EntitySpawnReason reason,
                                                ConversionParams.AfterConversion<T> complete,
                                                CallbackInfoReturnable<T> callback) {
        var event = Events.dispatch(new Events.LivingConversionEvent.Pre((Mob) (Object) this));
        if (event.isCanceled()) callback.setReturnValue(null);
    }
}
