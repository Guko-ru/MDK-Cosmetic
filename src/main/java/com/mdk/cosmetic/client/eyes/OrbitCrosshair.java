package com.mdk.cosmetic.client.eyes;

import net.neoforged.neoforge.client.event.RenderGuiEvent;
import com.mdk.cosmetic.client.HudLayerIds;
import net.minecraft.util.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Vector4f;




/** Shoulder-camera sight on the eye ray. It retains its focus during a pan and settles on a held target. */

@EventBusSubscriber(modid="mdkcosmetic",value=Dist.CLIENT)

public final class OrbitCrosshair {

    private static final Identifier SPRITE = Identifier.withDefaultNamespace("hud/crosshair");

    private static final Vector4f CLIP = new Vector4f();

    private static LocalPlayer owner;

    private static CameraType cameraMode;

    private static long lastFrame;

    private static long focusSince;

    private static float lastYaw, lastPitch;

    private static double candidateDepth, depthVelocity;

    private static double inverseDepth;

    private static boolean visible;

    private static float x, y;



    private OrbitCrosshair() {}



    @SubscribeEvent

    public static void project(net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel event) {

        if ((!(event instanceof RenderLevelStageEvent.AfterLevel))) return;

        var mc = Minecraft.getInstance();

        visible = false;

        if (mc.player == null || mc.gui.hud.isHidden() || mc.gui.screen() != null || !BodyOrbitCamera.active(mc.player)) {

            owner = null;

            return;

        }

        float partial = net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);

        var eye = mc.player.getEyePosition(partial);

        var direction = mc.player.getViewVector(partial);

        var hit = mc.hitResult;

        double sample = hit != null && hit.getType() != HitResult.Type.MISS

                ? 1 / Math.max(.1, hit.getLocation().subtract(eye).dot(direction)) : 0;

        var mode = mc.options.getCameraType();

        long now = Util.getNanos();

        float yaw = BodyOrbitCamera.yaw(), pitch = BodyOrbitCamera.pitch();

        boolean turning = Math.abs(Mth.wrapDegrees(yaw - lastYaw)) > .002f || Math.abs(pitch - lastPitch) > .002f;

        if (owner != mc.player || cameraMode != mode) {

            inverseDepth = sample > 0 ? sample : 1 / Math.max(1, mc.player.blockInteractionRange());

            depthVelocity = 0;

            focusSince = now;

        } else if (turning || sample == 0 || Math.abs(sample - candidateDepth) > .1 * candidateDepth) {

            // Crossing a foreground silhouette mustn't pull the HUD toward and away from the shoulder.

            focusSince = now;

            depthVelocity = 0;

        } else if (now - focusSince >= 80_000_000L) {

            // Critically damped convergence once the eye rests on a surface. A slow frame should

            // not consume the full transition and produce a one-frame jump.

            double dt = Math.min((now - lastFrame) * 1e-9, .05);

            double error = inverseDepth - sample;

            double slope = depthVelocity + 15 * error;

            double decay = Math.exp(-15 * dt);

            inverseDepth = sample + (error + slope * dt) * decay;

            depthVelocity = (depthVelocity - 15 * slope * dt) * decay;

        }

        candidateDepth = sample;

        lastYaw = yaw;

        lastPitch = pitch;

        owner = mc.player;

        cameraMode = mode;

        lastFrame = now;

        var position = eye.add(direction.scale(1 / inverseDepth));

        var camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();

        CLIP.set((float)(position.x-camera.x),(float)(position.y-camera.y),(float)(position.z-camera.z),1);

        event.getPoseStack().last().pose().transform(CLIP);

        event.getLevelRenderState().cameraRenderState.projectionMatrix.transform(CLIP);

        if (CLIP.w <= 0 || Math.abs(CLIP.x) >= CLIP.w || Math.abs(CLIP.y) >= CLIP.w) return;

        x = (1 + CLIP.x/CLIP.w) * .5f * mc.getWindow().getGuiScaledWidth();

        y = (1 - CLIP.y/CLIP.w) * .5f * mc.getWindow().getGuiScaledHeight();

        visible = true;

    }



    @SubscribeEvent

    public static void draw(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        boolean canceled = false;
        listener: {
            if (!event.getName().equals(HudLayerIds.CROSSHAIR)) break listener;
    
            var mc = Minecraft.getInstance();
    
            if (mc.player == null || mc.gui.hud.isHidden() || mc.gui.screen() != null || !BodyOrbitCamera.active(mc.player)) break listener;
    
            canceled = true;
    
            if (!visible) break listener;
    
            var graphics = event.getGuiGraphics();
    
            var pose = graphics.pose();
    
            pose.pushMatrix();
    
            pose.translate(x, y);
    
            graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, SPRITE, -7, -7, 15, 15);
    
            pose.popMatrix();
    
        
        }
        if (canceled) event.setCanceled(true);
    }

}

