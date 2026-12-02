package com.mdk.cosmetic.platform;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** The Fabric entrypoints bind static event subscribers for their own physical side. */
public final class SubscriberBindings {
    private SubscriberBindings() {}

    private static final String[] COMMON = {
        "com.mdk.cosmetic.CollectorSaturationSync",
        "com.mdk.cosmetic.CollectorVoidPortalController",
        "com.mdk.cosmetic.MultitoolExcavation",
        "com.mdk.cosmetic.MultitoolTuning",
        "com.mdk.cosmetic.PedestalCombatPowers",
        "com.mdk.cosmetic.city.CityFloorRepair",
        "com.mdk.cosmetic.city.ExpeditionPaths",
        "com.mdk.cosmetic.progression.ArenaMatches",
        "com.mdk.cosmetic.progression.ArenaProtection"
    };
    private static final String[] CLIENT = {
        "com.mdk.cosmetic.client.ArenaRenderers",
        "com.mdk.cosmetic.client.CollectorBladeEffects",
        "com.mdk.cosmetic.client.CollectorShipPilotHands",
        "com.mdk.cosmetic.client.CollectorSoulClient",
        "com.mdk.cosmetic.client.CollectorStatusHud",
        "com.mdk.cosmetic.client.CollectorWikiScreen",
        "com.mdk.cosmetic.client.EncounterActorRenderers",
        "com.mdk.cosmetic.client.MultitoolControl",
        "com.mdk.cosmetic.client.MysteryAttachmentPreview",
        "com.mdk.cosmetic.client.MysterySkinModels",
        "com.mdk.cosmetic.client.ProgressionMistClient",
        "com.mdk.cosmetic.client.VoidTraderRenderer",
        "com.mdk.cosmetic.client.eyes.BodyClient",
        "com.mdk.cosmetic.client.eyes.BodyInteractions",
        "com.mdk.cosmetic.client.eyes.BodyOrbitCamera",
        "com.mdk.cosmetic.client.eyes.DualCombatClient",
        "com.mdk.cosmetic.client.eyes.DualSlashEffects",
        "com.mdk.cosmetic.client.eyes.FirstPersonBody",
        "com.mdk.cosmetic.client.eyes.OrbitCrosshair",
        "com.mdk.cosmetic.endcity.ArchonCitizenRenderer"
    };

    public static void register(boolean client, FabricLifecycle lifecycle) {
        for (String name : client ? CLIENT : COMMON) {
            try {
                Class<?> type = Class.forName(name, false, SubscriberBindings.class.getClassLoader());
                var subscriber = type.getAnnotation(EventBusSubscriber.class);
                FabricEventBus bus = subscriber.bus() == EventBusSubscriber.Bus.MOD ? lifecycle.listeners() : Events.BUS;
                for (Method method : type.getDeclaredMethods()) {
                    var annotation = method.getAnnotation(SubscribeEvent.class);
                    if (annotation == null) continue;
                    if (!Modifier.isStatic(method.getModifiers()) || method.getParameterCount() != 1)
                        throw new IllegalStateException("Invalid subscriber " + method);
                    method.setAccessible(true);
                    bus.register(method.getParameterTypes()[0], annotation.priority().ordinal(), annotation.receiveCanceled(),
                            event -> invoke(method, event));
                }
            } catch (ClassNotFoundException ex) {
                throw new IllegalStateException("A mod subscriber could not be loaded: " + name, ex);
            }
        }
    }

    private static void invoke(Method method, Object event) {
        try {
            method.invoke(null, event);
        } catch (InvocationTargetException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException("Subscriber failed: " + method, cause);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Subscriber could not be called: " + method, ex);
        }
    }
}
