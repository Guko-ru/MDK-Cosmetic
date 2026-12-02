package com.mdk.cosmetic.client.eyes;

import net.minecraft.util.Mth;

/** Breathing is shared by camera and pose. Its exhale lasts longer than its inhale. */
public final class BodyCameraMotion {
    private static final float BREATH_TICKS = 88f;

    private BodyCameraMotion() {}

    public record Offset(float side, float lift, float forward, float yaw, float pitch, float roll) {}

    public static float breath(float age) {
        float phase = age / BREATH_TICKS;
        phase -= (float) Math.floor(phase);
        if (phase < .36f) return smooth(phase / .36f);
        return 1 - smooth((phase - .36f) / .64f);
    }

    public static Offset sample(float age, float step, float speed, float turn, boolean crouching, boolean sprinting,
                                float amount) {
        float effort = Math.clamp(speed, 0, 1);
        float reflection = 1 - effort * .72f;
        float slow = breath(age) - .5f;
        float side = Mth.sin(step) * effort;
        float stepRise = (Mth.cos(step * 2 - .2f) - .15f) * effort;
        float pulse = Mth.sin(step * 2 + .17f) * effort;
        float energy = crouching ? .54f : sprinting ? 1.24f : 1;
        float drift = Mth.sin(age * .033f + .7f) * reflection;
        return new Offset(amount * (side * .093f * energy + drift * .014f),
                amount * (stepRise * .046f * energy + slow * .086f * reflection),
                amount * (pulse * .020f * energy + slow * .023f * reflection),
                amount * (side * .30f * energy + drift * .18f),
                amount * (pulse * .49f * energy - slow * .92f * reflection),
                amount * (side * 1.46f * energy + drift * .28f - Math.clamp(turn, -6, 6) * .05f));
    }

    private static float smooth(float progress) {
        return progress * progress * (3 - 2 * progress);
    }
}
