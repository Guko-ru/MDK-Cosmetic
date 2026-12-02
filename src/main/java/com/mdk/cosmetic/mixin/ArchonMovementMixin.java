package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Entity.class)
public abstract class ArchonMovementMixin {
    private boolean mdk$unhindered(){return (Object)this instanceof LivingEntity e&&(e.getItemBySlot(EquipmentSlot.LEGS).is(MDKCosmetic.ARCHON_LEGGINGS.get())||e.getItemBySlot(EquipmentSlot.LEGS).is(com.mdk.cosmetic.CinderRegistry.LEGS.get()))&&e.hasEffect(MDKCosmetic.ARCHON_UNHINDERED.holder());}
    @Inject(method="getBlockSpeedFactor",at=@At("HEAD"),cancellable=true)
    private void mdk$groundFactor(CallbackInfoReturnable<Float> ci){if(mdk$unhindered())ci.setReturnValue(1F);}
    @Inject(method="makeStuckInBlock",at=@At("HEAD"),cancellable=true)
    private void mdk$stuck(BlockState state,Vec3 multiplier,CallbackInfo ci){if(mdk$unhindered())ci.cancel();}
}
