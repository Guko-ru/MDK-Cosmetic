package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.client.eyes.BodyCubeLookup;
import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mdk.cosmetic.mixin.BodyBakedCubesAccess;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

/** Verifies geometry, not just survival after the renderer chooses the compatibility path. */
final class BodyModelCompatClientTest {
    private static final String JOINT = "mdk_lower_limb";

    private BodyModelCompatClientTest() {}

    static boolean runIfRequested(LegacyClientContext context) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_BODY_MODEL_COMPAT"))) return false;
        context.runOnClient(mc -> {
            long injected = Arrays.stream(ModelPart.Cube.class.getDeclaredFields())
                    .filter(field -> field.getName().startsWith("mdkTest$") && field.getType().isArray()
                            && field.getType().componentType().isPrimitive()).count();
            check(injected == 3, "Compatibility fixture must decorate the real transformed Cube with three extra arrays");
            List<ModelLayerLocation> layers = List.of(ModelLayers.PLAYER, ModelLayers.PLAYER_SLIM, ModelLayers.PLAYER_OUTER_ARMOR);
            for (var layer : layers) {
                var root = mc.getEntityModels().bakeLayer(layer);
                for (String side : List.of("right_arm", "left_arm")) verifyJoint(root.getChild(side), layer + " " + side);
            }
            LoggerFactory.getLogger("mdkcosmetic-test").info(
                    "MDK_BODY_EMF_COMPAT_OK Cube has {} injected arrays, six skin/armor joints weld at three angles and restore their neutral vertices",
                    injected);
        });
        return true;
    }

    private static void verifyJoint(ModelPart arm, String label) {
        check(arm.hasChild(JOINT), label + " has a real hinge");
        ModelPart joint = arm.getChild(JOINT);
        List<Vector3f> parent = points(arm, joint.y);
        List<Vector3f> child = points(joint, 0);
        var original = parent.stream().map(Vector3f::new).toList();
        for (float angle : new float[]{-.45f, -1.14f, .62f}) {
            BodyRig.bend(arm, angle);
            BodyRig.weld(arm);
            float motion = 0;
            for (int i = 0; i < parent.size(); i++) {
                motion = Math.max(motion, parent.get(i).distance(original.get(i)));
            }
            check(motion > .12f, label + " must really animate the surface at " + angle);
            var rotation = new Quaternionf().rotationZYX(joint.zRot, joint.yRot, joint.xRot);
            for (var vertex : child) {
                var posed = new Vector3f(vertex).rotate(rotation).add(joint.x, joint.y, joint.z);
                check(parent.stream().anyMatch(other -> posed.distanceSquared(other) < .000015f),
                        label + " must preserve a connected sleeve at " + angle);
            }
        }
        BodyRig.bend(arm, 0);
        BodyRig.weld(arm);
        for (int i = 0; i < parent.size(); i++) {
            check(parent.get(i).distanceSquared(original.get(i)) < .0000001f, label + " neutral geometry must be restored");
        }
    }

    private static List<Vector3f> points(ModelPart part, float y) {
        var corners = new IdentityHashMap<Vector3f, Boolean>();
        try {
            for (var cube : ((BodyBakedCubesAccess) (Object) part).mdk$bakedCubes()) {
                var lookup = ((BodyCubeLookup) cube).mdk$cubeLookup();
                // The verifier never picks primitive-array metadata as geometry.
                var polygons = Arrays.stream(ModelPart.Cube.class.getDeclaredFields())
                        .filter(f -> f.getType().isArray() && !f.getType().componentType().isPrimitive()).findFirst().orElseThrow();
                for (var polygon : (Object[]) lookup.unreflectGetter(polygons).invoke(cube)) {
                    if (polygon == null) continue;
                    var vertices = Arrays.stream(polygon.getClass().getDeclaredFields()).filter(f -> f.getType().isArray())
                            .findFirst().orElseThrow();
                    for (var vertex : (Object[]) lookup.unreflectGetter(vertices).invoke(polygon)) {
                        Field position = Arrays.stream(vertex.getClass().getDeclaredFields()).filter(f -> f.getType() == Vector3f.class)
                                .findFirst().orElseThrow();
                        var point = (Vector3f) lookup.unreflectGetter(position).invoke(vertex);
                        if (Math.abs(point.y - y) < .001f) corners.put(point, true);
                    }
                }
            }
        } catch (Throwable error) {
            throw new AssertionError("Could not inspect real model geometry", error);
        }
        check(corners.size() >= 4, "At least four baked corners must make up a visible seam");
        return List.copyOf(corners.keySet());
    }

    private static void check(boolean condition, String why) {
        if (!condition) throw new AssertionError(why);
    }
}

