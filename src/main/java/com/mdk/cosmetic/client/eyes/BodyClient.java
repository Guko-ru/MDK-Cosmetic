package com.mdk.cosmetic.client.eyes;



import com.google.gson.Gson;

import com.mdk.cosmetic.eyes.BodyNetwork;

import com.mdk.cosmetic.eyes.BodyNetwork.Feature;

import com.mojang.blaze3d.vertex.PoseStack;

import com.mojang.logging.LogUtils;

import com.mojang.math.Axis;

import java.io.IOException;

import java.nio.file.Files;

import java.nio.file.Path;

import java.util.HashMap;

import java.util.Locale;

import java.util.Map;

import java.util.UUID;

import net.minecraft.util.Util;

import net.minecraft.client.Minecraft;

import net.minecraft.client.model.player.PlayerModel;

import net.minecraft.client.player.AbstractClientPlayer;

import net.minecraft.world.InteractionHand;

import net.minecraft.world.entity.LivingEntity;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.MapItem;

import com.mdk.cosmetic.platform.Dist;

import com.mdk.cosmetic.platform.SubscribeEvent;

import com.mdk.cosmetic.platform.EventBusSubscriber;

import com.mdk.cosmetic.platform.client.ClientEvents.ClientPlayerNetworkEvent;

import com.mdk.cosmetic.platform.client.ClientEvents.ClientTickEvent;

import com.mdk.cosmetic.platform.client.ClientEvents.RenderNameTagEvent;

import com.mdk.cosmetic.platform.TriState;

import com.mdk.cosmetic.platform.Networking;



@EventBusSubscriber(modid = "mdkcosmetic", value = Dist.CLIENT)

public final class BodyClient {

    private static final Gson GSON = new Gson();

    private static final Map<UUID, Integer> PROFILES = new HashMap<>();

    private static View view;

    private static LivingEntity previewPlayer;

    private static int previewFlags;

    private static boolean previewSkin3d;

    private static BodyMotionLibrary.Clip previewClip;

    private static float previewPhase = Float.NaN;

    private static long previewStart;



    /** Shoulder distance uses tenths of a block and offsets use hundredths. */

    public record View(boolean sway, boolean shoulder, int amount, int side, int height, int distance,

                       boolean comboHints, boolean hideFirstPersonBody, boolean flatSkin) {

        public static final View DEFAULT = new View(true, true, 54, 57, 17, 39, false, true, false);



        public View {

            amount = Math.clamp(amount, 0, 100);

            side = Math.clamp(side, -90, 90);

            height = Math.clamp(height, -45, 55);

            distance = Math.clamp(distance, 25, 60);

        }

        public View sway(boolean value) { return new View(value, shoulder, amount, side, height, distance, comboHints, hideFirstPersonBody, flatSkin); }

        public View shoulder(boolean value) { return new View(sway, value, amount, side, height, distance, comboHints, hideFirstPersonBody, flatSkin); }

        public View amount(int value) { return new View(sway, shoulder, value, side, height, distance, comboHints, hideFirstPersonBody, flatSkin); }

        public View side(int value) { return new View(sway, shoulder, amount, value, height, distance, comboHints, hideFirstPersonBody, flatSkin); }

        public View height(int value) { return new View(sway, shoulder, amount, side, value, distance, comboHints, hideFirstPersonBody, flatSkin); }

        public View distance(int value) { return new View(sway, shoulder, amount, side, height, value, comboHints, hideFirstPersonBody, flatSkin); }

        public View comboHints(boolean value) { return new View(sway, shoulder, amount, side, height, distance, value, hideFirstPersonBody, flatSkin); }

        // Store the inverted option under its existing name to keep saved profiles compatible.

        public boolean firstPersonBody() { return !hideFirstPersonBody; }

        public boolean skin3d() { return !flatSkin; }

        public View firstPersonBody(boolean value) {

            return new View(sway, shoulder, amount, side, height, distance, comboHints, !value, flatSkin);

        }

        public View skin3d(boolean value) {

            return new View(sway, shoulder, amount, side, height, distance, comboHints, hideFirstPersonBody, !value);

        }

    }



    private BodyClient() {}



