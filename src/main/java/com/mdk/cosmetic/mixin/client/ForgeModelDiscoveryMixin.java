package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.AdditionalModelsEvent;
import net.minecraft.client.resources.model.ModelDiscovery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelDiscovery.class)
public abstract class ForgeModelDiscoveryMixin {
    @Invoker("registerTopModel") protected abstract void mdk$addTopLevel(ModelResourceLocation location, UnbakedModel unbaked);
    @Invoker("getBlockModel") protected abstract UnbakedModel mdk$getBlockModel(ResourceLocation location);

    @Inject(method = "registerStandardModels", at = @At("RETURN"))
    private void mdk$addCustomParts(CallbackInfo info) {
        AdditionalModelsEvent.discover(id -> mdk$addTopLevel(id, mdk$getBlockModel(id.id())));
    }
}
