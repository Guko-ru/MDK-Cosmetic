package com.mdk.cosmetic.platform;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

public final class NativeSwing {
    private NativeSwing() {}

    public static InteractionHand hand(LivingEntity entity) {
        var swing = entity.getCurrentSwing();
        return swing == null ? InteractionHand.MAIN_HAND : swing.hand();
    }

    public static int elapsed(LivingEntity entity) {
        var swing = entity.getCurrentSwing();
        return swing == null ? 0 : Math.round(entity.getSwingAnimation(1F) * swing.durationTicks());
    }
}
