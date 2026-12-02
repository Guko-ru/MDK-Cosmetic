package com.mdk.cosmetic.mixin;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.gen.Accessor;
/** Vanilla caps the armor attribute at 30; the requested T4 material has 60 actual armor points. */
@Mixin(RangedAttribute.class)
public interface CinderArmorRangeAccess {
    @Mutable @Accessor("maxValue") void mdk$setMax(double value);
}
