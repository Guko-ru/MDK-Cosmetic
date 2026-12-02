package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyCubeLookup;
import com.mdk.cosmetic.client.eyes.BodyMotionLibrary;
import com.mdk.cosmetic.client.eyes.BodyRig;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mdk.cosmetic.mixin.BodyBakedCubesAccess;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

/** Uses real baked NeoForge models, including both player variants and the armor renderer's pose copy. */
public final class BodyScoreClientTest {
    private static final int SAMPLES = 49;
    private static final int PER_PAGE = 9;
    private static final float[] SHEET_PHASES = {.22f, .46f, .72f};
    private static final float[] SHEET_ANGLES = {-.14f, -1.32f, .70f};
    private static final String LOWER_LIMB = "mdk_lower_limb", UPPER_SPINE = "mdk_upper_spine";
    private static final Method PREVIEW = method(BodyClient.class, "preview", LivingEntity.class, int.class,
            BodyMotionLibrary.Clip.class, float.class);
    private static final Method CLEAR = method(BodyClient.class, "clearPreview");
    private static final Method ANGLE = method(BodyMotionLibrary.Clip.class, "angle", BodyMotionLibrary.Bone.class,
            int.class, float.class);
    private static final Method REACH = method(type("com.mdk.cosmetic.client.eyes.BodyKinematics"), "reach", ModelPart.class,
            boolean.class, Vector3f.class, float.class);
    private static final Class<?> MOTION_STATE = type("com.mdk.cosmetic.client.eyes.BodyMotionState");
    private static final Method ACTOR_MOTION = method(MOTION_STATE, "of", AbstractClientPlayer.class);
    private static final Method IDLE_WEIGHT = method(MOTION_STATE, "idleWeight", float.class);

    private BodyScoreClientTest() {}

    public static boolean runIfRequested(LegacyClientContext context) {
        if (!"true".equalsIgnoreCase(System.getenv("MDK_BODY_SCORE"))) return false;
        try (var world = context.worldBuilder().create()) {
            context.getInput().resizeWindow(1280, 800);
            var clips = List.copyOf(BodyMotionLibrary.all().values());
            PoseSheet sheet = context.computeOnClient(client -> {
                client.options.guiScale().set(1);
                client.resizeDisplay();
                var actor = actor(client);
                audit(client, actor, clips);
                idleTransitions(actor);
                client.getToasts().clear();
                var result = new PoseSheet(actor, clips);
                client.setScreen(result);
                return result;
            });
            int pages = Math.ceilDiv(clips.size(), PER_PAGE);
            for (int page = 0; page < pages; page++) {
                int index = page;
                context.runOnClient(client -> sheet.page = index);
                context.waitFor(client -> sheet.drawn == index);
                context.takeScreenshot("body-motion-sheet-" + String.format(Locale.ROOT, "%02d", index + 1));
            }
            context.runOnClient(client -> client.setScreen(null));
            LoggerFactory.getLogger("mdkcosmetic-test").info(
                    "MDK_BODY_SCORE_OK clips={} frames={} native_samples={} pages={}",
                    clips.size(), clips.size() * SAMPLES * 2, clips.size() * SHEET_PHASES.length, pages);
        }
        return true;
    }

