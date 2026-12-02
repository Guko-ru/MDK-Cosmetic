package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorSwordProgress;
import com.mdk.cosmetic.client.eyes.BodyClient;
import com.mdk.cosmetic.client.eyes.BodyMotionLibrary;
import com.mdk.cosmetic.client.eyes.BodyMotionLibrary.Clip;
import com.mdk.cosmetic.client.eyes.BodyMotionLibrary.Group;
import com.mdk.cosmetic.eyes.BodyNetwork;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

/** Records aligned native frames for playback and pose traces under three actual FPS limits. */
final class BodyMotionPlaybackTest {
    private static final Method PREVIEW = method("preview", LivingEntity.class, int.class, Clip.class, float.class);
    private static final Method CLEAR = method("clearPreview");
    private static final String ACTOR = "BodyPlayback";

    private BodyMotionPlaybackTest() {}

    static boolean runIfRequested(LegacyClientContext context) {
        boolean rates = "true".equalsIgnoreCase(System.getenv("MDK_BODY_FRAMERATE"));
        boolean tapes = "true".equalsIgnoreCase(System.getenv("MDK_BODY_PLAYBACK"));
        if (!rates && !tapes) return false;
        try (var world = context.worldBuilder().create()) {
            context.getInput().resizeWindow(960, 540);
            var screen = context.computeOnClient(client -> {
                client.options.guiScale().set(1);
                client.options.enableVsync().set(false);
                client.resizeDisplay();
                client.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                client.getToasts().clear();
                var playback = new Playback(actor(client));
                client.setScreen(playback);
                return playback;
            });
            if (rates) sampleRates(context, screen);
            if (tapes) recordTapes(context, screen);
            context.runOnClient(client -> client.setScreen(null));
        }
        return true;
    }

