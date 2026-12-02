package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;

import com.mdk.cosmetic.client.ForgeArmorRegistration;
import com.mdk.cosmetic.client.ForgeMenuScreens;

// Client-only entrypoint: dedicated servers never load model classes.
public final class CollectorClient {
    public CollectorClient(BusGroup modBus) {
        net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent.getBus(modBus).addListener((net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent e)->e.enqueueWork(()->{
            ForgeArmorRegistration.getBus(modBus).post(new ForgeArmorRegistration());
            ForgeMenuScreens.getBus(modBus).post(new ForgeMenuScreens());
            registerItemColors();
        }));
        com.mdk.cosmetic.client.eyes.EyeClient.register(modBus);
        WayfinderColors.register(modBus);
        CityClient.register(modBus);
        ShardGuardClient.register(modBus);
        ArchonClient.register(modBus);
        CinderClient.register(modBus);
        CollectorMachineClient.register(modBus);
        net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers.BUS.addListener(CollectorGeologyRendering::register);
        net.minecraftforge.client.event.RegisterPictureInPictureRendererEvent.BUS.addListener(CollectorWikiStructureView::registerPreview);
        AdditionalModelsEvent.subscribe(CollectorGeologyRendering::registerModels);
        AdditionalModelsEvent.subscribe(CollectorIndustryCasingModels::registerModels);
        net.minecraftforge.client.event.ModelEvent.ModifyBakingResult.BUS.addListener(CollectorIndustryCasingModels::bake);
        CollectorShipScreen.register(modBus);
        CollectorShipViewClient.register(modBus);
        CollectorShipHarpoonClient.register(modBus);
        com.mdk.cosmetic.client.ForgeArmorRegistration.getBus(modBus).addListener(CollectorClient::registerClientExtensions);
        // The blade atlas contains its beveled metal highlights and travelling inlays.
        // Use the level lightmap without darkening broad vertical faces a second time.
        net.minecraftforge.client.event.RegisterNamedRenderTypesEvent.BUS.addListener((net.minecraftforge.client.event.RegisterNamedRenderTypesEvent event) ->
                event.register(net.minecraft.resources.Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "collector_sword_metal"),
                        net.minecraft.client.renderer.chunk.ChunkSectionLayer.SOLID,
                        net.minecraftforge.client.ForgeRenderTypes.ITEM_UNSORTED_UNLIT_TRANSLUCENT.get()));
        com.mdk.cosmetic.client.ForgeMenuScreens.getBus(modBus).addListener(CollectorClient::registerScreens);
        net.minecraftforge.client.event.RegisterKeyMappingsEvent.BUS.addListener(CollectorEquipmentKeys::register);
        net.minecraftforge.client.event.RegisterKeyMappingsEvent.BUS.addListener(CollectorRadial::register);
        com.mdk.cosmetic.client.ForgeGuiEvent.Post.BUS.addListener(CollectorRadial::render);
        net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener((net.minecraftforge.event.TickEvent.ClientTickEvent.Post e)->CollectorRadial.tick());
        net.minecraftforge.client.event.RegisterKeyMappingsEvent.BUS.addListener(CollectorHelpersClient::keys);
        net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers.BUS.addListener(CollectorHelpersClient::renderers);
        net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener((net.minecraftforge.event.TickEvent.ClientTickEvent.Post e)->CollectorHelpersClient.tick());
        com.mdk.cosmetic.client.RenderLevelStageEvent.BUS.addListener(CollectorHelpersClient::worldRender);
        net.minecraftforge.client.event.MovementInputUpdateEvent.BUS.addListener(CollectorHelpersClient::movement);
        net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered.UseItem.BUS.addListener((java.util.function.Predicate<net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered.UseItem>)CollectorHelpersClient::interaction);
        net.minecraftforge.event.TickEvent.ClientTickEvent.Post.BUS.addListener(CollectorEquipmentKeys::onTick);
        net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut.BUS.addListener((net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> CollectorStyleClient.clear());
        net.minecraftforge.client.event.EntityRenderersEvent.AddLayers.BUS.addListener(CollectorClient::registerPlayerHelmetLayers);
        net.minecraftforge.event.entity.player.ItemTooltipEvent.BUS.addListener(CollectorTooltip::onTooltip);
        com.mdk.cosmetic.client.ForgeGuiEvent.Post.BUS.addListener(CollectorDialogueOverlay::onRenderGui);
        com.mdk.cosmetic.client.ForgeGuiEvent.Post.BUS.addListener(GreedVignetteOverlay::onRenderGui);
        com.mdk.cosmetic.client.ForgeGuiEvent.Post.BUS.addListener(UnoEncounterOverlay::onRenderGui);
        net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles.BUS.addListener(UnoEncounterOverlay::onCameraAngles);
    }

    private static void registerPlayerHelmetLayers(net.minecraftforge.client.event.EntityRenderersEvent.AddLayers event) {
        for (net.minecraft.world.entity.player.PlayerModelType skin : event.getModelTypes()) {
            if (event.getPlayerRenderer(skin) instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer<?> renderer) {
                renderer.addLayer(new CollectorHelmetHeadLayer<>(renderer));
                renderer.addLayer(new CollectorBackpackLayer(renderer));
                renderer.addLayer(new CollectorStyleClient.CarriedSword(renderer));
                renderer.addLayer(new CollectorHelpersClient.Orbit(renderer));
            }
        }
    }

