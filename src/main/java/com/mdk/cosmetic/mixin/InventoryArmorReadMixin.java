package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.ArmorRenderView;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Inventory.class)
abstract class InventoryArmorReadMixin {
    @Shadow @Final public Player player;
    @Inject(method="getItem", at=@At("HEAD"), cancellable=true)
    private void mdk$visualInventorySlot(int index, CallbackInfoReturnable<ItemStack> result) {
        var slot = Inventory.EQUIPMENT_SLOT_MAPPING.get(index);
        if (slot != null && slot.getType() == net.minecraft.world.entity.EquipmentSlot.Type.HUMANOID_ARMOR && ArmorRenderView.active(player)) {
            var worn = player.getItemBySlot(slot);
            if (ArmorRenderView.visible(player, slot.getIndex(), worn).isEmpty()) result.setReturnValue(ItemStack.EMPTY);
        }
    }
}
