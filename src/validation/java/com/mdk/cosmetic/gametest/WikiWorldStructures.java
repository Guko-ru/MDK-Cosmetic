package com.mdk.cosmetic.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mdk.cosmetic.CollectorOriginPiece;
import com.mdk.cosmetic.city.ShardCityPiece;
import com.mdk.cosmetic.endcity.EndCityRegistry;
import com.mdk.cosmetic.progression.NetherLabyrinthWorldgen;
import com.mdk.cosmetic.progression.VoidIslands;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

/** Runs the real worldgen pieces against a private flat block buffer and exports their visible surfaces. */
final class WikiWorldStructures {
    private static final int WORLD_MIN = -64;
    private static final int WORLD_MAX = 320;
    private static final int GROUND = 82;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    private WikiWorldStructures() {}

    static JsonArray capture(ServerLevel serverLevel) {
        var output = new JsonArray();
        var cityCenter = new BlockPos(0, GROUND + 1, 0);
        output.add(sample("shard_city", ShardCityPiece.forNewCity(cityCenter, 34923L), cityCenter, 2, GROUND - 3));
        var originCenter = new BlockPos(0, GROUND, 0);
        output.add(sample("collector_origin", new CollectorOriginPiece(0, 0, GROUND, WORLD_MIN, 34923L), originCenter, 5, WORLD_MIN + 4));
        var expedition = new BlockPos(0, 96, 0);
        output.add(sample("nether_labyrinth", NetherLabyrinthWorldgen.pieceForAdmin(expedition, 34923L),
                expedition, 3, 91, false));
        output.add(sample("archon_city", EndCityRegistry.pieceForAdmin(expedition), expedition, 3, 80, false, serverLevel));
        output.add(sample("void_island", VoidIslands.preview(expedition, 34923L), expedition, 1, 76, false));
        output.add(sample("void_arena", new com.mdk.cosmetic.progression.ArenaPiece(expedition), expedition, 2, expedition.getY()-26, false, serverLevel));
        return output;
    }

    private static JsonObject sample(String id, StructurePiece piece, BlockPos center, int scale, int base) {
        return sample(id, piece, center, scale, base, true);
    }

    private static JsonObject sample(String id, StructurePiece piece, BlockPos center, int scale, int base, boolean terrain) {
        return sample(id, piece, center, scale, base, terrain, null);
    }

    private static JsonObject sample(String id, StructurePiece piece, BlockPos center, int scale, int base,
                                     boolean terrain, ServerLevel templateLevel) {
        var scene = new FlatScene(terrain, templateLevel);
        var bounds = piece.getBoundingBox();
        var random = RandomSource.create(34923L);
        for (int cx = bounds.minX() >> 4; cx <= bounds.maxX() >> 4; cx++) {
            for (int cz = bounds.minZ() >> 4; cz <= bounds.maxZ() >> 4; cz++) {
                var chunk = new ChunkPos(cx, cz);
                var clamped = new BoundingBox(chunk.getMinBlockX(), WORLD_MIN, chunk.getMinBlockZ(),
                        chunk.getMaxBlockX(), WORLD_MAX - 1, chunk.getMaxBlockZ());
                piece.postProcess(scene.level, templateLevel == null ? null : templateLevel.structureManager(),
                        null, random, clamped, chunk, center);
            }
        }

        var palette = new LinkedHashMap<String, Integer>();
        var blocks = new JsonArray();
        // Keep the sampled outer surface. Long neighboring faces and samples below the
        // world slice have a single base, so the overview stays quick to orbit.
        for (int z = bounds.minZ(); z <= bounds.maxZ(); z += scale) {
            int depth = Math.min(scale, bounds.maxZ() + 1 - z);
            for (int x = bounds.minX(); x <= bounds.maxX(); x += scale) {
                int width = Math.min(scale, bounds.maxX() + 1 - x);
                int atX = x + width / 2;
                int atZ = z + depth / 2;
                int top = bounds.maxY();
                while (top > WORLD_MIN && scene.block(atX, top, atZ).isAir()) top--;
                BlockState surface = scene.block(atX, top, atZ);
                int bottom = Math.min(base, top);
                List<int[]> runs = new ArrayList<>();
                // Exposed sample tops retain their material, while short gaps such as
                // gates still remain open instead of turning into solid terrain.
                int start = bottom;
                boolean solid = !scene.block(atX, start, atZ).isAir();
                for (int y = bottom + 1; y <= top + 1; y++) {
                    boolean next = y <= top && !scene.block(atX, y, atZ).isAir();
                    if (next == solid) continue;
                    if (solid) runs.add(new int[]{start, y});
                    start = y;
                    solid = next;
                }
                for (int[] run : runs) {
                    BlockState material = run[1] == top + 1 ? surface : scene.block(atX, run[1] - 1, atZ);
                    var key = BuiltInRegistries.BLOCK.getKey(material.getBlock()).toString();
                    var row = new JsonArray();
                    row.add(x);
                    row.add(run[0] - GROUND);
                    row.add(z);
                    row.add(width);
                    row.add(run[1] - run[0]);
                    row.add(depth);
                    row.add(palette.computeIfAbsent(key, missing -> palette.size()));
                    blocks.add(row);
                }
            }
        }
        var result = new JsonObject();
        result.addProperty("id", id);
        result.addProperty("scale", scale);
        var materials = new JsonArray();
        palette.keySet().forEach(materials::add);
        result.add("palette", materials);
        result.add("boxes", blocks);
        return result;
    }

    private static final class FlatScene {
        final boolean terrain;
        final ServerLevel templateLevel;
        final Long2ObjectOpenHashMap<BlockState> changes = new Long2ObjectOpenHashMap<>();
        final WorldGenLevel level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                new Class<?>[]{WorldGenLevel.class}, this::invoke);

        FlatScene(boolean terrain, ServerLevel templateLevel) {
            this.terrain = terrain;
            this.templateLevel = templateLevel;
        }

        private BlockState ground(int y) {
            if (!terrain) return AIR;
            if (y > GROUND) return AIR;
            if (y == GROUND) return GRASS;
            if (y >= GROUND - 3) return DIRT;
            return STONE;
        }

        BlockState block(int x, int y, int z) {
            return changes.getOrDefault(BlockPos.asLong(x, y, z), ground(y));
        }

        private Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) throws Throwable {
            return switch (method.getName()) {
                case "setBlock" -> {
                    var at = (BlockPos) args[0];
                    var state = (BlockState) args[1];
                    if (state == ground(at.getY())) changes.remove(at.asLong());
                    else changes.put(at.asLong(), state);
                    yield true;
                }
                case "getBlockState" -> {
                    var at = (BlockPos) args[0];
                    yield block(at.getX(), at.getY(), at.getZ());
                }
                case "getFluidState" -> {
                    var at = (BlockPos) args[0];
                    yield block(at.getX(), at.getY(), at.getZ()).getFluidState();
                }
                case "getBlockEntity" -> null;
                case "addFreshEntity" -> true;
                case "addFreshEntityWithPassengers" -> null;
                case "getLevel" -> templateLevel;
                case "registryAccess" -> templateLevel.registryAccess();
                case "blockUpdated" -> null;
                case "getMinBuildHeight" -> WORLD_MIN;
                case "getMaxBuildHeight" -> WORLD_MAX;
                case "getHeight" -> args != null && args.length > 0 ? GROUND + 1 : WORLD_MAX - WORLD_MIN;
                default -> {
                    if (method.isDefault()) yield InvocationHandler.invokeDefault(proxy, method, args);
                    throw new UnsupportedOperationException("Unexpected worldgen preview method: " + method);
                }
            };
        }
    }
}
