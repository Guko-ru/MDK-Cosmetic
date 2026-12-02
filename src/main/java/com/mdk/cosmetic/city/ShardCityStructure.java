package com.mdk.cosmetic.city;



import com.mojang.serialization.MapCodec;

import java.util.Arrays;

import java.util.Optional;

import java.util.OptionalInt;

import net.minecraft.core.BlockPos;

import net.minecraft.core.QuartPos;

import net.minecraft.core.registries.Registries;

import net.minecraft.resources.Identifier;

import net.minecraft.tags.TagKey;

import net.minecraft.world.level.ChunkPos;

import net.minecraft.world.level.levelgen.Heightmap;

import net.minecraft.world.level.levelgen.structure.Structure;

import net.minecraft.world.level.levelgen.structure.StructureType;

import net.minecraft.world.level.levelgen.structure.StructureSet;

import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;



public final class ShardCityStructure extends Structure {

    public static final MapCodec<ShardCityStructure> CODEC = simpleCodec(ShardCityStructure::new);



    private static final int FOOTPRINT = ShardCityBlueprints.RADIUS + ShardCityPiece.APRON;

    private static final int SETBACK_CHUNKS = 13;

    private static final TagKey<StructureSet> SURFACE_NEIGHBORS = TagKey.create(Registries.STRUCTURE_SET,

            Identifier.fromNamespaceAndPath("mdkcosmetic", "shard_city_avoid"));

    private static final int PROBES = 5;

    private static final int STEP = 2 * FOOTPRINT / (PROBES - 1);

    private static final int MIDPOINT = PROBES / 2;

    private static final int[] PROBE_ORDER = {MIDPOINT, 0, PROBES - 1, 1, PROBES - 2};

    private static final int[] EDGE_OFFSETS = {-FOOTPRINT, 0, FOOTPRINT};



    public ShardCityStructure(StructureSettings settings) { super(settings); }



    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {

        int x = context.chunkPos().getMinBlockX() + 8;

        int z = context.chunkPos().getMinBlockZ() + 8;

        int seaLevel = context.chunkGenerator().getSeaLevel();



        // Biome sampling avoids creating a NoiseChunk for most rejected /locate candidates.

        if (!hasGrassySurroundings(context, x, z, seaLevel + 16) || nearSurfaceTown(context, seaLevel + 16)) return Optional.empty();

        int centralHeight = height(context, x, z);

        if (centralHeight <= seaLevel || centralHeight > 148 || !grassyBiome(context, x, centralHeight, z)) return Optional.empty();



        OptionalInt grade = terrainGrade(context, x, z, centralHeight, seaLevel);

        if (grade.isEmpty()) return Optional.empty();

        var center = new BlockPos(x, grade.getAsInt(), z);

        return Optional.of(new GenerationStub(center, builder -> builder.addPiece(

                ShardCityPiece.forNewCity(center, context.seed()))));

    }



    /** Reserve space against likely village starts without loading chunks or invoking another structure generator. */

    private static boolean nearSurfaceTown(GenerationContext context, int y) {

        var registry = context.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);

        ChunkPos site = context.chunkPos();

        for (var entry : registry.getTagOrEmpty(SURFACE_NEIGHBORS)) {

            var set = entry.value();

            if (!(set.placement() instanceof RandomSpreadStructurePlacement placement)) continue;

            int spacing = placement.spacing();

            int minX = Math.floorDiv(site.x() - SETBACK_CHUNKS, spacing);

            int maxX = Math.floorDiv(site.x() + SETBACK_CHUNKS, spacing);

            int minZ = Math.floorDiv(site.z() - SETBACK_CHUNKS, spacing);

            int maxZ = Math.floorDiv(site.z() + SETBACK_CHUNKS, spacing);

            for (int gridX = minX; gridX <= maxX; gridX++) {

                for (int gridZ = minZ; gridZ <= maxZ; gridZ++) {

                    var other = placement.getPotentialStructureChunk(context.seed(), gridX * spacing, gridZ * spacing);

                    if (Math.abs(other.x() - site.x()) > SETBACK_CHUNKS || Math.abs(other.z() - site.z()) > SETBACK_CHUNKS) continue;

                    int qx = QuartPos.fromBlock(other.getMiddleBlockX());

                    int qz = QuartPos.fromBlock(other.getMiddleBlockZ());

                    var biome = context.biomeSource().getNoiseBiome(qx, QuartPos.fromBlock(y), qz, context.randomState().sampler());

                    if (set.structures().stream().anyMatch(choice -> choice.structure().value().biomes().contains(biome))) return true;

                }

            }

        }

        return false;

    }



    private static boolean hasGrassySurroundings(GenerationContext context, int x, int z, int sampleY) {

        if (!grassyBiome(context, x, sampleY, z)) return false;

        int unsuitable = 0;

        for (int dx : EDGE_OFFSETS) {

            for (int dz : EDGE_OFFSETS) {

                if ((dx != 0 || dz != 0) && !grassyBiome(context, x + dx, sampleY, z + dz) && ++unsuitable > 3) {

                    return false;

                }

            }

        }

        return true;

    }



    private static OptionalInt terrainGrade(GenerationContext context, int x, int z, int center, int seaLevel) {

        int[] heights = new int[PROBES * PROBES];

        int low = center;

        int high = center;

        int lowPoints = 0;



        // Check the center and footprint edges first. A full height query samples the complete vanilla noise column.

        for (int row : PROBE_ORDER) {

            for (int col : PROBE_ORDER) {

                int sx = x - FOOTPRINT + STEP * col;

                int sz = z - FOOTPRINT + STEP * row;

                int sample = row == MIDPOINT && col == MIDPOINT ? center : height(context, sx, sz);

                if (sample < seaLevel - 5 || Math.abs(sample - center) > 17) return OptionalInt.empty();

                if (sample <= seaLevel && ++lowPoints > 9) return OptionalInt.empty();

                heights[row * PROBES + col] = sample;

                low = Math.min(low, sample);

                high = Math.max(high, sample);

                if (high - low > 22) return OptionalInt.empty();

            }

        }



        for (int row = 0; row < PROBES; row++) {

            for (int col = 0; col < PROBES; col++) {

                int i = row * PROBES + col;

                if (row > 0 && Math.abs(heights[i] - heights[i - PROBES]) > 13

                        || col > 0 && Math.abs(heights[i] - heights[i - 1]) > 13) {

                    return OptionalInt.empty();

                }

            }

        }



        Arrays.sort(heights);

        int grade = heights[heights.length / 2];

        if (grade < seaLevel + 2 || grade - low > 12 || high - grade > 12) return OptionalInt.empty();



        // Sample between the first probes only after the site's overall slope passes.

        for (int row = 0; row < PROBES - 1; row++) {

            for (int col = 0; col < PROBES - 1; col++) {

                int sx = x - FOOTPRINT + STEP / 2 + STEP * col;

                int sz = z - FOOTPRINT + STEP / 2 + STEP * row;

                int sample = height(context, sx, sz);

                if (Math.abs(sample - grade) > 13 || sample <= seaLevel && ++lowPoints > 14) return OptionalInt.empty();

            }

        }

        return OptionalInt.of(grade);

    }



    private static boolean grassyBiome(GenerationContext context, int x, int y, int z) {

        var biome = context.chunkGenerator().getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y),

                QuartPos.fromBlock(z), context.randomState().sampler());

        return context.validBiome().test(biome);

    }



    private static int height(GenerationContext context, int x, int z) {

        return context.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG,

                context.heightAccessor(), context.randomState());

    }



    @Override public StructureType<?> type() { return CityRegistry.STRUCTURE.get(); }

}

