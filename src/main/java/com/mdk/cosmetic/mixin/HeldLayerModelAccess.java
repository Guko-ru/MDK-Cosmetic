package com.mdk.cosmetic.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import java.util.List;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemStackRenderState.LayerRenderState.class)
interface HeldLayerModelAccess {
    @Accessor("quads") net.minecraft.client.resources.model.geometry.ItemQuads mdk$getQuads();
    @Accessor("specialRenderer") SpecialModelRenderer<?> mdk$getSpecialRenderer();
}
