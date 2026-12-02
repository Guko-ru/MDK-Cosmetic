package com.mdk.cosmetic.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

/** Samples angles from the actual entity render pass, including the remote player's interpolated pose. */
@EventBusSubscriber(modid = "mdkcosmetic_validation", value = Dist.CLIENT)
public final class BodyFrameTrace {
    private record Sample(String stage, long nanos, int tick, float partial, float progress, float speed,
                          double x, double y, double z, float pitch, float yaw, float roll,
                          float neckX, float neckY, float neckZ,
                          float shoulder, float elbow, float knee) {}

    private static Trace active;
    private static int movementAllowed, movementDeferred;

    private BodyFrameTrace() {}

    public static void movementUpdate(boolean send) {
        if (send) movementAllowed++;
        else movementDeferred++;
    }

    static int movementAllowed() { return movementAllowed; }
    static int movementDeferred() { return movementDeferred; }

    static Trace begin(String actor) {
        var trace = new Trace(actor);
        active = trace;
        return trace;
    }

    static final class Trace {
        private final String actor;
        private final long initial = System.nanoTime();
        private final List<Sample> rows = new ArrayList<>();
        String stage = "initial";
        float previewProgress = Float.NaN;

        Trace(String actor) { this.actor = actor; }

        int size() { return rows.size(); }

        void write(Path path) {
            if (active == this) active = null;
            var output = new StringBuilder("stage\ttime_ms\tentity_tick\tpartial\tpreview_phase\twalk_speed\tx\ty\tz\thead_pitch_deg\thead_yaw_deg\thead_roll_deg\t"
                    + "neck_x_px\tneck_y_px\tneck_z_px\tshoulder_deg\telbow_deg\tknee_deg\n");
            for (var row : rows) output.append(String.format(Locale.ROOT,
                    "%s\t%.3f\t%d\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f\t%.5f%n",
                    row.stage, row.nanos / 1e6, row.tick, row.partial, row.progress, row.speed, row.x, row.y, row.z, row.pitch, row.yaw,
                    row.roll, row.neckX, row.neckY, row.neckZ, row.shoulder, row.elbow, row.knee));
            try {
                Files.writeString(path, output);
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }
    }

    @SubscribeEvent
    public static void rendered(RenderLivingEvent.Post<?, ?> event) {
        var trace = active;
        if (trace == null || !(event.getEntity() instanceof AbstractClientPlayer actor)
                || !actor.getScoreboardName().equals(trace.actor)
                || !(event.getRenderer().getModel() instanceof PlayerModel<?> model)) return;
        float partial = event.getPartialTick();
        var pos = actor.getPosition(partial);
        var head = model.head;
        trace.rows.add(new Sample(trace.stage, System.nanoTime() - trace.initial, actor.tickCount, partial, trace.previewProgress,
                actor.walkAnimation.speed(partial), pos.x, pos.y, pos.z, deg(head.xRot), deg(head.yRot), deg(head.zRot),
                head.x, head.y, head.z, deg(model.rightArm.xRot), deg(com.mdk.cosmetic.client.eyes.BodyRig.bend(model.rightArm)),
                deg(com.mdk.cosmetic.client.eyes.BodyRig.bend(model.leftLeg))));
    }

    private static float deg(float radians) { return (float) Math.toDegrees(radians); }
}
