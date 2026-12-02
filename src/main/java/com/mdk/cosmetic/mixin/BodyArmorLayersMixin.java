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
        for (var set : java.util.List.of(ModelLayers.PLAYER_ARMOR, ModelLayers.PLAYER_SLIM_ARMOR)) {
            layers.put(set.head(), outer);
            layers.put(set.chest(), outer);
            layers.put(set.legs(), inner);
            layers.put(set.feet(), outer);
        }
        result.setReturnValue(Map.copyOf(layers));
    }

    private static LayerDefinition armor(float size) {
        var growth = new CubeDeformation(size);
        var mesh = HumanoidModel.createMesh(growth, 0);
        BodyRig.armorMesh(mesh, growth);
        // Native PlayerModel expects its clothing fields below the corresponding body part.
        var clothing = Map.of("left_arm", "left_sleeve", "right_arm", "right_sleeve",
                "left_leg", "left_pants", "right_leg", "right_pants", "body", "jacket");
        clothing.forEach((joint, layer) -> mesh.getRoot().getChild(joint).addOrReplaceChild(layer,
                net.minecraft.client.model.geom.builders.CubeListBuilder.create(),
                net.minecraft.client.model.geom.PartPose.ZERO));
        return LayerDefinition.create(mesh, 64, 32);
    }
}
