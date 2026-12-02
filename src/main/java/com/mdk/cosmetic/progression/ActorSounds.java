package com.mdk.cosmetic.progression;
import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
public final class ActorSounds {
    private static final DeferredRegister<SoundEvent> EVENTS = com.mdk.cosmetic.platform.ContextualRegister.forKey(Registries.SOUND_EVENT, MDKCosmetic.MOD_ID);
    public static final DeferredHolder<SoundEvent,SoundEvent> SCOFF = sound("island_scoff"),
        BARGAIN = sound("island_bargain"), ORDER = sound("island_order"), WOUND = sound("crystal_wound"),
        FADE = sound("crystal_fade"), ASH = sound("ash_voice"), RIFT = sound("rift_voice"),
        RALLY = sound("war_chorus"), CAST = sound("charge"), IMPACT = sound("impact"),
        STEP = sound("armored_step"), SWEEP = sound("edge_sweep"), CITIZEN = sound("city_voice");
    private static DeferredHolder<SoundEvent,SoundEvent> sound(String path) {
        return EVENTS.register(path, () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID,path)));
    }
    static void register(IEventBus bus) { EVENTS.register(bus); }
    private ActorSounds() {}
}
