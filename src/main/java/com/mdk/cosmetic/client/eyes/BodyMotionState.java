package com.mdk.cosmetic.client.eyes;

import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.client.CollectorShipRenderer;
import com.mdk.cosmetic.eyes.BodyNetwork;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;




final class BodyMotionState {

    private static final int SETTLE_TICKS = 26;

    private static final float GAIT_BLEND_TICKS = 6;

    private static final float DUAL_TRANSITION_TICKS = 2.5f;

    record Action(BodyMotionLibrary.Clip clip, float phase, boolean mirrored, InteractionHand hand) {}

    record Gait(Action prior, Action action, float mix) {}



    private static final Map<AbstractClientPlayer, BodyMotionState> ACTORS = new WeakHashMap<>();

    private static boolean externalCombat;

    private static boolean checkedExternal;



    private int tick = Integer.MIN_VALUE, attackStart = Integer.MIN_VALUE, previousSwing, groundChanged, useStart;

    private double previousX, previousY, previousZ;

    private float previousYaw, previousPitch;

    private double airHeight, peakHeight;

    private double deckGroundY = Double.NaN;

    private float previousTuck, tuck;

    private int lastAirTicks;

    private boolean bigDrop;

    private float lotus, oldLotus, balance, oldBalance, falling, oldFalling;

    private boolean wasSwinging, grounded, landed, using, mainCharged, offCharged;

    private String family, use, release;

    private String gait, priorGait;

    private int gaitChanged, gaitSampled;

    private int stillSince;

    private float idleWeight, previousIdleWeight;

    private float dualWeight, previousDualWeight;

    private int combo;

    private boolean receivesStrikes;

    private double sideways, forward, vertical;

    private float yawVelocity;

    private InteractionHand usedHand, actionHand;

    private Item actionItem;

    private BodyMotionLibrary.Clip attack;

    private float attackFraction;

    private BodyMotionLibrary.Clip priorDual;

    private InteractionHand priorDualHand;

    private float priorDualPhase;

    private BodyRig.ArmPose leftSample, rightSample, outgoingLeft, outgoingRight;

    private float armSampleAt = -100;

    private float armBlendStart;

    private boolean carryOutgoingArms;



    private BodyMotionState() {}



    static BodyMotionState of(AbstractClientPlayer player) {

        var state = ACTORS.computeIfAbsent(player, ignored -> new BodyMotionState());

        if (state.tick != player.tickCount) state.read(player);

        return state;

    }



    static void sampleGesture(AbstractClientPlayer player) {

        // The actor can swing between frames or while outside the camera's view.

        if (player.isSwinging() || player.isUsingItem()) {

            of(player);

            return;

        }

        var state = ACTORS.get(player);

        if (state != null && state.tick != player.tickCount

                && (state.wasSwinging || state.using || state.mainCharged || state.offCharged)) {

            state.read(player);

        }

    }



    static void clear() { ACTORS.clear(); }



