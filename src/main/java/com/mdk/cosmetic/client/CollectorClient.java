package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;

import com.mdk.cosmetic.client.ForgeArmorRegistration;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import com.mdk.cosmetic.client.ForgeMenuScreens;

// Client-only entrypoint: dedicated servers never load model classes.
public final class CollectorClient {
    public CollectorClient(IEventBus modBus) {
        modBus.addListener((net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent e)->e.enqueueWork(()->{
            modBus.post(new ForgeArmorRegistration());
            modBus.post(new ForgeMenuScreens());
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
        // The blade atlas contains its beveled metal highlights and travelling inlays.
        // Use the level lightmap without darkening broad vertical faces a second time.
        modBus.addListener((net.minecraftforge.client.event.RegisterNamedRenderTypesEvent event) ->
                event.register("collector_sword_metal",
                        net.minecraft.client.renderer.RenderType.solid(),
                        net.minecraftforge.client.ForgeRenderTypes.ITEM_UNSORTED_UNLIT_TRANSLUCENT.get()));
        modBus.addListener(CollectorClient::registerItemColors);
        modBus.addListener(CollectorClient::registerScreens);
        modBus.addListener(CollectorEquipmentKeys::register);
        modBus.addListener(CollectorRadial::register);
        MinecraftForge.EVENT_BUS.addListener(CollectorRadial::render);
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.TickEvent.ClientTickEvent.Post e)->CollectorRadial.tick());
        modBus.addListener(CollectorHelpersClient::keys);
        modBus.addListener(CollectorHelpersClient::renderers);
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.TickEvent.ClientTickEvent.Post e)->CollectorHelpersClient.tick());
        MinecraftForge.EVENT_BUS.addListener(CollectorHelpersClient::worldRender);
        MinecraftForge.EVENT_BUS.addListener(CollectorHelpersClient::movement);
        MinecraftForge.EVENT_BUS.addListener(CollectorHelpersClient::interaction);
        MinecraftForge.EVENT_BUS.addListener(CollectorEquipmentKeys::onTick);
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> CollectorStyleClient.clear());
        modBus.addListener(CollectorClient::registerPlayerHelmetLayers);
        MinecraftForge.EVENT_BUS.addListener(CollectorTooltip::onTooltip);
        MinecraftForge.EVENT_BUS.addListener(CollectorDialogueOverlay::onRenderGui);
        MinecraftForge.EVENT_BUS.addListener(GreedVignetteOverlay::onRenderGui);
        MinecraftForge.EVENT_BUS.addListener(UnoEncounterOverlay::onRenderGui);
        MinecraftForge.EVENT_BUS.addListener(UnoEncounterOverlay::onCameraAngles);
    }

    private static void registerPlayerHelmetLayers(net.minecraftforge.client.event.EntityRenderersEvent.AddLayers event) {
        for (net.minecraft.client.resources.PlayerSkin.Model skin : event.getSkins()) {
            if (event.getPlayerSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer) {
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
                    ArmorMaterial.Layer layer, int layerIdx, int fallbackColor) {
                if (stack.is(MDKCosmetic.COLLECTOR_HELMET.get())) return 0;
                return layer.dyeable() ? CollectorTrimColors.color(stack) : 0xFFFFFFFF;
            }
        };
        event.registerItem(collectorArmorExtensions, MDKCosmetic.COLLECTOR_HELMET.get(),
                MDKCosmetic.COLLECTOR_CHESTPLATE.get(), MDKCosmetic.COLLECTOR_LEGGINGS.get(),
                MDKCosmetic.COLLECTOR_BOOTS.get());
    }
}
