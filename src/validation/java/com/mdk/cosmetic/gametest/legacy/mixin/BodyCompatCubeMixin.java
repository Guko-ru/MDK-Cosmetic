package com.mdk.cosmetic.gametest.legacy.mixin;

import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Mirrors the fields added by Entity Model Features 3.3.11 to the actual runtime cube. */
@Mixin(ModelPart.Cube.class)
abstract class BodyCompatCubeMixin {
    @Unique private final int[] mdkTest$textureUV = {0, 0};
    @Unique private final float[] mdkTest$sizeAdd = {0, 0, 0};
    @Unique private final int[] mdkTest$textureXY = {64, 64};
}

