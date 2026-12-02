package com.mdk.cosmetic.progression;



import net.minecraft.core.BlockPos;

import net.minecraft.core.Direction;

import net.minecraft.core.registries.BuiltInRegistries;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.resources.Identifier;

import net.minecraft.util.RandomSource;

import net.minecraft.world.level.ChunkPos;

import net.minecraft.world.level.StructureManager;

import net.minecraft.world.level.WorldGenLevel;

import net.minecraft.world.level.block.Block;

import net.minecraft.world.level.block.Blocks;

import net.minecraft.world.level.block.state.BlockState;

import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import net.minecraft.world.level.chunk.ChunkGenerator;

import net.minecraft.world.level.levelgen.structure.BoundingBox;

import net.minecraft.world.level.levelgen.structure.StructurePiece;

import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;



final class VoidIslandPiece extends StructurePiece {

    private static final int RX = 24, RZ = 19;

    private final BlockPos center;

    private final long seed;

    private final boolean market;



    VoidIslandPiece(BlockPos center, long seed) {

        super(VoidIslands.PIECE.get(), 0, new BoundingBox(center.getX() - RX, center.getY() - 20, center.getZ() - RZ,

                center.getX() + RX, center.getY() + 14, center.getZ() + RZ));

        this.center = center.immutable();

        this.seed = seed;

        this.market = true;

    }



    VoidIslandPiece(CompoundTag tag) {

        super(VoidIslands.PIECE.get(), tag);

        center = BlockPos.of(tag.getLongOr("Center",0L));

        seed = tag.getLongOr("Seed",0L);

        market = tag.getBooleanOr("Market",false);

    }



    BlockPos center() {

        return center;

    }



    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {

        tag.putLong("Center", center.asLong());

        tag.putLong("Seed", seed);

        tag.putBoolean("Market", market);

    }



    @Override public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,

