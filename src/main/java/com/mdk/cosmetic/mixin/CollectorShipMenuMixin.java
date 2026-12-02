package com.mdk.cosmetic.mixin;
import com.mdk.cosmetic.CollectorShipInteraction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(AbstractContainerMenu.class)
abstract class CollectorShipMenuMixin {
    @Inject(method="stillValid(Lnet/minecraft/world/inventory/ContainerLevelAccess;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/block/Block;)Z",at=@At("HEAD"),cancellable=true)
    private static void collectorValid(ContainerLevelAccess access,Player player,Block block,CallbackInfoReturnable<Boolean> ci){
        var value=CollectorShipInteraction.validMenu(access,player);if(value!=null)ci.setReturnValue(value);
    }
}
