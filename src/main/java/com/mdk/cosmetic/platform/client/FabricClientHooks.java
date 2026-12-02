package com.mdk.cosmetic.platform.client;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.FabricNetworking;
import com.mdk.cosmetic.platform.Events;
import com.mdk.cosmetic.platform.FabricLifecycle;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;

public final class FabricClientHooks {
    private static FabricLifecycle lifecycle;

    private FabricClientHooks() {}

    public static void initialize(FabricLifecycle registrations) {
        if (lifecycle != null) throw new IllegalStateException("Client hooks already installed");
        lifecycle = registrations;
        com.mdk.cosmetic.client.CollectorWikiStructureView.registerPreview();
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
        HudRenderCallback.EVENT.register((graphics, ticks) -> Events.dispatch(new ClientEvents.RenderGuiEvent.Post(graphics)));
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> Events.dispatch(new Events.ItemTooltipEvent(stack, lines)));
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
                Events.dispatch(new ClientEvents.ScreenEvent.Init.Post(screen)));
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerRenderer player) {
                lifecycle.fire(new ClientEvents.EntityRenderersEvent.AddLayers(player, PlayerSkin.Model.WIDE));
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
        WorldRenderEvents.AFTER_ENTITIES.register(context -> Events.dispatch(
                new ClientEvents.RenderLevelStageEvent(ClientEvents.RenderLevelStageEvent.Stage.AFTER_ENTITIES, context)));
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(context -> Events.dispatch(
                new ClientEvents.RenderLevelStageEvent(ClientEvents.RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES, context)));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> Events.dispatch(
                new ClientEvents.RenderLevelStageEvent(ClientEvents.RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS, context)));
        WorldRenderEvents.LAST.register(context -> Events.dispatch(
                new ClientEvents.RenderLevelStageEvent(ClientEvents.RenderLevelStageEvent.Stage.AFTER_LEVEL, context)));
    }

    public static void fireSetupEvent(Object event) {
        if (lifecycle != null) lifecycle.fire(event);
    }
}

