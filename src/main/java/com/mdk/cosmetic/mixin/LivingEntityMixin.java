package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.EventsMod;
import com.mdk.cosmetic.platform.FabricHooks;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow private ItemStack getLastArmorItem(EquipmentSlot slot) { throw new AssertionError(); }
    @Shadow private ItemStack getLastHandItem(EquipmentSlot slot) { throw new AssertionError(); }

    @WrapMethod(method = "dropAllDeathLoot")
    private void mdk$deathLoot(ServerLevel level, DamageSource source, Operation<Void> original) {
        var self = (LivingEntity) (Object) this;
        FabricHooks.beginDrops(self, source);
        try {
            original.call(level, source);
        } finally {
            FabricHooks.endDrops(self);
        }
    }

    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    private void mdk$fall(float distance, float multiplier, DamageSource source, CallbackInfoReturnable<Boolean> callback) {
        if (Events.dispatch(new Events.LivingFallEvent((LivingEntity) (Object) this)).isCanceled()) {
            callback.setReturnValue(false);
        }
    }

    @WrapMethod(method = "hurtServer")
    private boolean mdk$incoming(ServerLevel level, DamageSource source, float originalAmount, Operation<Boolean> original) {
        var self = (LivingEntity) (Object) this;
        if (self.isInvulnerableTo(level, source) || self.isDeadOrDying()) {
            return original.call(level, source, originalAmount);
        }
        var event = Events.dispatch(new Events.LivingIncomingDamageEvent(self, source, originalAmount));
        return !event.isCanceled() && original.call(level, source, event.getAmount());
    }

    @WrapMethod(method = "actuallyHurt")
    private void mdk$actual(ServerLevel level, DamageSource source, float amount, Operation<Void> original) {
        var self = (LivingEntity) (Object) this;
        FabricHooks.applyDamage(self, source, amount, value -> original.call(level, source, (float) value));
    }

    @Inject(method = "knockback", at = @At("HEAD"), cancellable = true)
    private void mdk$knockback(double strength, double x, double z, CallbackInfo callback) {
        var self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide && Events.dispatch(new Events.LivingKnockBackEvent(self)).isCanceled()) callback.cancel();
    }

    @WrapOperation(method = "dropExperience", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ExperienceOrb;award(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;I)V"))
    private void mdk$experience(ServerLevel level, Vec3 pos, int amount, Operation<Void> original) {
        var event = Events.dispatch(new Events.LivingExperienceDropEvent((LivingEntity) (Object) this, amount));
        if (event.getDroppedExperience() > 0) original.call(level, pos, event.getDroppedExperience());
    }

    @Inject(method = "collectEquipmentChanges", at = @At("RETURN"))
    private void mdk$equipment(CallbackInfoReturnable<Map<EquipmentSlot, ItemStack>> callback) {
        var changes = callback.getReturnValue();
        if (changes == null || changes.isEmpty()) return;
        var self = (LivingEntity) (Object) this;
        changes.forEach((slot, stack) -> {
            ItemStack previous = slot.getType() == EquipmentSlot.Type.HAND ? getLastHandItem(slot) : getLastArmorItem(slot);
            Events.dispatch(new Events.LivingEquipmentChangeEvent(self, slot, previous, stack));
        });
    }

    @ModifyArg(method = "travelInFluid", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V"), index = 0)
    private float mdk$boostSwimming(float acceleration) {
        var self = (LivingEntity) (Object) this;
        var speed = EventsMod.SWIM_SPEED;
        if (speed == null || !self.getAttributes().hasAttribute(speed)) return acceleration;
        return acceleration * (float) self.getAttributeValue(speed);
    }
}
