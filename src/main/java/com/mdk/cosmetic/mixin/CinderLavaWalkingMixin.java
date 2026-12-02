package com.mdk.cosmetic.mixin;
import com.mdk.cosmetic.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.tags.FluidTags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(LivingEntity.class)
public abstract class CinderLavaWalkingMixin {
    @Inject(method="canStandOnFluid",at=@At("HEAD"),cancellable=true)
    private void cinder$surface(FluidState state,CallbackInfoReturnable<Boolean> c){var e=(LivingEntity)(Object)this;if(state.is(FluidTags.LAVA)&&!e.isShiftKeyDown()&&CinderEffects.wears(e,EquipmentSlot.FEET)&&e.hasEffect(CinderRegistry.LAVA_WALK.holder()))c.setReturnValue(true);}
}
