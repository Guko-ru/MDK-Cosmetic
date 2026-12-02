package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mdk.cosmetic.CollectorInteractionMotion;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class CollectorInteractionClickMixin {
    @WrapOperation(method = "handleContainerClick", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/inventory/AbstractContainerMenu;clicked(IILnet/minecraft/world/inventory/ContainerInput;Lnet/minecraft/world/entity/player/Player;)V"))
    private void collectorTraceSlotTransfer(AbstractContainerMenu menu, int slot, int button, ContainerInput type,
                                           Player player, Operation<Void> original) {
        if (!(player instanceof ServerPlayer actor)) {
            original.call(menu, slot, button, type, player);
            return;
        }
        var before = CollectorInteractionMotion.beforeClick(actor, menu);
        original.call(menu, slot, button, type, player);
        CollectorInteractionMotion.afterClick(actor, menu, before);
    }
}
