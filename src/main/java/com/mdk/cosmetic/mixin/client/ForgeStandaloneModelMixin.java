package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.client.AdditionalModelsEvent;
import com.mojang.math.Transformation;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.block.model.MultiVariant;
import net.minecraft.client.renderer.block.model.UnbakedBlockStateModel;
import net.minecraft.client.renderer.block.model.Variant;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ModelBakery.class)
abstract class ForgeStandaloneModelMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static Map<ModelResourceLocation, UnbakedBlockStateModel> mdk$bakeCustomParts(
            Map<ModelResourceLocation, UnbakedBlockStateModel> vanilla) {
        var models = new HashMap<>(vanilla);
        AdditionalModelsEvent.discover(id -> models.putIfAbsent(id,
                new MultiVariant(List.of(new Variant(id.id(), Transformation.identity(), false, 1)))));
        return models;
    }
}
