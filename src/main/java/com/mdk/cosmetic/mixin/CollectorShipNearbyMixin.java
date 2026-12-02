package com.mdk.cosmetic.mixin;
import com.mdk.cosmetic.CollectorShipInteraction;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(EntityGetter.class)
interface CollectorShipNearbyMixin {
    @Inject(method="hasNearbyAlivePlayer",at=@At("HEAD"),cancellable=true)
    private void collectorNearby(double x,double y,double z,double range,CallbackInfoReturnable<Boolean> ci){
        if((Object)this instanceof Level level){var value=CollectorShipInteraction.nearby(level,x,y,z,range);if(value!=null)ci.setReturnValue(value);}
    }
}
