package com.mdk.cosmetic.client.eyes;

import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Skin vertices in part-local block units. Each joint has a narrow shared band across its seam. */
public final class SkinOverlayWarp {
    private static final float PIXEL = 1f / 16;
    private static final float BLEND_HALF_WIDTH = PIXEL * .55f;
    private final ArrayJoint limb = new ArrayJoint();
    private final ArrayJoint waist = new ArrayJoint();
    private final ArrayJoint chest = new ArrayJoint();
    private final Vector3f scratch = new Vector3f();
    private final Vector3f edge = new Vector3f();

    public boolean prepare(ModelPart part) {
        limb.set(null, 0);
        waist.set(null, 0);
        chest.set(null, 0);
        if (part.hasChild(BodyRig.JOINT)) {
            var lower = part.getChild(BodyRig.JOINT);
            limb.set(lower, lower.y * PIXEL);
        } else if (part.hasChild(BodyRig.SPINE)) {
            var center = part.getChild(BodyRig.SPINE);
            var upper = center.getChild(BodyRig.SPINE);
            waist.set(center, center.y * PIXEL);
            chest.set(upper, (center.y + upper.y) * PIXEL);
        }
        return limb.active || waist.active || chest.active;
    }

    public void deform(Vector4f at) {
        float y = at.y;
        limb.apply(at, y - limb.pivot, scratch);
        chest.apply(at, chest.pivot - y, scratch);
        waist.apply(at, waist.pivot - y, scratch);
    }

    int cutCount() { return limb.active ? 1 : (waist.active ? 1 : 0) + (chest.active ? 1 : 0); }

    float cutPlane(int index) {
        if (limb.active) return limb.pivot;
        return waist.active && index == 0 ? waist.pivot : chest.pivot;
    }

    public void normal(Vector4f[] quad, Vector3f out, boolean preserveDirection) {
        scratch.set(quad[1].x - quad[0].x, quad[1].y - quad[0].y, quad[1].z - quad[0].z);
        edge.set(quad[2].x - quad[0].x, quad[2].y - quad[0].y, quad[2].z - quad[0].z);
        scratch.cross(edge);
        edge.set(quad[2].x - quad[0].x, quad[2].y - quad[0].y, quad[2].z - quad[0].z)
                .cross(quad[3].x - quad[0].x, quad[3].y - quad[0].y, quad[3].z - quad[0].z);
        scratch.add(edge);
        if (scratch.lengthSquared() > 1e-12f) {
            if (preserveDirection) scratch.negate();
            out.set(scratch.normalize());
        }
    }

    private static final class ArrayJoint {
        private static final int SAMPLES = 32;
        private final Quaternionf[] rotations = new Quaternionf[SAMPLES + 1];
        private float pitch, yaw, roll;
        private boolean active;
        private float pivot;

        private ArrayJoint() {
            for (int i = 0; i < rotations.length; i++) rotations[i] = new Quaternionf();
        }

        void set(ModelPart joint, float y) {
            active = joint != null && (joint.xRot != 0 || joint.yRot != 0 || joint.zRot != 0);
            if (!active) return;
            pivot = y;
            if (pitch == joint.xRot && yaw == joint.yRot && roll == joint.zRot) return;
            pitch = joint.xRot;
            yaw = joint.yRot;
            roll = joint.zRot;
            var end = rotations[SAMPLES].rotationZYX(roll, yaw, pitch);
            for (int i = 1; i < SAMPLES; i++) rotations[i].identity().slerp(end, (float) i / SAMPLES);
        }

        void apply(Vector4f point, float distance, Vector3f work) {
            if (!active || distance <= -BLEND_HALF_WIDTH) return;
            float blend = Math.min(1, (distance + BLEND_HALF_WIDTH) / (2 * BLEND_HALF_WIDTH));
            int index = Math.round(blend * SAMPLES);
            work.set(point.x, point.y - pivot, point.z).rotate(rotations[index]);
            point.set(work.x, work.y + pivot, work.z, 1);
        }
    }
}

