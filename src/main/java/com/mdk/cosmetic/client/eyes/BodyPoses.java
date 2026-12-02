package com.mdk.cosmetic.client.eyes;



import com.mdk.cosmetic.CollectorCannonOperatorSeat;

import com.mdk.cosmetic.CollectorShipLadder;

import com.mdk.cosmetic.CollectorShipSeat;

import com.mdk.cosmetic.CollectorSwordProgress;

import com.mdk.cosmetic.MDKCosmetic;

import com.mdk.cosmetic.client.CollectorHelpersClient;

import com.mdk.cosmetic.client.eyes.BodyMotionLibrary.Bone;

import com.mdk.cosmetic.client.eyes.BodyMotionLibrary.Clip;

import com.mdk.cosmetic.client.eyes.BodyMotionLibrary.Group;

import com.mdk.cosmetic.eyes.BodyNetwork.Feature;

import net.minecraft.client.model.player.PlayerModel;

import net.minecraft.client.model.geom.ModelPart;

import net.minecraft.client.player.AbstractClientPlayer;

import net.minecraft.tags.BlockTags;

import net.minecraft.util.Mth;

import net.minecraft.world.entity.LivingEntity;

import net.minecraft.world.InteractionHand;

import net.minecraft.world.item.ItemStack;

import java.util.Locale;



/** Combines the locomotion rig, the upper-body action and the final physical contacts. */

final class BodyPoses {

    private static final ThreadLocal<PoseFrame> FRAMES = ThreadLocal.withInitial(PoseFrame::new);



    private BodyPoses() {}



