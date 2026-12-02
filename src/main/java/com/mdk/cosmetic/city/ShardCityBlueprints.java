package com.mdk.cosmetic.city;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;




/** Immutable block columns shared by all newly generated Shard Cities. */

final class ShardCityBlueprints {

    static final int RADIUS = 112;

    private static final int X_OFFSET = 104;

    private static final int Z_OFFSET = 98;

    private static final String ASSETS = "/assets/mdkcosmetic/city/shard_blueprints/";

    private static final int WIDTH = 213;

    private static final int LENGTH = 196;



    private final Layers[] blocks = new Layers[WIDTH * LENGTH];

    private final boolean[] road = new boolean[WIDTH * LENGTH];

    private final List<BlockPos> entrances = new ArrayList<>(100);

    private final List<BlockPos> approaches = new ArrayList<>();

    private final List<BlockPos> patrol = new ArrayList<>();



    private static final class Holder {

        static final ShardCityBlueprints PLAN = load();

    }



    static ShardCityBlueprints get() { return Holder.PLAN; }



    private static ShardCityBlueprints load() {

        try (var input = new InputStreamReader(open("city-plan.json"), StandardCharsets.UTF_8)) {

            var json = JsonParser.parseReader(input).getAsJsonObject();

            if (field(json, "width") != WIDTH || field(json, "length") != LENGTH) {

                throw new IOException("Unexpected Shard City blueprint dimensions");

            }

            var plan = new ShardCityBlueprints();

            for (var element : json.getAsJsonArray("roads")) plan.addRoad(element.getAsJsonObject());

            for (var element : json.getAsJsonArray("lots")) plan.addHouse(element.getAsJsonObject());

            if (plan.entrances.size() != 100) throw new IOException("Expected 100 Shard City house plots");

            plan.addLeg(4 - X_OFFSET, plan.patrol.getLast().getZ());

            var first = plan.patrol.getFirst();

            plan.addLeg(first.getX(), first.getZ());

            return plan;

        } catch (IOException ex) {

            throw new IllegalStateException("Could not load the bundled Shard City blueprints", ex);

        }

    }



    boolean road(int dx, int dz) {

        int x = dx + X_OFFSET;

        int z = dz + Z_OFFSET;

        return within(x, z) ? road[x * LENGTH + z] : dx >= -4 && dx < 4;

    }



    Layers column(int dx, int dz) {

        int x = dx + X_OFFSET;

        int z = dz + Z_OFFSET;

        return within(x, z) ? blocks[x * LENGTH + z] : null;

    }



    List<BlockPos> entrances(BlockPos center) { return entrances.stream().map(center::offset).toList(); }

    List<BlockPos> approaches() { return approaches; }

    List<BlockPos> patrol(BlockPos center) { return patrol.stream().map(center::offset).toList(); }



    private void addRoad(JsonObject entry) {

        int x0 = field(entry, "x");

        int z0 = field(entry, "z");

        int width = field(entry, "width");

        int depth = field(entry, "length");

        for (int x = x0; x < x0 + width; x++) {

            for (int z = z0; z < z0 + depth; z++) {

                if (!within(x, z)) throw new IllegalArgumentException("Shard City road extends outside its plan");

                road[x * LENGTH + z] = true;

            }

        }

        if ("x".equals(entry.get("axis").getAsString())) {

            int z = z0 + depth / 2 - Z_OFFSET;

            int left = 4 - X_OFFSET;

            int right = WIDTH - X_OFFSET - 4;

            int from = patrol.isEmpty() ? left : patrol.getLast().getX();

            addLeg(from, z);

            addLeg(from == left ? right : left, z);

        }

    }



    private void addLeg(int x, int z) {

        if (!patrol.isEmpty()) {

            var from = patrol.getLast();

            int dx = x - from.getX();

            int dz = z - from.getZ();

            int segments = (Math.max(Math.abs(dx), Math.abs(dz)) + 15) / 16;

            for (int i = 1; i < segments; i++) {

                patrol.add(from.offset(dx * i / segments, 0, dz * i / segments));

            }

            if (segments == 0) return;

        }

        patrol.add(new BlockPos(x, 0, z));

    }



    private void addHouse(JsonObject entry) throws IOException {

        String id = entry.get("id").getAsString();

        var origin = entry.getAsJsonArray("origin");

        var door = entry.getAsJsonArray("door");

        var rotation = field(entry, "rotation") == 180 ? Rotation.CLOCKWISE_180 : Rotation.NONE;

        int sign = rotation == Rotation.NONE ? 1 : -1;

        var nbt = NbtIo.readCompressed(open(id + ".nbt"), NbtAccounter.create(2L * 1024 * 1024));

        var sourcePalette = nbt.getListOrEmpty("palette");

        var palette = new BlockState[sourcePalette.size()];

        for (int i = 0; i < palette.length; i++) {

            palette[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, sourcePalette.getCompoundOrEmpty(i)).rotate(rotation);

            if (palette[i].isAir()) throw new IOException("Invalid block palette in " + id);

        }

        var size = nbt.getListOrEmpty("size");

        var source = nbt.getListOrEmpty("blocks");

        for (int i = 0; i < source.size(); i++) {

            var entryBlock = source.getCompoundOrEmpty(i);

            var pos = entryBlock.getListOrEmpty("pos");

            int x = number(origin, 0) + sign * pos.getIntOr(0, 0);

            int y = pos.getIntOr(1, 0);

            int z = number(origin, 2) + sign * pos.getIntOr(2, 0);

            if (!within(x, z) || road[x * LENGTH + z]) throw new IOException("House intersects a street: " + id);

            int index = x * LENGTH + z;

            if (blocks[index] == null) blocks[index] = new Layers(new BlockState[size.getIntOr(1, 0)]);

            var states = blocks[index].states();

            if (states[y] != null) throw new IOException("Overlapping Shard City houses at " + id);

            states[y] = palette[entryBlock.getIntOr("state", 0)];

        }

        entrances.add(new BlockPos(number(door, 0) - X_OFFSET, number(door, 1) - 1, number(door, 2) - Z_OFFSET));

        for (var cell : entry.getAsJsonArray("approach")) {

            var pos = cell.getAsJsonArray();

            approaches.add(new BlockPos(number(pos, 0) - X_OFFSET, number(pos, 1) - 1, number(pos, 2) - Z_OFFSET));

        }

    }



    record Layers(BlockState[] states) {}



    private static boolean within(int x, int z) { return x >= 0 && x < WIDTH && z >= 0 && z < LENGTH; }

    private static int field(JsonObject json, String key) { return json.get(key).getAsInt(); }

    private static int number(JsonArray json, int index) { return json.get(index).getAsInt(); }



    private static InputStream open(String name) throws IOException {

        var resource = ShardCityBlueprints.class.getResourceAsStream(ASSETS + name);

        if (resource == null) throw new IOException("Missing blueprint " + name);

        return resource;

    }

}

