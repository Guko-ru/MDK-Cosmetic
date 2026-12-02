package com.mdk.cosmetic.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mdk.cosmetic.client.CollectorShipRenderer;
import com.mdk.cosmetic.client.EquipmentRenderData;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;

/** A tracked player's body and camera use the same render frame as the blocks under their feet. */
@Mixin(EntityRenderDispatcher.class)
abstract class CollectorShipEntityRenderMixin {
    @WrapMethod(method="submit")
    private void collectorRelativeRender(EntityRenderState state, CameraRenderState camera, double x, double y, double z,
            PoseStack pose, SubmitNodeCollector submissions, Operation<Void> original){
        var actor = state instanceof EquipmentRenderData data ? data.mdk$getActor() : null;
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var offset=CollectorShipRenderer.cameraOffset(actor,partial);
        if(offset!=null){x+=offset.x;y+=offset.y;z+=offset.z;}
        original.call(state,camera,x,y,z,pose,submissions);
    }
}