    private static RemotePlayer actor(Minecraft client) {
        PlayerSkin appearance = client.player.getSkin();
        var actor = new RemotePlayer(client.level, new GameProfile(UUID.randomUUID(), client.player.getGameProfile().getName())) {
            { getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 127); }
            @Override public PlayerSkin getSkin() { return appearance; }
        };
        actor.tickCount = 780;
        actor.yBodyRot = actor.yBodyRotO = 180;
        actor.yHeadRot = actor.yHeadRotO = 180;
        actor.setYRot(180);
        actor.setXRot(0);
        return actor;
    }

    private static ItemStack prop(BodyMotionLibrary.Clip clip) {
        if (clip.item() == null) return ItemStack.EMPTY;
        if (clip.id().startsWith("combat/collector_t")) return CollectorSwordProgress.create(clip.id().charAt(18) - '0');
        var item = BuiltInRegistries.ITEM.get(clip.item());
        check(item != Items.AIR, clip.id(), "Preview item is registered");
        return new ItemStack(item);
    }

    private static void audit(Minecraft client, AbstractClientPlayer actor, List<BodyMotionLibrary.Clip> clips) {
        check(clips.size() >= 100, "library", "At least 100 scored clips loaded");
        var standard = new PlayerModel<AbstractClientPlayer>(client.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
        var slim = new PlayerModel<AbstractClientPlayer>(client.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
        var armor = new HumanoidModel<AbstractClientPlayer>(client.getEntityModels().bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR));
        var standardSeams = seams(standard);
        var slimSeams = seams(slim);
        var armorSeams = seams(armor);
        var signatures = new HashSet<String>();
        var report = new StringBuilder("clip\tframes\tmax_seam_px\tmax_grip_px\tmax_floor_px\tmax_reach_error_px\n");
        for (var clip : clips) {
            actor.setItemSlot(EquipmentSlot.MAINHAND, prop(clip));
            var signature = new StringBuilder();
            float seam = 0, grip = 0, floor = 0, hand = 0;
            for (int frame = 0; frame < SAMPLES; frame++) {
                float t = frame / (float) (SAMPLES - 1);
                invoke(PREVIEW, null, actor, BodyNetwork.ALL, clip, t);
                standard.setupAnim(actor, 0, 0, actor.tickCount + .25f, 0, 0);
                slim.setupAnim(actor, 0, 0, actor.tickCount + .25f, 0, 0);
                standard.copyPropertiesTo(armor);
                seam = Math.max(seam, Math.max(gap(standardSeams), Math.max(gap(slimSeams), gap(armorSeams))));
                grip = Math.max(grip, Math.max(handAttachment(standard, 0), handAttachment(slim, .5f)));
                if (clip.floor()) floor = Math.max(floor, Math.max(deviation(standard), deviation(slim)));
                append(signature, standard, clip.id());
                if (clip.group() == BodyMotionLibrary.Group.CONTACT && frame == SAMPLES / 2) {
                    for (boolean right : new boolean[]{true, false}) {
                        var arm = right ? standard.rightArm : standard.leftArm;
                        var target = new Vector3f(arm.x + (right ? -.8f : .8f), arm.y + 2.4f, arm.z - 7.9f);
                        check((boolean) invoke(REACH, null, arm, right, target, 1f), clip.id(), "Reachable target produced a pose");
                        hand = Math.max(hand, handCenter(arm).distance(target));
                    }
                }
            }
            check(signatures.add(signature.toString()), clip.id(), "A separate clip must give a different rendered pose sequence");
            check(seam < .003f, clip.id(), "Visible seam between baked joint segments: " + seam);
            check(grip < .035f, clip.id(), "Held object escaped the posed hand: " + grip);
            check(floor < .018f, clip.id(), "Planted sole left its ground: " + floor);
            check(hand < .06f, clip.id(), "Grip solver missed contact: " + hand);
            if (clip.group() == BodyMotionLibrary.Group.IDLE) quietHead(clip);
            report.append(String.format(Locale.ROOT, "%s\t%d\t%.5f\t%.5f\t%.5f\t%.5f%n",
                    clip.id(), SAMPLES * 2, seam, grip, floor, hand));
        }
        combatSmoothing(standard, actor);
        invoke(CLEAR, null);
        try {
            Files.writeString(client.gameDirectory.toPath().resolve("body-motion-geometry.tsv"), report, StandardCharsets.UTF_8);
        } catch (Exception error) { throw new AssertionError("Could not write per-clip result", error); }
    }

    private static void quietHead(BodyMotionLibrary.Clip clip) {
        for (int axis = 0; axis < 3; axis++) {
            float previous = (float) invoke(ANGLE, clip, BodyMotionLibrary.Bone.HEAD, axis, 0f);
            for (int time = 1; time <= clip.duration(); time++) {
                float angle = (float) invoke(ANGLE, clip, BodyMotionLibrary.Bone.HEAD, axis, time / (float) clip.duration());
                check(Math.abs(angle - previous) < .023f, clip.id(), "Idle head moved faster than 1.32 degrees per tick");
                previous = angle;
            }
        }
    }

    private static void combatSmoothing(PlayerModel<AbstractClientPlayer> model, AbstractClientPlayer actor) {
        var byId = BodyMotionLibrary.all();
        for (String id : List.of("combat/collector_t2/vault_rise", "combat/golden_sword/gilt_rise",
                "combat/collector_t4/void_column")) {
            var clip = byId.get(id);
            actor.setItemSlot(EquipmentSlot.MAINHAND, prop(clip));
            float previousAuthored = 0, previousRendered = 0, fastestAuthored = 0, fastestRendered = 0;
            int samples = clip.duration() * 4;
            for (int sample = 0; sample <= samples; sample++) {
                float phase = sample / (float) samples;
                invoke(PREVIEW, null, actor, BodyNetwork.ALL, clip, phase);
                model.setupAnim(actor, 0, 0, actor.tickCount + .25f, 0, 0);
                float authored = (float) invoke(ANGLE, clip, BodyMotionLibrary.Bone.RIGHT_ARM, 0, phase);
                float rendered = model.rightArm.xRot;
                if (sample > 0) {
                    fastestAuthored = Math.max(fastestAuthored, Math.abs(authored - previousAuthored));
                    fastestRendered = Math.max(fastestRendered, Math.abs(rendered - previousRendered));
                }
                previousAuthored = authored;
                previousRendered = rendered;
            }
            check(fastestRendered < fastestAuthored * .82f, id,
                    "Rush in the arm quarter-tick samples authored=" + fastestAuthored + " rendered=" + fastestRendered);
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_COMBAT_TEMPO_OK {} authored_deg_per_tick={} rendered_deg_per_tick={}",
                    id, Math.toDegrees(fastestAuthored * 4), Math.toDegrees(fastestRendered * 4));
        }
    }

    private static void idleTransitions(AbstractClientPlayer actor) {
        actor.setOnGround(true);
        var state = invoke(ACTOR_MOTION, null, actor);
        float previous = 0;
        for (int tick = 0; tick < 40; tick++) {
            actor.tickCount++;
            invoke(ACTOR_MOTION, null, actor);
            float atStart = (float) invoke(IDLE_WEIGHT, state, 0f);
            float atEnd = (float) invoke(IDLE_WEIGHT, state, 1f);
            check(Math.abs(atStart - previous) < .0001f, "idle", "Weight continuity across ticks while settling");
            check(atEnd >= atStart && atEnd - atStart < .18f, "idle", "A stable idle starts with acceleration");
            if (tick < 25) check(atEnd == 0, "idle", "No gesture while the player is settling");
            previous = atEnd;
        }
        check(previous == 1, "idle", "A settled player can play the full idle pose");

        actor.setXRot(20);
        for (int tick = 0; tick < 8; tick++) {
            actor.tickCount++;
            invoke(ACTOR_MOTION, null, actor);
            float atStart = (float) invoke(IDLE_WEIGHT, state, 0f);
            float atEnd = (float) invoke(IDLE_WEIGHT, state, 1f);
            check(Math.abs(atStart - previous) < .0001f, "idle", "Looking up doesn't remove the current pose in one frame");
            check(atEnd <= atStart && atStart - atEnd < .24f, "idle", "An interrupted idle decays gradually");
            previous = atEnd;
        }
        check(previous == 0, "idle", "Idle yields to player input");
        actor.setXRot(0);
        LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_IDLE_TRANSITIONS_OK");
    }

    private static void append(StringBuilder signature, PlayerModel<?> model, String clip) {
        for (var part : List.of(model.head, model.body, model.leftArm, model.rightArm, model.leftLeg, model.rightLeg)) {
            check(Float.isFinite(part.x) && Float.isFinite(part.y) && Float.isFinite(part.z) && Float.isFinite(part.xRot)
                    && Float.isFinite(part.yRot) && Float.isFinite(part.zRot), clip, "One model transform is non-finite");
            signature.append(Math.round(part.xRot * 1500)).append(',').append(Math.round(part.yRot * 1500)).append(',')
                    .append(Math.round(part.zRot * 1500)).append(',').append(Math.round(BodyRig.bend(part) * 1500)).append(',');
        }
        var upper = model.body.getChild(UPPER_SPINE);
        signature.append(Math.round(upper.xRot * 1500)).append(',').append(Math.round(upper.yRot * 1500)).append(',')
                .append(Math.round(upper.zRot * 1500)).append('|');
    }

    private static float deviation(PlayerModel<?> model) {
        return Math.abs(24.016f - Math.max(lowestFoot(model.leftLeg), lowestFoot(model.rightLeg)));
    }

    private static Quaternionf rotation(ModelPart part) { return new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot); }

    private static float lowestFoot(ModelPart leg) {
        var thigh = rotation(leg);
        var joint = leg.getChild(LOWER_LIMB);
        var shin = new Quaternionf(thigh).mul(rotation(joint));
        var knee = new Vector3f(joint.x, joint.y, joint.z).rotate(thigh);
        float floor = Float.NEGATIVE_INFINITY;
        for (int index = 0; index < 4; index++) {
            var sole = new Vector3f((index & 1) == 0 ? -2 : 2, 6, (index & 2) == 0 ? -2 : 2).rotate(shin);
            floor = Math.max(floor, leg.y + knee.y + sole.y);
        }
        return floor;
    }

    private static Vector3f handCenter(ModelPart arm) {
        var rotation = rotation(arm);
        var elbow = arm.getChild(LOWER_LIMB);
        var hinge = new Vector3f(elbow.x, elbow.y, elbow.z).rotate(rotation);
        return new Vector3f(0, 5.65f, 0).rotate(rotation(elbow)).rotate(rotation).add(hinge).add(arm.x, arm.y, arm.z);
    }

    private static float handAttachment(PlayerModel<?> model, float slim) {
        float error = 0;
        for (var side : HumanoidArm.values()) {
            var pose = new PoseStack();
            var arm = side == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
            model.translateToHand(side, pose);
            var gripping = pose.last().pose().transformPosition(new Vector3f(0, 9.65f / 16, 0)).mul(16);
            // Vanilla's Alex attachment applies the half-pixel correction at the shoulder pivot.
            var hand = handCenter(arm).add(side == HumanoidArm.RIGHT ? slim : -slim, 0, 0);
            error = Math.max(error, hand.distance(gripping));
        }
        return error;
    }

    private record Seam(ModelPart parent, ModelPart joint, List<Vector3f> a, List<Vector3f> b) {}

    private static List<Seam> seams(HumanoidModel<?> model) {
        var seams = new ArrayList<Seam>();
        for (var limb : List.of(model.leftArm, model.rightArm, model.leftLeg, model.rightLeg)) addSeam(seams, limb, LOWER_LIMB);
        addSpine(seams, model.body);
        if (model instanceof PlayerModel<?> player) {
            for (var fabric : List.of(player.leftSleeve, player.rightSleeve, player.leftPants, player.rightPants)) addSeam(seams, fabric, LOWER_LIMB);
            addSpine(seams, player.jacket);
        }
        return List.copyOf(seams);
    }

    private static void addSpine(List<Seam> seams, ModelPart canonical) {
        addSeam(seams, canonical, UPPER_SPINE);
        addSeam(seams, canonical.getChild(UPPER_SPINE), UPPER_SPINE);
    }

    private static void addSeam(List<Seam> seams, ModelPart part, String childName) {
        var child = part.getChild(childName);
        seams.add(new Seam(part, child, vertices(part, child.y), vertices(child, 0)));
    }

    private static float gap(List<Seam> seams) {
        float largest = 0;
        for (var seam : seams) {
            BodyRig.weld(seam.parent);
            var rotation = rotation(seam.joint);
            for (var vertex : seam.b) {
                var moved = new Vector3f(vertex).rotate(rotation).add(seam.joint.x, seam.joint.y, seam.joint.z);
                float smallest = Float.MAX_VALUE;
                for (var bound : seam.a) smallest = Math.min(smallest, moved.distanceSquared(bound));
                largest = Math.max(largest, (float) Math.sqrt(smallest));
            }
        }
        return largest;
    }

    private static List<Vector3f> vertices(ModelPart part, float y) {
        var results = Collections.newSetFromMap(new IdentityHashMap<Vector3f, Boolean>());
        try {
            for (var cube : ((BodyBakedCubesAccess) (Object) part).mdk$bakedCubes()) {
                var lookup = ((BodyCubeLookup) cube).mdk$cubeLookup();
                Field polygons = field(ModelPart.Cube.class, null);
                for (var polygon : (Object[]) lookup.unreflectGetter(polygons).invoke(cube)) {
                    if (polygon == null) continue;
                    Field vertices = field(polygon.getClass(), null);
                    for (var vertex : (Object[]) lookup.unreflectGetter(vertices).invoke(polygon)) {
                        var point = (Vector3f) lookup.unreflectGetter(field(vertex.getClass(), Vector3f.class)).invoke(vertex);
                        if (Math.abs(point.y - y) < .001f) results.add(point);
                    }
                }
            }
        } catch (Throwable error) { throw new AssertionError("Cannot inspect the baked vertices", error); }
        check(results.size() >= 4, "mesh", "Both halves supply actual visible seam vertices");
        return List.copyOf(results);
    }

    private static Field field(Class<?> owner, Class<?> type) {
        for (var candidate : owner.getDeclaredFields())
            if (type == null ? candidate.getType().isArray() : candidate.getType() == type) return candidate;
        throw new AssertionError("Unknown mesh format " + owner.getName());
    }

    private static Class<?> type(String name) {
        try { return Class.forName(name); }
        catch (ClassNotFoundException error) { throw new AssertionError(error); }
    }

    private static Method method(Class<?> owner, String name, Class<?>... arguments) {
        try {
            var method = owner.getDeclaredMethod(name, arguments);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static Object invoke(Method method, Object receiver, Object... arguments) {
        try { return method.invoke(receiver, arguments); }
        catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static final class PoseSheet extends Screen {
        private final RemotePlayer actor;
        private final List<BodyMotionLibrary.Clip> clips;
        int page, drawn = -1;

        PoseSheet(RemotePlayer actor, List<BodyMotionLibrary.Clip> clips) {
            super(Component.literal("MDK Cosmetic · Pose sheets"));
            this.actor = actor;
            this.clips = clips;
        }

        @Override public void render(GuiGraphics graphics, int mx, int my, float partial) {
            graphics.fillGradient(0, 0, width, height, 0xFF101B28, 0xFF0A1420);
            graphics.drawString(font, "MDK Cosmetic · " + (page + 1) + " / " + Math.ceilDiv(clips.size(), PER_PAGE), 26, 18, 0xFFCDF4EC);
            int cardWidth = (width - 52) / 3, cardHeight = (height - 53) / 3;
            for (int slot = 0; slot < PER_PAGE && page * PER_PAGE + slot < clips.size(); slot++) {
                var clip = clips.get(page * PER_PAGE + slot);
                int x = 18 + slot % 3 * (cardWidth + 8), y = 36 + slot / 3 * cardHeight;
                graphics.fill(x, y, x + cardWidth, y + cardHeight - 8, 0xFF1A2A39);
                graphics.drawString(font, clip.title(false), x + 12, y + 11, 0xFFE5F5FD);
                graphics.drawString(font, clip.id(), x + 12, y + 23, 0xFF9CBCDA);
                int subWidth = (cardWidth - 20) / 3;
                boolean sleeping = clip.id().equals("locomotion/sleep");
                int scale = Math.min(sleeping ? (subWidth - 8) / 2 : 80, Math.min(subWidth - 19, (cardHeight - 57) / 2));
                int anchorY = y + (cardHeight + 11) / 2;
                actor.setItemSlot(EquipmentSlot.MAINHAND, prop(clip));
                for (int sample = 0; sample < SHEET_PHASES.length; sample++) {
                    int at = x + 10 + sample * subWidth;
                    int mid = at + subWidth / 2;
                    if (clip.floor()) {
                        int ground = anchorY + Math.round(scale * .9f);
                        graphics.fill(at + 3, ground, at + subWidth - 3, ground + 1, 0xFF547084);
                    }
                    graphics.enableScissor(at + 1, y + 34, at + subWidth - 1, y + cardHeight - 10);
                    try {
                        invoke(PREVIEW, null, actor, BodyNetwork.ALL, clip, SHEET_PHASES[sample]);
                        float sleep = sleeping ? (float) Math.PI / 2 : 0;
                        var turn = new Quaternionf().rotateZ((float) Math.PI + sleep).rotateY(SHEET_ANGLES[sample]);
                        var modelCenter = sleeping ? new Vector3f(-.9f, 0, 0) : new Vector3f(0, .9f, 0);
                        InventoryScreen.renderEntityInInventory(graphics, mid, anchorY, scale, modelCenter,
                                turn, new Quaternionf(), actor);
                    } finally {
                        graphics.disableScissor();
                    }
                }
            }
            drawn = page;
        }

        @Override public void removed() { invoke(CLEAR, null); }
        @Override public boolean isPauseScreen() { return false; }
    }

    private static void check(boolean valid, String clip, String message) {
        if (!valid) throw new AssertionError(clip + " · " + message);
    }
}
