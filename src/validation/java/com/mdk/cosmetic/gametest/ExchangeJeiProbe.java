package com.mdk.cosmetic.gametest;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;

@JeiPlugin
public final class ExchangeJeiProbe implements IModPlugin {
    static IJeiRuntime runtime;

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("mdkcosmetic_validation", "exchange");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime instance) {
        runtime = instance;
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }
}
