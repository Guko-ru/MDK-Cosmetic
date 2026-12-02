package com.mdk.cosmetic.eyes;

/** Three idle clips, two locomotion clips and nine contextual reactions. */
public enum EyeAnimation {
    IDLE_BLINK, IDLE_DOUBLE, IDLE_SOFT_LOOK, WALK_SCAN, RUN_FOCUS,
    HURT_STARTLE, BUSY_FOCUS, EAT_CONTENT, ATTACK_FOCUS, SWIM_FOCUS,
    SLEEP_CLOSED, WAKE_UP, LAND_BLINK, SNEAK_PEEK;
    public String key(){return name().toLowerCase(java.util.Locale.ROOT);}
    public String translation(){return "screen.mdkcosmetic.eyes.animation."+key();}
}