    private void read(AbstractClientPlayer player) {

        int now = player.tickCount;

        boolean onGround = CollectorShipRenderer.groundedForAnimation(player);

        float heading = BodyOrbitCamera.controlsHead(player) ? player.yBodyRot : player.getYRot();

        boolean reset = tick == Integer.MIN_VALUE || now < tick || now - tick > 20;

        var dual = com.mdk.cosmetic.combat.DualCombat.equipped(player);

        // A stationary remote player can arrive via teleport without a grounded movement

        // packet. Sample just below their soles until the next positional update.

        if (!onGround && dual && player instanceof net.minecraft.client.player.RemotePlayer

                && Math.abs(player.getY() - player.yo) < .015 && !player.getAbilities().flying && !player.isPassenger()) {

            var box = player.getBoundingBox();

            var soles = new net.minecraft.world.phys.AABB(box.minX + .02, box.minY - .04, box.minZ + .02,

                    box.maxX - .02, box.minY, box.maxZ - .02);

            onGround = player.level().getBlockCollisions(player, soles).iterator().hasNext();

        }

        boolean ready = dual && onGround && !player.isUsingItem() && !player.isCrouching() && !player.isSprinting();

        if (reset) {

            previousX = player.getX();

            previousY = player.getY();

            previousZ = player.getZ();

            previousYaw = heading;

            previousPitch = player.getXRot();

            grounded = onGround;

            airHeight = peakHeight = 0;

            deckGroundY = Double.NaN;

            previousTuck = tuck = 0;

            bigDrop = false;

            lotus = oldLotus = balance = oldBalance = falling = oldFalling = 0;

            groundChanged = now;

            wasSwinging = landed = mainCharged = offCharged = false;

            using = false;

            attack = null;

            priorDual = null;

            carryOutgoingArms = false;

            armSampleAt = -100;

            release = null;

            gait = priorGait = null;

            stillSince = now;

            idleWeight = previousIdleWeight = 0;

            dualWeight = previousDualWeight = ready ? 1 : 0;

            sideways = forward = yawVelocity = 0;

        }

        int elapsed = reset ? 1 : Math.max(1, now - tick);

        previousDualWeight = dualWeight;

        dualWeight = approach(dualWeight, ready, elapsed / 4f);

        if (!dual) priorDual = null;

        double deltaX = (player.getX() - previousX) / elapsed;

        double deltaZ = (player.getZ() - previousZ) / elapsed;

        vertical = (player.getY() - previousY) / elapsed;

        var deck = CollectorShipRenderer.relativeMovementInWorld(player);

        if (deck != null) {

            deltaX = deck.x;

            deltaZ = deck.z;

            vertical = deck.y;

        }

        float yaw = player.yBodyRot * Mth.DEG_TO_RAD;

        double lateral = deltaX * Mth.cos(yaw) + deltaZ * Mth.sin(yaw);

        double along = -deltaX * Mth.sin(yaw) + deltaZ * Mth.cos(yaw);

        float yawChange = Mth.wrapDegrees(heading - previousYaw) / elapsed;

        float pitchChange = (player.getXRot() - previousPitch) / elapsed;

        float velocityBlend = Math.min(1, elapsed * .36f);

        sideways = Mth.lerp(velocityBlend, sideways, lateral);

        forward = Mth.lerp(velocityBlend, forward, along);

        yawVelocity = deck == null ? Mth.lerp(velocityBlend, yawVelocity, yawChange) : 0;

        boolean still = onGround && !player.isCrouching() && !player.isSprinting() && !player.isUsingItem()

                && !player.isSwinging() && !player.onClimbable() && player.walkAnimation.speed() < .075f

                && deltaX * deltaX + deltaZ * deltaZ < .0004

                && Math.abs(yawChange) < 2.5f && Math.abs(pitchChange) < 2.5f;

        if (!still) stillSince = now;

        previousIdleWeight = idleWeight;

        idleWeight = Math.clamp(idleWeight + (now - stillSince >= SETTLE_TICKS ? elapsed / 12f : -elapsed / 8f), 0, 1);

        previousX = player.getX();

        previousY = player.getY();

        previousZ = player.getZ();

        previousYaw = heading;

        previousPitch = player.getXRot();

        boolean flight = BodyClient.flying(player) && !player.isPassenger() && !player.isFallFlying();

        double deckY = CollectorShipRenderer.crewLocalHeight(player);

        if (!Double.isFinite(deckY)) deckGroundY = Double.NaN;

        previousTuck = tuck;

        if (onGround || flight) {

            deckGroundY = deckY;

            airHeight = peakHeight = 0;

            tuck = 0;

        } else {

            if (grounded) bigDrop = false;

            // A remote crew snapshot may cover several ticks at once. Its displacement above the

            // last support is authoritative even when the playback cursor accelerates or slows.

            if (Double.isFinite(deckGroundY)) airHeight = deckY - deckGroundY;

            else airHeight += vertical * elapsed;

            peakHeight = Math.max(peakHeight, airHeight);

            double referenceHeight = Math.max(0, peakHeight - 1.35);

            if (referenceHeight - airHeight > 2.15) bigDrop = true;

            tuck = (float) Math.clamp(airHeight, 0, 1);

        }

        oldLotus = lotus;

        oldBalance = balance;

        oldFalling = falling;

        lotus = approach(lotus, flight, elapsed / 9f);

        balance = approach(balance, !flight && !onGround && !bigDrop, elapsed / 5f);

        falling = approach(falling, !flight && !onGround && bigDrop, elapsed / 6f);

        if (flight) bigDrop = false;

        if (grounded != onGround) {

            if (onGround) lastAirTicks = now - groundChanged;

            landed = onGround && bigDrop && !flight;

            grounded = onGround;

            groundChanged = now;

        }



        InteractionHand hand = com.mdk.cosmetic.platform.NativeSwing.hand(player) == null ? InteractionHand.MAIN_HAND : com.mdk.cosmetic.platform.NativeSwing.hand(player);

        ItemStack main = player.getMainHandItem();

        ItemStack off = player.getOffhandItem();

        boolean mainLoaded = main.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(main);

        boolean offLoaded = off.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(off);

        String mode = player.isUsingItem() ? useType(player.getUseItem()) : null;

        if (mode != null && (!using || !mode.equals(use))) {

            use = mode;

            useStart = now;

            usedHand = player.getUsedItemHand();

            release = null;

        } else if (mode == null && using) {

            release = switch (use) {

                case "bow_draw" -> now - useStart >= 3 ? "bow_release" : null;

                case "trident_aim" -> now - useStart >= 9 ? "trident_release" : null;

                case "shield_raise" -> "shield_relax";

                default -> null;

            };

            useStart = now;

        } else if (mode == null) {

            boolean mainFired = mainCharged && !mainLoaded && main.getItem() instanceof CrossbowItem;

            boolean offFired = offCharged && !offLoaded && off.getItem() instanceof CrossbowItem;

            if (mainFired || offFired) {

                release = "crossbow_shot";

                useStart = now;

                usedHand = mainFired ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;

            }

        }

        using = mode != null;

        mainCharged = mainLoaded;

        offCharged = offLoaded;



        if (attack != null && player.getItemInHand(actionHand).getItem() != actionItem) attack = null;

        boolean newSwing = player.isSwinging() && (!wasSwinging || com.mdk.cosmetic.platform.NativeSwing.elapsed(player) < previousSwing);

        if (newSwing && !receivesStrikes && !dual

                && !player.isUsingItem() && (attack == null || now - attackStart >= 2) && !otherCombat()) {

            ItemStack stack = player.getItemInHand(hand);

            String weapon = weapon(stack);

            var moves = weapon == null ? java.util.List.<BodyMotionLibrary.Clip>of() : BodyMotionLibrary.weapon(weapon);

            if (!moves.isEmpty()) {

                if (!weapon.equals(family) || now - attackStart > 24 || hand != actionHand) combo = 0;

                else combo = (combo + 1) % moves.size();

                setAttack(weapon, moves.get(combo), now, hand, stack.getItem());

                var client = Minecraft.getInstance();

                if (player == client.player && client.getConnection() != null

                        && net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(client.getConnection().getConnection(), net.minecraft.network.ConnectionProtocol.PLAY, BodyNetwork.Strike.TYPE.id())) {

                    net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new BodyNetwork.Strike(

                            0, hand, BuiltInRegistries.ITEM.getId(actionItem), combo));

                }

            } else attack = null;

        }

