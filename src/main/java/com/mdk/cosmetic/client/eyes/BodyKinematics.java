package com.mdk.cosmetic.client.eyes;

import com.mdk.cosmetic.client.CollectorShipRenderer;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;




final class BodyKinematics {

    private static final float UPPER_ARM = 4f;

    private static final float LOWER_ARM = 5.65f;

    private static final float FLOOR = 24.016f;



    private BodyKinematics() {}



    static void pinFloor(PlayerModel model) {

        float correction = FLOOR - Math.max(lowestFoot(model.leftLeg), lowestFoot(model.rightLeg));

        if (Float.isFinite(correction) && Math.abs(correction) > .001f) BodyRig.rootHeight(model, correction);

    }



    static float lowestFoot(ModelPart leg) {

        var upper = BodyRig.rotation(leg);

        var shank = new Quaternionf(upper).rotateX(BodyRig.bend(leg));

        var knee = new Vector3f(0, 6, 0).rotate(upper);

        float lowest = Float.NEGATIVE_INFINITY;

        var vertex = new Vector3f();

        for (int i = 0; i < 4; i++) {

            vertex.set((i & 1) == 0 ? -2 : 2, 6, (i & 2) == 0 ? -2 : 2).rotate(shank);

            lowest = Math.max(lowest, leg.y + knee.y + vertex.y);

        }

        return lowest;

    }



    static void contact(PlayerModel model, AbstractClientPlayer actor, boolean right, Vec3 target,

                        float partial, float progress, float blend) {

        if (target == null) return;

        float engagement = smooth((progress - .15f) / .27f) * smooth((.85f - progress) / .23f) * blend;

        if (engagement < .001f) return;

        Vec3 feet = renderFeet(actor, partial);

        float facing = Mth.rotLerp(partial, actor.yBodyRotO, actor.yBodyRot) * Mth.DEG_TO_RAD;

        reachWorld(right ? model.rightArm : model.leftArm, right, feet, facing, actor.isCrouching(), target, engagement);

    }



    static void ladder(PlayerModel model, AbstractClientPlayer actor, float partial, float phase, boolean stationary) {

        var at = actor.blockPosition();

        var ladder = actor.level().getBlockState(at);

        if (!ladder.is(Blocks.LADDER)) return;

        var face = ladder.getValue(LadderBlock.FACING);

        float bodyYaw = Mth.rotLerp(partial, actor.yBodyRotO, actor.yBodyRot);

        float alignment = Mth.cos(Mth.wrapDegrees(bodyYaw - face.getOpposite().toYRot()) * Mth.DEG_TO_RAD);

        float facingWeight = smooth((alignment - .38f) / .52f);

        if (facingWeight < .001f) return;



        var feet = renderFeet(actor, partial);

        var across = new Vec3(-face.getStepZ(), 0, face.getStepX());

        var rail = Vec3.atCenterOf(at).subtract(face.getUnitVec3().scale(.35));

        float step = Mth.cos((phase - .24f) * Mth.TWO_PI);

        float crouch = actor.isCrouching() ? 2 : 0;

        float yaw = bodyYaw * Mth.DEG_TO_RAD;

        ladderHand(actor, model.rightArm, true, feet, yaw, crouch, rail.subtract(across.scale(.235)),

                facingWeight * (stationary ? 1 : smooth((step - .15f) / .59f)));

        ladderHand(actor, model.leftArm, false, feet, yaw, crouch, rail.add(across.scale(.235)),

                facingWeight * (stationary ? 1 : smooth((-step - .15f) / .59f)));

    }



    private static Vec3 renderFeet(AbstractClientPlayer actor, float partial) {

        Vec3 feet = actor.getPosition(partial);

        Vec3 deck = CollectorShipRenderer.cameraOffset(actor, partial);

        return deck == null ? feet : feet.add(deck);

    }



    private static void ladderHand(AbstractClientPlayer actor, ModelPart arm, boolean right, Vec3 feet, float facing,

                                   float crouch, Vec3 rail, float weight) {

        if (weight < .001f) return;

        var upper = BodyRig.rotation(arm);

        float gripY = arm.y + new Vector3f(0, UPPER_ARM, 0).rotate(upper).y

                + new Vector3f(0, LOWER_ARM, 0).rotateX(BodyRig.bend(arm)).rotate(upper).y;

        double handY = feet.y + (FLOOR - gripY - crouch) / 16;

        double rungY = Math.floor(handY * 4) / 4 + .125;

        if (!actor.level().getBlockState(BlockPos.containing(rail.x, rungY, rail.z)).is(Blocks.LADDER)) return;

        var target = new Vec3(rail.x, rungY, rail.z);

        float rungWeight = smooth((float) ((.125 - Math.abs(rungY - handY)) / .064));

        reachWorld(arm, right, feet, facing, crouch != 0, target, weight * rungWeight);

    }



    private static void reachWorld(ModelPart arm, boolean right, Vec3 feet, float facing, boolean crouching,

                                   Vec3 target, float engagement) {

        var world = target.subtract(feet);

        float x = (float) (world.x * Mth.cos(facing) + world.z * Mth.sin(facing)) * 16;

        float y = FLOOR - (float) world.y * 16 - (crouching ? 2 : 0);

        float z = (float) (world.x * Mth.sin(facing) - world.z * Mth.cos(facing)) * 16;

        reach(arm, right, new Vector3f(x, y, z), engagement);

    }



    /** An anatomically limited two-link solve. The pole keeps the elbow outside the torso. */

    static boolean reach(ModelPart arm, boolean right, Vector3f target, float weight) {

        if (!arm.hasChild(BodyRig.JOINT)) return false;

        var aim = new Vector3f(target).sub(arm.x, arm.y, arm.z);

        float length = aim.length();

        if (!Float.isFinite(length) || length < .06f || length > 14f) return false;

        float safe = Math.clamp(length, 3.9f, UPPER_ARM + LOWER_ARM - .065f);

        aim.div(length);

        var pole = new Vector3f(right ? -.79f : .79f, .72f, -.12f);

        pole.fma(-pole.dot(aim), aim);

        if (pole.lengthSquared() < .0001f) pole.set(0, 0, 1).fma(-aim.z, aim);

        pole.normalize();

        float angle = (UPPER_ARM * UPPER_ARM + safe * safe - LOWER_ARM * LOWER_ARM) / (2 * UPPER_ARM * safe);

        angle = Math.clamp(angle, -1, 1);

        var upper = new Vector3f(aim).mul(angle).fma((float) Math.sqrt(Math.max(0, 1 - angle * angle)), pole);

        var lower = new Vector3f(aim).mul(safe).fma(-UPPER_ARM, upper).normalize();

        float dot = Math.clamp(upper.dot(lower), -1, 1);

        var zAxis = new Vector3f(upper).mul(dot).sub(lower).normalize();

        var xAxis = new Vector3f(upper).cross(zAxis).normalize();

        var basis = new Matrix3f().setColumn(0, xAxis).setColumn(1, upper).setColumn(2, zAxis);

        var desired = new Quaternionf().setFromNormalized(basis);

        float blend = weight * smooth((14 - length) / 4.2f);

        BodyRig.orient(arm, BodyRig.rotation(arm).slerp(desired, blend));

        BodyRig.bend(arm, Mth.lerp(blend, BodyRig.bend(arm), -(float) Math.acos(dot)));

        return true;

    }



    private static float smooth(float input) {

        float t = Math.clamp(input, 0, 1);

        return t * t * (3 - 2 * t);

    }

}

