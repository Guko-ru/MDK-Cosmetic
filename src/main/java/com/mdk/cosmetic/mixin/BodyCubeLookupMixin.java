package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.eyes.BodyCubeLookup;
import java.lang.invoke.MethodHandles;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ModelPart.Cube.class)
abstract class BodyCubeLookupMixin implements BodyCubeLookup {
    @Override public MethodHandles.Lookup mdk$cubeLookup() {
        return MethodHandles.lookup();
    }
}
