package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import com.mdk.cosmetic.platform.ArmorDefinition;
import com.mdk.cosmetic.platform.FabricLifecycle;
import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.Dist;
import com.mdk.cosmetic.platform.client.ClientEvents.IClientItemExtensions;
import com.mdk.cosmetic.platform.client.ClientEvents.RegisterClientExtensionsEvent;
import com.mdk.cosmetic.platform.client.ClientEvents.RegisterColorHandlersEvent;
import com.mdk.cosmetic.platform.client.ClientEvents.RegisterMenuScreensEvent;

// Client-only entrypoint: dedicated servers never load model classes.
public final class CollectorClient implements net.fabricmc.api.ClientModInitializer {
    @Override
    public void onInitializeClient() {
        var registrations = new com.mdk.cosmetic.platform.FabricLifecycle();
        register(registrations);
        com.mdk.cosmetic.platform.SubscriberBindings.register(true, registrations);
        // A separate client phase installs renderer, input, and screen callbacks.
        com.mdk.cosmetic.platform.client.FabricClientHooks.initialize(registrations);
    }

    private void register(FabricLifecycle modBus) {
        modBus.addListener((com.mdk.cosmetic.platform.client.ClientEvents.FMLClientSetupEvent e)->e.enqueueWork(()->{
            var key=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"backpack_skin");
            for(var item:java.util.List.of(MDKCosmetic.COLLECTOR_BACKPACK_BASIC.get(),MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get()))
                net.minecraft.client.renderer.item.ItemProperties.register(item,key,(stack,level,entity,seed)->CollectorBackpackDesign.model(stack,entity) / 16f);
            var swordKey = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID, "sword_style");
            net.minecraft.client.renderer.item.ItemProperties.register(MDKCosmetic.COLLECTOR_SWORD.get(), swordKey,
                    (stack, level, entity, seed) -> CollectorStyleClient.model(stack, entity));
        }));
        com.mdk.cosmetic.client.eyes.EyeClient.register(modBus);
        WayfinderColors.register(modBus);
        CityClient.register(modBus);
        ShardGuardClient.register(modBus);
        ArchonClient.register(modBus);
        CinderClient.register(modBus);
        CollectorMachineClient.register(modBus);
        modBus.addListener(CollectorGeologyRendering::register);
        modBus.addListener(CollectorGeologyRendering::registerModels);
        modBus.addListener(CollectorIndustryCasingModels::registerModels);
        modBus.addListener(CollectorIndustryCasingModels::bake);
        CollectorShipScreen.register(modBus);
        CollectorShipViewClient.register(modBus);
        CollectorShipHarpoonClient.register(modBus);
        modBus.addListener(CollectorClient::registerClientExtensions);
        modBus.addListener(CollectorClient::registerItemColors);
        modBus.addListener(CollectorClient::registerScreens);
        modBus.addListener(CollectorEquipmentKeys::register);
        modBus.addListener(CollectorRadial::register);
        Events.BUS.addListener(CollectorRadial::render);
        Events.BUS.addListener((com.mdk.cosmetic.platform.client.ClientEvents.ClientTickEvent.Post e)->CollectorRadial.tick());
        modBus.addListener(CollectorHelpersClient::keys);
        modBus.addListener(CollectorHelpersClient::renderers);
        Events.BUS.addListener((com.mdk.cosmetic.platform.client.ClientEvents.ClientTickEvent.Post e)->CollectorHelpersClient.tick());
        Events.BUS.addListener(CollectorHelpersClient::worldRender);
        Events.BUS.addListener(CollectorHelpersClient::movement);
        Events.BUS.addListener(CollectorHelpersClient::interaction);
        Events.BUS.addListener(CollectorEquipmentKeys::onTick);
        Events.BUS.addListener((com.mdk.cosmetic.platform.client.ClientEvents.ClientPlayerNetworkEvent.LoggingOut e) -> CollectorStyleClient.clear());
        modBus.addListener(CollectorClient::registerPlayerHelmetLayers);
        Events.BUS.addListener(CollectorTooltip::onTooltip);
        Events.BUS.addListener(CollectorDialogueOverlay::onRenderGui);
        Events.BUS.addListener(GreedVignetteOverlay::onRenderGui);
        Events.BUS.addListener(UnoEncounterOverlay::onRenderGui);
        Events.BUS.addListener(UnoEncounterOverlay::onCameraAngles);
    }

    private static void registerPlayerHelmetLayers(com.mdk.cosmetic.platform.client.ClientEvents.EntityRenderersEvent.AddLayers event) {
        for (net.minecraft.client.resources.PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer) {
                renderer.addLayer(new CollectorHelmetHeadLayer<>(renderer));
                renderer.addLayer(new CollectorBackpackLayer(renderer));
                renderer.addLayer(new CollectorStyleClient.CarriedSword(renderer));
                renderer.addLayer(new CollectorHelpersClient.Orbit(renderer));
            }
        }
    }

    private static void registerScreens(RegisterMenuScreensEvent event) {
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

    private static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register(CollectorBackpackDesign::tint, MDKCosmetic.COLLECTOR_BACKPACK_BASIC.get(), MDKCosmetic.COLLECTOR_BACKPACK_REINFORCED.get());
        event.register(ResonantShardColor::color, MDKCosmetic.POWER_ESSENCE.get());
        // Generated armor item icons tint layer 1; the Collector 3D helmet tints only its secondary overlay (index 0).
        event.register((stack, tintIndex) -> tintIndex == 1
                ? CollectorTrimColors.color(stack) : 0xFFFFFFFF,
                MDKCosmetic.COLLECTOR_CHESTPLATE.get(), MDKCosmetic.COLLECTOR_LEGGINGS.get(),
                MDKCosmetic.COLLECTOR_BOOTS.get());
        event.register((stack, tintIndex) -> tintIndex == 0
                ? CollectorTrimColors.color(stack) : 0xFFFFFFFF, MDKCosmetic.COLLECTOR_HELMET.get());
        event.register((stack, tintIndex) -> tintIndex == 1 ? 0xFFF2E8FF : 0xFFFFFFFF,
                MDKCosmetic.COLLECTOR_BACKPACK_CRAFTING.get(),
                MDKCosmetic.COLLECTOR_BACKPACK_FURNACE.get(),
                MDKCosmetic.COLLECTOR_BACKPACK_TOTEM.get());
        event.register((stack, tintIndex) -> tintIndex == 1 ? 0xFFDDF4FF : 0xFFFFFFFF,
                MDKCosmetic.COLLECTOR_BACKPACK_MAGNET.get());
    }

    private static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        var plates = new CollectorArmorModel();
        final IClientItemExtensions collectorArmorExtensions = new IClientItemExtensions() {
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
                    ArmorDefinition.Layer layer, int layerIdx, int fallbackColor) {
                if (stack.is(MDKCosmetic.COLLECTOR_HELMET.get())) return 0;
                return layer.dyeable() ? CollectorTrimColors.color(stack) : 0xFFFFFFFF;
            }
        };
        event.registerItem(collectorArmorExtensions, MDKCosmetic.COLLECTOR_HELMET.get(),
                MDKCosmetic.COLLECTOR_CHESTPLATE.get(), MDKCosmetic.COLLECTOR_LEGGINGS.get(),
                MDKCosmetic.COLLECTOR_BOOTS.get());
    }
}
