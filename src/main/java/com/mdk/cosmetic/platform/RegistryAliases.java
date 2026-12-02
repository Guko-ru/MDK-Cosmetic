package com.mdk.cosmetic.platform;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

public final class RegistryAliases {
    private static final Map<ResourceKey<?>, Map<ResourceLocation, ResourceLocation>> ALIASES = new HashMap<>();

    private RegistryAliases() {}

    static void register(ResourceKey<?> registry, ResourceLocation oldId, ResourceLocation replacement) {
        var entries = ALIASES.computeIfAbsent(registry, unused -> new HashMap<>());
        if (oldId.equals(replacement) || entries.putIfAbsent(oldId, replacement) != null)
            throw new IllegalArgumentException("Invalid registry alias: " + oldId);
    }

    public static ResourceLocation resolve(ResourceKey<?> registry, ResourceLocation id) {
        var entries = ALIASES.get(registry);
        return entries == null ? id : entries.getOrDefault(id, id);
    }
}

