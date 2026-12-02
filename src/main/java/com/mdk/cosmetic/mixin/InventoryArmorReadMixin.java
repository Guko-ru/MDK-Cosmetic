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
        // Inventory.getItem subtracts the preceding compartment sizes from its argument.
        // Read the original combined index before vanilla rewrites it.
        var inventory=(Inventory)(Object)this;
        int armorIndex=index-inventory.getNonEquipmentItems().size();
        if (armorIndex >= 0 && armorIndex < com.mdk.cosmetic.platform.ForgeEquipment.items(player).size() && ArmorRenderView.active(player)) {
            var worn=com.mdk.cosmetic.platform.ForgeEquipment.items(player).get(armorIndex);
            if (!worn.isEmpty() && ArmorRenderView.visible(player,armorIndex,worn).isEmpty())
                result.setReturnValue(ItemStack.EMPTY);
        }
    }
}
