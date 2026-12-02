package com.mdk.cosmetic.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Connection between the rigid plates and the flexible shell around an elbow or knee. */
enum ArmorMeshJoint {
    RIGID(0), HINGE(0), UPPER_SHELL(-.5f), LOWER_SHELL(.5f);

    final float seamRotation;

    ArmorMeshJoint(float seamRotation) {
        this.seamRotation = seamRotation;
    }

    static ArmorMeshJoint fromGroup(String name) {
        if (name.startsWith("Elbow_hinge_") || name.startsWith("Knee_hinge_")) return HINGE;
        if (name.startsWith("Joint_shell_upper_")) return UPPER_SHELL;
        if (name.startsWith("Joint_shell_lower_")) return LOWER_SHELL;
        return RIGID;
    }

    /** The two cut rings share the halfway rotation, keeping the shell closed at the joint. */
    static void face(float[] face, boolean trim, PoseStack.Pose matrix, VertexConsumer vertices,
                     int color, int overlay, int light, float seamAngle, float sin, float cos,
                     float atlasOffset, float atlasScale) {
        for (int at = 4; at < 24; at += 5) {
            int trimUv = 25 + (at - 4) / 5 * 2;
            float y = face[at + 1], z = face[at + 2];
            float normalY = face[2], normalZ = face[3];
            if (seamAngle != 0 && Math.abs(y) <= .0001f) {
                y = -z * sin;
                z *= cos;
                normalY = face[2] * cos - face[3] * sin;
                normalZ = face[2] * sin + face[3] * cos;
            }
            vertices.addVertex(matrix, face[at], y, z).setColor(color)
                    .setUv(trim ? face[trimUv] : face[at + 3],
                            trim ? face[trimUv + 1] : (face[at + 4] + atlasOffset) * atlasScale)
                    .setOverlay(overlay).setLight(light).setNormal(matrix, face[1], normalY, normalZ);
        }
    }
}
