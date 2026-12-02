package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.platform.RegistryAliases;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MappedRegistry.class)
public abstract class RegistryAliasesMixin<T> {
    @Shadow public abstract ResourceKey<? extends Registry<T>> key();

    @ModifyVariable(method = "getValue(Lnet/minecraft/resources/ResourceLocation;)Ljava/lang/Object;",
            at = @At("HEAD"), argsOnly = true)
    private ResourceLocation mdk$readAlias(ResourceLocation id) {
        return RegistryAliases.resolve(key(), id);
    }

    @ModifyVariable(method = "get(Lnet/minecraft/resources/ResourceKey;)Ljava/util/Optional;",
            at = @At("HEAD"), argsOnly = true)
    private ResourceKey<T> mdk$readHolderAlias(ResourceKey<T> id) {
        ResourceLocation replaced = RegistryAliases.resolve(key(), id.location());
        return replaced.equals(id.location()) ? id : ResourceKey.create(key(), replaced);
    }
}

