package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.CollectorItemModels;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RangeSelectItemModelProperties.class)
abstract class CosmeticItemPredicatesMixin {
    @Shadow @Final private static ExtraCodecs.LateBoundIdMapper<ResourceLocation, MapCodec<? extends RangeSelectItemModelProperty>> ID_MAPPER;

    @Inject(method = "bootstrap", at = @At("TAIL"))
    private static void mdk$registerPredicates(CallbackInfo info) {
        ID_MAPPER.put(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "backpack_skin"), CollectorItemModels.BackpackSkin.CODEC);
        ID_MAPPER.put(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "sword_style"), CollectorItemModels.SwordStyle.CODEC);
    }
}