    private static void registerScreens(ForgeMenuScreens event) {
        event.register(com.mdk.cosmetic.CollectorEssenceIndustry.MENU.get(), CollectorExtractorScreen::new);
        event.register(com.mdk.cosmetic.CollectorWeaponPedestal.MENU.get(), CollectorPedestalScreen::new);
        event.register(com.mdk.cosmetic.CollectorEssenceIndustry.PROCESSOR_MENU.get(), CollectorLiquidProcessorScreen::new);
        event.register(com.mdk.cosmetic.CollectorSpawnerRegistry.MENU.get(), CollectorSpawnerScreen::new);
        event.register(com.mdk.cosmetic.CollectorAutomationRegistry.RECYCLER_MENU.get(), CollectorRecyclerScreen::new);
        event.register(com.mdk.cosmetic.CollectorAutomationRegistry.PORT_MENU.get(), CollectorTransferScreen::new);
        event.register(com.mdk.cosmetic.CollectorFarm.MENU.get(), CollectorFarmScreen::new);
        event.register(com.mdk.cosmetic.CollectorGeology.MENU.get(), CollectorGeologyScreen::new);
        event.register(com.mdk.cosmetic.CollectorDevices.MENU.get(), CollectorWayfinderScreen::new);
        event.register(MDKCosmetic.ESSENCE_WORKTABLE_MENU.get(), EssenceWorktableScreen::new);
        event.register(MDKCosmetic.COLLECTOR_LINK_MENU.get(), CollectorLinkScreen::new);
        event.register(MDKCosmetic.COLLECTOR_MEMORY_MENU.get(), CollectorMemoryScreen::new);
        event.register(MDKCosmetic.COLLECTOR_BACKPACK_MENU.get(), CollectorBackpackScreen::new);
        event.register(MDKCosmetic.COLLECTOR_EQUIPPED_BACKPACK_MENU.get(), CollectorBackpackScreen::new);
        event.register(MDKCosmetic.COLLECTOR_EQUIPMENT_MENU.get(), CollectorEquipmentScreen::new);
        event.register(MDKCosmetic.COLLECTOR_SMELTER_MENU.get(), CollectorSmelterScreen::new);
    }

    private static void registerItemColors() {
        CollectorItemModels.tint(CollectorBackpackDesign::tint, MDKCosmetic.COLLECTOR_BACKPACK_BASIC.get(), MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get());
        // Generated armor item icons tint layer 1; the Collector 3D helmet tints only its secondary overlay (index 0).
        CollectorItemModels.tint((stack, tintIndex) -> tintIndex == 1
                ? CollectorTrimColors.color(stack) : 0xFFFFFFFF,
                MDKCosmetic.COLLECTOR_CHESTPLATE.get(), MDKCosmetic.COLLECTOR_LEGGINGS.get(),
                MDKCosmetic.COLLECTOR_BOOTS.get());
        CollectorItemModels.tint((stack, tintIndex) -> tintIndex == 0
                ? CollectorTrimColors.color(stack) : 0xFFFFFFFF, MDKCosmetic.COLLECTOR_HELMET.get());
        CollectorItemModels.tint((stack, tintIndex) -> tintIndex == 1 ? 0xFFF2E8FF : 0xFFFFFFFF,
                MDKCosmetic.COLLECTOR_BACKPACK_CRAFTING.get(),
                MDKCosmetic.COLLECTOR_BACKPACK_FURNACE.get(),
                MDKCosmetic.COLLECTOR_BACKPACK_TOTEM.get());
        CollectorItemModels.tint((stack, tintIndex) -> tintIndex == 1 ? 0xFFDDF4FF : 0xFFFFFFFF,
                MDKCosmetic.COLLECTOR_BACKPACK_MAGNET.get());
    }

    private static void registerClientExtensions(ForgeArmorRegistration event) {
        var plates = new CollectorArmorModel();
        final ForgeArmorExtensions.Appearance collectorArmorExtensions = new ForgeArmorExtensions.Appearance() {
            @Override
            public net.minecraft.client.model.Model getGenericArmorModel(LivingEntity entity, ItemStack stack,
                    EquipmentSlot slot, HumanoidModel<?> original) {
                return slot == EquipmentSlot.HEAD ? original : plates.bind(original, slot);
            }

            @Override
            public int getDefaultDyeColor(ItemStack stack) {
                return CollectorTrimColors.color(stack);
            }

            @Override
            public int getArmorLayerTintColor(ItemStack stack, LivingEntity entity,
                    EquipmentClientInfo.Layer layer, int layerIdx, int fallbackColor) {
                if (stack.is(MDKCosmetic.COLLECTOR_HELMET.get())) return 0;
                return layer.dyeable().isPresent() ? CollectorTrimColors.color(stack) : 0xFFFFFFFF;
            }
        };
        event.registerItem(collectorArmorExtensions, MDKCosmetic.COLLECTOR_HELMET.get(),
                MDKCosmetic.COLLECTOR_CHESTPLATE.get(), MDKCosmetic.COLLECTOR_LEGGINGS.get(),
                MDKCosmetic.COLLECTOR_BOOTS.get());
    }
}
