package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.MysterySkinModels;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemModelResolver.class)
public abstract class MysteryStackModelMixin {
    @ModifyVariable(method = "appendItemLayers", at = @At("HEAD"), argsOnly = true)
    private ItemStack mdk$mimic(ItemStack stack) {
        var selected = MysterySkinModels.stackModel(stack);
        if (selected == null) return stack;
        var visual = stack.copy();
        visual.set(DataComponents.ITEM_MODEL, selected);
        return visual;
    }
}
