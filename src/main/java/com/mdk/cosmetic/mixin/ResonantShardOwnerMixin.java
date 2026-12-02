package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.ResonantShardColor;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemRenderer.class)
abstract class ResonantShardOwnerMixin {
    @Inject(method = "getModel", at = @At("HEAD"))
    private void mdkcosmetic$shardOwner(ItemStack stack, Level world, LivingEntity wearer, int seed,
                                        CallbackInfoReturnable<BakedModel> result) {
        if (stack.is(MDKCosmetic.POWER_ESSENCE.get())) ResonantShardColor.prepare(stack, wearer);
    }
}