    static void pose(PlayerModel model, LivingEntity actor, float limb, float motion, float age,

                     Clip preview, float previewTime) {

        clearArticulation(model);

        BodyRig.clearCape(model);

        if (!(actor instanceof AbstractClientPlayer player) || player.isSpectator() || !player.isAlive()

                || player.getVehicle() instanceof CollectorShipSeat || player.getVehicle() instanceof CollectorCannonOperatorSeat) return;

        int flags = BodyClient.flags(player);

        if (!Feature.BODY.in(flags)) return;

        // The first-person arm-only pass supplies a dummy life and swing. Its item pass is independent.

        if (preview == null && age == 0 && limb == 0 && motion == 0) return;

        var frame = FRAMES.get();

        frame.begin(model, Feature.JOINTS.in(flags));

        var reference = model.body.storePose();

        boolean floor;

        BodyInteractions.Contact contact = null;

        BodyInteractions.Contact outgoingContact = null;

        BodyMotionState.Action ladderAction = null;

        BodyMotionState dualActionState = null;

        float partial = Math.clamp(age - player.tickCount, 0, 1);



        if (preview != null) {

            if (permitted(preview, flags)) frame.apply(preview, previewTime, 1, preview.id().startsWith("use/bow_"), false, 0);

            if (Feature.BREATHING.in(flags) && preview.group() == Group.IDLE) breathe(model, previewTime * preview.duration(), .78f);

            floor = preview.floor();

        } else if (player.isSleeping()) {

            if (Feature.SLEEP.in(flags)) frame.apply(BodyMotionLibrary.get(Group.LOCOMOTION, "sleep"), age / 116, 1, false, false, 0);

            floor = false;

        } else if (player.isPassenger() || player.isFallFlying() || player.isVisuallySwimming() || player.isAutoSpinAttack()) {

            frame.end();

            return;

        } else {

            var state = BodyMotionState.of(player);

            boolean climbing = player.onClimbable();

            boolean wall = mimicWall(player) && !player.level().getBlockState(player.blockPosition()).is(BlockTags.CLIMBABLE)

                    && CollectorShipLadder.contact(player) == null;

            if ((climbing || wall) && Feature.CLIMB.in(flags)) {

                var action = state.climb(player, age, partial, !wall);

                frame.apply(action, 1, player.isUsingItem(), 0);

                if (!wall && !player.isUsingItem()) ladderAction = action;

                floor = false;

            } else {

                floor = state.grounded();

                if (canMove(player, flags) && (motion > .025f || player.isCrouching())) {

                    frame.walk(state.walk(player, age, limb, motion, partial, player.isCrouching(), player.isSprinting()),

                            player.isCrouching() ? 1 : smooth(motion / .44f), player.isUsingItem());

                }

                if (Feature.WALK.in(flags) && !player.isInWater()) {

                    // A short unsupported stride keeps its footfall underneath a light balancing motion.

                    frame.air("air_stride", age / 30, state.balance(partial) * .46f, player.isUsingItem());

                    if (frame.joints) {

                        float tuck = state.kneeFlex(partial);

                        // Lift the thighs as the knees flex; retain the existing stride and its leading foot.

                        model.leftLeg.xRot -= tuck * .58f;

                        model.rightLeg.xRot -= tuck * .58f;

                        BodyRig.bend(model.leftLeg, BodyRig.bend(model.leftLeg) + tuck);

                        BodyRig.bend(model.rightLeg, BodyRig.bend(model.rightLeg) + tuck);

                    }

                    frame.air("jump_fall", state.descentTime(partial) / 18, state.falling(partial), player.isUsingItem());

                    frame.air("land", state.airTime(partial) / 12, state.landing(partial), player.isUsingItem());

                    frame.air("lotus_flight", age / 80, state.lotus(partial), player.isUsingItem());

                }



                float guardWeight = Feature.COMBAT.in(flags) ? state.dualGuard(partial) : 0;

                if (Feature.IDLE.in(flags)) applyIdle(frame, player, partial, state.idleWeight(partial) * (1 - guardWeight));

                if (guardWeight > .001f) {

                    var guard = BodyMotionLibrary.get(Group.COMBAT, "dual/guard");

                    frame.guard(guard, age / guard.duration(), guardWeight, motion,

                            BodyMotionState.isLeft(player, InteractionHand.MAIN_HAND));

                }

                if (Feature.BLOCK_ACTIONS.in(flags)) contact = BodyInteractions.pose(player, partial);

                var action = Feature.COMBAT.in(flags) ? state.action(player, partial) : null;

                if (contact != null) {

                    outgoingContact = BodyInteractions.outgoingPose(player, partial);

                    applyContact(frame, player, outgoingContact);

                    applyContact(frame, player, contact);

                } else if (action != null) {

                    float transition = 1;

                    if (action.clip().id().startsWith("combat/dual/")) {

                        dualActionState = state;

                        var previous = state.previousDual(player, partial);

                        if (previous != null) {

                            transition = state.dualTransition(partial);

                            frame.apply(previous, actionEnvelope(previous.clip(), previous.phase()) * (1 - transition), false, 0);

                        }

                    }

                    float aim = aiming(action.clip()) ? model.head.xRot : 0;

                    frame.apply(action, actionEnvelope(action.clip(), action.phase()) * transition, false, aim);

                }

                if (Feature.BREATHING.in(flags)) breathe(model, age, 1 - Math.clamp(motion, 0, 1) * .83f);

            }

        }



        BodyRig.carryUpper(model, reference);

        if (floor) BodyKinematics.pinFloor(model);

        if (ladderAction != null && frame.joints) BodyKinematics.ladder(model, player, partial, ladderAction.phase(),

                ladderAction.clip().id().equals("locomotion/climb_hold"));

        if (frame.joints) {

            followContact(model, player, outgoingContact, partial);

            followContact(model, player, contact, partial);

        }

        if (dualActionState != null) dualActionState.blendDualArms(model, partial);

        if (preview == null && BodyOrbitCamera.controlsHead(player)) {

            float facing = Mth.rotLerp(partial,player.yBodyRotO,player.yBodyRot);

            float gaze = Mth.rotLerp(partial,player.yHeadRotO,player.yHeadRot);

            model.head.yRot = Mth.clamp(Mth.wrapDegrees(gaze-facing),-com.mdk.cosmetic.eyes.OrbitFacing.LIMIT,

                    com.mdk.cosmetic.eyes.OrbitFacing.LIMIT) * Mth.DEG_TO_RAD;

            model.head.xRot = player.getViewXRot(partial) * Mth.DEG_TO_RAD;

        }

        if (floor) {

            boolean mainLeft = BodyMotionState.isLeft(player, InteractionHand.MAIN_HAND);

            limitGrip(player, model.leftArm, player.getItemInHand(mainLeft ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND), true);

            limitGrip(player, model.rightArm, player.getItemInHand(mainLeft ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND), false);

        }

        if (dualActionState != null) dualActionState.rememberDualArms(model, partial);

        copyLayers(model);

        frame.end();

    }



