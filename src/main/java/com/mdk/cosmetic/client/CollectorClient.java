package com.mdk.cosmetic.client;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.fml.common.Mod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

// Client-only entrypoint: dedicated servers never load model classes.
@Mod(value = MDKCosmetic.MOD_ID, dist = Dist.CLIENT)
public final class CollectorClient {
    public CollectorClient(IEventBus modBus) {
        modBus.addListener((net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent event) -> {
            event.register(com.mdk.cosmetic.eyes.BodyNetwork.Strike.TYPE,(packet,context) -> com.mdk.cosmetic.client.eyes.BodyClient.receive(packet));
            event.register(com.mdk.cosmetic.eyes.OrbitFacing.Pose.TYPE,(packet,context) -> com.mdk.cosmetic.client.eyes.BodyOrbitCamera.receive(packet));
        });

        com.mdk.cosmetic.client.eyes.EyeClient.register(modBus);
        WayfinderColors.register(modBus);
        CityClient.register(modBus);
        ShardGuardClient.register(modBus);
        ArchonClient.register(modBus);
        CinderClient.register(modBus);
        CollectorMachineClient.register(modBus);
        modBus.addListener(CollectorGeologyRendering::register);
        AdditionalModelsEvent.subscribe(CollectorGeologyRendering::registerModels);
        modBus.addListener(AdditionalModelsEvent::discover);
        AdditionalModelsEvent.subscribe(CollectorIndustryCasingModels::registerModels);
        modBus.addListener(CollectorIndustryCasingModels::bake);
        CollectorShipScreen.register(modBus);
        CollectorShipViewClient.register(modBus);
        CollectorShipHarpoonClient.register(modBus);
        modBus.addListener(CollectorClient::registerClientExtensions);
        modBus.addListener(MultiblockPreview::register);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterRangeSelectItemModelPropertyEvent event) -> {
            event.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"backpack_skin"),CollectorItemModels.BackpackSkin.CODEC);
            event.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"sword_style"),CollectorItemModels.SwordStyle.CODEC);
        });
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent event) -> {
            event.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"collector_equipment"),CollectorItemModels.Equipment.CODEC);
            var archon = new ArchonArmorItemRenderer();
            var cinder = new CinderArmorItemRenderer();
            for(var slot:java.util.List.of("helmet","chestplate","leggings","boots")) {
                CollectorItemModels.equipment(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"archon_"+slot),archon);
                CollectorItemModels.equipment(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cinder_"+slot),cinder);
            }
            CollectorItemModels.equipment(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"shard_guard_helmet"),new ShardGuardHelmetItemRenderer());
        });
        modBus.addListener(CollectorWikiStructureView::registerPreview);
        // The blade atlas contains its beveled metal highlights and travelling inlays.
        // Use the level lightmap without darkening broad vertical faces a second time.
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterNamedRenderTypesEvent event) ->
                event.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "collector_sword_metal"),
                        net.minecraft.client.renderer.chunk.ChunkSectionLayer.SOLID,
                        net.neoforged.neoforge.client.NeoForgeRenderTypes.ITEM_UNSORTED_UNLIT_TRANSLUCENT.get()));
        modBus.addListener((RegisterColorHandlersEvent.ItemTintSources event)->{
            event.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,"cosmetic_color"),CollectorItemModels.CosmeticTint.CODEC);
            registerItemColors();
        });
        modBus.addListener(CollectorClient::registerScreens);
        modBus.addListener(CollectorEquipmentKeys::register);
        modBus.addListener(CollectorRadial::register);
        NeoForge.EVENT_BUS.addListener(CollectorRadial::render);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e)->CollectorRadial.tick());
        modBus.addListener(CollectorHelpersClient::keys);
        modBus.addListener(CollectorHelpersClient::renderers);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e)->CollectorHelpersClient.tick());
        NeoForge.EVENT_BUS.addListener(CollectorHelpersClient::worldRender);
        NeoForge.EVENT_BUS.addListener(CollectorHelpersClient::movement);
        NeoForge.EVENT_BUS.addListener(CollectorHelpersClient::interaction);
        NeoForge.EVENT_BUS.addListener(CollectorEquipmentKeys::onTick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> CollectorStyleClient.clear());
        modBus.addListener(CollectorClient::registerPlayerHelmetLayers);
        NeoForge.EVENT_BUS.addListener(CollectorTooltip::onTooltip);
        NeoForge.EVENT_BUS.addListener(CollectorDialogueOverlay::onRenderGui);
        NeoForge.EVENT_BUS.addListener(GreedVignetteOverlay::onRenderGui);
        NeoForge.EVENT_BUS.addListener(UnoEncounterOverlay::onRenderGui);
        NeoForge.EVENT_BUS.addListener(UnoEncounterOverlay::onCameraAngles);
    }

    private static void registerPlayerHelmetLayers(net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event) {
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

    private static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        var plates = new CollectorArmorModel();
        final IClientItemExtensions collectorArmorExtensions = new IClientItemExtensions() {
            @Override
            public net.minecraft.client.model.Model getGenericArmorModel(ItemStack stack, net.minecraft.client.resources.model.EquipmentClientInfo.LayerType layer,
                    net.minecraft.client.model.Model defaultModel) {
                EquipmentSlot slot = ArmorRendering.slot(stack);
                return slot != EquipmentSlot.HEAD && defaultModel instanceof HumanoidModel<?> original
                        ? plates.bind(original, slot) : defaultModel;
            }

            @Override
            public int getDefaultDyeColor(ItemStack stack) {
                return CollectorTrimColors.color(stack);
            }

            @Override
            public int getArmorLayerTintColor(ItemStack stack,
                    net.minecraft.client.resources.model.EquipmentClientInfo.Layer layer, int layerIdx, int fallbackColor) {
                if (stack.is(MDKCosmetic.COLLECTOR_HELMET.get())) return 0;
                return layer.dyeable().isPresent() ? CollectorTrimColors.color(stack) : 0xFFFFFFFF;
            }
        };
        event.registerItem(collectorArmorExtensions, MDKCosmetic.COLLECTOR_HELMET.get(),
                MDKCosmetic.COLLECTOR_CHESTPLATE.get(), MDKCosmetic.COLLECTOR_LEGGINGS.get(),
                MDKCosmetic.COLLECTOR_BOOTS.get());
    }
}
