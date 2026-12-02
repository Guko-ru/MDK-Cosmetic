package com.mdk.cosmetic.client;

import com.mdk.cosmetic.progression.ProgressionMist.Sight;
import com.mdk.cosmetic.progression.ProgressionMistPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = "mdkcosmetic", value = Dist.CLIENT)
public final class ProgressionMistClient {
    private static ProgressionMistPayload packet;
    private static ClientLevel level;
    private static Profile previous, target;
    private static int transition;

    private ProgressionMistClient() {}

    public static void receive(ProgressionMistPayload update) {
        packet = update;
    }

    public static Sight sight() {
        var world = Minecraft.getInstance().level;
        return packet != null && world != null && packet.dimension().equals(world.dimension().identifier())
                ? packet.sight() : Sight.CLEAR;
    }

    @SubscribeEvent
    public static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        packet = null;
        level = null;
        previous = target = null;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var world = Minecraft.getInstance().level;
        var next = profile(sight());
        if (world != level) {
            level = world;
            previous = target = next;
            transition = 10;
        } else if (next != target) {
            previous = target;
            target = next;
            transition = 0;
        } else if (transition < 10) {
            transition++;
        }
    }

    @SubscribeEvent
    public static void color(ViewportEvent.ComputeFogColor event) {
        if (!mistCanRender(Minecraft.getInstance().gameRenderer.mainCamera())) return;
        var profile = blend((float) event.getPartialTick());
        if (profile == null) return;
        float strength = profile.strength;
        event.setRed(Mth.lerp(strength, event.getRed(), profile.red));
        event.setGreen(Mth.lerp(strength, event.getGreen(), profile.green));
        event.setBlue(Mth.lerp(strength, event.getBlue(), profile.blue));
    }

    @SubscribeEvent
    public static void handleDistance(ViewportEvent.RenderFog event) { distance(event); }

    public static boolean distance(ViewportEvent.RenderFog event) {
        boolean canceled = false;
        listener: {
            if (event.getType() != FogType.NONE || !mistCanRender(Minecraft.getInstance().gameRenderer.mainCamera())) break listener;
            var profile = blend((float) event.getPartialTick());
            if (profile == null) break listener;
            float weight = profile.strength;
            float far = Mth.lerp(weight, event.getFarPlaneDistance(), Math.min(event.getFarPlaneDistance(), profile.far));
            float near = Math.min(far * .75f, Mth.lerp(weight, event.getNearPlaneDistance(), profile.near));
            event.setNearPlaneDistance(near);
            event.setFarPlaneDistance(far);
            event.getFogData().skyEnd = Mth.lerp(weight * .95f, event.getFogData().skyEnd, Math.min(event.getFogData().skyEnd, profile.far));
            event.getFogData().cloudEnd = Math.min(event.getFogData().cloudEnd, far);
            canceled = true;
        
        }
        return canceled;
    }

    @SubscribeEvent
    public static void composite(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel event) {
        if ((!(event instanceof RenderLevelStageEvent.AfterLevel)) || level == null
                || level != Minecraft.getInstance().level || !mistCanRender(Minecraft.getInstance().gameRenderer.mainCamera())) return;
        var profile = blend(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        if (profile == null) return;
        CityMistComposite.render(event, profile.strength, profile.near, profile.far,
                profile.red, profile.green, profile.blue, sight() == Sight.BLUE);
    }

    private static Profile blend(float partial) {
        if (previous == null && target == null) return null;
        if (transition >= 10) return target;
        float t = Mth.clamp((transition + partial) / 10f, 0, 1);
        if (previous == null) return target.withStrength(t);
        if (target == null) return previous.withStrength(1 - t);
        return new Profile(Mth.lerp(t, previous.red, target.red), Mth.lerp(t, previous.green, target.green),
                Mth.lerp(t, previous.blue, target.blue), Mth.lerp(t, previous.near, target.near),
                Mth.lerp(t, previous.far, target.far), 1);
    }

    private static boolean mistCanRender(Camera camera) {
        return camera.getFluidInCamera() == FogType.NONE
                && (!(camera.entity() instanceof LivingEntity living)
                        || !living.hasEffect(MobEffects.BLINDNESS) && !living.hasEffect(MobEffects.DARKNESS));
    }

    private static Profile profile(Sight sight) {
        return switch (sight) {
            case CLEAR -> null;
            case RED -> Profile.RED;
            case ASH -> Profile.ASH;
            case VIOLET -> Profile.VIOLET;
            case DENSE_BLUE -> Profile.DENSE_BLUE;
            case BLUE -> Profile.BLUE;
        };
    }

    private record Profile(float red, float green, float blue, float near, float far, float strength) {
        private static final Profile RED = new Profile(.27f, .018f, .038f, 0, 8, 1);
        private static final Profile ASH = new Profile(.35f, .14f, .073f, 20, 84, 1);
        private static final Profile VIOLET = new Profile(.24f, .14f, .34f, 22, 108, 1);
        private static final Profile DENSE_BLUE = new Profile(.022f, .088f, .21f, 0, 6, 1);
        private static final Profile BLUE = new Profile(.065f, .29f, .51f, 27, 132, 1);

        private Profile withStrength(float value) {
            return new Profile(red, green, blue, near, far, value);
        }
    }
}
