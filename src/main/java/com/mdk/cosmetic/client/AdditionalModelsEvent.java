package com.mdk.cosmetic.client;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
/** Registers standalone machine parts through the native model bake cycle. */
public final class AdditionalModelsEvent {
    private static final Map<Identifier, StandaloneModelKey<BlockStateModel>> KEYS = new ConcurrentHashMap<>();
    private static final ArrayList<Consumer<AdditionalModelsEvent>> LISTENERS = new ArrayList<>();
    private final ModelEvent.RegisterStandalone event;
    private final Set<Identifier> registered = new HashSet<>();
    private AdditionalModelsEvent(ModelEvent.RegisterStandalone event) { this.event = event; }
    public static void subscribe(Consumer<AdditionalModelsEvent> listener) { LISTENERS.add(listener); }
    public static void discover(ModelEvent.RegisterStandalone event) {
        var registration = new AdditionalModelsEvent(event);
        LISTENERS.forEach(listener -> listener.accept(registration));
    }
    public void register(Identifier id) {
        if (!registered.add(id)) return;
        var key = KEYS.computeIfAbsent(id, model -> new StandaloneModelKey<BlockStateModel>(model::toString));
        event.register(key, SimpleUnbakedStandaloneModel.blockStateModel(id));
    }
    static BlockStateModel baked(ModelEvent.ModifyBakingResult event, Identifier id) {
        return event.getBakingResult().standaloneModels().get(KEYS.get(id));
    }
    public static BlockStateModel model(Identifier id) {
        var manager = Minecraft.getInstance().getModelManager();
        var key = KEYS.get(id);
        var model = key == null ? null : manager.getStandaloneModel(key);
        return model == null ? manager.getMissingBlockStateModel() : model;
    }
}
