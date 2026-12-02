package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.AdditionalModelsEvent;
import net.minecraft.client.resources.model.ModelDiscovery;
import net.minecraft.client.resources.model.ResolvableModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ModelDiscovery.class)
abstract class ForgeModelDiscoveryMixin {
    @Shadow public abstract void addRoot(ResolvableModel root);

    @Inject(method = "resolve", at = @At("HEAD"))
    private void mdk$discoverCustomParts(CallbackInfoReturnable<java.util.Map<net.minecraft.resources.ResourceLocation, net.minecraft.client.resources.model.ResolvedModel>> info) {
        AdditionalModelsEvent.discover(id -> addRoot(resolver -> resolver.markDependency(id)));
    }
}
