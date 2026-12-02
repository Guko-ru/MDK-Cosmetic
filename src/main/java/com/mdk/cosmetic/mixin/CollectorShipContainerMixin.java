package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.CollectorShip;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Container.class)
interface CollectorShipContainerMixin {
    @Inject(method="stillValidBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/player/Player;F)Z",
            at=@At("HEAD"),cancellable=true)
    private static void collectorRemoteContainer(BlockEntity container,Player player,float range,CallbackInfoReturnable<Boolean> result){
        var valid=CollectorShip.validContainer(container,player);
        if(valid!=null)result.setReturnValue(valid);
    }
}