    private static void limitGrip(AbstractClientPlayer player, ModelPart arm, ItemStack item, boolean left) {

        float angle = BodyRig.grip(arm);

        if (angle == 0 || !item.is(MDKCosmetic.COLLECTOR_SWORD.get())) return;

        BodyRig.placeBlade(arm, com.mdk.cosmetic.client.CollectorStyleClient.model(item, player), left, angle);

    }



    private static void applyContact(PoseFrame frame, AbstractClientPlayer player, BodyInteractions.Contact contact) {

        if (contact == null) return;

        var clip = BodyMotionLibrary.get(Group.CONTACT, contact.motion().name().toLowerCase(Locale.ROOT));

        float weight = actionEnvelope(clip, contact.progress()) * contact.blend();

        frame.apply(clip, contact.progress(), weight, BodyMotionState.isLeft(player, contact.hand()), false, 0);

    }



    private static void followContact(PlayerModel model, AbstractClientPlayer player,

                                      BodyInteractions.Contact contact, float partial) {

        if (contact == null || contact.target() == null) return;

        var target = contact.target();

        if (contact.motion().name().endsWith("CHEST_OPEN"))

            target = target.add(0, smooth((contact.progress() - .42f) / .29f) * .16, 0);

        BodyKinematics.contact(model, player, !BodyMotionState.isLeft(player, contact.hand()),

                target, partial, contact.progress(), contact.blend());

    }



    static boolean permitted(Clip clip, int flags) {

        return switch (clip.group()) {

            case IDLE -> Feature.IDLE.in(flags);

            case COMBAT, USE -> Feature.COMBAT.in(flags);

            case CONTACT -> Feature.BLOCK_ACTIONS.in(flags);

            case LOCOMOTION -> {

                String name = clip.id().substring("locomotion/".length());

                if (name.startsWith("crouch")) yield Feature.CROUCH.in(flags);

                if (name.startsWith("sprint")) yield Feature.SPRINT.in(flags);

                if (name.startsWith("climb")) yield Feature.CLIMB.in(flags);

                if (name.equals("sleep")) yield Feature.SLEEP.in(flags);

                yield Feature.WALK.in(flags);

            }

        };

    }



    private static boolean aiming(Clip clip) {

        String name = clip.id();

        return name.startsWith("use/bow_") || name.startsWith("use/crossbow_") || name.startsWith("use/trident_")

                || name.equals("use/spyglass");

    }



    private static boolean canMove(AbstractClientPlayer actor, int flags) {

        if (actor.isCrouching()) return Feature.CROUCH.in(flags);

        return actor.isSprinting() ? Feature.SPRINT.in(flags) : Feature.WALK.in(flags);

    }



    private static boolean mimicWall(AbstractClientPlayer player) {

        return CollectorHelpersClient.mimicClimbing(player) && !player.onGround()

                && player.getY() - player.yo > .012 && !player.getAbilities().flying

                && !player.level().noCollision(player, player.getBoundingBox().inflate(.07, 0, .07));

    }



    private static void breathe(PlayerModel model, float age, float weight) {

        float inhale = (BodyCameraMotion.breath(age) - .5f) * weight;

        BodyRig.addSpine(model, inhale * -.049f, inhale * .009f, inhale * .012f);

        // The shoulder anchors follow the rib cage and the head stays almost level with the horizon.

        model.head.xRot += inhale * .018f;

        model.leftArm.zRot += inhale * .038f;

        model.rightArm.zRot -= inhale * .036f;

    }



