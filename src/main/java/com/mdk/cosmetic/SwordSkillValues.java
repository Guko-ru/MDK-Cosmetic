package com.mdk.cosmetic;

/** Values are shared by server actions, the pedestal and their previews. */
public final class SwordSkillValues {
    private SwordSkillValues() {}

    private static int interpolate(int level, int first, int middle, int last) {
        int rank = Math.clamp(level, 1, 100);
        return rank <= 50 ? Math.round(first + (middle-first) * ((rank-1) / 49f))
                : Math.round(middle + (last-middle) * ((rank-50) / 50f));
    }

    public static double radius(int level) { return 3 + .02 * Math.clamp(level, 0, 100); }
    public static final double SLASH_SPEED = 2.0;
    public static double reach(int level) { return 3.0 + 17.0 * (Math.clamp(level,1,100)-1) / 99.0; }
    public static int waves(int level) { return 1 + Math.clamp(level, 0, 100) / 50; }
    public static int extraWaveChance(int level) { return (Math.clamp(level, 0, 100) % 50) * 2; }
    public static int rollWaves(int level, int rollPercent) {
        return waves(level) + (rollPercent < extraWaveChance(level) ? 1 : 0);
    }
    public static int echoHealth(int level) { return interpolate(level, 6, 18, 30); }
    public static int echoTicks(int level) { return interpolate(level, 60, 120, 200); }
    public static int echoPercent(int level) { return interpolate(level, 10, 55, 100); }
    public static int echoCount(int level) { return level >= 90 ? 2 : 1; }
    public static int pushWaves(int level) { return waves(level); }
    public static double pushDistance(int level) {
        int rank = Math.clamp(level, 1, 100);
        return rank <= 50 ? 1 + 9 * (rank-1) / 49.0 : 10 + 10 * (rank-50) / 50.0;
    }
    public static int stormTicks(int level) { return interpolate(level, 40, 120, 200); }
    public static int stormDamage(int level) { return interpolate(level, 10, 55, 100); }
    public static double stormWidth(int level) { return 3 + Math.min(2, 2 * (Math.clamp(level, 1, 100)-1) / 49.0); }
}
