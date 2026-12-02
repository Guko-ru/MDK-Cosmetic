package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.CollectorShipCollision;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

/** Never asks vanilla's axis-aligned clipping to approximate a rotated vessel. */
@Mixin(Entity.class)
abstract class CollectorShipEntityCollisionMixin {
    @WrapMethod(method="collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;")
    private Vec3 collectorShipExactCollision(Vec3 motion,Operation<Vec3> original){
        Vec3 terrain;
        CollectorShipCollision.beginVanilla();
        try{terrain=original.call(motion);}
        finally{CollectorShipCollision.endVanilla();}
        return CollectorShipCollision.collide((Entity)(Object)this,motion,terrain);
    }
}
