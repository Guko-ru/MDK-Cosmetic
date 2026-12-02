package com.mdk.cosmetic;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Precomputes the four rotations of each generated, block-local collision mesh. */
final class CollectorAssemblyShapes {
    private static final Direction[] FACINGS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private CollectorAssemblyShapes() {}

    static Map<String, Map<Integer, Map<Direction, VoxelShape>>> load(String resource) {
        var result = new HashMap<String, Map<Integer, Map<Direction, VoxelShape>>>();
        var stream = Objects.requireNonNull(CollectorAssemblyShapes.class.getResourceAsStream(resource), resource);
        try (var input = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var root = JsonParser.parseReader(input).getAsJsonObject();
            for (var entry : root.entrySet()) {
                var positions = new HashMap<Integer, Map<Direction, VoxelShape>>();
                for (var cell : entry.getValue().getAsJsonObject().entrySet()) {
                    var directions = new EnumMap<Direction, VoxelShape>(Direction.class);
                    for (var facing : FACINGS) {
                        var shape = Shapes.empty();
                        for (var element : cell.getValue().getAsJsonArray()) {
                            var row = element.getAsJsonArray();
                            shape = Shapes.or(shape, rotatedBox(facing, row.get(0).getAsDouble(),
                                    row.get(1).getAsDouble(), row.get(2).getAsDouble(), row.get(3).getAsDouble(),
                                    row.get(4).getAsDouble(), row.get(5).getAsDouble()));
                        }
                        directions.put(facing, shape.optimize());
                    }
                    positions.put(Integer.parseInt(cell.getKey()), Map.copyOf(directions));
                }
                result.put(entry.getKey(), Map.copyOf(positions));
            }
        } catch (IOException error) {
            throw new IllegalStateException("Cannot load assembly collision shapes: " + resource, error);
        }
        return Map.copyOf(result);
    }

    static VoxelShape rotatedBox(Direction facing, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (facing) {
            case EAST -> Block.box(16-z1, y0, x0, 16-z0, y1, x1);
            case SOUTH -> Block.box(16-x1, y0, 16-z1, 16-x0, y1, 16-z0);
            case WEST -> Block.box(z0, y0, 16-x1, z1, y1, 16-x0);
            default -> Block.box(x0, y0, z0, x1, y1, z1);
        };
    }
}