    private static void applyIdle(PoseFrame frame, AbstractClientPlayer player, float partial, float weight) {

        if (weight <= .001f) return;

        long now = player.level().getGameTime();

        long slot = Math.floorDiv(now, 820);

        long hash = mix(player.getUUID().getLeastSignificantBits() ^ slot * 0x9E3779B97F4A7C15L);

        var motions = BodyMotionLibrary.group(Group.IDLE);

        var clip = motions.get(Math.floorMod((int) (hash >>> 35), motions.size()));

        float elapsed = Math.floorMod(now, 820) + partial - (72 + Math.floorMod((int) hash, 540));

        if (elapsed >= 0 && elapsed < clip.duration()) frame.apply(clip, elapsed / clip.duration(), weight, false, false, 0);

    }



    static float actionEnvelope(Clip clip, float phase) {

        return switch (clip.group()) {

            case COMBAT -> BodyMotionState.ease(phase / .16f) * BodyMotionState.ease((1 - phase) / .23f);

            case CONTACT -> BodyMotionState.ease(phase / .17f) * BodyMotionState.ease((1 - phase) / .20f);

            default -> 1;

        };

    }



    static void clearArticulation(PlayerModel model) {

        BodyRig.spine(model, 0, 0, 0);

        if (model.jacket.hasChild(BodyRig.SPINE)) BodyRig.copySpine(model.body, model.jacket);

        BodyRig.bend(model.leftArm, 0);

        BodyRig.bend(model.rightArm, 0);

        BodyRig.bend(model.leftLeg, 0);

        BodyRig.bend(model.rightLeg, 0);

        BodyRig.bend(model.leftSleeve, 0);

        BodyRig.bend(model.rightSleeve, 0);

        BodyRig.bend(model.leftPants, 0);

        BodyRig.bend(model.rightPants, 0);

        BodyRig.grip(model.leftArm, 0);

        BodyRig.grip(model.rightArm, 0);

    }



    static void copyLayers(PlayerModel model) {

        model.hat.loadPose(model.head.storePose());

        model.jacket.loadPose(model.body.storePose());

        model.leftSleeve.loadPose(model.leftArm.storePose());

        model.rightSleeve.loadPose(model.rightArm.storePose());

        model.leftPants.loadPose(model.leftLeg.storePose());

        model.rightPants.loadPose(model.rightLeg.storePose());

        BodyRig.copySpine(model.body, model.jacket);

        BodyRig.copyBend(model.leftArm, model.leftSleeve);

        BodyRig.copyBend(model.rightArm, model.rightSleeve);

        BodyRig.copyBend(model.leftLeg, model.leftPants);

        BodyRig.copyBend(model.rightLeg, model.rightPants);

    }



    private static long mix(long value) {

        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;

        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;

        return value ^ (value >>> 31);

    }



    private static float smooth(float time) {

        float x = Math.clamp(time, 0, 1);

        return x * x * (3 - 2 * x);

    }



    private static final class PoseFrame implements BodyMotionLibrary.PoseSink {

        private static final Bone[] BONES = Bone.values();

        private final float[] blends = new float[BONES.length * 3];

        private PlayerModel model;

        private boolean joints, additive, hands, collecting, guard;

        private float weight, aimPitch, mix;

        private float guardMotion, guardStride;

        private int present;



        void begin(PlayerModel model, boolean joints) {

            this.model = model;

            this.joints = joints;

        }



        void end() { model = null; }



        void air(String name, float phase, float blend, boolean holding) {

            if (blend > .001f) apply(BodyMotionLibrary.get(Group.LOCOMOTION, name), phase, blend, false, holding, 0);

        }



        void guard(Clip clip, float phase, float blend, float motion, boolean left) {

            guard = true;

            guardMotion = Math.clamp(motion, 0, 1);

            guardStride = smooth(motion / .38f);

            apply(clip, phase, blend, left, false, 0);

            guard = false;

        }



        void apply(BodyMotionState.Action action, float weight, boolean hands, float aim) {

            apply(action.clip(), action.phase(), weight, action.mirrored(), hands, aim);

        }



