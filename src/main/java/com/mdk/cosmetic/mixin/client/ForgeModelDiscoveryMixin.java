package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.AdditionalModelsEvent;
import net.minecraft.client.resources.model.ModelDiscovery;
import net.minecraft.client.resources.model.ResolvableModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelDiscovery.class)
abstract class ForgeModelDiscoveryMixin {
    @Shadow public abstract void addRoot(ResolvableModel root);

    @Inject(method = "registerSpecialModels", at = @At("RETURN"))
    private void mdk$discoverCustomParts(CallbackInfo info) {
        AdditionalModelsEvent.discover(id -> addRoot(resolver -> resolver.resolve(id.id())));
    }
}
