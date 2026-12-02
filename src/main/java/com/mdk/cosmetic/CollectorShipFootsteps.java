package com.mdk.cosmetic;

import java.util.ArrayDeque;
import net.minecraft.world.phys.Vec3;

/** Crew snapshots use the same server-tick cursor as the deck they stand on. */
public final class CollectorShipFootsteps {
    private record Sample(long tick, Vec3 feet, Vec3 pace, boolean grounded) {}
    private final ArrayDeque<Sample> history = new ArrayDeque<>(16);
    private long receivedAt;

    public void accept(long tick, long now, Vec3 feet, boolean grounded) {
        var last = history.peekLast();
        if (last != null && tick <= last.tick) return;
        if (last != null && (tick - last.tick > 10 || feet.distanceToSqr(last.feet) > 16)) {
            history.clear();
            last = null;
        }
        Vec3 movement = last == null ? Vec3.ZERO : feet.subtract(last.feet).scale(1D / (tick - last.tick));
        if (movement.lengthSqr() < .00000625) movement = Vec3.ZERO;
        if (history.size() == 16) history.removeFirst();
        history.addLast(new Sample(tick,feet,movement,grounded));
        receivedAt = now;
    }

    public Vec3 at(double tick) {
        var first = history.getFirst();
        if (tick <= first.tick) return first.feet;
        var last = history.getLast();
        if (tick >= last.tick) return last.feet;
        var before = first;
        for (var after : history) {
            if (after.tick >= tick) return before.feet.lerp(after.feet,(tick-before.tick)/(after.tick-before.tick));
            before = after;
        }
        return last.feet;
    }

    public boolean grounded(double tick) {
        var before = history.getFirst();
        for (var next : history) {
            if (tick < next.tick) return before.grounded && next.grounded;
            before = next;
        }
        return before.grounded;
    }

    public Vec3 movement(double tick, long now) {
        var last = history.getLast();
        if (tick >= last.tick) return now - receivedAt <= 200 ? last.pace : Vec3.ZERO;
        for (var next : history) if (next.tick >= tick) return next.pace;
        return Vec3.ZERO;
    }
}

