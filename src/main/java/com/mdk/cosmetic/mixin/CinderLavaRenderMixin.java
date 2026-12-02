package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CinderVision;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Client-local sight beneath lava. Solid terrain and every other fluid keep their normal mesh. */
@Mixin(FluidRenderer.class)
public abstract class CinderLavaRenderMixin {
    @Inject(method="tesselate",at=@At("HEAD"),cancellable=true)
    private void cinder$clearLava(BlockAndTintGetter world,BlockPos pos,FluidRenderer.Output out,BlockState block,FluidState fluid,CallbackInfo result){
        if(fluid.is(FluidTags.LAVA)&&CinderVision.hidesLava())result.cancel();
    }
}
