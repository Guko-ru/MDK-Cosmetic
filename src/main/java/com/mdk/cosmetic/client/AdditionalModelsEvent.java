package com.mdk.cosmetic.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.resources.model.ModelResourceLocation;

public final class AdditionalModelsEvent {
    private static final List<Consumer<AdditionalModelsEvent>> LISTENERS = new ArrayList<>();
    private final Consumer<ModelResourceLocation> register;
    private AdditionalModelsEvent(Consumer<ModelResourceLocation> register) { this.register = register; }
    public static void subscribe(Consumer<AdditionalModelsEvent> listener) { LISTENERS.add(listener); }
    public static void discover(Consumer<ModelResourceLocation> register) {
        AdditionalModelsEvent event = new AdditionalModelsEvent(register);
        LISTENERS.forEach(listener -> listener.accept(event));
    }
    public void register(ModelResourceLocation model) { register.accept(model); }
}
