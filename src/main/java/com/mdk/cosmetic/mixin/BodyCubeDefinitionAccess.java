package com.mdk.cosmetic.mixin;

import java.util.Set;
import net.minecraft.client.model.geom.builders.CubeDefinition;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(CubeDefinition.class)
public interface BodyCubeDefinitionAccess {
    @Invoker("<init>")
    static CubeDefinition mdk$define(String comment, float textureU, float textureV,
                                     float x, float y, float z, float width, float height, float depth,
                                     CubeDeformation grow, boolean mirror, float scaleU, float scaleV,
                                     Set<Direction> faces) {
        throw new AssertionError();
    }
}
