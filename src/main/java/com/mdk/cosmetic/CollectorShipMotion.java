package com.mdk.cosmetic;

/** One fixed 20 Hz flight step, independent of any block grid, rendering, or networking. */
public final class CollectorShipMotion {
    private static final double SPEED_PER_GEAR = .067;
    private static final double LIFT_SPEED = .14;
    private static final double STOP_EPSILON = .0004;
    private static final double ANGLE_EPSILON = .015;

    private record Profile(double speed, double acceleration, double braking, double turn, double steering) {}

    private static final Profile[] WEIGHT = {
            new Profile(1.0, .14, .19, 4.2, .29),
            new Profile(.66, .08, .12, 3.2, .20),
            new Profile(.40, .045, .068, 2.3, .13)
    };

    /**
     * Positions are in blocks, speeds in blocks per tick and angles in degrees.
     * Positive yaw turns right, positive pitch raises the nose, and positive roll lowers the starboard side.
     */
    public record State(double x, double y, double z, double vx, double vy, double vz,
                        float yaw, float pitch, float roll, float yawVelocity) {
        public State withY(double y, double vy) {
            return new State(x, y, z, vx, vy, vz, yaw, pitch, roll, yawVelocity);
        }
    }

    /** The signed gear sets cruise speed; starboard turn and lift are positive. */
    public record Control(int gear, int turn, int lift, boolean freeze) {
        public Control {
            gear = Math.clamp(gear, -3, 7);
            turn = Integer.signum(turn);
            lift = Integer.signum(lift);
        }
    }

    /** Height limits refer to the provided pivot. The caller supplies any hull clearance. */
    public record Limits(int weight, double minY, double maxY,int forwardGears) {
        public Limits {
            weight = Math.clamp(weight, 0, WEIGHT.length - 1);
            forwardGears=Math.clamp(forwardGears,1,7);
            if (Double.isNaN(minY) || Double.isNaN(maxY) || minY > maxY) {
                throw new IllegalArgumentException("Invalid ship flight height limits");
            }
        }

        public Limits(int weight) {
            this(weight, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
        }
        public Limits(int weight,double minY,double maxY){this(weight,minY,maxY,weight==0 ? 7 : weight==1 ? 5 : 3);}
    }

    private CollectorShipMotion() {}
    public static double cruiseSpeed(int weight,int gear){return Math.abs(gear)*SPEED_PER_GEAR*WEIGHT[Math.clamp(weight,0,2)].speed;}

    public static State stationary(double x, double y, double z, float yaw) {
        return new State(x, y, z, 0, 0, 0, wrap(yaw), 0, 0, 0);
    }

    public static State halt(State state) {
        return new State(state.x, state.y, state.z, 0, 0, 0, state.yaw, state.pitch, state.roll, 0);
    }

    public static State step(State state, Control control, Limits limits) {
        if (control.freeze) return halt(state);
        var profile = WEIGHT[limits.weight];
        double horizontalSpeed = Math.hypot(state.vx, state.vz);
        double forwardPace = Math.min(1, horizontalSpeed / (limits.forwardGears * SPEED_PER_GEAR * profile.speed));
        double turnLimit = profile.turn * (1 - .38 * forwardPace);
        float yawVelocity = (float) approach(state.yawVelocity, control.turn * turnLimit, profile.steering, ANGLE_EPSILON);
        float yaw = wrap(state.yaw + yawVelocity);
        double heading = Math.toRadians(yaw);
        double forwardX = -Math.sin(heading), forwardZ = Math.cos(heading);

        double forwardSpeed = state.vx * forwardX + state.vz * forwardZ;
        double thrust = Math.clamp(control.gear,-3,limits.forwardGears) * SPEED_PER_GEAR * profile.speed;
        boolean braking = thrust == 0 || thrust * forwardSpeed < 0 || Math.abs(thrust) < Math.abs(forwardSpeed);
        double horizontalResponse = braking ? profile.braking : profile.acceleration;
        double vx = approach(state.vx, thrust * forwardX, horizontalResponse, STOP_EPSILON);
        double vz = approach(state.vz, thrust * forwardZ, horizontalResponse, STOP_EPSILON);

        double lift = control.lift * LIFT_SPEED * profile.speed;
        double verticalResponse = lift == 0 || lift * state.vy < 0 ? profile.braking : profile.acceleration;
        double vy = approach(state.vy, lift, verticalResponse, STOP_EPSILON);
        double y = Math.clamp(state.y + vy, Math.min(state.y, limits.minY), Math.max(state.y, limits.maxY));
        if ((vy > 0 && y >= limits.maxY) || (vy < 0 && y <= limits.minY)) vy = 0;

        double longitudinalAcceleration = (vx - state.vx) * forwardX + (vz - state.vz) * forwardZ;
        double pitchTarget = Math.clamp(longitudinalAcceleration * 245, -10, 10);
        double rollTarget = Math.clamp(yawVelocity / turnLimit * (6 + 8 * forwardPace), -14, 14);
        float pitch = (float) approach(state.pitch, pitchTarget, profile.steering, ANGLE_EPSILON);
        float roll = (float) approach(state.roll, rollTarget, profile.steering, ANGLE_EPSILON);
        return new State(state.x + vx, y, state.z + vz, vx, vy, vz, yaw, pitch, roll, yawVelocity);
    }

    private static double approach(double previous, double target, double response, double settleThreshold) {
        double value = previous + (target - previous) * response;
        return Math.abs(target - value) < settleThreshold ? target : value;
    }

    private static float wrap(float yaw) {
        float angle = yaw % 360F;
        if (angle >= 180F) return angle - 360F;
        if (angle < -180F) return angle + 360F;
        return angle;
    }
}
