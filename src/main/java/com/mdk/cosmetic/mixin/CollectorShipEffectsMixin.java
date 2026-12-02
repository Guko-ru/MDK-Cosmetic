package com.mdk.cosmetic.mixin;
import com.mdk.cosmetic.CollectorShipInteraction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(ServerLevel.class)
abstract class CollectorShipEffectsMixin {
    @Inject(method="addFreshEntity",at=@At("HEAD"),cancellable=true)
    private void collectorSpawn(Entity entity,CallbackInfoReturnable<Boolean> ci){
        var world=CollectorShipInteraction.spawnWorld(entity);
        if(world!=null){CollectorShipInteraction.moveSpawn(entity);ci.setReturnValue(world.addFreshEntity(entity));}
    }
    @Inject(method="playSeededSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",at=@At("HEAD"),cancellable=true)
    private void collectorSound(Entity except,double x,double y,double z,Holder<SoundEvent> sound,SoundSource source,float volume,float pitch,long seed,CallbackInfo ci){
        if(CollectorShipInteraction.sound((ServerLevel)(Object)this, except instanceof net.minecraft.world.entity.player.Player player ? player : null,
                x,y,z,sound,source,volume,pitch,seed))ci.cancel();
    }
}
