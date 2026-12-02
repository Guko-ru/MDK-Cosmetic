package com.mdk.cosmetic.client.eyes;



import com.mdk.cosmetic.mixin.BodyCubeDefinitionAccess;

import com.mdk.cosmetic.mixin.BodyCubeGrowthAccess;

import com.mdk.cosmetic.mixin.BodyCubeListAccess;

import com.mdk.cosmetic.mixin.BodyBakedCubesAccess;

import com.mojang.blaze3d.vertex.PoseStack;

import com.mojang.logging.LogUtils;

import com.mojang.math.Axis;

import java.lang.invoke.MethodHandle;

import java.lang.reflect.Field;

import java.lang.reflect.Modifier;

import java.util.ArrayList;

import java.util.Arrays;

import java.util.IdentityHashMap;

import java.util.List;

import java.util.Map;

import java.util.Set;

import java.util.WeakHashMap;

import net.minecraft.client.model.HumanoidModel;

import net.minecraft.client.model.player.PlayerModel;

import net.minecraft.client.model.geom.ModelPart;

import net.minecraft.client.model.geom.PartPose;

import net.minecraft.client.model.geom.builders.CubeDeformation;

import net.minecraft.client.model.geom.builders.CubeListBuilder;

import net.minecraft.client.model.geom.builders.MeshDefinition;

import net.minecraft.client.model.geom.builders.PartDefinition;

import net.minecraft.core.Direction;

import net.minecraft.util.Mth;

import org.joml.Quaternionf;

import org.joml.Matrix4f;

import org.joml.Vector3f;



/** Uses the original skin UVs on both halves of each arm, leg and outer layer. */

public final class BodyRig {

    public static final String JOINT = "mdk_lower_limb";

    static final String SPINE = "mdk_upper_spine";

    private static final String GRIP = "mdk_grip";

    private static final float GRIP_Y = 10f / 16;

    private static final float GRIP_Z = -2f / 16;

