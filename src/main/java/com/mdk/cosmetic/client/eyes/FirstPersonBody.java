package com.mdk.cosmetic.client.eyes;



import com.mdk.cosmetic.CollectorCannonOperatorSeat;

import com.mdk.cosmetic.CollectorShipSeat;

import com.mdk.cosmetic.client.CollectorCannonScreen;

import com.mdk.cosmetic.client.CollectorShipViewClient;

import com.mojang.logging.LogUtils;

import com.mojang.blaze3d.vertex.PoseStack;

import java.lang.invoke.MethodHandles;

import java.lang.invoke.MethodType;

import java.util.IdentityHashMap;

import java.util.function.BooleanSupplier;

import net.minecraft.client.Camera;

import net.minecraft.client.Minecraft;

import net.minecraft.client.model.geom.ModelPart;

import net.minecraft.client.player.LocalPlayer;

import net.minecraft.client.player.AbstractClientPlayer;

import net.minecraft.util.Mth;

import net.minecraft.world.InteractionHand;

import net.minecraft.world.entity.Entity;

import net.minecraft.world.entity.HumanoidArm;

import net.minecraft.world.item.MapItem;

import com.mdk.cosmetic.platform.Dist;

import com.mdk.cosmetic.platform.EventPriority;

import com.mdk.cosmetic.platform.SubscribeEvent;

import net.fabricmc.loader.api.FabricLoader;

import com.mdk.cosmetic.platform.EventBusSubscriber;

import com.mdk.cosmetic.platform.client.ClientEvents.RenderHandEvent;

import com.mdk.cosmetic.platform.client.ClientEvents.RenderNameTagEvent;

import com.mdk.cosmetic.platform.client.ClientEvents.RenderFrameEvent;

import com.mdk.cosmetic.platform.client.ClientEvents.RenderPlayerEvent;

import com.mdk.cosmetic.platform.TriState;



/** The first-person body participates in the ordinary entity pass, including the same rig and lighting as a peer. */

@EventBusSubscriber(modid = "mdkcosmetic", value = Dist.CLIENT)

public final class FirstPersonBody {

    private static final IdentityHashMap<ModelPart, Boolean> HIDDEN = new IdentityHashMap<>();

    private static LocalPlayer drawing;

    private static final int MAIN = 1, OFF = 2;

    private static int bodyHands;

    private static int renderedHands;

    private static Boolean external;

    private static BooleanSupplier shadowPass;



    private FirstPersonBody() {}



    public static boolean externalRendererPresent() {

        if (external == null) external = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("firstperson");

        return external;

    }



    public static boolean showBody(Camera camera) {

        var mc = Minecraft.getInstance();

        var player = mc.player;

        if (player == null || camera.getEntity() != player || camera.isDetached() || !mc.options.getCameraType().isFirstPerson()

                || externalRendererPresent() || !BodyClient.view().firstPersonBody()

                || player.isSpectator() || player.isInvisible() || player.isSleeping() || player.isScoping()

                || player.getVehicle() instanceof CollectorShipSeat || player.getVehicle() instanceof CollectorCannonOperatorSeat

                || CollectorShipViewClient.custom() || CollectorCannonScreen.aiming()) return false;

        if (shadowPass == null) shadowPass = findShadowPass();

        return !shadowPass.getAsBoolean();

    }



    private static BooleanSupplier findShadowPass() {

        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("iris")) {

            try {

                var api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");

                var instance = api.getMethod("getInstance").invoke(null);

                var query = MethodHandles.publicLookup().findVirtual(api, "isRenderingShadowPass",

                        MethodType.methodType(boolean.class)).bindTo(instance);

                return () -> {

                    try {

                        return (boolean) query.invokeExact();

                    } catch (Throwable error) {

                        shadowPass = () -> true;

                        LogUtils.getLogger().warn("Could not identify Iris shadow pass for first-person body", error);

                        return true;

                    }

                };

            } catch (ReflectiveOperationException | LinkageError error) {

                LogUtils.getLogger().warn("Iris shadow pass API unavailable; skipping first-person body", error);

                return () -> true;

            }

        }

