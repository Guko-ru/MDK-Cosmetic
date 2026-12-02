package com.mdk.cosmetic;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3f;

/** Exact upright-entity/rotated-voxel collision. World AABBs are broad phase only. */
public final class CollectorShipDeck {
    private static final double EPS = 1.0e-7;
    private static final double SKIN = 2.0e-5;
    private static final double BELOW_TOLERANCE = .15;
    private static final double ABOVE_TOLERANCE = .24;
    private static final double WALKABLE_NORMAL = .55;

    private CollectorShipDeck() {}

    /** Cache the exact union of full cubes when the hull changes. Keep partial-block geometry verbatim. */
    public static List<AABB> compact(List<AABB> shapes) {
        var groups=new java.util.HashMap<Long,java.util.Set<net.minecraft.core.BlockPos>>();
        var result=new ArrayList<AABB>();
        for(var box:shapes) {
            double x=box.minX+.5,y=box.minY+.5,z=box.minZ+.5;
            if(x!=(int)x || y!=(int)y || z!=(int)z || box.getXsize()!=1 || box.getYsize()!=1 || box.getZsize()!=1) {
                result.add(box);
                continue;
            }
            // Bounding individual groups keeps the native broad phase local even on a banked ship.
            long group=net.minecraft.core.SectionPos.asLong((int)x>>3,(int)y>>3,(int)z>>3);
            groups.computeIfAbsent(group,ignored->new java.util.HashSet<>()).add(new net.minecraft.core.BlockPos((int)x,(int)y,(int)z));
        }
        for(var cells:groups.values())result.addAll(CollectorShipWorld.mergeCells(cells));
        return List.copyOf(result);
    }

    public record Contact(AABB localShape, double surfaceY, double clearance) {}
    private record Surface(AABB local, AABB world, Vec3 center, double[] radii, VoxelShape collision) {}
    private record Hit(double time, Vec3 normal) {}
    private record Penetration(Vec3 push, double depth) {}

    public static final class Frame {
        private final CollectorShipPose pose;
        private final List<Surface> surfaces;
        private final List<Vec3> axes;

        public Frame(CollectorShipPose pose, List<AABB> localCollisionShapes) {
            this.pose = pose;
            var basis = new Matrix3f().rotation(pose.rotation());
            var right = new Vec3(basis.m00, basis.m01, basis.m02);
            var up = new Vec3(basis.m10, basis.m11, basis.m12);
            var back = new Vec3(basis.m20, basis.m21, basis.m22);
            var worldAxes = List.of(new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1));
            var directions = new ArrayList<Vec3>();
            for (var axis : worldAxes) addAxis(directions, axis);
            for (var axis : List.of(right, up, back)) {
                addAxis(directions, axis);
                for (var worldAxis : worldAxes) addAxis(directions, axis.cross(worldAxis));
            }
            axes = List.copyOf(directions);
            var result = new ArrayList<Surface>(localCollisionShapes.size());
            for (var local : localCollisionShapes) {
                if (local.getXsize() <= EPS || local.getYsize() <= EPS || local.getZsize() <= EPS) continue;
                var point = local.getCenter();
                var center = pose.center().add(right.scale(point.x)).add(up.scale(point.y)).add(back.scale(point.z));
                double x = local.getXsize() * .5, y = local.getYsize() * .5, z = local.getZsize() * .5;
                var extent = new Vec3(Math.abs(right.x) * x + Math.abs(up.x) * y + Math.abs(back.x) * z,
                        Math.abs(right.y) * x + Math.abs(up.y) * y + Math.abs(back.y) * z,
                        Math.abs(right.z) * x + Math.abs(up.z) * y + Math.abs(back.z) * z);
                var world = new AABB(center.subtract(extent), center.add(extent));
                var radii = new double[axes.size()];
                for (int i = 0; i < axes.size(); i++) {
                    var axis = axes.get(i);
                    radii[i] = x * Math.abs(axis.dot(right)) + y * Math.abs(axis.dot(up)) + z * Math.abs(axis.dot(back));
                }
                result.add(new Surface(local, world, center, radii, Shapes.create(world)));
            }
            surfaces = List.copyOf(result);
        }

        public CollectorShipPose pose() { return pose; }

