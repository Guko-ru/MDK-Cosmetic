package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.ArmorRenderView;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class PlayerArmorReadMixin {
    @Inject(method="getItemBySlot", at=@At("RETURN"), cancellable=true)
    private void mdk$visualSlot(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> result) {
        if ((Object)this instanceof Player player && slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && ArmorRenderView.active(player))
            result.setReturnValue(ArmorRenderView.visible(player, slot.getIndex(), result.getReturnValue()));
    }
}
