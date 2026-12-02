package com.mdk.cosmetic.client.eyes;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The shipped motion score is read once, then sampled without allocating keyframes. */
public final class BodyMotionLibrary {
    public enum Group {
        IDLE, LOCOMOTION, COMBAT, USE, CONTACT;

        String key() { return name().toLowerCase(Locale.ROOT); }
    }

    public enum Bone {
        BODY, SPINE, HEAD, LEFT_ARM, RIGHT_ARM, LEFT_ELBOW, RIGHT_ELBOW, LEFT_LEG, RIGHT_LEG, LEFT_KNEE, RIGHT_KNEE,
        LEFT_GRIP, RIGHT_GRIP;

        Bone mirror() {
            return switch (this) {
                case LEFT_ARM -> RIGHT_ARM;
                case RIGHT_ARM -> LEFT_ARM;
                case LEFT_ELBOW -> RIGHT_ELBOW;
                case RIGHT_ELBOW -> LEFT_ELBOW;
                case LEFT_GRIP -> RIGHT_GRIP;
                case RIGHT_GRIP -> LEFT_GRIP;
                case LEFT_LEG -> RIGHT_LEG;
                case RIGHT_LEG -> LEFT_LEG;
                case LEFT_KNEE -> RIGHT_KNEE;
                case RIGHT_KNEE -> LEFT_KNEE;
                default -> this;
            };
        }
    }

    @FunctionalInterface
    interface PoseSink {
        void angle(Bone bone, float pitch, float yaw, float roll);
    }

    public static final class Clip {
        private final String id, english, russian;
        private final Group group;
        private final ResourceLocation item;
        private final int duration;
        private final boolean loop, floor;
        private final Track[] tracks;
        private final CombatTempo bodyTempo;

        private Clip(String id, String english, String russian, Group group, ResourceLocation item, int duration,
                     boolean loop, boolean floor, Track[] tracks) {
            this.id = id;
            this.english = english;
            this.russian = russian;
            this.group = group;
            this.item = item;
            this.duration = duration;
            this.loop = loop;
            this.floor = floor;
            this.tracks = tracks;
            this.bodyTempo = group == Group.COMBAT ? CombatTempo.from(tracks, duration) : null;
        }

        public String id() { return id; }
        public Group group() { return group; }
        public ResourceLocation item() { return item; }
        public int duration() { return duration; }
        public boolean loop() { return loop; }
        public boolean floor() { return floor; }

        public Component title(boolean russianLanguage) {
            return Component.translatableWithFallback("screen.mdkcosmetic.body.clip." + id.replace('/', '.'),
                    russianLanguage ? russian : english);
        }

        void pose(float time, boolean leftHanded, PoseSink sink) {
            float progress = loop ? time - (float) Math.floor(time) : Math.clamp(time, 0, 1);
            if (bodyTempo != null) progress = bodyTempo.authoredPhase(progress);
            for (var track : tracks) track.pose(progress, leftHanded, sink);
        }

        float angle(Bone bone, int axis, float time) {
            float progress = loop ? time - (float) Math.floor(time) : Math.clamp(time, 0, 1);
            for (var track : tracks) if (track.bone == bone) return track.angle(axis, progress);
            return 0;
        }
    }

    /** Gives a fast wind-up time to travel while retaining its authored contact and recovery poses. */
    private record CombatTempo(float start, float end, float bodyStart, float bodyEnd, float startSpeed, float endSpeed) {
        static CombatTempo from(Track[] tracks, int duration) {
            float start = 0, end = 0, travel = 0;
            float fastest = 45 * Mth.DEG_TO_RAD;
            for (var track : tracks) {
                if (track.bone != Bone.RIGHT_ARM && track.bone != Bone.LEFT_ARM) continue;
                for (int frame = 1; frame < track.key.length - 2; frame++) {
                    if (track.key[frame] > .5f) break;
                    for (int axis = 0; axis < 3; axis++) {
                        float movement = Math.abs(track.value[axis][frame + 1] - track.value[axis][frame]);
                        float speed = movement / (duration * (track.key[frame + 1] - track.key[frame]));
                        if (speed > fastest) {
                            fastest = speed;
                            start = track.key[frame];
                            end = track.key[frame + 1];
                            travel = movement;
                        }
                    }
                }
            }
            if (travel == 0) return null;
            float desiredSpan = Math.min(.39f, 1.38f * travel / (60 * Mth.DEG_TO_RAD * duration));
            float extra = desiredSpan - (end - start);
            if (extra <= 0) return null;
            float bodyStart = Math.max(.075f, start - extra * .70f);
            float bodyEnd = Math.min(.72f, end + extra * .30f);
            float upcoming = (end - start) / (bodyEnd - bodyStart);
            float leading = start / bodyStart;
            float recovery = (1 - end) / (1 - bodyEnd);
            return new CombatTempo(start, end, bodyStart, bodyEnd,
                    Track.tangent(leading, upcoming), Track.tangent(upcoming, recovery));
        }

        float authoredPhase(float phase) {
            if (phase < bodyStart) return interpolate(0, start, 0, startSpeed, phase / bodyStart, bodyStart);
            if (phase < bodyEnd) {
                float span = bodyEnd - bodyStart;
                return interpolate(start, end, startSpeed, endSpeed, (phase - bodyStart) / span, span);
            }
            float span = 1 - bodyEnd;
            return interpolate(end, 1, endSpeed, 0, (phase - bodyEnd) / span, span);
        }
    }

    private static float interpolate(float left, float right, float leftSpeed, float rightSpeed, float t, float duration) {
        float square = t * t;
        float cube = square * t;
        return (2 * cube - 3 * square + 1) * left + (cube - 2 * square + t) * duration * leftSpeed
                + (-2 * cube + 3 * square) * right + (cube - square) * duration * rightSpeed;
    }