        /**
         * Native boolean noCollision and sneak-support queries still use VoxelShapes.
         * Return a shape only after the queried body actually intersects the OBB.
         * Movement itself suppresses these enclosing shapes and uses resolve().
         */
        public List<VoxelShape> collisions(AABB query) {
            var result = new ArrayList<VoxelShape>();
            for (var surface : surfaces)
                if (surface.world.intersects(query) && penetration(surface, query) != null) result.add(surface.collision);
            return result;
        }

        public boolean intersects(AABB query) { return overlaps(query); }
        public boolean overlaps(AABB query) {
            for (var surface : surfaces)
                if (surface.world.intersects(query) && penetration(surface, query) != null) return true;
            return false;
        }

        public Contact support(Vec3 feet, AABB body) { return support(feet, body, ABOVE_TOLERANCE); }

        /** Sweep the real upright body downward; an enclosing AABB top is never a floor. */
        public Contact support(Vec3 feet, AABB body, double aboveTolerance) {
            if (aboveTolerance < 0) return null;
            var lifted = body.move(0, BELOW_TOLERANCE + SKIN, 0);
            var downward = new Vec3(0, -(aboveTolerance + BELOW_TOLERANCE + SKIN), 0);
            var area = lifted.expandTowards(downward).inflate(SKIN);
            Surface best = null;
            double top = -Double.MAX_VALUE;
            for (var surface : surfaces) {
                if (!surface.world.intersects(area)) continue;
                var hit = sweep(surface, lifted, downward);
                if (hit == null || hit.normal.y < WALKABLE_NORMAL) continue;
                double height = feet.y + BELOW_TOLERANCE + SKIN + downward.y * hit.time;
                if (height > top) { best = surface; top = height; }
            }
            return best == null ? null : new Contact(best.local, top, feet.y - top);
        }

        /** Frame transport is rigid, independent of support-box switching or look direction. */
        public Vec3 carry(Contact contact, Vec3 feet, CollectorShipPose next) {
            if (pose.equals(next)) return feet;
            if (pose.yaw() == next.yaw() && pose.pitch() == next.pitch()
                    && pose.roll() == next.roll() && pose.heading() == next.heading())
                return feet.add(next.center().subtract(pose.center()));
            return next.toWorld(pose.toLocal(feet));
        }

        /** Resolve all sides, ceilings, walkable slopes and optional vanilla-sized steps. */
        public Vec3 resolve(AABB body, Vec3 requested, double stepHeight) {
            var area = body.expandTowards(requested).inflate(Math.max(.2, stepHeight + SKIN));
            var nearby = new ArrayList<Surface>();
            for (var surface : surfaces) if (surface.world.intersects(area)) nearby.add(surface);
            if (nearby.isEmpty()) return requested;
            var flat = slide(body, requested, nearby);
            if (stepHeight <= EPS || requested.y > EPS || requested.horizontalDistanceSqr() <= EPS
                    || horizontalDifference(flat, requested) < 1.0e-8
                    || support(new Vec3(body.getCenter().x, body.minY, body.getCenter().z), body, .08) == null)
                return flat;

            var up = slide(body, new Vec3(0, stepHeight, 0), nearby);
            if (up.y <= SKIN) return flat;
            var across = slide(body.move(up), new Vec3(requested.x, 0, requested.z), nearby);
            var down = slide(body.move(up).move(across), new Vec3(0, requested.y - up.y, 0), nearby);
            var stepped = up.add(across).add(down);
            if (stepped.horizontalDistanceSqr() > flat.horizontalDistanceSqr() + 1.0e-8
                    && stepped.y <= stepHeight + SKIN && !overlaps(body.move(stepped).deflate(SKIN))) return stepped;
            return flat;
        }

        /** Exact static/swept validation; useful for server-side frame-relative movement. */
        public boolean clearPath(AABB body, Vec3 motion) {
            for (var surface : surfaces) {
                if (!surface.world.intersects(body.expandTowards(motion).inflate(SKIN))) continue;
                var initial = penetration(surface, body.deflate(SKIN));
                var after = penetration(surface, body.move(motion).deflate(SKIN));
                if (after != null && (initial == null || after.depth > initial.depth + SKIN)) return false;
                if (initial == null) {
                    var hit = sweep(surface, body.deflate(SKIN), motion);
                    if (hit != null && hit.time < 1 - EPS) return false;
                }
            }
            return true;
        }

