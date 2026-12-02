package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyRig;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LayerDefinitions.class)
abstract class BodyArmorLayersMixin {
    @Inject(method = "createRoots", at = @At("RETURN"), cancellable = true)
    private static void mdk$playerArmorJoints(CallbackInfoReturnable<Map<ModelLayerLocation, LayerDefinition>> result) {
        var layers = new HashMap<>(result.getReturnValue());
        LayerDefinition inner = armor(.5f);
        LayerDefinition outer = armor(1f);
        layers.put(ModelLayers.PLAYER_INNER_ARMOR, inner);
        layers.put(ModelLayers.PLAYER_OUTER_ARMOR, outer);
        layers.put(ModelLayers.PLAYER_SLIM_INNER_ARMOR, inner);
        layers.put(ModelLayers.PLAYER_SLIM_OUTER_ARMOR, outer);
        result.setReturnValue(Map.copyOf(layers));
    }

    private static LayerDefinition armor(float size) {
        var growth = new CubeDeformation(size);
        var mesh = HumanoidModel.createMesh(growth, 0);
        BodyRig.armorMesh(mesh, growth);
        return LayerDefinition.create(mesh, 64, 32);
    }
}
