package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorShipPlayerAnimation;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import com.mdk.cosmetic.client.EquipmentRenderData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class CollectorShipPilotModelMixin {
    @Inject(method="setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V",at=@At("TAIL"))
    private void collectorStandAtHelm(HumanoidRenderState state, CallbackInfo info){
        var actor = EquipmentRenderData.actor(state);
        if (actor != null) CollectorShipPlayerAnimation.pose((HumanoidModel<?>)(Object)this,actor,state.ageInTicks);
    }
}
