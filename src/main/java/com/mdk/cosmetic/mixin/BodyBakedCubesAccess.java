package com.mdk.cosmetic.mixin;

import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ModelPart.class)
public interface BodyBakedCubesAccess {
    @Accessor("cubes")
    List<ModelPart.Cube> mdk$bakedCubes();
}
