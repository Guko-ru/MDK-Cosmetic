package com.mdk.cosmetic.client;

import net.neoforged.neoforge.common.NeoForge;
import com.mdk.cosmetic.MDKCosmetic;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
public final class CollectorMachineClient {
    public static void register(IEventBus bus){bus.addListener(CollectorMachineClient::renderers);CollectorShipStationRenderer.registerModels(bus);CollectorShipLadderRenderer.registerModels(bus);CollectorShipCannonRenderer.registerModels(bus);}
    private static void renderers(EntityRenderersEvent.RegisterRenderers e){
        e.registerBlockEntityRenderer(MDKCosmetic.COLLECTOR_SOUL_STORAGE_BE.get(),CollectorMachineRenderer::new);
        e.registerBlockEntityRenderer(MDKCosmetic.COLLECTOR_MEMORY_CORE_BE.get(),CollectorMachineRenderer::new);
        e.registerBlockEntityRenderer(MDKCosmetic.COLLECTOR_LINK_BE.get(),CollectorMachineRenderer::new);
        e.registerBlockEntityRenderer(MDKCosmetic.ESSENCE_WORKTABLE_BE.get(), ExchangeRenderer::new);
        e.registerBlockEntityRenderer(MDKCosmetic.COLLECTOR_AUTOCRAFT_SPIRE_BE.get(), CollectorAutocraftSpireRenderer::new);
        e.registerBlockEntityRenderer(com.mdk.cosmetic.CollectorSpawnerRegistry.ENTITY.get(), CollectorSpawnerRenderer::new);
        e.registerBlockEntityRenderer(com.mdk.cosmetic.CollectorMonitorRegistry.ENTITY.get(), CollectorMonitorRenderer::new);
        e.registerBlockEntityRenderer(com.mdk.cosmetic.CollectorSacrificialFrame.ENTITY.get(), CollectorSacrificialFieldRenderer::new);
        CollectorIndustryRendering.register(e);
        e.registerBlockEntityRenderer(com.mdk.cosmetic.CollectorWeaponPedestal.ENTITY.get(), CollectorPedestalRenderer::new);
        e.registerBlockEntityRenderer(com.mdk.cosmetic.CollectorShipStationBlockEntity.TYPE.get(), CollectorShipStationRenderer::new);
        e.registerBlockEntityRenderer(com.mdk.cosmetic.CollectorShipLadder.ENTITY.get(), CollectorShipLadderRenderer::new);
        e.registerBlockEntityRenderer(com.mdk.cosmetic.CollectorShipCannon.ENTITY.get(),CollectorShipCannonRenderer::new);
        e.registerEntityRenderer(com.mdk.cosmetic.CollectorShipCannon.PROJECTILE.get(),CollectorShipCannonRenderer.Projectile::new);
        e.registerEntityRenderer(com.mdk.cosmetic.CollectorCannonOperatorSeat.TYPE.get(),net.minecraft.client.renderer.entity.NoopRenderer::new);
    }
}