    public static void receive(BodyNetwork.Strike strike) {

        var mc = Minecraft.getInstance();

        if (mc.level == null || !(mc.level.getEntity(strike.actor()) instanceof net.minecraft.client.player.RemotePlayer actor)) return;

        int profile = flags(actor);

        if (Feature.BODY.in(profile) && Feature.COMBAT.in(profile)) BodyMotionState.remoteStrike(actor, strike);

    }



    private static final java.util.Set<UUID> FLYING = new java.util.HashSet<>();



    public static void receive(BodyNetwork.Flight message) {

        if (message.flying()) FLYING.add(message.owner()); else FLYING.remove(message.owner());

    }



    @SubscribeEvent

    public static void forgetFlight(com.mdk.cosmetic.platform.Events.EntityLeaveLevelEvent event) {

        if (event.getEntity() instanceof net.minecraft.client.player.RemotePlayer actor) FLYING.remove(actor.getUUID());

    }



    static boolean flying(AbstractClientPlayer player) {

        return player == Minecraft.getInstance().player ? player.getAbilities().flying : FLYING.contains(player.getUUID());

    }



    public static float lotus(AbstractClientPlayer player, float partial) {

        int flags = flags(player);

        return Feature.BODY.in(flags) && Feature.WALK.in(flags) && !player.isPassenger() && !player.isFallFlying()

                && !player.isSleeping() && !player.isInWater() ? BodyMotionState.of(player).lotus(partial) : 0;

    }



    public static void receive(BodyNetwork.Sync message) {

        PROFILES.put(message.owner(), BodyNetwork.normalizeProfile(message.flags()));

    }



    @SubscribeEvent

    public static void leave(ClientPlayerNetworkEvent.LoggingOut event) {

        PROFILES.clear();

        FLYING.clear();

        BodyOrbitCamera.clear();

        BodyMotionState.clear();

        clearPreview();

    }



    public static int hiddenArmor(LivingEntity actor) {

        return actor instanceof AbstractClientPlayer ? flags(actor) & BodyNetwork.HIDE_ARMOR : 0;

    }



    /** Older render integrations ask whether the entire kit is hidden. */

    public static boolean hidesArmor(LivingEntity actor) {

        return hiddenArmor(actor) == BodyNetwork.HIDE_ARMOR;

    }



    public static boolean hidesArmor(LivingEntity actor, net.minecraft.world.entity.EquipmentSlot slot) {

        return (hiddenArmor(actor) & BodyNetwork.armorBit(slot)) != 0;

    }



    public static int flags(LivingEntity player) {

        return player == previewPlayer ? previewFlags : PROFILES.getOrDefault(player.getUUID(), BodyNetwork.ALL);

    }



    @SubscribeEvent

    public static void trackGestures(ClientTickEvent.Post event) {

        var level = Minecraft.getInstance().level;

        if (level == null) return;

        for (var player : level.players()) {

            int flags = flags(player);

            if (Feature.BODY.in(flags) && Feature.COMBAT.in(flags)) BodyMotionState.sampleGesture(player);

        }

    }



    @SubscribeEvent

    public static void previewName(RenderNameTagEvent event) {

        if (event.getEntity() == previewPlayer) event.setCanRender(TriState.FALSE);

    }



    private static Path settingsFile() { return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("mdkcosmetic").resolve("body-camera.json"); }



    public static View view() {

        if (view == null) {

            view = View.DEFAULT;

            var path = settingsFile();

            if (Files.isRegularFile(path)) {

                try {

                    var preferences = GSON.fromJson(Files.readString(path), com.google.gson.JsonObject.class);
                    if (preferences != null && (!preferences.has("hideFirstPersonBody") || preferences.get("hideFirstPersonBody").isJsonNull())) {
                        preferences.addProperty("hideFirstPersonBody", true);
                    }
                    var loaded = GSON.fromJson(preferences, View.class);

                    if (loaded != null) view = loaded;

                } catch (IOException | RuntimeException ex) {

                    LogUtils.getLogger().warn("Unable to read body camera preferences", ex);

                }

            }

        }

        return view;

    }



    static boolean save(int flags, View next) {

        var game = Minecraft.getInstance();

        if (game.player == null || game.getConnection() == null) return false;

        if (!view().equals(next)) {

            try {

                Path file = settingsFile();

                Files.createDirectories(file.getParent());

                Files.writeString(file, GSON.toJson(next));

                view = next;

            } catch (IOException ex) {

                LogUtils.getLogger().warn("Unable to save body camera preferences", ex);

                return false;

            }

        }

        // The server's acknowledged flags can lag behind a choice that is already in flight.

        Networking.sendToServer(new BodyNetwork.Update(flags));

        return true;

    }



