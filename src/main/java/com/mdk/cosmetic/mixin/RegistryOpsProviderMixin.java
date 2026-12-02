package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.RegistryOpsProvider;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RegistryOps.class)
abstract class RegistryOpsProviderMixin implements RegistryOpsProvider {
    @Unique private HolderLookup.Provider mdk$registries;

    @Inject(method = "create(Lcom/mojang/serialization/DynamicOps;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/resources/RegistryOps;",
            at = @At("RETURN"))
    private static <V> void mdk$bind(DynamicOps<V> parent, HolderLookup.Provider registries,
                                     CallbackInfoReturnable<RegistryOps<V>> result) {
        ((RegistryOpsProvider) result.getReturnValue()).mdk$provider(registries);
    }

    @Inject(method = "withParent", at = @At("RETURN"))
    private <V> void mdk$copy(DynamicOps<V> parent, CallbackInfoReturnable<RegistryOps<V>> result) {
        ((RegistryOpsProvider) result.getReturnValue()).mdk$provider(mdk$registries);
    }

    @Override public HolderLookup.Provider mdk$provider() { return mdk$registries; }
    @Override public void mdk$provider(HolderLookup.Provider registries) { mdk$registries = registries; }
}