                                      RandomSource random, BoundingBox chunk, ChunkPos chunkPos, BlockPos pivot) {

        var movable = new BlockPos.MutableBlockPos();

        var ore = block("void_opal_ore");

        var plant = block("ghost_orchid_flower");

        for (int x = Math.max(chunk.minX(), boundingBox.minX()); x <= Math.min(chunk.maxX(), boundingBox.maxX()); x++) {

            for (int z = Math.max(chunk.minZ(), boundingBox.minZ()); z <= Math.min(chunk.maxZ(), boundingBox.maxZ()); z++) {

                int dx = x - center.getX(), dz = z - center.getZ();

                double radius = (double) (dx * dx) / (RX * RX) + (double) (dz * dz) / (RZ * RZ);

                long pattern = mix(seed + 6323L * dx + 25251L * dz);

                double uneven = ((pattern & 15) - 7) * .011;

                if (radius > 1 + uneven || market && dz >= 16 && Math.abs(dx) < 4) {

                    if (market && dz >= 14 && dz <= 19 && Math.abs(dx) <= 2)

                        VoidTradingPost.pier(level, movable, x, center.getY(), z, dx, dz);

                    continue;

                }

                int depth = Math.max(2, (int) (18 * Math.max(0, 1 - radius)) + (int) ((pattern >>> 4) & 1));

                int crest = market && radius < .77 ? 0 : crest(dx, dz, pattern);

                for (int y = -depth; y < crest; y++) {

                    boolean exposedOre = ore != Blocks.AIR && y > -depth + 2 && y < crest - 2

                            && ((pattern >>> 10) + 19L * y & 127) < 3;

                    var material = exposedOre ? ore : market ? VoidTradingPost.stratum(dx, y, dz, depth, crest, pattern) : y < -7 && ((pattern + y) & 7) < 3 ? Blocks.BASALT

                            : y < -3 && ((pattern + y) & 7) < 2 ? Blocks.CRYING_OBSIDIAN : Blocks.END_STONE;

                    place(level, movable, x, y, z, material.defaultBlockState());

                }

                var surface = market ? VoidTradingPost.paving(dx, dz, radius, pattern) : surface(dx, dz, pattern);

                place(level, movable, x, crest, z, surface.defaultBlockState());

                if (market) {

                    VoidTradingPost.buildColumn(level, movable, x, center.getY(), z, dx, dz);

                    if (plant != Blocks.AIR && surface == Blocks.GRASS_BLOCK)

                        place(level, movable, x, crest + 1, z, plant.defaultBlockState());

                } else decorate(level, movable, x, z, dx, dz, crest, radius, pattern, plant, surface);

            }

        }

    }



    private int crest(int x, int z, long pattern) {

        if (Math.abs(x) <= 3 || Math.abs(z) <= 3 || Math.abs(x) < 9 && Math.abs(z) < 9) return 0;

        return (int) (((pattern >>> 7) & 3) / 2);

    }



    private static Block surface(int x, int z, long pattern) {

        int ring = x * x + z * z;

        if (ring <= 25) return (x + z & 1) == 0 ? Blocks.PURPUR_BLOCK : Blocks.SMOOTH_QUARTZ;

        if (Math.abs(x) == 6 && Math.abs(z) <= 6 || Math.abs(z) == 6 && Math.abs(x) <= 6) return Blocks.PURPUR_PILLAR;

        if (Math.abs(x) <= 1 || Math.abs(z) <= 1) return (pattern & 3) == 0 ? Blocks.CUT_COPPER.weathering().unaffected() : Blocks.END_STONE_BRICKS;

        if ((pattern & 31) < 5) return Blocks.END_STONE_BRICKS;

        return (pattern & 31) == 6 ? Blocks.GRASS_BLOCK : Blocks.END_STONE;

    }



    private void decorate(WorldGenLevel level, BlockPos.MutableBlockPos movable, int x, int z, int dx, int dz,

                          int crest, double radius, long pattern, Block plant, Block surface) {

        int ax = Math.abs(dx), az = Math.abs(dz);

        if (ax == 6 && az == 6) {

            for (int y = 1; y <= 7; y++)

                place(level, movable, x, y, z, (y == 4 ? Blocks.AMETHYST_BLOCK : Blocks.PURPUR_PILLAR).defaultBlockState());

            place(level, movable, x, 8, z, Blocks.END_ROD.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));

        } else if ((ax == 6 && az < 6 || az == 6 && ax < 6) && (ax + az) > 7) {

            place(level, movable, x, 7, z, Blocks.PURPUR_BLOCK.defaultBlockState());

        } else if ((ax == 12 && az == 2 || az == 12 && ax == 2)) {

            place(level, movable, x, 1, z, Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState());

            place(level, movable, x, 2, z, Blocks.SOUL_LANTERN.defaultBlockState());

        } else if (plant != Blocks.AIR && surface == Blocks.GRASS_BLOCK) {

            place(level, movable, x, crest + 1, z, plant.defaultBlockState());

        } else if (radius > .45 && ax > 3 && az > 3 && (pattern & 63) == 7) {

            place(level, movable, x, crest + 1, z, Blocks.AMETHYST_BLOCK.defaultBlockState());

            place(level, movable, x, crest + 2, z, Blocks.AMETHYST_CLUSTER.defaultBlockState()

                    .setValue(BlockStateProperties.FACING, Direction.UP));

        }

    }



    private void place(WorldGenLevel level, BlockPos.MutableBlockPos movable, int x, int dy, int z, BlockState state) {

        level.setBlock(movable.set(x, center.getY() + dy, z), state, Block.UPDATE_CLIENTS);

    }



    private static Block block(String id) {

        return BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("mdkcosmetic", id));

    }



    private static long mix(long value) {

        value = (value ^ value >>> 33) * 0xff51afd7ed558ccdl;

        return value ^ value >>> 33;

    }

}

