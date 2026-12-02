package com.mdk.cosmetic.client.eyes;

import com.mdk.cosmetic.eyes.OrbitFacing;
import com.mdk.cosmetic.platform.ForgePayloads;
import java.util.HashMap;
import net.minecraft.util.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;




/** The camera orbits freely. The real interaction ray follows the neck while movement steers the hips. */

@EventBusSubscriber(modid = "mdkcosmetic", value = Dist.CLIENT)

public final class BodyOrbitCamera {

    private static LocalPlayer owner;

    private static CameraType mode;

    private static float yaw, pitch;

    private static float torso, neck, lastAim, lastPitch;

    private static int rearSide;

    private static boolean crossingShoulders;

    private static long lastAimTime;

    private static float lastActionYaw = Float.NaN, lastActionPitch = Float.NaN;

    private static short published = OrbitFacing.OFF;

    private static ClientLevel observedLevel;

    private static final HashMap<Integer, Float> REMOTE = new HashMap<>();



    private BodyOrbitCamera() {}



    public static boolean active(LocalPlayer player) {

        var mc = Minecraft.getInstance();

        CameraType current = mc.options.getCameraType();

        if (current.isFirstPerson() || mc.getCameraEntity() != player || !BodyClient.cinematic(player)

                || !BodyClient.view().shoulder()) {

            clear();

            return false;

        }

        if (player != owner || current != mode) {

            if (player != owner) {

                torso = player.yBodyRot;

                published = OrbitFacing.OFF;

            }

            owner = player;

            mode = current;

            boolean front = current == CameraType.THIRD_PERSON_FRONT;

            yaw = front ? torso + 180 : player.getYRot();

            pitch = player.getXRot();

            lastAim = player.getYRot();

            lastPitch = player.getXRot();

            neck = Mth.clamp(Mth.wrapDegrees(lastAim - torso), -OrbitFacing.LIMIT, OrbitFacing.LIMIT);

            rearSide = 0;

            crossingShoulders = false;

            lastAimTime = Util.getNanos();

        } else if (Math.abs(Mth.wrapDegrees(player.getYRot() - lastAim)) > .01f || Math.abs(player.getXRot() - lastPitch) > .01f) {

            // Respect server teleports and other authoritative changes of facing.

            float correction = Mth.wrapDegrees(player.getYRot() - lastAim);

            torso = Mth.wrapDegrees(torso + correction);

            yaw = Mth.wrapDegrees(yaw + correction);

            pitch = Mth.clamp(pitch + player.getXRot() - lastPitch, -89, 89);

            lastAim = player.getYRot();

            lastPitch = player.getXRot();

        }

        return true;

    }



    public static void clear() { owner = null; mode = null; lastActionYaw = Float.NaN; }



    public static boolean turn(LocalPlayer player, double dx, double dy) {

        if (!active(player)) return false;

        yaw = Mth.wrapDegrees(yaw + (float)(dx * .15));

        pitch = Mth.clamp(pitch + (float)(dy * .15), -89, 89);

        aim(player);

        return true;

    }



    public static void preparePick(LocalPlayer player) {

        if (active(player)) aim(player);

    }



    private static void aim(LocalPlayer player) {

        float angle = Mth.wrapDegrees(yaw - torso);

        float target = Mth.clamp(angle, -OrbitFacing.LIMIT, OrbitFacing.LIMIT);

        // Across the rear seam a neck cannot instantly jump from one shoulder to the other.

        int previousSide = rearSide;

        if (Math.abs(angle) < OrbitFacing.LIMIT) rearSide = 0;

        else if (Math.abs(angle) < 155) rearSide = angle > 0 ? 1 : -1;

        if (Math.abs(angle) >= OrbitFacing.LIMIT) target = rearSide == 0 ? neck : rearSide * OrbitFacing.LIMIT;

        if (previousSide != 0 && previousSide * (target - neck) < -OrbitFacing.LIMIT) crossingShoulders = true;

        long now = Util.getNanos();

        float seconds = Math.clamp((now - lastAimTime) * 1e-9f, 0, .12f);

        lastAimTime = now;

        // Mouse, client tick and pick can all run within microseconds of one another. Rate-limiting

        // ordinary mouse motion here made the neck fall behind depending on which ran first.

        neck = crossingShoulders ? Mth.approach(neck, target, 520 * seconds) : target;

        if (neck == target) crossingShoulders = false;

        lastAim = Mth.wrapDegrees(torso + neck);

        lastPitch = pitch;

        if (Float.isFinite(lastActionYaw) && (Math.abs(Mth.wrapDegrees(lastAim-lastActionYaw)) >= .01f

                || Math.abs(lastPitch-lastActionPitch) >= .01f)) lastActionYaw = Float.NaN;

        float yawDelta = Mth.wrapDegrees(lastAim - player.getYRot());

        float pitchDelta = lastPitch - player.getXRot();

        // As with vanilla mouse look, keep the same rotation delta at either end of the render tick.

        player.yRotO += yawDelta;

        player.xRotO += pitchDelta;

        player.yHeadRotO += Mth.wrapDegrees(lastAim - player.getYHeadRot());

        player.setYRot(player.getYRot() + yawDelta);

        player.setXRot(lastPitch);

        player.setYHeadRot(lastAim);

        player.yBodyRot = torso;

    }



