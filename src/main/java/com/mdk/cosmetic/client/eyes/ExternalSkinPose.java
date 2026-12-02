package com.mdk.cosmetic.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Adapts the external mesh after its own morphs. Keeps its scaling, offsets and UVs. */
public final class ExternalSkinPose {
    private static final Matrix4f BASE = new Matrix4f();
    private static final SkinOverlayWarp WARP = new SkinOverlayWarp();
    private static final Matrix4f INTO_PART = new Matrix4f();
    private static final Matrix4f INTO_MESH = new Matrix4f();
    private static final Vector3f NORMAL = new Vector3f();
    private static final Vector4f[] BASE_QUAD = {new Vector4f(), new Vector4f(), new Vector4f(), new Vector4f()};
    private static final float[] CUTS = new float[4];
    private static final Vector4f[] QUAD = {new Vector4f(), new Vector4f(), new Vector4f(), new Vector4f()};
    private static final Map<ModelPart.Cube, List<BakedFace>> CUBES = new WeakHashMap<>();
    private static BodyRig.MeshAccess meshAccess;
    private static boolean unsupportedCube;
    private static ModelPart lastPart;
    private static boolean active;

    private ExternalSkinPose() {}

    public static void partTransform(ModelPart part, PoseStack.Pose pose) {
        if (!(part.hasChild(BodyRig.JOINT) || part.hasChild(BodyRig.SPINE))) return;
        lastPart = part;
        BASE.set(pose.pose());
    }

    public static void begin(ModelPart part, PoseStack.Pose pose) {
        active = part != null && part == lastPart && WARP.prepare(part);
        if (!active) return;
        INTO_PART.set(BASE).invert().mul(pose.pose());
        INTO_MESH.set(INTO_PART).invert();
    }

    public static Vector3f deform(Vector3f normal, Vector4f[] quad) {
        if (active) {
            NORMAL.set(normal);
            WARP.normal(quad, NORMAL, false);
            boolean reversed = normal.dot(NORMAL) < 0;
            for (var point : quad) {
                INTO_PART.transform(point);
                WARP.deform(point);
                INTO_MESH.transform(point);
            }
            WARP.normal(quad, normal, reversed);
        }
        return normal;
    }

    /** Tessellate contiguous baked faces at the animation joints before moving their vertices. */
    public static boolean drawCube(ModelPart.Cube cube, PoseStack.Pose pose, VertexConsumer out,
                                   int light, int overlay, int color) {
        if (!active || unsupportedCube) return false;
        var faces = CUBES.get(cube);
        if (faces == null) {
            try {
                if (meshAccess == null) meshAccess = BodyRig.MeshAccess.bind(cube);
                faces = collectFaces(cube);
                CUBES.put(cube, faces);
            } catch (Throwable error) {
                if (error instanceof VirtualMachineError fatal) throw fatal;
                if (error instanceof ThreadDeath death) throw death;
                unsupportedCube = true;
                LogUtils.getLogger().warn("Unable to adapt the baked faces of a Skin Layers cube", error);
                return false;
            }
        }
        for (var face : faces) drawFace(face, pose, out, light, overlay, color);
        return true;
    }

    private record BakedVertex(Vector3f position, float u, float v) {}
    private record BakedFace(BakedVertex[] vertices, Vector3f normal) {}

    private static List<BakedFace> collectFaces(ModelPart.Cube cube) throws Throwable {
        var faces = new ArrayList<BakedFace>();
        for (Object polygon : (Object[]) meshAccess.faces().invoke(cube)) {
            if (polygon == null) continue;
            var source = (Object[]) meshAccess.vertices().invoke(polygon);
            if (source.length != 4) throw new IllegalStateException("Expected a baked quad");
            var vertices = new BakedVertex[4];
            for (int i = 0; i < vertices.length; i++) {
                var v = source[i];
                vertices[i] = new BakedVertex((Vector3f) meshAccess.position().invoke(v),
                        (float) meshAccess.u().invoke(v), (float) meshAccess.v().invoke(v));
            }
            faces.add(new BakedFace(vertices, (Vector3f) meshAccess.normal().invoke(polygon)));
        }
        return List.copyOf(faces);
    }

    private static void drawFace(BakedFace face, PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
        for (int i = 0; i < 4; i++) {
            var at = face.vertices[i].position;
            INTO_PART.transform(BASE_QUAD[i].set(at.x / 16, at.y / 16, at.z / 16, 1));
            QUAD[i].set(at.x, at.y, at.z, 1);
        }
        NORMAL.set(face.normal);
        WARP.normal(QUAD, NORMAL, false);
        boolean reverseNormal = face.normal.dot(NORMAL) < 0;

        int offset = Math.abs(BASE_QUAD[0].y - BASE_QUAD[1].y) > 1e-4f ? 1 : 0;
        float firstY = BASE_QUAD[offset].y, lastY = BASE_QUAD[(offset + 3) % 4].y;
        CUTS[0] = 0;
        int count = 1;
        if (Math.abs(lastY - firstY) > 1e-4f) {
            for (int i = 0; i < WARP.cutCount(); i++) {
                float fraction = (WARP.cutPlane(i) - firstY) / (lastY - firstY);
                if (fraction > .001f && fraction < .999f) CUTS[count++] = fraction;
            }
        }
        CUTS[count++] = 1;
        Arrays.sort(CUTS, 0, count);
        for (int segment = 1; segment < count; segment++) {
            float first = CUTS[segment - 1], last = CUTS[segment];
            for (int i = 0; i < 4; i++) {
                int a = (offset + (i == 0 || i == 3 ? 0 : 1)) % 4;
                int b = (offset + (i == 0 || i == 3 ? 3 : 2)) % 4;
                QUAD[i].set(BASE_QUAD[a]).lerp(BASE_QUAD[b], i < 2 ? first : last);
                WARP.deform(QUAD[i]);
                INTO_MESH.transform(QUAD[i]);
            }
            NORMAL.set(face.normal);
            WARP.normal(QUAD, NORMAL, reverseNormal);
            for (int i = 0; i < 4; i++) {
                var a = face.vertices[(offset + (i == 0 || i == 3 ? 0 : 1)) % 4];
                var b = face.vertices[(offset + (i == 0 || i == 3 ? 3 : 2)) % 4];
                float t = i < 2 ? first : last;
                var point = QUAD[i];
                out.addVertex(pose, point.x, point.y, point.z).setColor(color)
                        .setUv(net.minecraft.util.Mth.lerp(t, a.u, b.u), net.minecraft.util.Mth.lerp(t, a.v, b.v))
                        .setOverlay(overlay).setLight(light).setNormal(pose, NORMAL.x, NORMAL.y, NORMAL.z);
            }
        }
    }
}
