package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.HeldItemScale;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemModelResolver.class)
abstract class HeldItemResolverMixin {
    @Inject(method = "updateForTopItem", at = @At("HEAD"))
    private void mdk$trackItem(ItemStackRenderState state, ItemStack stack, ItemDisplayContext view,
                                Level level, net.minecraft.world.entity.ItemOwner owner, int seed, CallbackInfo info) {
        ((HeldItemScale.ResolvedItem)state).mdk$fitItem(stack.getItem());
    }
}
