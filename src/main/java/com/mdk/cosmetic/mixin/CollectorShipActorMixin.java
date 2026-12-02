package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorShipInteraction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Native use callbacks see deck coordinates only for their dynamic extent. */
@Mixin(Entity.class)
abstract class CollectorShipActorMixin {
    @Inject(method="level",at=@At("HEAD"),cancellable=true)
    private void collectorLevel(CallbackInfoReturnable<Level> ci){var value=CollectorShipInteraction.level((Entity)(Object)this);if(value!=null)ci.setReturnValue(value);}
    @Inject(method="position",at=@At("HEAD"),cancellable=true)
    private void collectorPosition(CallbackInfoReturnable<Vec3> ci){var value=CollectorShipInteraction.position((Entity)(Object)this);if(value!=null)ci.setReturnValue(value);}
    @Inject(method="blockPosition",at=@At("HEAD"),cancellable=true)
    private void collectorBlockPosition(CallbackInfoReturnable<BlockPos> ci){var value=CollectorShipInteraction.position((Entity)(Object)this);if(value!=null)ci.setReturnValue(BlockPos.containing(value));}
    @Inject(method="getX()D",at=@At("HEAD"),cancellable=true)
    private void collectorX(CallbackInfoReturnable<Double> ci){var value=CollectorShipInteraction.position((Entity)(Object)this);if(value!=null)ci.setReturnValue(value.x);}
    @Inject(method="getY()D",at=@At("HEAD"),cancellable=true)
    private void collectorY(CallbackInfoReturnable<Double> ci){var value=CollectorShipInteraction.position((Entity)(Object)this);if(value!=null)ci.setReturnValue(value.y);}
    @Inject(method="getZ()D",at=@At("HEAD"),cancellable=true)
    private void collectorZ(CallbackInfoReturnable<Double> ci){var value=CollectorShipInteraction.position((Entity)(Object)this);if(value!=null)ci.setReturnValue(value.z);}
    @Inject(method="getBoundingBox",at=@At("HEAD"),cancellable=true)
    private void collectorBounds(CallbackInfoReturnable<AABB> ci){var value=CollectorShipInteraction.bounds((Entity)(Object)this);if(value!=null)ci.setReturnValue(value);}
}
