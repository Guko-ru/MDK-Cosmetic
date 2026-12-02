package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.CollectorShipRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/** A tracked player's body and camera use the same render frame as the blocks under their feet. */
@Mixin(EntityRenderDispatcher.class)
abstract class CollectorShipEntityRenderMixin {
    @WrapMethod(method="render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private <E extends Entity> void collectorRelativeRender(E entity,double x,double y,double z,float yaw,float partial,
            PoseStack pose,MultiBufferSource buffers,int light,Operation<Void> original){
        var offset=CollectorShipRenderer.cameraOffset(entity,partial);
        if(offset!=null){x+=offset.x;y+=offset.y;z+=offset.z;}
        original.call(entity,x,y,z,yaw,partial,pose,buffers,light);
    }
}
