package com.mdk.cosmetic.client;

import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;




/** Resolves the wearer before ItemRenderer calls the ownerless quad tint callback. */

public final class ResonantShardColor {

    private static final int AMETHYST = 0xffae7bf1;

    private static final WeakHashMap<LivingEntity, Palette> WEARERS = new WeakHashMap<>();

    private static final WeakHashMap<ItemStack, Integer> STACK_COLORS = new WeakHashMap<>();

    private static final class Palette {

        final EquipmentResonanceTheme theme = new EquipmentResonanceTheme(true);

        long tick = Long.MIN_VALUE;

        int color = AMETHYST;

    }



    private ResonantShardColor() {}



    public static void prepare(ItemStack stack, LivingEntity wearer) {

        if (wearer == null) {

            STACK_COLORS.remove(stack);

            return;

        }

        Palette palette = WEARERS.computeIfAbsent(wearer, unused -> new Palette());

        if (palette.tick != wearer.level().getGameTime()) {

            palette.tick = wearer.level().getGameTime();

            palette.theme.update(wearer);

            palette.color = palette.theme.hasArmor() ? 0xff000000 | palette.theme.dominantColor() : AMETHYST;

        }

        STACK_COLORS.put(stack, palette.color);

    }



    public static int color(ItemStack stack, int index) {

        if (index != 0) return 0xffffffff;

        int base = STACK_COLORS.getOrDefault(stack, AMETHYST);

        var mc = Minecraft.getInstance();

        double t = mc.level == null ? net.minecraft.util.Util.getMillis() / 50.0

                : mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);

        double glint = (1 + Math.sin(t * Math.PI / 60)) * .5;

        return EquipmentResonanceTheme.mix(base, 0xfffbf6ff, .04 + .88 * glint * glint * glint);

    }

}

