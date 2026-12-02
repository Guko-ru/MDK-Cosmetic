package com.mdk.cosmetic.client;

import net.minecraft.resources.Identifier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class AdditionalModelsEvent {
    private static volatile java.util.Map<Identifier, net.minecraft.client.renderer.block.dispatch.BlockStateModel> models = java.util.Map.of();
    public static net.minecraft.client.renderer.block.dispatch.BlockStateModel model(Identifier id) {
        var baked = baked(id);
        return baked != null ? baked : net.minecraft.client.Minecraft.getInstance().getModelManager().getBlockStateModelSet().missingModel();
    }
    static net.minecraft.client.renderer.block.dispatch.BlockStateModel baked(Identifier id) { return models.get(id); }
    public static void install(java.util.Map<Identifier, net.minecraft.client.renderer.block.dispatch.BlockStateModel> baked) { models = java.util.Map.copyOf(baked); }

    private static final List<Consumer<AdditionalModelsEvent>> LISTENERS = new ArrayList<>();
    private static final java.util.Map<Identifier,
            net.neoforged.neoforge.client.model.standalone.StandaloneModelKey<net.minecraft.client.renderer.block.dispatch.BlockStateModel>> NATIVE_KEYS = new java.util.HashMap<>();

    static void registerNative(net.neoforged.neoforge.client.event.ModelEvent.RegisterStandalone event) {
        discover(id -> {
            var key = NATIVE_KEYS.computeIfAbsent(id,
                value -> new net.neoforged.neoforge.client.model.standalone.StandaloneModelKey<>(value::toString));
            event.register(key, net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel.blockStateModel(id));
        });
    }

    static void loadNative(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
        var prepared = new java.util.HashMap<Identifier, net.minecraft.client.renderer.block.dispatch.BlockStateModel>();
        NATIVE_KEYS.forEach((id, key) -> {
            var baked = event.getBakingResult().standaloneModels().get(key);
            if (baked != null) prepared.put(id, baked);
        });
        install(prepared);
    }

    private final Consumer<Identifier> register;
    private AdditionalModelsEvent(Consumer<Identifier> register) { this.register = register; }
    public static void subscribe(Consumer<AdditionalModelsEvent> listener) { LISTENERS.add(listener); }
    public static void discover(Consumer<Identifier> register) {
        AdditionalModelsEvent event = new AdditionalModelsEvent(register);
        LISTENERS.forEach(listener -> listener.accept(event));
    }
    public void register(Identifier model) { register.accept(model); }
}