        return () -> false;

    }



    // A map needs the readable first-person cartography renderer. Other held items follow the same grip as in F5.

    private static int modelHands(LocalPlayer player) {

        boolean mainMap = player.getMainHandItem().getItem() instanceof MapItem;

        if (mainMap && player.getOffhandItem().isEmpty()) return 0; // the large map uses both hands

        return (mainMap ? 0 : MAIN) | (player.getOffhandItem().getItem() instanceof MapItem ? 0 : OFF);

    }



    public static void begin(LocalPlayer player) {

        drawing = player;

        bodyHands = modelHands(player);

    }



    public static boolean drawing(Entity actor) { return drawing != null && drawing == actor; }



    /** Include the lower visual field while the real eye stays at the player's aiming position. The entire

     * rig remains articulated at world scale. Scope this to the avatar so flames, shadows and hitboxes stay put. */

    public static void project(AbstractClientPlayer player, PoseStack poses) {

        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();

        float pitch = camera.getXRot();

        float yaw = camera.getYRot() * Mth.DEG_TO_RAD;

        float lookDown = Mth.clamp(pitch / 43f, 0, 1);

        lookDown = lookDown * lookDown * (3 - 2 * lookDown);

        // Camera eye interpolates between poses. Using it here avoids a one-frame jump

        // at the start of a sneak and compensates for the shoulder moving forward.

        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);

        float scale = player.getScale();

        float eye = (float) (camera.getPosition().y - Mth.lerp(partial, player.yo, player.getY()));

        float crouch = Mth.clamp((1.62f - eye / scale) / .35f, 0, 1);

        float tilt = -9 * Mth.DEG_TO_RAD * (1 - lookDown);

        // For a shallow glance the collar enters at the bottom of the frame. When

        // looking down, the eye needs room in front of the chest to also see the feet.

        float collar = (float) Mth.smoothstep(Mth.clamp(pitch / 24f, 0, 1));

        float feet = (float) Mth.smoothstep(Mth.clamp((pitch - 24f) / 58f, 0, 1));

        float setback = (player.isVisuallySwimming() || player.isFallFlying() ? .68f

                : Mth.lerp(collar, .19f + .12f * crouch, -.015f) + .44f * feet) * scale;

        float drop = (.05f + .05f * crouch) * (1 - lookDown) * scale;

        poses.translate(0, eye, 0);

        poses.mulPose(new org.joml.Quaternionf().rotationAxis(tilt, Mth.cos(yaw), 0, Mth.sin(yaw)));

        poses.translate(Mth.sin(yaw) * setback, -eye - drop, -Mth.cos(yaw) * setback);

    }

    public static boolean keepsModelHands() { return bodyHands != 0; }

    public static boolean excludesItem(Entity actor, InteractionHand hand) {

        return drawing(actor) && (bodyHands & handMask(hand)) == 0;

    }



    private static int handMask(InteractionHand hand) { return hand == InteractionHand.MAIN_HAND ? MAIN : OFF; }



    public static void maskArms(ModelPart left, ModelPart right) {

        if (drawing == null) return;

        boolean rightHanded = drawing.getMainArm() == HumanoidArm.RIGHT;

        if ((bodyHands & (rightHanded ? MAIN : OFF)) == 0) hide(right);

        if ((bodyHands & (rightHanded ? OFF : MAIN)) == 0) hide(left);

    }



    public static void end() {

        HIDDEN.forEach((part, value) -> part.visible = value);

        HIDDEN.clear();

        drawing = null;

        bodyHands = 0;

    }



    public static void hide(ModelPart part) {

        HIDDEN.putIfAbsent(part, part.visible);

        part.visible = false;

    }



    @SubscribeEvent(priority = EventPriority.LOWEST)

    public static void maskPlayer(RenderPlayerEvent.Pre event) {

        if (!drawing(event.getEntity())) return;

        var model = (net.minecraft.client.model.PlayerModel) event.getRenderer().getModel();

        hide(model.head);

        hide(model.hat);

        maskArms(model.leftArm, model.rightArm);

        maskArms(model.leftSleeve, model.rightSleeve);

    }



    @SubscribeEvent

    public static void name(RenderNameTagEvent event) {

        if (drawing(event.getEntity())) event.setCanRender(TriState.FALSE);

    }



    @SubscribeEvent

    public static void nextFrame(RenderFrameEvent.Pre event) { renderedHands = 0; }



    @SubscribeEvent

    public static void rendered(RenderPlayerEvent.Post event) {

        if (drawing(event.getEntity())) renderedHands = bodyHands;

    }



    @SubscribeEvent

    public static void hands(RenderHandEvent event) {

        var mc = Minecraft.getInstance();

        if ((renderedHands & handMask(event.getHand())) != 0 && showBody(mc.gameRenderer.getMainCamera())) event.setCanceled(true);

    }

}

