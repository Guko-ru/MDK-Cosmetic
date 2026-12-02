package com.mdk.cosmetic.platform;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

public final class FabricLifecycle {
    private static final List<ResourceKey<?>> REGISTRY_ORDER = List.of(
            Registries.SOUND_EVENT, Registries.MOB_EFFECT, Registries.ARMOR_MATERIAL,
            Registries.BLOCK, Registries.ENTITY_TYPE, Registries.ITEM,
            Registries.BLOCK_ENTITY_TYPE, Registries.MENU, Registries.FEATURE,
            Registries.STRUCTURE_TYPE, Registries.STRUCTURE_PIECE, Registries.STRUCTURE_PLACEMENT,
            Registries.CREATIVE_MODE_TAB
    );
    private final List<RegistryBatch<?>> registrations = new ArrayList<>();
    private final FabricEventBus listeners = new FabricEventBus();

    void register(RegistryBatch<?> batch) {
        if (registrations.contains(batch)) throw new IllegalStateException("Duplicate Fabric registry batch " + batch.key());
        registrations.add(batch);
    }

    public <E> void addListener(FabricEventBus.Listener<E> listener) {
        listeners.addListener(listener);
    }

    public FabricEventBus listeners() {
        return listeners;
    }

    public void fire(Object event) {
        listeners.post(event);
    }

    public void initialize() {
        for (var key : REGISTRY_ORDER) {
            for (var batch : registrations) {
                if (batch.key().equals(key)) batch.registerAll();
            }
        }
        for (var batch : registrations) {
            if (!REGISTRY_ORDER.contains(batch.key())) batch.registerAll();
        }
        fire(new LifecycleEvents.EntityAttributeCreationEvent());
        fire(new LifecycleEvents.BlockEntityTypeAddBlocksEvent());
        fire(new Networking.RegisterPayloadHandlersEvent());
        fire(new LifecycleEvents.FMLCommonSetupEvent());
    }
}