    static void preview(LivingEntity actor, int flags, BodyMotionLibrary.Clip clip, float phase) {

        preview(actor, flags, clip, phase, view());

    }



    static void preview(LivingEntity actor, int flags, BodyMotionLibrary.Clip clip, float phase, View appearance) {

        previewSkin3d = appearance.skin3d();

        if (previewPlayer != actor || previewClip != clip) previewStart = Util.getMillis();

        previewPlayer = actor;

        previewFlags = flags;

        previewClip = clip;

        previewPhase = phase;

    }



    public static boolean skin3d(LivingEntity actor) {

        return actor != null && actor == previewPlayer ? previewSkin3d : view().skin3d();

    }



    static void clearPreview() {

        previewPlayer = null;

        previewClip = null;

        previewPhase = Float.NaN;

    }



    public static boolean cinematic(AbstractClientPlayer player) {

        return player.isAlive() && !player.isSpectator() && !player.isSleeping() && !player.isPassenger()

                && !player.isFallFlying() && !com.mdk.cosmetic.client.CollectorShipViewClient.custom()

                && !com.mdk.cosmetic.client.CollectorCannonScreen.aiming();

    }



    public static void firstPersonHand(AbstractClientPlayer player, float partial, InteractionHand hand,

                                       ItemStack visible, PoseStack pose) {

        int flags = flags(player);

        if (!Feature.BODY.in(flags) || !cinematic(player) || visible.getItem() instanceof MapItem) return;

        var contact = Feature.BLOCK_ACTIONS.in(flags) ? BodyInteractions.pose(player, partial) : null;

        BodyMotionLibrary.Clip clip;

        float progress;

        boolean mirrored;

        if (contact != null && contact.hand() == hand) {

            clip = BodyMotionLibrary.get(BodyMotionLibrary.Group.CONTACT, contact.motion().name().toLowerCase(Locale.ROOT));

            progress = contact.progress();

            mirrored = BodyMotionState.isLeft(player, hand);

        } else {

            if (!Feature.COMBAT.in(flags) || visible.getItem() != player.getItemInHand(hand).getItem()) return;

            var action = BodyMotionState.of(player).action(player, partial);

            if (action == null || action.hand() != hand) return;

            clip = action.clip();

            progress = action.phase();

            mirrored = action.mirrored();

        }

        boolean authoredLeft = clip.id().startsWith("use/bow_");

        var arm = authoredLeft ? BodyMotionLibrary.Bone.LEFT_ARM : BodyMotionLibrary.Bone.RIGHT_ARM;

        var elbow = authoredLeft ? BodyMotionLibrary.Bone.LEFT_ELBOW : BodyMotionLibrary.Bone.RIGHT_ELBOW;

        float side = mirrored ? -1 : 1;

        float pitch = Math.clamp((clip.angle(arm, 0, progress) + .25f * clip.angle(elbow, 0, progress)) * .16f, -.47f, .20f);

        float yaw = Math.clamp(clip.angle(arm, 1, progress) * side * .27f, -.41f, .41f);

        float roll = Math.clamp(clip.angle(arm, 2, progress) * side * .34f, -.37f, .37f);

        pose.translate(yaw * .19f, pitch * .07f, -Math.abs(pitch) * .13f);

        pose.mulPose(Axis.YP.rotation(yaw));

        pose.mulPose(Axis.XP.rotation(pitch));

        pose.mulPose(Axis.ZP.rotation(roll));

    }



    public static void pose(PlayerModel model, LivingEntity actor, float limb, float motion, float age) {

        var clip = actor == previewPlayer ? previewClip : null;

        float time = 0;

        if (clip != null) {

            float elapsed = (Util.getMillis() - previewStart) * .02f;

            age = elapsed;

            if (Float.isFinite(previewPhase)) time = previewPhase;

            else time = clip.loop() ? elapsed / clip.duration() : (elapsed % (clip.duration() + 15)) / clip.duration();

        }

        BodyPoses.pose(model, actor, limb, motion, age, clip, time);

    }

}

