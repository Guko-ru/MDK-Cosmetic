package com.mdk.cosmetic.platform.client;

import net.minecraft.world.entity.player.PlayerModelType;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.FabricNetworking;
import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.FabricLifecycle;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.player.PlayerSkin;

public final class FabricClientHooks {
    private static FabricLifecycle lifecycle;

    private FabricClientHooks() {}

    public static void initialize(FabricLifecycle registrations) {
        if (lifecycle != null) throw new IllegalStateException("Client hooks already installed");
        lifecycle = registrations;
        com.mdk.cosmetic.client.CollectorWikiStructureView.registerPreview();
        com.mdk.cosmetic.client.MultiblockPreview.initialize();
        CollectorItemModels.initialize();
        CollectorObjModels.initialize();
        lifecycle.fire(new ClientEvents.FMLClientSetupEvent());
        lifecycle.fire(new ClientEvents.RegisterClientReloadListenersEvent(MDKCosmetic.MOD_ID));
        lifecycle.fire(new ClientEvents.RegisterKeyMappingsEvent());
        lifecycle.fire(new ClientEvents.RegisterMenuScreensEvent());
        lifecycle.fire(new ClientEvents.RegisterColorHandlersEvent.Item());
        lifecycle.fire(new ClientEvents.RegisterColorHandlersEvent.Block());
        lifecycle.fire(new ClientEvents.EntityRenderersEvent.RegisterLayerDefinitions());
        lifecycle.fire(new ClientEvents.EntityRenderersEvent.RegisterRenderers());
        lifecycle.fire(new ClientEvents.RegisterClientExtensionsEvent());
        FabricNetworking.initialize();


        ClientTickEvents.END_CLIENT_TICK.register(client -> Events.dispatch(new ClientEvents.ClientTickEvent.Post()));
        ClientPlayConnectionEvents.DISCONNECT.register((connection, client) ->
                Events.dispatch(new ClientEvents.ClientPlayerNetworkEvent.LoggingOut()));
        HudElementRegistry.addLast(net.minecraft.resources.Identifier.fromNamespaceAndPath("mdkcosmetic", "overlays"), (graphics, ticks) -> Events.dispatch(new ClientEvents.RenderGuiEvent.Post(graphics)));
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> Events.dispatch(new Events.ItemTooltipEvent(stack, lines)));
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
                Events.dispatch(new ClientEvents.ScreenEvent.Init.Post(screen)));
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> player) {
                lifecycle.fire(new ClientEvents.EntityRenderersEvent.AddLayers(player, PlayerModelType.WIDE));
            }
        });
        ModelLoadingPlugin.register(context -> {
            lifecycle.fire(new ClientEvents.ModelEvent.RegisterAdditional(model -> ContextualModel.register(context, model)));
            context.modifyBlockModelAfterBake().register((model, bake) -> {
                var event = new ClientEvents.ModelEvent.ModifyBakingResult(bake.state(), bake.baker(), model);
                lifecycle.fire(event);
                Events.dispatch(event);
                return event.model();
            });
        });
    }

    public static void fireSetupEvent(Object event) {
        if (lifecycle != null) lifecycle.fire(event);
    }
}

