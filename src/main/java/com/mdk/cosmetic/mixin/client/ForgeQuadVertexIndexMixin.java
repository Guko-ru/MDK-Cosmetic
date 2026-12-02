package com.mdk.cosmetic.mixin.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraftforge.client.model.pipeline.BakedQuadBuilder;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge 61.2.5 increments the index before writing the first quad vertex. */
@Mixin(value = BakedQuadBuilder.class, remap = false)
abstract class ForgeQuadVertexIndexMixin {
    @Shadow int vertexIndex;
    @Shadow private Vector3f[] positions;
    @Shadow public abstract BakedQuad build();

    @Inject(method = "setup", at = @At("RETURN"))
    private void mdk$startBeforeFirstVertex(CallbackInfo callback) {
        vertexIndex = -1;
    }

    @Inject(method = "addVertex", at = @At("HEAD"), cancellable = true)
    private void mdk$addVertex(float x, float y, float z, CallbackInfoReturnable<VertexConsumer> result) {
        if (vertexIndex == positions.length - 1) build();
        positions[++vertexIndex].set(x, y, z);
        result.setReturnValue((VertexConsumer)(Object)this);
    }
}
