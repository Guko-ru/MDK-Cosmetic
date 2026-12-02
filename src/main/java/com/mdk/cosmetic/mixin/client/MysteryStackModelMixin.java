package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.MysterySkinModels;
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
public abstract class MysteryStackModelMixin {
    @Inject(method = "getModel", at = @At("RETURN"), cancellable = true)
    private void mdk$mimic(ItemStack stack, Level level, LivingEntity actor, int seed, CallbackInfoReturnable<BakedModel> result) {
        var selected = MysterySkinModels.stackModel(stack);
        if (selected != null) result.setReturnValue(selected);
    }
}
