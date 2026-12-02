package com.mdk.cosmetic;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Coordinates are relative to the centre of the memory core. Heading is the original front. */
public record CollectorShipPose(Vec3 center, float yaw, float pitch, float roll, float heading) {
    public Quaternionf rotation() {
        return new Quaternionf().rotationY(-(heading + yaw) * Mth.DEG_TO_RAD)
                .rotateX(-pitch * Mth.DEG_TO_RAD)
                .rotateZ(roll * Mth.DEG_TO_RAD)
                .rotateY(heading * Mth.DEG_TO_RAD);
    }

    public Vec3 toWorld(Vec3 relative) {
        var v = rotation().transform(new Vector3f((float)relative.x, (float)relative.y, (float)relative.z));
        return center.add(v.x, v.y, v.z);
    }

    public Vec3 toLocal(Vec3 world) {
        var relative = world.subtract(center);
        var v = rotation().conjugate().transform(new Vector3f((float)relative.x, (float)relative.y, (float)relative.z));
        return new Vec3(v.x, v.y, v.z);
    }

    public AABB bounds(AABB local) {
        var origin = toWorld(local.getCenter());
        var basis = new Matrix3f().rotation(rotation());
        double x = local.getXsize()/2, y = local.getYsize()/2, z = local.getZsize()/2;
        double dx = Math.abs(basis.m00)*x+Math.abs(basis.m10)*y+Math.abs(basis.m20)*z;
        double dy = Math.abs(basis.m01)*x+Math.abs(basis.m11)*y+Math.abs(basis.m21)*z;
        double dz = Math.abs(basis.m02)*x+Math.abs(basis.m12)*y+Math.abs(basis.m22)*z;
        return new AABB(origin,origin).inflate(dx,dy,dz);
    }

    public CollectorShipPose interpolate(CollectorShipPose next, float fraction) {
        return new CollectorShipPose(center.lerp(next.center,fraction),Mth.rotLerp(fraction,yaw,next.yaw),
                Mth.lerp(fraction,pitch,next.pitch),Mth.lerp(fraction,roll,next.roll),heading);
    }
}
