package com.mdk.cosmetic.mixin;

import net.minecraft.client.model.geom.builders.CubeDeformation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CubeDeformation.class)
public interface BodyCubeGrowthAccess {
    @Accessor("growX") float mdk$growX();
    @Accessor("growY") float mdk$growY();
    @Accessor("growZ") float mdk$growZ();
}
