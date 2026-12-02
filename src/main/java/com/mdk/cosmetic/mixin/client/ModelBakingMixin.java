package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import com.mdk.cosmetic.platform.client.FabricClientHooks;
import net.minecraft.client.resources.model.ModelBakery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelBakery.class)
public abstract class ModelBakingMixin {
    @Inject(method = "bakeModels", at = @At("RETURN"))
    private void mdk$wrapBakedModels(CallbackInfo ci) {
        var bakery = (ModelBakery) (Object) this;
        var event = new ClientEvents.ModelEvent.ModifyBakingResult(bakery.getBakedTopLevelModels());
        FabricClientHooks.fireSetupEvent(event);
        Events.dispatch(event);
    }
}

