package com.mdk.cosmetic.progression;

import java.util.Arrays;
import java.util.List;
import net.minecraft.world.phys.Vec3;

public enum EncounterAttack {
    IRON_CLEAVE(2, 1, Pattern.CONE, 14, 1, 1, 6.5, .48, 8),
    DRUM_QUAKE(2, 1, Pattern.RING, 19, 1, 1, 9, 2.2, 8),
    CROWN_VOLLEY(2, 1, Pattern.MARKS, 23, 1, 1, 30, 2.4, 9),
    WATCHTOWER_FIRE(2, 1, Pattern.LANES, 21, 1, 1, 21, 1.4, 8),
    BARRACK_CHARGE(2, 1, Pattern.DASH, 16, 1, 1, 11, 2.1, 10),
    CINDER_CLAW(2, 2, Pattern.CONE, 13, 12, 2, 8, .36, 9),
    SIEGE_RING(2, 2, Pattern.RING, 16, 13, 2, 8, 2.6, 10),
    CROSSBOW_LINES(2, 2, Pattern.FORK, 23, 1, 1, 25, 1.3, 11),
    TRIPLE_BRAND(2, 2, Pattern.MARKS, 20, 12, 3, 30, 2.5, 7),
    GATEKEEPER_CHARGE(2, 2, Pattern.DASH, 19, 13, 2, 13, 2.5, 9),
    THREE_MOUTHS(2, 3, Pattern.FORK, 20, 12, 3, 21, 1.7, 8),
    FALLING_TOWERS(2, 3, Pattern.IMPACT, 18, 1, 1, 15, 5.6, 13),
    SEAL_THE_GATES(2, 3, Pattern.CROSS, 23, 13, 2, 24, 1.9, 10),
    ASHEN_DEBT(2, 3, Pattern.MARKS, 17, 11, 3, 30, 3.3, 8),
    LAST_MARCH(2, 3, Pattern.DASH, 14, 12, 3, 14, 2.65, 11),

    ARCHON_CUT(3, 1, Pattern.CONE, 15, 1, 1, 8, .38, 10),
    PURPUR_ARC(3, 1, Pattern.RING, 16, 1, 1, 11, 2.7, 11),
    RIFT_LANCE(3, 1, Pattern.LANE, 22, 1, 1, 26, 1.7, 10),
    MARKET_SEAL(3, 1, Pattern.MARKS, 22, 1, 1, 30, 3.1, 11),
    WING_PASS(3, 1, Pattern.DASH, 18, 1, 1, 15, 2.25, 10),
    GRAVITY_WELL(3, 1, Pattern.WELL, 23, 1, 1, 15, 6.2, 6),
    GOLDEN_FAN(3, 1, Pattern.FORK, 24, 1, 1, 24, 1.25, 11),
    ECHO_SLASH(3, 2, Pattern.CONE, 13, 11, 2, 9, .33, 10),
    CITY_BELL(3, 2, Pattern.RING, 19, 12, 2, 10, 3.0, 11),
    SKY_BRIDGE(3, 2, Pattern.LANES, 21, 1, 1, 28, 1.7, 12),
    EXILE_SEAL(3, 2, Pattern.MARKS, 19, 12, 2, 30, 3.6, 10),
    WING_COMMAND(3, 2, Pattern.IMPACT, 19, 1, 1, 17, 6, 14),
    HOLLOW_THRONE(3, 2, Pattern.WELL, 20, 13, 2, 16, 6.6, 8),
    ARCHON_CROSS(3, 2, Pattern.CROSS, 22, 1, 1, 26, 1.7, 13),
    GILDED_RETRIBUTION(3, 3, Pattern.CONE, 14, 11, 3, 10, .24, 11),
    COLLAPSING_RIFT(3, 3, Pattern.RING, 16, 12, 3, 8, 3.3, 12),
    SKYFALL(3, 3, Pattern.IMPACT, 16, 13, 2, 18, 6.3, 13),
    LAST_SENTENCE(3, 3, Pattern.MARKS, 16, 11, 3, 30, 3.8, 10),
    FLIGHT_OF_JUDGMENT(3, 3, Pattern.DASH, 15, 12, 3, 16, 2.45, 13),
    HORIZON_BREAKER(3, 3, Pattern.CROSS, 19, 12, 2, 29, 2.0, 13),
    FALLEN_CROWN(3, 3, Pattern.WELL, 18, 12, 3, 18, 7.0, 9);

    public enum Pattern { CONE, RING, MARKS, LANE, LANES, DASH, FORK, CROSS, IMPACT, WELL }

    private static final List<EncounterAttack> ALL = List.of(values());
    private static final List<List<EncounterAttack>> PHASES = Arrays.stream(new int[]{21, 22, 23, 31, 32, 33})
            .mapToObj(key -> ALL.stream().filter(move -> move.tier * 10 + move.phase == key).toList()).toList();

    private final int tier;
    private final int phase;
    private final Pattern pattern;
    private final int windup;
    private final int interval;
    private final int pulses;
    private final double reach;
    private final double width;
    private final float damage;

    EncounterAttack(int tier, int phase, Pattern pattern, int windup, int interval, int pulses, double reach, double width, float damage) {
        this.tier = tier;
        this.phase = phase;
        this.pattern = pattern;
        this.windup = windup;
        this.interval = interval;
        this.pulses = pulses;
        this.reach = reach;
        this.width = width;
        this.damage = damage;
    }

    public int tier() { return tier; }
    public int phase() { return phase; }
    public Pattern pattern() { return pattern; }
    public int id() { return ordinal() + 1; }
    public int windup() { return Math.max(8, Math.round(windup * (phase == 1 ? .81f : phase == 2 ? .72f : .62f))); }
    private int beat() { return pulses < 2 ? 1 : Math.max(10, interval - phase + 1); }
    private int finish() { return (tier == 2 ? 14 : 12) - phase; }
    public int duration() { return windup() + beat() * (pulses - 1) + finish(); }

    /** Play the authored anticipation, hit keys and recovery at the same instants as server damage. */
    public float clipTime(float tick) {
        if (tick <= windup()) return tick * windup / windup();
        float sinceImpact = tick - windup();
        int train = (pulses - 1) * beat();
        if (sinceImpact <= train) return windup + sinceImpact * interval / beat();
        return windup + (pulses - 1) * interval + (sinceImpact - train) * (tier == 2 ? 19 : 16) / finish();
    }
    public double reach() { return reach; }
    public double width() { return width; }
    public float damage() { return damage; }

    public int pulse(int age) {
        int elapsed = age - windup();
        int spacing = beat();
        return elapsed >= 0 && elapsed % spacing == 0 && elapsed / spacing < pulses ? elapsed / spacing : -1;
    }
    public int nextPulse(int age) {
        int elapsed = Math.max(0, age - windup());
        int next = (elapsed + beat() - 1) / beat();
        return next < pulses ? next : -1;
    }
    public String clip() { return name().toLowerCase(java.util.Locale.ROOT); }

    public static List<EncounterAttack> forPhase(int tier, int phase) {
        return PHASES.get((tier - 2) * 3 + phase - 1);
    }

    public static EncounterAttack byId(int id) {
        return id > 0 && id <= ALL.size() ? ALL.get(id - 1) : null;
    }

    public static boolean withinLane(Vec3 delta, Vec3 forward, double length, double width) {
        double along = delta.dot(forward);
        double side = delta.x * forward.z - delta.z * forward.x;
        return along > -.9 && along < length && Math.abs(side) <= width;
    }

    public static Vec3 rotate(Vec3 forward, double radians) {
        return forward.yRot((float) radians);
    }
}

