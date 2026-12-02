package com.mdk.cosmetic.gametest.legacy.mixin;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class ValidationMixinGate implements IMixinConfigPlugin {
    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String targetName, String mixinName) {
        if (mixinName.endsWith(".BodyLowRateClientMixin")) return "true".equalsIgnoreCase(System.getenv("MDK_BODY_LOW_RATE"));
        if (mixinName.startsWith("com.mdk.cosmetic.gametest.legacy.mixin.BodyStrike"))
            return "true".equalsIgnoreCase(System.getenv("MDK_BODY_CONTEXT_LAN"));
        return !mixinName.endsWith(".BodyCompatCubeMixin") || "true".equalsIgnoreCase(System.getenv("MDK_BODY_MODEL_COMPAT"));
    }
    @Override public void acceptTargets(Set<String> mine, Set<String> other) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetName, ClassNode target, String mixinName, IMixinInfo info) {}
    @Override public void postApply(String targetName, ClassNode target, String mixinName, IMixinInfo info) {}
}

