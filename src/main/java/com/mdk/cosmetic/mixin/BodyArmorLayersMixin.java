package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyRig;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LayerDefinitions.class)
abstract class BodyArmorLayersMixin {
    @Inject(method = "createRoots", at = @At("RETURN"), cancellable = true)
    private static void mdk$playerArmorJoints(CallbackInfoReturnable<Map<ModelLayerLocation, LayerDefinition>> result) {
        var layers = new HashMap<>(result.getReturnValue());
        var inner = new CubeDeformation(.5f);
        var outer = new CubeDeformation(1f);
        var meshes = PlayerModel.createArmorMeshSet(inner, outer);
        BodyRig.armorMesh(meshes.chest(), outer, EquipmentSlot.CHEST);
        BodyRig.armorMesh(meshes.legs(), inner, EquipmentSlot.LEGS);
        BodyRig.armorMesh(meshes.feet(), outer, EquipmentSlot.FEET);
        var baked = meshes.map(mesh -> LayerDefinition.create(mesh, 64, 32));
        for (var set : java.util.List.of(ModelLayers.PLAYER_ARMOR, ModelLayers.PLAYER_SLIM_ARMOR)) {
            layers.put(set.head(), baked.head());
            layers.put(set.chest(), baked.chest());
            layers.put(set.legs(), baked.legs());
            layers.put(set.feet(), baked.feet());
        }
        result.setReturnValue(Map.copyOf(layers));
    }
}