        wasSwinging = player.isSwinging();
        previousSwing = com.mdk.cosmetic.platform.NativeSwing.elapsed(player);

        tick = now;

    }



    private void setAttack(String weapon, BodyMotionLibrary.Clip selected, int now, InteractionHand hand, Item item) {

        family = weapon;

        attack = selected;

        attackStart = now;

        attackFraction = 0;

        actionHand = hand;

        actionItem = item;

    }



    static void remoteStrike(AbstractClientPlayer actor, BodyNetwork.Strike strike) {

        if (com.mdk.cosmetic.combat.DualCombat.equipped(actor)) return;

        var stack = actor.getItemInHand(strike.hand());

        if (BuiltInRegistries.ITEM.getId(stack.getItem()) != strike.item() || otherCombat()) return;

        String weapon = weapon(stack);

        if (weapon == null) return;

        var moves = BodyMotionLibrary.weapon(weapon);

        if (strike.variant() < 0 || strike.variant() >= moves.size()) return;

        var state = of(actor);

        state.receivesStrikes = true;

        state.combo = strike.variant();

        state.setAttack(weapon, moves.get(state.combo), actor.tickCount, strike.hand(), stack.getItem());

    }



    Action action(AbstractClientPlayer player, float partial) {

        if (using || release != null) {

            String name = using ? use : release;

            var clip = BodyMotionLibrary.get(BodyMotionLibrary.Group.USE, name);

            float time = tick - useStart + partial;

            if (using || time < clip.duration()) {

                boolean mirrored = isLeft(player, usedHand) ^ name.startsWith("bow_");

                return new Action(clip, time / clip.duration(), mirrored, usedHand);

            }

        }

        if (attack == null || player.isUsingItem()) return null;

        float time = attackAge(partial);

        return time < attack.duration() ? new Action(attack, time / attack.duration(), isLeft(player, actionHand), actionHand) : null;

    }



    static void dualStrike(AbstractClientPlayer actor, com.mdk.cosmetic.combat.DualCombat.Move move, InteractionHand hand) {

        var clip = BodyMotionLibrary.get(BodyMotionLibrary.Group.COMBAT,"dual/" + move.clip);

        var state = of(actor);

        float fraction = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);

        float elapsed = state.attackAge(fraction);

        state.priorDual = "dual".equals(state.family) && state.attack != null && elapsed < state.attack.duration()

                ? state.attack : null;

        if (state.priorDual != null) state.priorDualPhase = elapsed / state.priorDual.duration();

        state.priorDualHand = state.actionHand;

        float clock = actor.tickCount + fraction;

        state.carryOutgoingArms = "dual".equals(state.family) && state.leftSample != null

                && Math.abs(clock - state.armSampleAt) <= 2;

        if (state.carryOutgoingArms) {

            state.armBlendStart = Float.NaN;

            if (state.outgoingLeft == null) {

                state.outgoingLeft = new BodyRig.ArmPose();

                state.outgoingRight = new BodyRig.ArmPose();

            }

            state.outgoingLeft.copy(state.leftSample);

            state.outgoingRight.copy(state.rightSample);

        }

        state.setAttack("dual", clip, actor.tickCount, hand, actor.getItemInHand(hand).getItem());

        state.attackFraction = fraction;

    }



    Action previousDual(AbstractClientPlayer actor, float partial) {

        if (priorDual == null || attack == null || !"dual".equals(family)

                || attackAge(partial) >= DUAL_TRANSITION_TICKS) return null;

        return new Action(priorDual, priorDualPhase, isLeft(actor, priorDualHand), priorDualHand);

    }



    float dualTransition(float partial) {

        return ease(attackAge(partial) / DUAL_TRANSITION_TICKS);

    }



    void blendDualArms(PlayerModel model, float partial) {

        if (!carryOutgoingArms) return;

        float age = tick + partial;

        if (Float.isNaN(armBlendStart)) {

            if (age - armSampleAt > 2) {

                carryOutgoingArms = false;

                return;

            }

            armBlendStart = age;

        }

        float weight = ease((age - armBlendStart) / DUAL_TRANSITION_TICKS);

        if (weight >= 1) {

            carryOutgoingArms = false;

            return;

        }

        outgoingLeft.blend(model.leftArm, weight);

        outgoingRight.blend(model.rightArm, weight);

    }



    void rememberDualArms(PlayerModel model, float partial) {

        float age = tick + partial;

        // Some renderers draw the same actor again in a shadow or first-person pass.

        if (age <= armSampleAt) return;

        if (leftSample == null) {

            leftSample = new BodyRig.ArmPose();

            rightSample = new BodyRig.ArmPose();

        }

        leftSample.remember(model.leftArm);

        rightSample.remember(model.rightArm);

        armSampleAt = age;

    }



    private float attackAge(float partial) {

        return Math.max(0, tick - attackStart + partial - attackFraction);

    }



    float dualGuard(float partial) {

        return ease(Mth.lerp(partial, previousDualWeight, dualWeight));

    }



    private static float approach(float value, boolean up, float step) {

        return Math.clamp(value + (up ? step : -step), 0, 1);

    }



    float lotus(float partial) { return ease(Mth.lerp(partial, oldLotus, lotus)); }

    float balance(float partial) { return ease(Mth.lerp(partial, oldBalance, balance)); }

    float kneeFlex(float partial) {

        float lift = ease(Mth.lerp(partial, previousTuck, tuck));

        return .31f * Math.max(balance(partial), lift) + .32f * lift;

    }

    float falling(float partial) { return ease(Mth.lerp(partial, oldFalling, falling)); }



    float landing(float partial) {

        if (!grounded || !landed) return 0;

        float age = tick - groundChanged + partial;

        return ease(age / 3) * ease((12 - age) / 6);

    }



    float descentTime(float partial) { return (grounded ? lastAirTicks : 0) + airTime(partial); }



    float airTime(float partial) { return tick - groundChanged + partial; }



    boolean grounded() { return grounded; }



    float idleWeight(float partial) {

        return ease(Mth.lerp(partial, previousIdleWeight, idleWeight));

    }



    Gait walk(AbstractClientPlayer player, float life, float limb, float velocity, float partial,

              boolean crouching, boolean sprinting) {

        String clip;

        boolean strafe = Math.abs(sideways) > Math.max(.035, Math.abs(forward) * 1.2);

        if (crouching) {

            if (velocity < .07f) clip = "crouch_still";

            else clip = strafe ? (sideways > 0 ? "crouch_left" : "crouch_right") : forward < -.045 ? "crouch_back" : "crouch";

        } else if (sprinting) {

            clip = yawVelocity > 3 ? "sprint_turn_right" : yawVelocity < -3 ? "sprint_turn_left"

                    : velocity < .52 ? "sprint_low" : "sprint";

        } else if (strafe) clip = sideways > 0 ? "walk_left" : "walk_right";

        else if (forward < -.045) clip = "walk_back";

        else if (player.isInWater()) clip = "walk_wade";

        else if (vertical > .12) clip = "step_up";

        else if (vertical < -.11) clip = "step_down";

        else if (slippery(player)) clip = "walk_ice";

        else if (velocity < .26f || "walk_slow".equals(gait) && velocity < .29f) clip = "walk_slow";

        else if (velocity > .66f || "walk_brisk".equals(gait) && velocity > .61f) clip = "walk_brisk";

        else clip = "walk";

        boolean fresh = gait == null || tick - gaitSampled > GAIT_BLEND_TICKS;

        if (!fresh && tick - gaitChanged < GAIT_BLEND_TICKS) clip = gait;

        if (fresh || !clip.equals(gait)) {

            priorGait = fresh ? null : gait;

            gait = clip;

            gaitChanged = tick;

        }

        gaitSampled = tick;

        var action = locomotion(clip, phase(clip, life, limb));

        float transition = ease((tick - gaitChanged + partial) / GAIT_BLEND_TICKS);

        if (priorGait == null || transition >= 1) return new Gait(null, action, 1);

        return new Gait(locomotion(priorGait, phase(priorGait, life, limb)), action, transition);

    }



    private static float phase(String mode, float life, float limb) {

        if (mode.equals("crouch_still")) return life / 89;

        // The engine advances limb faster when running. Both gaits share the same footfall phase.

        return limb * .106f;

    }



    static float ease(float time) {

        float t = Math.clamp(time, 0, 1);

        return t * t * t * (t * (6 * t - 15) + 10);

    }



    Action climb(AbstractClientPlayer player, float life, float partial, boolean ladder) {

        if (Math.abs(vertical) < .013) return locomotion("climb_hold", life / 91);

        double lift = player.getY() - vertical * (1 - partial);

        return locomotion(!ladder ? "climb_wall" : vertical > 0 ? "climb_up" : "climb_down",

                (float) (lift * (vertical > 0 ? .94 : -.79)));

    }



    static Action locomotion(String name, float phase) {

        return new Action(BodyMotionLibrary.get(BodyMotionLibrary.Group.LOCOMOTION, name), phase, false, null);

    }



    static boolean isLeft(AbstractClientPlayer player, InteractionHand hand) {

        return (player.getMainArm() == HumanoidArm.LEFT) == (hand == InteractionHand.MAIN_HAND);

    }



    private static boolean slippery(AbstractClientPlayer player) {

        var block = player.level().getBlockState(player.getOnPosLegacy());

        return block.is(Blocks.ICE) || block.is(Blocks.PACKED_ICE) || block.is(Blocks.BLUE_ICE) || block.is(Blocks.FROSTED_ICE);

    }



    private static String useType(ItemStack stack) {

        return switch (stack.getUseAnimation()) {

            case BOW -> "bow_draw";

            case CROSSBOW -> "crossbow_load";

            case SPEAR -> "trident_aim";

            case BLOCK -> "shield_raise";

            case EAT -> "eat";

            case DRINK -> "drink";

            case SPYGLASS -> "spyglass";

            case TOOT_HORN -> "horn";

            default -> null;

        };

    }



    private static String weapon(ItemStack stack) {

        if (stack.isEmpty()) return "unarmed";

        if (stack.is(MDKCosmetic.COLLECTOR_SWORD.get())) return "collector_t" + Math.clamp(CollectorSwordProgress.tier(stack), 1, 4);

        if (stack.is(MDKCosmetic.COLLECTOR_PICKAXE.get())) return "multitool";

        if (stack.is(Items.MACE)) return "mace";

        if (stack.is(Items.TRIDENT)) return "trident";

        if (stack.is(Items.SHIELD)) return "shield";

        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());

        String name = id.getPath();

        if (name.contains("dagger") || name.contains("knife")) return "dagger";

        if (name.contains("spear") || name.contains("pike") || name.contains("glaive")) return "spear";

        if (name.contains("hammer") || name.contains("mace")) return "mace";

        if (stack.is(ItemTags.SWORDS)) return id.getNamespace().equals("minecraft") && !BodyMotionLibrary.weapon(name).isEmpty() ? name : "iron_sword";

        if (stack.is(ItemTags.AXES)) return id.getNamespace().equals("minecraft") && !BodyMotionLibrary.weapon(name).isEmpty() ? name : "iron_axe";

        if (stack.is(ItemTags.PICKAXES)) return "pickaxe";

        if (stack.is(ItemTags.SHOVELS)) return "shovel";

        if (stack.is(ItemTags.HOES)) return "hoe";

        return null;

    }



    private static boolean otherCombat() {

        if (!checkedExternal) {

            externalCombat = ModList.get().isLoaded("bettercombat");

            checkedExternal = true;

        }

        return externalCombat;

    }

}