    private record Track(Bone bone, float[] key, float[][] value, float[][] speed) {
        Track(Bone bone, JsonArray keyframes, boolean loop) {
            this(bone, new float[keyframes.size()], new float[3][keyframes.size()], new float[3][keyframes.size()]);
            if (key.length < 2) throw new IllegalArgumentException("Motion needs at least two keys");
            for (int frame = 0; frame < key.length; frame++) {
                var row = keyframes.get(frame).getAsJsonArray();
                key[frame] = row.get(0).getAsFloat();
                if (!Float.isFinite(key[frame]) || frame > 0 && key[frame] <= key[frame - 1])
                    throw new IllegalArgumentException("Unordered keys for " + bone);
                for (int axis = 0; axis < 3; axis++) {
                    float angle = row.get(axis + 1).getAsFloat();
                    if (!Float.isFinite(angle) || Math.abs(angle) > 180)
                        throw new IllegalArgumentException("Angle outside articulation range " + bone);
                    value[axis][frame] = angle * Mth.DEG_TO_RAD;
                }
            }
            int last = key.length - 1;
            if (key[0] != 0 || key[last] != 1) throw new IllegalArgumentException("Clip endpoints must be 0 and 1");
            for (int axis = 0; axis < 3; axis++) {
                if (loop && value[axis][0] != value[axis][last]) throw new IllegalArgumentException("Open loop " + bone);
                for (int i = 1; i < last; i++) speed[axis][i] = tangent(slope(axis, i - 1), slope(axis, i));
                if (loop) speed[axis][0] = speed[axis][last] = tangent(slope(axis, last - 1), slope(axis, 0));
            }
        }

        private float slope(int axis, int at) { return (value[axis][at + 1] - value[axis][at]) / (key[at + 1] - key[at]); }

        private static float tangent(float before, float after) {
            return before * after <= 0 ? 0 : 2 * before * after / (before + after);
        }

        private int segment(float progress) {
            int frame = 0;
            while (frame < key.length - 2 && progress > key[frame + 1]) frame++;
            return frame;
        }

        float angle(int axis, float progress) {
            int index = segment(progress);
            float duration = key[index + 1] - key[index];
            return curve(axis, index, (progress - key[index]) / duration, duration);
        }

        void pose(float progress, boolean mirror, PoseSink sink) {
            int index = segment(progress);
            float duration = key[index + 1] - key[index];
            float phase = (progress - key[index]) / duration;
            float side = mirror ? -1 : 1;
            sink.angle(mirror ? bone.mirror() : bone, curve(0, index, phase, duration),
                    curve(1, index, phase, duration) * side, curve(2, index, phase, duration) * side);
        }

        private float curve(int axis, int index, float t, float duration) {
            float left = value[axis][index], right = value[axis][index + 1];
            if (left == right) return left;
            return interpolate(left, right, speed[axis][index], speed[axis][index + 1], t, duration);
        }
    }

    private final Map<String, Clip> byId = new LinkedHashMap<>();
    private final Map<Group, List<Clip>> groups = new EnumMap<>(Group.class);
    private final Map<String, List<Clip>> weapons = new LinkedHashMap<>();
    private static final BodyMotionLibrary LIBRARY = new BodyMotionLibrary();

    private BodyMotionLibrary() {
        load("/assets/mdkcosmetic/animation/body_clips.json");
        load("/assets/mdkcosmetic/animation/dual_clips.json");
        groups.replaceAll((group, motions) -> List.copyOf(motions));
        weapons.replaceAll((family, motions) -> List.copyOf(motions));
    }

    private void load(String resource) {
        try (var input = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream(resource), resource),
                StandardCharsets.UTF_8)) {
            for (var record : JsonParser.parseReader(input).getAsJsonArray()) {
                var row = record.getAsJsonObject();
                String id = row.get("id").getAsString();
                String[] path = id.split("/", 3);
                var group = Group.valueOf(path[0].toUpperCase(Locale.ROOT));
                int ticks = row.get("ticks").getAsInt();
                if (ticks < 4 || ticks > 200) throw new IllegalArgumentException("Invalid length of " + id);
                boolean loop = row.get("loop").getAsBoolean();
                var tracks = row.getAsJsonObject("tracks").entrySet().stream().map(track ->
                        new Track(Bone.valueOf(track.getKey().toUpperCase(Locale.ROOT)), track.getValue().getAsJsonArray(), loop))
                        .toArray(Track[]::new);
                var item = row.has("item") ? ResourceLocation.parse(row.get("item").getAsString()) : null;
                var clip = new Clip(id, row.get("en").getAsString(), row.get("ru").getAsString(), group, item, ticks,
                        loop, row.get("floor").getAsBoolean(), tracks);
                if (byId.put(id, clip) != null) throw new IllegalArgumentException("Duplicate motion " + id);
                groups.computeIfAbsent(group, unused -> new ArrayList<>()).add(clip);
                if (group == Group.COMBAT) weapons.computeIfAbsent(path[1], unused -> new ArrayList<>()).add(clip);
            }
        } catch (Exception error) {
            throw new IllegalStateException("Cannot read the MDK player motion score", error);
        }
    }

    static Clip get(Group group, String path) {
        String id = group.key() + '/' + path;
        return Objects.requireNonNull(LIBRARY.byId.get(id), id);
    }

    public static List<Clip> group(Group group) { return LIBRARY.groups.getOrDefault(group, List.of()); }
    public static Map<String, Clip> all() { return Collections.unmodifiableMap(LIBRARY.byId); }
    static List<Clip> weapon(String family) { return LIBRARY.weapons.getOrDefault(family, List.of()); }
}
