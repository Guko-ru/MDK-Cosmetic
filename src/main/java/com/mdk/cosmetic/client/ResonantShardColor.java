package com.mdk.cosmetic.client;

import java.util.WeakHashMap;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

/** Tints the shard from the item resolver's wearer and pulses toward white. */
public final class ResonantShardColor {
    private static final int AMETHYST = 0xffae7bf1;
    private static final WeakHashMap<LivingEntity, Palette> WEARERS = new WeakHashMap<>();

    private static final class Palette {
        final EquipmentResonanceTheme theme = new EquipmentResonanceTheme(true);
        long tick = Long.MIN_VALUE;
        int color = AMETHYST;
    }

    private ResonantShardColor() {}

    public static int color(int index, LivingEntity wearer) {
        if (index != 0) return 0xffffffff;
        int base = wearer == null ? AMETHYST : armorColor(wearer);
        var client = Minecraft.getInstance();
        double time = client.level == null ? Util.getMillis() / 50.0
                : client.level.getGameTime() + client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double glint = (1 + Math.sin(time * Math.PI / 60)) * .5;
        return EquipmentResonanceTheme.mix(base, 0xfffbf6ff, .04 + .88 * glint * glint * glint);
    }

    private static int armorColor(LivingEntity wearer) {
        Palette palette = WEARERS.computeIfAbsent(wearer, unused -> new Palette());
        if (palette.tick != wearer.level().getGameTime()) {
            palette.tick = wearer.level().getGameTime();
            palette.theme.update(wearer);
            palette.color = palette.theme.hasArmor() ? 0xff000000 | palette.theme.dominantColor() : AMETHYST;
        }
        return palette.color;
    }
}
