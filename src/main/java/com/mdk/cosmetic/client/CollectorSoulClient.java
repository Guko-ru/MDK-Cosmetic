package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.platform.Dist;
import com.mdk.cosmetic.platform.SubscribeEvent;
import com.mdk.cosmetic.platform.EventBusSubscriber;
import com.mdk.cosmetic.platform.client.ClientEvents.EntityRenderersEvent;

@EventBusSubscriber(modid=MDKCosmetic.MOD_ID,bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class CollectorSoulClient {
    private CollectorSoulClient() {}
    @SubscribeEvent public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(CollectorSoulModel.LAYER,CollectorSoulModel::createBodyLayer);
    }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(MDKCosmetic.COLLECTOR_SOUL_ENTITY.get(), CollectorSoulRenderer::new);
        event.registerEntityRenderer(MDKCosmetic.UNO_ENTITY.get(), UnoRenderer::new);
        event.registerEntityRenderer(MDKCosmetic.COLLECTOR_ECHO.get(), CollectorEchoRenderer::new);
        event.registerEntityRenderer(MDKCosmetic.COLLECTOR_HEART_ENTITY.get(),
                CollectorHeartRenderer::new);
    }
}
