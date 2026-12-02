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
        int armorIndex=index-inventory.items.size();
        if (armorIndex >= 0 && armorIndex < inventory.armor.size() && ArmorRenderView.active(player)) {
            var worn=inventory.armor.get(armorIndex);
            if (!worn.isEmpty() && ArmorRenderView.visible(player,armorIndex,worn).isEmpty())
                result.setReturnValue(ItemStack.EMPTY);
        }
    }
    @Inject(method="getArmor", at=@At("RETURN"), cancellable=true)
    private void mdk$visualArmor(int index, CallbackInfoReturnable<ItemStack> result) {
        if (ArmorRenderView.active(player)) result.setReturnValue(ArmorRenderView.visible(player,index,result.getReturnValue()));
    }
}
