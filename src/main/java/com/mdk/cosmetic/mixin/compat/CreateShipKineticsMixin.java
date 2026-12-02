package com.mdk.cosmetic.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mdk.cosmetic.client.CollectorShipRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Detached block entities have no Flywheel chunk instance. Use Create's own buffered renderer here. */
@Pseudo
@Mixin(targets="com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer",remap=false)
abstract class CreateShipKineticsMixin {
    @ModifyExpressionValue(method="renderSafe",at=@At(value="INVOKE",target=
            "Ldev/engine_room/flywheel/api/visualization/VisualizationManager;supportsVisualization(Lnet/minecraft/world/level/LevelAccessor;)Z"),require=0)
    private boolean collectorRenderDetachedKinetics(boolean instanced){
        return instanced && !CollectorShipRenderer.renderingShip();
    }
}
