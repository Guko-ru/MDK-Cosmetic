package com.mdk.cosmetic.mixin;
import com.mdk.cosmetic.CollectorShipInteraction;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(Level.class)
abstract class CollectorShipContactsMixin {
    @Inject(method="getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",at=@At("RETURN"),cancellable=true)
    private void collectorContacts(Entity except,AABB area,Predicate<? super Entity> filter,CallbackInfoReturnable<List<Entity>> ci){
        ci.setReturnValue(CollectorShipInteraction.entities((Level)(Object)this,except,area,filter,ci.getReturnValue()));
    }
    @Inject(method="getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",at=@At("RETURN"),cancellable=true)
    private <T extends Entity> void collectorTypedContacts(EntityTypeTest<Entity,T> type,AABB area,Predicate<? super T> filter,CallbackInfoReturnable<List<T>> ci){
        ci.setReturnValue(CollectorShipInteraction.entities((Level)(Object)this,type,area,filter,ci.getReturnValue()));
    }
}
