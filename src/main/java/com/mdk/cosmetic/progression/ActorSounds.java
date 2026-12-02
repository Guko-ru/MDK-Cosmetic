package com.mdk.cosmetic.progression;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import com.mdk.cosmetic.platform.FabricLifecycle;
import com.mdk.cosmetic.platform.RegistryBatch;
import com.mdk.cosmetic.platform.RegistryEntry;

public final class ActorSounds {
    private static final RegistryBatch<SoundEvent> EVENTS = RegistryBatch.create(Registries.SOUND_EVENT, MDKCosmetic.MOD_ID);
    public static final RegistryEntry<SoundEvent,SoundEvent> SCOFF = sound("island_scoff"),
        BARGAIN = sound("island_bargain"), ORDER = sound("island_order"), WOUND = sound("crystal_wound"),
        FADE = sound("crystal_fade"), ASH = sound("ash_voice"), RIFT = sound("rift_voice"),
        RALLY = sound("war_chorus"), CAST = sound("charge"), IMPACT = sound("impact"),
        STEP = sound("armored_step"), SWEEP = sound("edge_sweep"), CITIZEN = sound("city_voice");
    private static RegistryEntry<SoundEvent,SoundEvent> sound(String path) {
        return EVENTS.register(path, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MDKCosmetic.MOD_ID,path)));
    }
    static void register(FabricLifecycle bus) { EVENTS.register(bus); }
    private ActorSounds() {}
}