        void apply(Clip motion, float phase, float weight, boolean left, boolean hands, float aim) {

            if (weight <= .001f) return;

            this.weight = weight;

            this.hands = hands;

            this.aimPitch = aim;

            additive = motion.group() == Group.IDLE;

            motion.pose(phase, left, this);

        }



        void walk(BodyMotionState.Gait gait, float weight, boolean hands) {

            if (gait.prior() == null) {

                apply(gait.action(), weight, hands, 0);

                return;

            }

            this.weight = weight;

            this.hands = hands;

            this.aimPitch = 0;

            additive = false;

            java.util.Arrays.fill(blends, 0);

            present = 0;

            collecting = true;

            mix = 1 - gait.mix();

            gait.prior().clip().pose(gait.prior().phase(), false, this);

            mix = gait.mix();

            gait.action().clip().pose(gait.action().phase(), false, this);

            collecting = false;

            for (int bone = 0; bone < BONES.length; bone++) {

                if ((present & 1 << bone) == 0) continue;

                int start = bone * 3;

                angle(BONES[bone], blends[start], blends[start + 1], blends[start + 2]);

            }

        }



        @Override public void angle(Bone bone, float x, float y, float z) {

            if (collecting) {

                int start = bone.ordinal() * 3;

                blends[start] += x * mix;

                blends[start + 1] += y * mix;

                blends[start + 2] += z * mix;

                present |= 1 << bone.ordinal();

                return;

            }

            float blend = weight;

            if (guard) weight *= switch (bone) {

                case LEFT_ARM, RIGHT_ARM, LEFT_ELBOW, RIGHT_ELBOW, LEFT_GRIP, RIGHT_GRIP -> 1 - .22f * guardStride;

                case LEFT_LEG, RIGHT_LEG, LEFT_KNEE, RIGHT_KNEE -> 1 - guardStride;

                default -> 1 - .7f * guardMotion;

            };

            switch (bone) {

                case SPINE -> BodyRig.addSpine(model, x * weight, y * weight, z * weight);

                case HEAD -> {

                    if (additive) add(model.head, x * .72f, y * .68f, z * .55f);

                    else add(model.head, x, y, z);

                }

                case BODY -> rotate(model.body, x, y, z);

                case LEFT_ARM -> { if (!hands) rotate(model.leftArm, x + aimPitch, y, z); }

                case RIGHT_ARM -> { if (!hands) rotate(model.rightArm, x + aimPitch, y, z); }

                case LEFT_ELBOW -> { if (!hands) fold(model.leftArm, x); }

                case RIGHT_ELBOW -> { if (!hands) fold(model.rightArm, x); }

                case LEFT_GRIP -> { if (!hands) grip(model.leftArm, x); }

                case RIGHT_GRIP -> { if (!hands) grip(model.rightArm, x); }

                case LEFT_LEG -> rotate(model.leftLeg, x, y, z);

                case RIGHT_LEG -> rotate(model.rightLeg, x, y, z);

                case LEFT_KNEE -> fold(model.leftLeg, x);

                case RIGHT_KNEE -> fold(model.rightLeg, x);

            }

            weight = blend;

        }



        private void grip(ModelPart limb, float x) {

            if (joints) BodyRig.grip(limb, Mth.lerp(weight, BodyRig.grip(limb), x));

        }



        private void fold(ModelPart sub, float x) {

            if (!joints) return;

            float original = BodyRig.bend(sub);

            BodyRig.bend(sub, additive ? original + x * weight : Mth.lerp(weight, original, x));

        }



        private void rotate(ModelPart part, float x, float y, float z) {

            if (additive) add(part, x, y, z);

            else part.setRotation(turn(part.xRot, x), turn(part.yRot, y), turn(part.zRot, z));

        }



        private float turn(float from, float to) {

            return from + Mth.wrapDegrees((to - from) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * weight;

        }



        private void add(ModelPart part, float x, float y, float z) {

            part.setRotation(part.xRot + x * weight, part.yRot + y * weight, part.zRot + z * weight);

        }

    }

}

