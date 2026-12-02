package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class ShardWaterWalkingMixin {
    @Inject(method="canStandOnFluid",at=@At("HEAD"),cancellable=true)
    private void shardGuardWaterSurface(FluidState state,CallbackInfoReturnable<Boolean> ci){
        var self=(LivingEntity)(Object)this;
        if(state.is(FluidTags.WATER)&&!self.isShiftKeyDown()&&(com.mdk.cosmetic.CollectorArmorTiers.tier(self,net.minecraft.world.entity.EquipmentSlot.FEET)==4||self.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).is(MDKCosmetic.SHARD_GUARD_BOOTS.get()))&&self.hasEffect(MDKCosmetic.SHARD_WATER_WALKING.holder()))ci.setReturnValue(true);
    }
}
