package com.mdk.cosmetic.client;

import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class AdditionalModelsEvent {
    private static volatile java.util.Map<ResourceLocation, net.minecraft.client.renderer.block.model.BlockStateModel> models = java.util.Map.of();
    public static net.minecraft.client.renderer.block.model.BlockStateModel model(ResourceLocation id) {
        var baked = baked(id);
        return baked != null ? baked : net.minecraft.client.Minecraft.getInstance().getModelManager().getMissingBlockStateModel();
    }
    static net.minecraft.client.renderer.block.model.BlockStateModel baked(ResourceLocation id) { return models.get(id); }
    public static void install(java.util.Map<ResourceLocation, net.minecraft.client.renderer.block.model.BlockStateModel> baked) { models = java.util.Map.copyOf(baked); }

    private static final List<Consumer<AdditionalModelsEvent>> LISTENERS = new ArrayList<>();
    private final Consumer<ResourceLocation> register;
    private AdditionalModelsEvent(Consumer<ResourceLocation> register) { this.register = register; }
    public static void subscribe(Consumer<AdditionalModelsEvent> listener) { LISTENERS.add(listener); }
    public static void discover(Consumer<ResourceLocation> register) {
        AdditionalModelsEvent event = new AdditionalModelsEvent(register);
        LISTENERS.forEach(listener -> listener.accept(event));
    }
    public void register(ResourceLocation model) { register.accept(model); }
}