    public static void receive(OrbitFacing.Pose packet) {

        var level = Minecraft.getInstance().level;

        observe(level);

        if (level == null) return;

        if (packet.angle() == OrbitFacing.OFF) REMOTE.remove(packet.actor());

        else REMOTE.put(packet.actor(),OrbitFacing.decode(packet.angle()));

    }



    private static void observe(ClientLevel level) {

        if (observedLevel != level) {

            REMOTE.clear();

            observedLevel = level;

            published = OrbitFacing.OFF;

        }

    }



    @SubscribeEvent

    public static void depart(EntityLeaveLevelEvent event) {

        if (event.getLevel() == observedLevel && event.getEntity() instanceof RemotePlayer actor) REMOTE.remove(actor.getId());

    }



    static boolean controlsHead(AbstractClientPlayer actor) {

        return actor instanceof LocalPlayer local ? owner == local : observedLevel == actor.level() && REMOTE.containsKey(actor.getId());

    }



    @SubscribeEvent

    public static void pose(PlayerTickEvent.Post event) {

        if (!(event.player() instanceof RemotePlayer player)) return;

        var heading = REMOTE.get(player.getId());

        if (heading == null) return;

        player.yBodyRot = Mth.approachDegrees(player.yBodyRotO, heading, 30);

        player.yHeadRot = player.yBodyRot + Mth.clamp(Mth.wrapDegrees(player.yHeadRot - player.yBodyRot),

                -OrbitFacing.LIMIT,OrbitFacing.LIMIT);

    }



    @SubscribeEvent

    public static void synchronize(ClientTickEvent.Post event) {

        var mc = Minecraft.getInstance();

        observe(mc.level);

        if (mc.player == null || mc.getConnection() == null) {

            clear();

            published = OrbitFacing.OFF;

            return;

        }

        boolean inOrbit = active(mc.player);

        if (inOrbit) aim(mc.player);

        short next = inOrbit ? OrbitFacing.encode(torso) : OrbitFacing.OFF;

        if (next != published && com.mdk.cosmetic.platform.ForgePayloads.available(mc.getConnection().getConnection(), OrbitFacing.Pose.TYPE)) {

            ForgePayloads.sendToServer(new OrbitFacing.Pose(0, next));

            published = next;

        }

    }



    @SubscribeEvent(priority=Priority.HIGHEST)

    public static void faceAction(InputEvent.InteractionKeyMappingTriggered event) {

        var mc = Minecraft.getInstance();

        if ((!(event instanceof net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered.Attack) && !(event instanceof net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered.UseItem)) || mc.player == null || mc.getConnection() == null || !active(mc.player)) return;

        // Input can run before vanilla sends this tick's rotation, including off-hand attacks.

        float currentYaw = mc.player.getYRot(), currentPitch = mc.player.getXRot();

        if (Float.isFinite(lastActionYaw) && Math.abs(Mth.wrapDegrees(currentYaw-lastActionYaw)) < .01f

                && Math.abs(currentPitch-lastActionPitch) < .01f) return;

        mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(currentYaw,currentPitch,mc.player.onGround(), mc.player.horizontalCollision));

        lastActionYaw=currentYaw;

        lastActionPitch=currentPitch;

    }



    public static float yaw() { return yaw; }

    public static float pitch() { return pitch; }



    @SubscribeEvent

    public static void steer(MovementInputUpdateEvent event) {

        var mc = Minecraft.getInstance();

        if (mc.player == null || mc.gui.screen() != null || event.getEntity() != mc.player || !active(mc.player)) return;

        var input = event.getInput();

        double speed = Math.hypot(input.getMoveVector().y, input.getMoveVector().x);

        if (speed < .001) {

            aim(mc.player);

            return;

        }

        float desired = yaw - (float)Math.toDegrees(Math.atan2(input.getMoveVector().x, input.getMoveVector().y));

        torso = Mth.approachDegrees(torso, desired, 30);

        aim(mc.player);

        float difference = Mth.wrapDegrees(desired - mc.player.getYRot()) * Mth.DEG_TO_RAD;

        ((com.mdk.cosmetic.mixin.ForgeClientInputAccess)input).mdk$setMoveVector(new net.minecraft.world.phys.Vec2((float)(-speed * Mth.sin(difference)), (float)(speed * Mth.cos(difference))));

    }

}

