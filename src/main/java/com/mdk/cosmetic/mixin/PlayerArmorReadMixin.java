package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.ArmorRenderView;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class PlayerArmorReadMixin {
    @Inject(method="getItemBySlot", at=@At("RETURN"), cancellable=true)
    private void mdk$visualSlot(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> result) {
        if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && ArmorRenderView.active((Player)(Object)this))
            result.setReturnValue(ArmorRenderView.visible((Player)(Object)this,slot.getIndex(),result.getReturnValue()));
    }
    @Inject(method="getArmorSlots", at=@At("HEAD"), cancellable=true)
    private void mdk$visualArmorSlots(CallbackInfoReturnable<Iterable<ItemStack>> result) {
        var actor=(Player)(Object)this;
        if (ArmorRenderView.active(actor)) result.setReturnValue(ArmorRenderView.armorSlots(actor));
    }
}
