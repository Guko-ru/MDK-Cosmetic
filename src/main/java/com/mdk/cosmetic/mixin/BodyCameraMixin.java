package com.mdk.cosmetic.mixin;

import com.mdk.cosmetic.client.CollectorShipRenderer;
import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyOrbitCamera;
import com.mdk.cosmetic.client.eyes.BodyCameraMotion;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Camera.class, priority = 950)
abstract class BodyCameraMixin {
    @Unique private double mdk$lastFrame = Double.NaN;
    @Unique private double mdk$boomFraction = 1;
    @Unique private net.minecraft.client.CameraType mdk$mode;
    @Shadow private net.minecraft.world.level.Level level;
    @Shadow private Entity entity;
    @Shadow private boolean detached;
    @Shadow private float eyeHeight;
    @Shadow private float eyeHeightOld;
    @Shadow public abstract Vec3 position();
    @Shadow public abstract float xRot();
    @Shadow public abstract float yRot();
    @Shadow public abstract Vector3fc leftVector();
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void mdk$view(float partial, CallbackInfo info) {
        var actor = entity;
        if (!(actor instanceof net.minecraft.client.player.LocalPlayer player) || player != Minecraft.getInstance().player) {
            mdk$lastFrame = Double.NaN;
            return;
        }
        boolean orbit = BodyOrbitCamera.active(player);
        var mode = Minecraft.getInstance().options.getCameraType();
        if (!detached || !orbit || mode != mdk$mode) mdk$lastFrame = Double.NaN;
        mdk$mode = mode;
        if (!BodyClient.cinematic(player)) return;
        var settings = BodyClient.view();
        if (detached) {
            if (orbit) mdk$shoulder(level, player, partial, settings);
        } else if (settings.sway() && settings.amount() > 0 && !player.isVisuallySwimming()) {
            mdk$sway(level, player, partial, settings.amount() / 100f);
        }
    }

    private void mdk$sway(BlockGetter level, AbstractClientPlayer player, float partial, float amount) {
        float speed = player.onGround() ? Math.clamp(player.walkAnimation.speed(partial), 0, 1) : 0;
        var motion = BodyCameraMotion.sample(player.tickCount + partial, player.walkAnimation.position(partial) * .61f,
                speed, Mth.wrapDegrees(player.getYRot() - player.yRotO), player.isCrouching(), player.isSprinting(), amount);
        Vector3fc left = leftVector();
        Vec3 start = position();
        Vec3 gaze = Vec3.directionFromRotation(0, yRot());
        Vec3 next = start.add(left.x() * motion.side() + gaze.x * motion.forward(), motion.lift(),
                left.z() * motion.side() + gaze.z * motion.forward());
        var hit = level.clip(new ClipContext(start, next, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS && CollectorShipRenderer.cameraClip(start, next, 0) == 1) setPosition(next);
        setRotation(yRot() + motion.yaw(), Math.clamp(xRot() + motion.pitch(), -90, 90));
        if (motion.roll() != 0) ((Camera) (Object) this).rotation().rotateZ(motion.roll() * Mth.DEG_TO_RAD);
    }

    private void mdk$shoulder(BlockGetter level, AbstractClientPlayer player, float partial, BodyClient.View settings) {
        float yaw = BodyOrbitCamera.yaw(), pitch = BodyOrbitCamera.pitch();
        setRotation(yaw, pitch);
        Vec3 forward = Vec3.directionFromRotation(pitch, yaw);
        // Retain the ship's interpolated render position for the player on its deck.
        Vec3 eye = player.getPosition(partial).add(0, Mth.lerp(partial, eyeHeightOld, eyeHeight), 0);
        Vec3 deck = CollectorShipRenderer.cameraOffset(player, partial);
        if (deck != null) eye = eye.add(deck);
        Vector3fc left = leftVector();
        Vec3 offset = forward.scale(-settings.distance() / 10.0)
                .add(-left.x() * settings.side() / 100.0, settings.height() / 100.0, -left.z() * settings.side() / 100.0);
        double safe = mdk$cameraSafe(level, player, eye, offset);
        double time = player.tickCount+(double)partial;
        if (!Double.isFinite(mdk$lastFrame) || time < mdk$lastFrame || time-mdk$lastFrame > 10 || safe <= mdk$boomFraction)
            mdk$boomFraction = safe;
        else mdk$boomFraction += (safe-mdk$boomFraction) * -Math.expm1((mdk$lastFrame-time)*.24);
        mdk$lastFrame = time;
        Vec3 target = eye.add(offset.scale(mdk$boomFraction));
        setPosition(target);
    }

    private static double mdk$cameraSafe(BlockGetter level, Entity actor, Vec3 eye, Vec3 offset) {
        double factor = 1;
        double length = offset.length();
        for (int i = 0; i < 8; i++) {
            Vec3 corner = eye.add((i & 1) == 0 ? -.09 : .09, (i & 2) == 0 ? -.09 : .09, (i & 4) == 0 ? -.09 : .09);
            var hit = level.clip(new ClipContext(corner, corner.add(offset), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, actor));
            if (hit.getType() != HitResult.Type.MISS)
                factor = Math.min(factor, Math.max(0, (hit.getLocation().distanceTo(corner) - .04) / length));
        }
        double ship = CollectorShipRenderer.cameraClip(eye, eye.add(offset.scale(factor)), .14);
        if (ship < 1) factor = Math.max(0, factor * ship - .04 / length);
        return factor;
    }
}
