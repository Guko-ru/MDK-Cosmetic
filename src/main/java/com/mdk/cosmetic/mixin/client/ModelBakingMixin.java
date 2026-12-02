package com.mdk.cosmetic.mixin.client;

import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.client.ClientEvents;
import com.mdk.cosmetic.platform.client.FabricClientHooks;
import net.minecraft.client.resources.model.ModelBakery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ModelBakery.class, priority = 900)
public abstract class ModelBakingMixin {
    @Inject(method = "bakeModels", at = @At("RETURN"))
    private void mdk$wrapBakedModels(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<ModelBakery.BakingResult> cir) {
        var result = cir.getReturnValue();
        var blocks = result.blockStateModels();
        var all = new java.util.HashMap<>(blocks);
        var models = (net.fabricmc.fabric.impl.client.model.loading.BakedModelsHooks) (Object) result;
        var additional = models.fabric_getExtraModels();
        if (additional != null) additional.forEach((id, model) -> all.put(
                com.mdk.cosmetic.platform.client.ContextualModel.standalone(id), model));
        var event = new ClientEvents.ModelEvent.ModifyBakingResult(all);
        FabricClientHooks.fireSetupEvent(event);
        Events.dispatch(event);
        blocks.replaceAll((id, model) -> all.getOrDefault(id, model));
    }
}