        private Vec3 slide(AABB body, Vec3 motion, List<Surface> nearby) {
            var moved = body;
            Vec3 result = Vec3.ZERO;
            // A newly boarded/rotated hull can already overlap slightly.
            for (int pass = 0; pass < 6; pass++) {
                Penetration deepest = null;
                for (var surface : nearby) {
                    if (!surface.world.intersects(moved)) continue;
                    var hit = penetration(surface, moved);
                    if (hit != null && (deepest == null || hit.depth > deepest.depth)) deepest = hit;
                }
                if (deepest == null) break;
                var push = deepest.push;
                result = result.add(push); moved = moved.move(push);
            }
            Vec3 remaining = motion;
            for (int pass = 0; pass < 6 && remaining.lengthSqr() > EPS * EPS; pass++) {
                Hit first = null;
                var area = moved.expandTowards(remaining).inflate(SKIN);
                for (var surface : nearby) {
                    if (!surface.world.intersects(area)) continue;
                    var hit = sweep(surface, moved, remaining);
                    if (hit != null && (first == null || hit.time < first.time - EPS
                            || Math.abs(hit.time - first.time) < EPS && hit.normal.y > first.normal.y)) first = hit;
                }
                if (first == null) { result = result.add(remaining); break; }
                double advance = Math.max(0, first.time - EPS / Math.max(EPS, remaining.length()));
                var travelled = remaining.scale(advance);
                result = result.add(travelled); moved = moved.move(travelled);
                remaining = remaining.scale(1 - advance);
                double into = remaining.dot(first.normal);
                if (into >= -EPS) break;
                if (first.normal.y >= WALKABLE_NORMAL && motion.y <= EPS) {
                    // Preserve walking speed on a gentle tilted deck.
                    remaining = remaining.add(0, -into / first.normal.y, 0);
                } else remaining = remaining.subtract(first.normal.scale(into));
            }
            return result;
        }

        private Penetration penetration(Surface surface, AABB body) {
            var offset = body.getCenter().subtract(surface.center);
            double depth = Double.MAX_VALUE;
            Vec3 normal = null;
            for (int i = 0; i < axes.size(); i++) {
                var axis = axes.get(i);
                double distance = offset.dot(axis);
                double overlap = radius(body, axis) + surface.radii[i] - Math.abs(distance);
                if (overlap <= EPS) return null;
                if (overlap < depth) { depth = overlap; normal = distance >= 0 ? axis : axis.scale(-1); }
            }
            if (normal == null) return null;
            Vec3 push = normal.y >= WALKABLE_NORMAL ? new Vec3(0, (depth + SKIN) / normal.y, 0)
                    : normal.scale(depth + SKIN);
            return new Penetration(push, depth);
        }

        private Hit sweep(Surface surface, AABB body, Vec3 motion) {
            var offset = body.getCenter().subtract(surface.center);
            double entry = -Double.MAX_VALUE, exit = Double.MAX_VALUE;
            Vec3 normal = null;
            for (int i = 0; i < axes.size(); i++) {
                var axis = axes.get(i);
                double distance = offset.dot(axis), velocity = motion.dot(axis);
                double radius = radius(body, axis) + surface.radii[i];
                if (Math.abs(velocity) <= EPS) {
                    if (Math.abs(distance) >= radius - EPS) return null;
                    continue;
                }
                double first = (-radius - distance) / velocity, last = (radius - distance) / velocity;
                if (first > last) { double swap = first; first = last; last = swap; }
                if (first > entry) { entry = first; normal = velocity > 0 ? axis.scale(-1) : axis; }
                exit = Math.min(exit, last);
                if (entry > exit + EPS) return null;
            }
            if (normal == null || entry < -EPS || exit < 0 || entry > 1 + EPS || motion.dot(normal) >= -EPS) return null;
            return new Hit(Math.max(0, Math.min(1, entry)), normal);
        }
    }

    private static double radius(AABB body, Vec3 axis) {
        return (body.getXsize() * Math.abs(axis.x) + body.getYsize() * Math.abs(axis.y)
                + body.getZsize() * Math.abs(axis.z)) * .5;
    }
    private static double horizontalDifference(Vec3 first, Vec3 second) {
        double x = first.x - second.x, z = first.z - second.z;
        return x * x + z * z;
    }
    private static void addAxis(List<Vec3> directions, Vec3 candidate) {
        double length = candidate.lengthSqr();
        if (length < 1.0e-12) return;
        var normalized = candidate.scale(1 / Math.sqrt(length));
        for (var axis : directions) if (Math.abs(axis.dot(normalized)) > 1 - 1.0e-9) return;
        directions.add(normalized);
    }
}

