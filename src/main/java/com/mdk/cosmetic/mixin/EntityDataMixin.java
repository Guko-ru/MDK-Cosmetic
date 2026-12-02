package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.FabricHooks;
import com.mdk.cosmetic.platform.PersistentData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityDataMixin implements PersistentData, FabricHooks.LoadedEntity {
    @Unique private CompoundTag mdk$persistentData = new CompoundTag();
    @Unique private boolean mdk$fromDisk;

    @Override public CompoundTag mdk$getPersistentData() { return mdk$persistentData; }
    @Override public boolean mdk$wasLoadedFromDisk() { return mdk$fromDisk; }

    @Inject(method = "saveWithoutId", at = @At("RETURN"))
    private void mdk$save(ValueOutput output, CallbackInfo callback) {
        PersistentData.save(output, mdk$persistentData);
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void mdk$load(ValueInput input, CallbackInfo callback) {
        mdk$persistentData = PersistentData.load(input);
        mdk$fromDisk = true;
    }

    @Inject(method = "isInvulnerableToBase", at = @At("RETURN"), cancellable = true)
    private void mdk$protect(DamageSource source, CallbackInfoReturnable<Boolean> callback) {
        var event = Events.dispatch(new Events.EntityInvulnerabilityCheckEvent((Entity) (Object) this, source, callback.getReturnValue()));
        callback.setReturnValue(event.isInvulnerable());
    }

    @Inject(method = "teleport", at = @At("HEAD"), cancellable = true)
    private void mdk$travel(TeleportTransition transition, CallbackInfoReturnable<Entity> callback) {
        var entity = (Entity) (Object) this;
        if (Events.dispatch(new Events.EntityTravelToDimensionEvent(entity, transition.newLevel().dimension())).isCanceled()) {
            callback.setReturnValue(null);
        }
    }

    @WrapOperation(method = "spawnAtLocation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean mdk$captureDrop(ServerLevel level, Entity entity, Operation<Boolean> original) {
        return FabricHooks.captureDrop(entity) || original.call(level, entity);
    }
}
