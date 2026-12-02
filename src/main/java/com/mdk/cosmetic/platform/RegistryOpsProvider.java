package com.mdk.cosmetic.platform;

import net.minecraft.core.HolderLookup;

public interface RegistryOpsProvider {
    HolderLookup.Provider mdk$provider();
    void mdk$provider(HolderLookup.Provider registries);
}
