package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorShip;
import com.mdk.cosmetic.CollectorShipSeat;
import com.mdk.cosmetic.CollectorShipCollision;
import com.google.common.collect.Iterables;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CollisionGetter.class)
public interface CollectorShipCollisionMixin {
    @Inject(method="getBlockCollisions",at=@At("RETURN"),cancellable=true)
    private void collectorDeck(Entity entity,AABB area,CallbackInfoReturnable<Iterable<VoxelShape>> result) {
        if (!CollectorShipCollision.skipShapes() && (Object)this instanceof Level level && !(entity instanceof CollectorShipSeat))
            result.setReturnValue(Iterables.concat(result.getReturnValue(),CollectorShip.collision(level,area)));
    }
}