    private static final Set<Direction> SIDES = Set.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);

    private static final Set<Direction> SIDES_AND_TOP = Set.of(

            Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN);

    // Model coordinates grow down from the head. The baked cube's UP quad is the sole/palm.

    private static final Set<Direction> BOTTOM = Set.of(Direction.UP);

    private static final Set<Direction> TOP = Set.of(Direction.DOWN);

    // A null value remembers a baked part whose geometry cannot be safely welded.

    private static final Map<ModelPart, Seam> SEAMS = new WeakHashMap<>();

    private static MeshAccess meshes;

    private static boolean meshBindingUnavailable;

    private static boolean warnedUnsupportedGeometry;



    private BodyRig() {}



    public static void playerMesh(MeshDefinition mesh, CubeDeformation base, boolean slim) {

        var root = mesh.getRoot();

        float shoulder = slim ? 2.5f : 2;

        int armWidth = slim ? 3 : 4;

        int rightOffset = slim ? -2 : -3;

        var overlay = base.extend(.25f);

        torso(root, "body", 16, 16, base);

        torso(root, "jacket", 16, 32, overlay);

        limb(root, "right_arm", 40, 16, -5, shoulder, rightOffset, -2, armWidth, base, false);

        limb(root, "left_arm", 32, 48, 5, shoulder, -1, -2, armWidth, base, false);

        root.getChild("right_arm").addOrReplaceChild(GRIP, CubeListBuilder.create(), PartPose.ZERO);

        root.getChild("left_arm").addOrReplaceChild(GRIP, CubeListBuilder.create(), PartPose.ZERO);

        limb(root, "right_sleeve", 40, 32, -5, shoulder, rightOffset, -2, armWidth, overlay, false);

        limb(root, "left_sleeve", 48, 48, 5, shoulder, -1, -2, armWidth, overlay, false);

        limb(root, "right_leg", 0, 16, -1.9f, 12, -2, 0, 4, base, false);

        limb(root, "left_leg", 16, 48, 1.9f, 12, -2, 0, 4, base, false);

        limb(root, "right_pants", 0, 32, -1.9f, 12, -2, 0, 4, overlay, false);

        limb(root, "left_pants", 0, 48, 1.9f, 12, -2, 0, 4, overlay, false);

        // The bend rig uses independently posed apparel parts at the model root.
        // Clear vanilla's nested cubes so the same skin layer is not drawn twice.
        java.util.Map.of("left_arm", "left_sleeve", "right_arm", "right_sleeve",
                "left_leg", "left_pants", "right_leg", "right_pants", "body", "jacket")
                .forEach((bone, layer) -> root.getChild(bone).addOrReplaceChild(layer,
                        CubeListBuilder.create(), PartPose.ZERO));

    }



    public static void armorMesh(MeshDefinition mesh, CubeDeformation inflate, net.minecraft.world.entity.EquipmentSlot slot) {

        var root = mesh.getRoot();

        if (slot == net.minecraft.world.entity.EquipmentSlot.CHEST || slot == net.minecraft.world.entity.EquipmentSlot.LEGS) {
            torso(root, "body", 16, 16, inflate);
        }
        if (slot == net.minecraft.world.entity.EquipmentSlot.CHEST) {
            limb(root, "right_arm", 40, 16, -5, 2, -3, -2, 4, inflate, false);
            limb(root, "left_arm", 40, 16, 5, 2, -1, -2, 4, inflate, true);
        }
        if (slot == net.minecraft.world.entity.EquipmentSlot.LEGS || slot == net.minecraft.world.entity.EquipmentSlot.FEET) {
            var legs = inflate.extend(-.1f);
            limb(root, "right_leg", 0, 16, -1.9f, 12, -2, 0, 4, legs, false);
            limb(root, "left_leg", 0, 16, 1.9f, 12, -2, 0, 4, legs, true);
        }

    }



    /** Three sculpted bands along the original torso UV strip. The waist and chest rotate separately. */

    private static void torso(PartDefinition root, String name, int u, int v, CubeDeformation growth) {

        var inflate = (BodyCubeGrowthAccess) growth;

        var sides = new CubeDeformation(inflate.mdk$growX(), 0, inflate.mdk$growZ());

        float trim = inflate.mdk$growY();

        var pelvis = band(u, v, 8, 8, 4 + trim, sides, BOTTOM);

        var waist = band(u, v, 4, -4, 4, sides, Set.of());

        var chest = band(u, v, 0, -4 - trim, 4 + trim, sides, TOP);

        var base = root.addOrReplaceChild(name, pelvis, PartPose.ZERO);

        var center = base.addOrReplaceChild(SPINE, waist, PartPose.offset(0, 8, 0));

        center.addOrReplaceChild(SPINE, chest, PartPose.offset(0, -4, 0));

    }



    private static CubeListBuilder band(int u, int v, int uvY, float y, float size, CubeDeformation growth,

                                        Set<Direction> end) {

        var builder = CubeListBuilder.create();

        var cubes = ((BodyCubeListAccess) builder).mdk$cubes();

        cubes.add(BodyCubeDefinitionAccess.mdk$define(null, u, v + uvY, -4, y, -2, 8, size, 4,

                growth, false, 1, 1, SIDES));

        if (!end.isEmpty()) cubes.add(BodyCubeDefinitionAccess.mdk$define(null, u, v, -4, y, -2, 8, size, 4,

                growth, false, 1, 1, end));

        return builder;

    }



    private static void limb(PartDefinition root, String name, int u, int v, float pivotX, float pivotY,

                             int x, int y, int width, CubeDeformation growth, boolean mirror) {

        var deformation = (BodyCubeGrowthAccess) growth;

        float halfHeight = deformation.mdk$growY() / 2;

        // Inflate toward the elbow/knee only as far as the join. No double-thick overlapping sleeve faces.

        var segment = new CubeDeformation(deformation.mdk$growX(), halfHeight, deformation.mdk$growZ());

        var upper = CubeListBuilder.create();

        ((BodyCubeListAccess) upper).mdk$cubes().add(BodyCubeDefinitionAccess.mdk$define(null, u, v, x,

                y - halfHeight, -2, width, 6, 4, segment, mirror, 1, 1, SIDES_AND_TOP));

        var upperPart = root.addOrReplaceChild(name, upper, PartPose.offset(pivotX, pivotY, 0));

        CubeListBuilder lower = CubeListBuilder.create();

        var cubes = ((BodyCubeListAccess) lower).mdk$cubes();

        // Offset the vertical side UVs; keep the sole/palm cap in its original rectangle.

        cubes.add(BodyCubeDefinitionAccess.mdk$define(null, u, v + 6, x, halfHeight, -2, width, 6, 4, segment, mirror, 1, 1, SIDES));

        cubes.add(BodyCubeDefinitionAccess.mdk$define(null, u, v, x, halfHeight, -2, width, 6, 4, segment, mirror, 1, 1, BOTTOM));

        upperPart.addOrReplaceChild(JOINT, lower, PartPose.offset(0, y + 6, 0));

    }



    public static void bend(ModelPart limb, float pitch) {

        if (limb.hasChild(JOINT)) limb.getChild(JOINT).xRot = Math.clamp(pitch, -2.15f, 2.02f);

    }



    public static float bend(ModelPart limb) {

        return limb.hasChild(JOINT) ? limb.getChild(JOINT).xRot : 0;

    }



    public static void copyBend(ModelPart from, ModelPart to) {

        bend(to, bend(from));

    }



    public static void spine(HumanoidModel<?> model, float pitch, float yaw, float roll) {

        if (!model.body.hasChild(SPINE)) return;

        float x = Math.clamp(pitch, -.82f, .82f), y = Math.clamp(yaw, -.65f, .65f), z = Math.clamp(roll, -.48f, .48f);

        var waist = model.body.getChild(SPINE);

        var chest = waist.getChild(SPINE);

        waist.setRotation(x * .57f, y * .38f, z * .55f);

        chest.setRotation(x * .43f, y * .62f, z * .45f);

    }



    public static void addSpine(HumanoidModel<?> model, float pitch, float yaw, float roll) {

        if (!model.body.hasChild(SPINE)) return;

        var waist = model.body.getChild(SPINE);

        var chest = waist.getChild(SPINE);

        spine(model, waist.xRot + chest.xRot + pitch, waist.yRot + chest.yRot + yaw, waist.zRot + chest.zRot + roll);

    }



    public static void copySpine(ModelPart from, ModelPart to) {

        if (!to.hasChild(SPINE)) return;

        var target = to.getChild(SPINE);

        if (!from.hasChild(SPINE)) {

            target.resetPose();

            target.getChild(SPINE).resetPose();

            return;

        }

        var source = from.getChild(SPINE);

        target.loadPose(source.storePose());

        target.getChild(SPINE).loadPose(source.getChild(SPINE).storePose());

    }



    private static final java.util.Map<HumanoidModel<?>, org.joml.Matrix4f> CAPES = new java.util.WeakHashMap<>();



    static void clearCape(HumanoidModel<?> model) {

        var matrix = CAPES.get(model);

        if (matrix != null) matrix.identity();

    }



    public static void carryCape(HumanoidModel<?> model, PoseStack pose) {

        var matrix = CAPES.get(model);

        if (matrix != null) pose.mulPose(matrix);

    }



    /** Moves the shoulder and neck attachments with both torso joints while retaining the vanilla reference pose. */

    static void carryUpper(HumanoidModel<?> model, PartPose reference) {

        var body = model.body;

        if (!body.hasChild(SPINE)) return;

        var waist = body.getChild(SPINE);

        var chest = waist.getChild(SPINE);

        if (body.x == reference.x() && body.y == reference.y() && body.z == reference.z() && body.xRot == reference.xRot()

                && body.yRot == reference.yRot() && body.zRot == reference.zRot() && waist.xRot == 0 && waist.yRot == 0 && waist.zRot == 0

                && chest.xRot == 0 && chest.yRot == 0 && chest.zRot == 0) return;

        var inverse = new Quaternionf().rotationZYX(reference.zRot(), reference.yRot(), reference.xRot()).conjugate();

        var base = rotation(body);

        var atWaist = new Quaternionf(base).mul(rotation(waist));

        var atChest = new Quaternionf(atWaist).mul(rotation(chest));

        var delta = new Quaternionf(atChest).mul(inverse);

        var origin = new Vector3f(chest.x, chest.y, chest.z).rotate(atWaist)

                .add(new Vector3f(waist.x, waist.y, waist.z).rotate(base)).add(body.x, body.y, body.z);

        float restY = waist.y + chest.y;

        CAPES.computeIfAbsent(model, ignored -> new org.joml.Matrix4f()).translation(origin.x / 16, origin.y / 16, origin.z / 16)

                .rotate(atChest).translate(0, -restY / 16, 0).rotate(inverse)

                .translate(-reference.x() / 16, -reference.y() / 16, -reference.z() / 16);

        carryPosition(model.rightArm, reference, inverse, atChest, origin, restY);

        carryPosition(model.leftArm, reference, inverse, atChest, origin, restY);

        orient(model.rightArm, new Quaternionf(delta).mul(rotation(model.rightArm)));

        orient(model.leftArm, new Quaternionf(delta).mul(rotation(model.leftArm)));

        // Head tracks already include the gaze and neck rotation. Move the attachment with the chest.

        carryPosition(model.head, reference, inverse, atChest, origin, restY);

    }



    private static void carryPosition(ModelPart part, PartPose before, Quaternionf inverse,

                                      Quaternionf target, Vector3f origin, float restY) {

        var offset = new Vector3f(part.x - before.x(), part.y - before.y(), part.z - before.z()).rotate(inverse);

        offset.y -= restY;

        offset.rotate(target).add(origin);

        part.setPos(offset.x, offset.y, offset.z);

    }



    static Quaternionf rotation(ModelPart part) {

        return new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot);

    }



    static void orient(ModelPart part, Quaternionf rotation) {

        // ModelPart applies Rz * Ry * Rx. Recover that exact order for a moved joint.

        float scale = 2f / rotation.lengthSquared();

        float x = rotation.x, y = rotation.y, z = rotation.z, w = rotation.w;

        float sineY = Math.clamp(scale * (w * y - z * x), -1f, 1f);

        float alongY = (float) Math.asin(sineY);

        if (Math.abs(sineY) > .999999f) {

            float alongZ = (float) Math.atan2(scale * (w * z - x * y), 1 - scale * (x * x + z * z));

            part.setRotation(0, alongY, alongZ);

            return;

        }

        float alongX = (float) Math.atan2(scale * (w * x + y * z), 1 - scale * (x * x + y * y));

        float alongZ = (float) Math.atan2(scale * (w * z + x * y), 1 - scale * (y * y + z * z));

        part.setRotation(alongX, alongY, alongZ);

    }



    static void rootHeight(PlayerModel model, float pixels) {

        model.body.y += pixels;

        model.head.y += pixels;

        model.leftArm.y += pixels;

        model.rightArm.y += pixels;

        model.leftLeg.y += pixels;

        model.rightLeg.y += pixels;

    }



    public static void attachHand(ModelPart limb, PoseStack pose) {

        attachLowerLimb(limb, pose);

        float angle = grip(limb);

        if (angle == 0) return;

        // The item layer places the handle here after the vanilla hand rotations.

        pose.translate(0, GRIP_Y, GRIP_Z);

        pose.mulPose(Axis.XP.rotation(angle));

        pose.translate(0, -GRIP_Y, -GRIP_Z);

    }



    static void grip(ModelPart limb, float pitch) {

        if (limb.hasChild(GRIP)) limb.getChild(GRIP).xRot = pitch;

    }



    static float grip(ModelPart limb) {

        return limb.hasChild(GRIP) ? limb.getChild(GRIP).xRot : 0;

    }



    /** Retains the two hand attachments from the last frame of an interrupted swing. */

    static final class ArmPose {

        private float x, y, z, pitch, yaw, roll, elbow, handle;

        private final Quaternionf blended = new Quaternionf(), target = new Quaternionf();



        void remember(ModelPart arm) {

            x = arm.x;

            y = arm.y;

            z = arm.z;

            pitch = arm.xRot;

            yaw = arm.yRot;

            roll = arm.zRot;

            elbow = bend(arm);

            handle = grip(arm);

        }



        void copy(ArmPose source) {

            x = source.x;

            y = source.y;

            z = source.z;

            pitch = source.pitch;

            yaw = source.yaw;

            roll = source.roll;

            elbow = source.elbow;

            handle = source.handle;

        }



        void blend(ModelPart arm, float weight) {

            arm.setPos(Mth.lerp(weight, x, arm.x), Mth.lerp(weight, y, arm.y), Mth.lerp(weight, z, arm.z));

            target.rotationZYX(arm.zRot, arm.yRot, arm.xRot);

            orient(arm, blended.rotationZYX(roll, yaw, pitch).slerp(target, weight));

            bend(arm, Mth.lerp(weight, elbow, bend(arm)));

            grip(arm, Mth.lerp(weight, handle, grip(arm)));

        }

    }



    static void placeBlade(ModelPart arm, int tier, boolean left, float preferredPitch) {

        var pose = new PoseStack();

        arm.translateAndRotate(pose);

        attachLowerLimb(arm, pose);

        pose.translate((left ? 1 : -1) / 16f, GRIP_Y, GRIP_Z);

        var basis = pose.last().pose();

        var outline = SwordOutlines.POINTS[Math.clamp(tier, 1, 4) - 1];

        final float clearance = 22.6f / 16;

        float chosen = preferredPitch;

        if (lowestBladePoint(basis, outline, chosen) > clearance) {

            float low = -.56f, high = preferredPitch;

            // Moving the grip toward horizontal leaves the shoulder and elbow where the score put them.

            for (int i = 0; i < 17; i++) {

                float candidate = (low + high) * .5f;

                if (lowestBladePoint(basis, outline, candidate) > clearance) high = candidate;

                else low = candidate;

            }

            chosen = low;

        }

        grip(arm, chosen);

    }



    private static float lowestBladePoint(Matrix4f basis, float[] outline, float pitch) {

        float sin = (float) Math.sin(pitch), cos = (float) Math.cos(pitch);

        float x = Math.abs(basis.m01());

        float y = basis.m11() * cos + basis.m21() * sin;

        float z = basis.m21() * cos - basis.m11() * sin;

        float low = -Float.MAX_VALUE;

        for (int i = 0; i < outline.length; i += 3)

            low = Math.max(low, x * outline[i] + y * outline[i + 1] + z * outline[i + 2]);

        return basis.m31() + low;

    }



    /** Applies the elbow or knee rotation without moving the origin used by rigid accessories. */

    public static void attachLowerLimb(ModelPart limb, PoseStack pose) {

        if (!limb.hasChild(JOINT)) return;

        var joint = limb.getChild(JOINT);

        if (joint.xRot == 0) return;

        joint.translateAndRotate(pose);

        pose.translate(-joint.x / 16f, -joint.y / 16f, -joint.z / 16f);

    }



    /** The parent and child share a bent cross-section instead of exposing two square end caps. */

    public static void weld(ModelPart parent) {

        if (meshBindingUnavailable) return;

        String childName = parent.hasChild(JOINT) ? JOINT : parent.hasChild(SPINE) ? SPINE : null;

        if (childName == null) return;

        var child = parent.getChild(childName);

        var seam = SEAMS.get(parent);

        if (seam == null) {

            if ((child.xRot == 0 && child.yRot == 0 && child.zRot == 0) || SEAMS.containsKey(parent)) return;

            try {

                seam = new Seam(parent, child);

                SEAMS.put(parent, seam);

            } catch (Throwable error) {

                if (error instanceof VirtualMachineError fatal) throw fatal;

                if (error instanceof ThreadDeath death) throw death;

                SEAMS.put(parent, null);

                if (!warnedUnsupportedGeometry) {

                    warnedUnsupportedGeometry = true;

                    LogUtils.getLogger().warn("Skipping seam welding for an unsupported player model part", error);

                }

                return;

            }

        }

        seam.update(child);

    }



    private record Corner(ModelPart.Vertex[] vertices, int index, ModelPart.Vertex rest) {
        void rotate(Quaternionf angle, float x, float y, float z, Vector3f position) {
            position.set(rest.x() - x, rest.y() - y, rest.z() - z).rotate(angle).add(x, y, z);
            vertices[index] = new ModelPart.Vertex(position.x, position.y, position.z, rest.u(), rest.v());
        }
    }

    private record Face(ModelPart.Vertex[] vertices, Vector3f normal, Vector3f restNormal) {}

    /** The baked cube stores face arrays. Individual native vertices are immutable. */
    record MeshAccess(MethodHandle faces) {
        static MeshAccess bind(ModelPart.Cube cube) throws ReflectiveOperationException {
            var field = Arrays.stream(ModelPart.Cube.class.getDeclaredFields())
                    .filter(candidate -> !Modifier.isStatic(candidate.getModifiers()))
                    .filter(candidate -> candidate.getType() == ModelPart.Polygon[].class)
                    .findFirst().orElseThrow(NoSuchFieldException::new);
            return new MeshAccess(((BodyCubeLookup) cube).mdk$cubeLookup().unreflectGetter(field));
        }

        ModelPart.Polygon[] polygons(ModelPart.Cube cube) throws Throwable {
            return (ModelPart.Polygon[]) faces.invoke(cube);
        }

        void scan(ModelPart.Cube cube, float y, List<Corner> corners, List<Face> surfaces) throws Throwable {
            var polygons = polygons(cube);
            for (int index = 0; index < polygons.length; index++) {
                var polygon = polygons[index];
                if (polygon == null) continue;
                var vertices = polygon.vertices();
                boolean joins = false;
                for (int i = 0; i < vertices.length; i++) {
                    var vertex = vertices[i];
                    if (Math.abs(vertex.y() - y) > .001f) continue;
                    corners.add(new Corner(vertices, i, vertex));
                    joins = true;
                }
                if (joins) {
                    var normal = new Vector3f(polygon.normal());
                    var rest = new Vector3f(normal);
                    surfaces.add(new Face(vertices, normal, rest));
                    polygons[index] = new ModelPart.Polygon(vertices, normal);
                }
            }
        }
    }

    private static final class Section {

        final List<Corner> corners = new ArrayList<>(4);

        final List<Face> faces = new ArrayList<>(4);



        Section(ModelPart part, float y) throws Throwable {

            for (var cube : ((BodyBakedCubesAccess) (Object) part).mdk$bakedCubes()) {

                if (meshes == null) {

                    try {

                        meshes = MeshAccess.bind(cube);

                    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {

                        meshBindingUnavailable = true;

                        throw error;

                    }

                }

                meshes.scan(cube, y, corners, faces);

            }

        }



        void rotate(Quaternionf angle, float x, float y, float z, boolean straight, Vector3f edgeA, Vector3f edgeB) {

            for (var corner : corners) {

                corner.rotate(angle, x, y, z, edgeA);

            }

            for (var face : faces) {

                if (straight) face.normal.set(face.restNormal);

                else {

                    var first = face.vertices[0];
                    var second = face.vertices[1];
                    var last = face.vertices[3];
                    edgeA.set(second.x() - first.x(), second.y() - first.y(), second.z() - first.z());
                    edgeB.set(last.x() - first.x(), last.y() - first.y(), last.z() - first.z());

                    edgeA.cross(edgeB);

                    if (edgeA.lengthSquared() < 1e-8f) face.normal.set(face.restNormal);

                    else {

                        edgeA.normalize();

                        if (edgeA.dot(face.restNormal) < 0) edgeA.negate();

                        face.normal.set(edgeA);

                    }

                }

            }

        }

    }



    private static final class Seam {

        final Section parent, child;

        final Quaternionf midpoint = new Quaternionf();

        final Vector3f edgeA = new Vector3f(), edgeB = new Vector3f();

        float pitch, yaw, roll;



        Seam(ModelPart parent, ModelPart child) throws Throwable {

            this.parent = new Section(parent, child.y);

            this.child = new Section(child, 0);

        }



        void update(ModelPart joint) {

            if (pitch == joint.xRot && yaw == joint.yRot && roll == joint.zRot) return;

            pitch = joint.xRot;

            yaw = joint.yRot;

            roll = joint.zRot;

            boolean straight = pitch == 0 && yaw == 0 && roll == 0;

            midpoint.rotationZYX(roll, yaw, pitch);

            midpoint.set(midpoint.x, midpoint.y, midpoint.z, midpoint.w + 1).normalize();

            parent.rotate(midpoint, joint.x, joint.y, joint.z, straight, edgeA, edgeB);

            child.rotate(midpoint.conjugate(), 0, 0, 0, straight, edgeA, edgeB);

        }

    }

}