    private static void sampleRates(LegacyClientContext context, Playback screen) {
        var clip = BodyMotionLibrary.all().get("idle/neck_release");
        for (int rate : new int[]{30, 60, 144}) {
            context.runOnClient(client -> {
                client.options.framerateLimit().set(rate);
                screen.select(clip);
                screen.sequence = "Частота кадров " + rate;
                screen.realtime = true;
                screen.started = 0;
                screen.done = false;
                screen.trace = BodyFrameTrace.begin(ACTOR);
                screen.trace.stage = "fps-" + rate;
            });
            context.waitFor(client -> screen.done);
            context.runOnClient(client -> {
                var trace = screen.trace;
                screen.trace = null;
                if (trace.size() < 40) throw new AssertionError("Not enough real rendered frames for " + rate);
                trace.write(client.gameDirectory.toPath().resolve("body-head-" + rate + ".tsv"));
                LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_RENDER_RATE cap={} native_frames={}",
                        rate, trace.size());
            });
            context.takeScreenshot("body-rate-" + rate);
        }
    }

    private static void recordTapes(LegacyClientContext context, Playback screen) {
        context.runOnClient(client -> {
            client.options.framerateLimit().set(120);
            screen.realtime = false;
        });
        String selectedGroup = System.getenv("MDK_BODY_PLAYBACK_GROUP");
        for (var group : Group.values()) {
            if (selectedGroup != null && !group.name().equalsIgnoreCase(selectedGroup)) continue;
            var clips = BodyMotionLibrary.group(group);
            int sequence = 0;
            for (var clip : clips) {
                context.runOnClient(client -> {
                    screen.select(clip);
                    screen.sequence = group.name();
                });
                int frames = group == Group.IDLE ? 10 : group == Group.LOCOMOTION ? 16 : 12;
                for (int index = 0; index < frames; index++) {
                    int id = sequence++;
                    float progress = (index + .5f) / frames;
                    context.runOnClient(client -> {
                        screen.phase = progress;
                        screen.frame = id;
                        screen.drawn = -1;
                    });
                    context.waitFor(client -> screen.drawn == id);
                    context.takeScreenshot(String.format(Locale.ROOT, "motion-%s-%04d", group.name().toLowerCase(Locale.ROOT), id));
                }
            }
            LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_BODY_NATIVE_TAPE {} clips={} frames={}",
                    group, clips.size(), sequence);
        }
    }

    private static RemotePlayer actor(Minecraft client) {
        PlayerSkin skin = client.player.getSkin();
        var actor = new RemotePlayer(client.level, new GameProfile(UUID.randomUUID(), ACTOR)) {
            { getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 127); }
            @Override public PlayerSkin getSkin() { return skin; }
        };
        actor.setId(-24108);
        actor.moveTo(client.player.getX() + 4, client.player.getY(), client.player.getZ(), 180, 0);
        actor.yBodyRot = actor.yBodyRotO = actor.yHeadRot = actor.yHeadRotO = 180;
        actor.tickCount = 800;
        actor.setOnGround(true);
        return actor;
    }

    private static Method method(String name, Class<?>... arguments) {
        try {
            var method = BodyClient.class.getDeclaredMethod(name, arguments);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static void invoke(Method method, Object... arguments) {
        try {
            method.invoke(null, arguments);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static final class Playback extends Screen {
        private final RemotePlayer actor;
        Clip clip;
        BodyFrameTrace.Trace trace;
        String sequence;
        boolean realtime, done;
        int frame, drawn = -1;
        long started;
        float phase;

        Playback(RemotePlayer actor) {
            super(Component.literal("MDK Cosmetic · Движение"));
            this.actor = actor;
        }

        void select(Clip selected) {
            invoke(CLEAR);
            clip = selected;
            actor.setItemSlot(EquipmentSlot.MAINHAND, item(selected));
        }

        private static ItemStack item(Clip clip) {
            if (clip.item() == null) return ItemStack.EMPTY;
            if (clip.id().startsWith("combat/collector_t")) return CollectorSwordProgress.create(clip.id().charAt(18) - '0');
            return new ItemStack(BuiltInRegistries.ITEM.get(clip.item()));
        }

        @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
            graphics.fillGradient(0, 0, width, height, 0xFF151722, 0xFF0B1525);
            if (clip == null) return;
            graphics.drawString(font, clip.title(true), 24, 16, 0xFFE0E8FF);
            graphics.drawString(font, clip.id(), 24, 31, 0xFFA8B9D0);
            graphics.drawString(font, sequence, width - 155, 16, 0xFFB8CCD9);
            if (realtime) {
                long now = System.nanoTime();
                if (started == 0) started = now;
                phase = (float) Math.min(1, (now - started) / (clip.duration() * 50_000_000.0));
                done = phase >= 1;
                if (trace != null) trace.previewProgress = phase;
            }
            invoke(PREVIEW, actor, BodyNetwork.ALL, clip, phase);
            boolean prone = clip.id().equals("locomotion/sleep");
            if (realtime) {
                drawActor(graphics, 20, width - 20, .35f, prone);
            } else {
                drawActor(graphics, 20, width / 2 - 5, .30f, prone);
                drawActor(graphics, width / 2 + 5, width - 20, 1.40f, prone);
            }
            graphics.fill(24, height - 30, width - 24, height - 27, 0xFF334051);
            graphics.fill(24, height - 30, 24 + Math.round((width - 48) * phase), height - 27, 0xFFC08CEB);
            drawn = frame;
        }

        private void drawActor(GuiGraphics graphics, int left, int right, float yaw, boolean prone) {
            graphics.fill(left, 54, right, height - 47, 0xFF24344B);
            int framing = prone ? 127 : 144;
            if (clip.id().startsWith("combat/collector_t")) framing = clip.id().charAt(18) == '1' ? 108 : 86;
            int scale = Math.min(framing, (right - left) / 2 - 12);
            int centerY = height / 2 + 1;
            if (clip.floor()) graphics.fill(left + 16, centerY + Math.round(scale * .9f),
                    right - 16, centerY + Math.round(scale * .9f) + 1, 0xFF60758C);
            float roll = prone ? (float) (Math.PI * 1.5) : (float) Math.PI;
            var turn = new Quaternionf().rotateZ(roll).rotateY(yaw);
            var origin = prone ? new Vector3f(-.9f, 0, 0) : new Vector3f(0, .9f, 0);
            InventoryScreen.renderEntityInInventory(graphics, (left + right) / 2, centerY, scale,
                    origin, turn, new Quaternionf(), actor);
        }

        @Override public void removed() { invoke(CLEAR); }
        @Override public boolean isPauseScreen() { return false; }
    }
}
