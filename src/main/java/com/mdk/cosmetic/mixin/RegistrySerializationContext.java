package com.mdk.cosmetic.mixin;

import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RegistryOps.class)
public interface RegistrySerializationContext {
    @Accessor("lookupProvider") RegistryOps.RegistryInfoLookup mdk$lookup();

    @Mixin(targets = "net.minecraft.resources.RegistryOps$HolderLookupAdapter")
    interface ProviderAccess {
        @Accessor("lookupProvider") HolderLookup.Provider mdk$provider();
    }
}
