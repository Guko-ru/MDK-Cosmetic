package com.mdk.cosmetic.city;



import net.minecraft.core.BlockPos;

import net.minecraft.core.Direction;

import net.minecraft.core.registries.Registries;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.resources.ResourceKey;

import net.minecraft.resources.Identifier;

import net.minecraft.util.RandomSource;

import net.minecraft.world.level.ChunkPos;

import net.minecraft.world.level.StructureManager;

import net.minecraft.world.level.WorldGenLevel;

import net.minecraft.world.level.block.Blocks;

import net.minecraft.world.level.block.DoorBlock;

import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

import net.minecraft.world.level.block.state.BlockState;

import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import net.minecraft.world.level.chunk.ChunkGenerator;

import net.minecraft.world.level.levelgen.Heightmap;

import net.minecraft.world.level.levelgen.structure.BoundingBox;

import net.minecraft.world.level.levelgen.structure.StructurePiece;

import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import net.minecraft.world.level.storage.loot.LootTable;



/** Chunk-clipped city. Ten by ten plots with a pair of central avenues and a fortified entrance. */

final class LegacyShardCityPiece extends StructurePiece {

    private static final int RADIUS = 77;

    private static final int PLOT_SPACING = 14;

    private static final int FIRST_PLOT = -63;

    private static final ResourceKey<LootTable> HOUSE_LOOT = ResourceKey.create(Registries.LOOT_TABLE,

            Identifier.fromNamespaceAndPath("mdkcosmetic", "chests/shard_city_house"));

    private final BlockPos center;

    private final long seed;



    LegacyShardCityPiece(BlockPos center, long seed) {

        super(CityRegistry.PIECE.get(), 0, new BoundingBox(center.getX() - RADIUS, center.getY() - 24, center.getZ() - RADIUS,

                center.getX() + RADIUS, center.getY() + 35, center.getZ() + RADIUS));

        this.center = center.immutable();

        this.seed = seed;

    }



    LegacyShardCityPiece(CompoundTag tag) {

        super(CityRegistry.PIECE.get(), tag);

        center = BlockPos.of(tag.getLongOr("Center",0L));

        seed = tag.getLongOr("CitySeed",0L);

    }



    public BlockPos center() { return center; }

    public static int plotCenter(int i) { return FIRST_PLOT + i * PLOT_SPACING; }



    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {

        tag.putLong("Center", center.asLong());

        tag.putLong("CitySeed", seed);

    }



    @Override public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,

            RandomSource random, BoundingBox chunk, ChunkPos chunkPos, BlockPos pivot) {

        int ground = center.getY();

        var surfaceHeight = level instanceof net.minecraft.server.level.ServerLevel

                ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG;

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int x = Math.max(chunk.minX(), center.getX() - RADIUS); x <= Math.min(chunk.maxX(), center.getX() + RADIUS); x++) {

            for (int z = Math.max(chunk.minZ(), center.getZ() - RADIUS); z <= Math.min(chunk.maxZ(), center.getZ() + RADIUS); z++) {

                int dx = x - center.getX(), dz = z - center.getZ();

                int surface = level.getHeight(surfaceHeight, x, z);

                for (int y = ground - 1; y >= ground - 23; y--) {

                    if (y < ground - 2 && level.getBlockState(pos.set(x, y, z)).isSolidRender()) break;

                    BlockState material = y == ground - 1 ? paving(dx, dz) : Blocks.STONE_BRICKS.defaultBlockState();

                    set(level, pos, x, y, z, material);

                }

                for (int y = ground; y < Math.min(ground + 35, Math.max(ground + 13, surface)); y++) {

                    if (!level.getBlockState(pos.set(x, y, z)).isAir()) set(level, pos, x, y, z, Blocks.AIR.defaultBlockState());

                }



                if (Math.abs(dx) >= RADIUS - 1 || Math.abs(dz) >= RADIUS - 1) {

                    buildWall(level, pos, x, z, dx, dz, ground);

                    continue;

                }



                int col = Math.floorDiv(dx - FIRST_PLOT + 7, PLOT_SPACING);

                int row = Math.floorDiv(dz - FIRST_PLOT + 7, PLOT_SPACING);

                if (col < 0 || col >= 10 || row < 0 || row >= 10) continue;

                int u = dx - plotCenter(col);

                int v = dz - plotCenter(row);

                int style = randomFor(col, row).nextInt(8);

                if (Math.abs(u) > 5 || Math.abs(v) > 5) continue;

                buildHouse(level, pos, x, z, ground, u, v, style, randomFor(col, row));

            }

        }

    }



    private BlockState paving(int x, int z) {

        if (Math.abs(x) <= 1 || Math.abs(z) <= 1) return Blocks.POLISHED_DEEPSLATE.defaultBlockState();

        return ((x * 11 + z * 19) & 7) == 0 ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();

    }



    private RandomSource randomFor(int col, int row) {

        return RandomSource.create(seed ^ center.asLong() ^ (col * 341873128712L + row * 132897987541L));

    }



    private void buildWall(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int dx, int dz, int ground) {

        if (dz <= -RADIUS + 1 && Math.abs(dx) <= 4) {

            int height = Math.abs(dx) <= 2 ? 8 : 6;

            for (int y = height; y < 10; y++) set(level, pos, x, ground + y, z, Blocks.POLISHED_DEEPSLATE.defaultBlockState());

            if (Math.abs(dx) >= 2) for (int y = 0; y < height; y++) set(level, pos, x, ground + y, z, Blocks.DEEPSLATE_BRICKS.defaultBlockState());

            if (dz == -RADIUS && Math.abs(dx) < 2) {

                for (int y = 0; y < 7; y++) {

                    if (dx == 0 && y == 0) set(level, pos, x, ground, z, Blocks.DARK_OAK_FENCE_GATE.defaultBlockState());

                    else if (dx != 0 || y >= 2) set(level, pos, x, ground + y, z, Blocks.IRON_BARS.defaultBlockState());

                }

            }

            return;

        }

        boolean post = (dx % 7 == 0 && Math.abs(dz) >= RADIUS - 1) || (dz % 7 == 0 && Math.abs(dx) >= RADIUS - 1);

        for (int y = 0; y < (post ? 8 : 6); y++) {

            var block = y == 0 || y == 5 || post ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS;

            set(level, pos, x, ground + y, z, block.defaultBlockState());

        }

    }



    private void buildHouse(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z,

            int ground, int u, int v, int style, RandomSource random) {

        int eaves = style >= 5 ? 8 : 5;

        boolean stone = (style & 1) == 0;

        var frame = stone ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.STRIPPED_SPRUCE_LOG;

        var wall = style % 3 == 0 ? Blocks.TUFF_BRICKS : stone ? Blocks.CALCITE : Blocks.MUD_BRICKS;

        var roof = stone ? Blocks.DEEPSLATE_TILES : Blocks.DARK_OAK_PLANKS;

        var boards = stone ? Blocks.SPRUCE_PLANKS : Blocks.DARK_OAK_PLANKS;

        set(level, pos, x, ground - 1, z, boards.defaultBlockState());

        int absU = Math.abs(u), absV = Math.abs(v);

        boolean perimeter = absU == 5 || absV == 5;

        if (perimeter) for (int y = 0; y < eaves; y++) {

            if (u == 0 && v == -5 && y < 2) {

                var door = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH)

                        .setValue(DoorBlock.HALF, y == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);

                set(level, pos, x, ground + y, z, door);

                continue;

            }

            boolean beam = (absU == 5 && absV == 5) || y == 0 || y == eaves - 1 || y == 4;

            boolean window = !beam && (y == 2 || y == 6) && ((absU == 5 && absV <= 2) || (absV == 5 && absU == 2));

            set(level, pos, x, ground + y, z, (beam ? frame : window ? Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.GRAY) : wall).defaultBlockState());

        }

        if (!perimeter && eaves == 8 && absU > 0) set(level, pos, x, ground + 4, z, boards.defaultBlockState());

        int slope = (5 - (style % 4 < 2 ? absU : absV)) / 2;

        for (int y = eaves; y <= eaves + slope; y++) {

            if (y == eaves + slope || perimeter) set(level, pos, x, ground + y, z, roof.defaultBlockState());

        }

        if (u == 2 && v == 4 && random.nextFloat() < .30f) {

            set(level, pos, x, ground, z, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.NORTH));

            if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity chest) chest.setLootTable(HOUSE_LOOT, random.nextLong());

        }

        if (u == -3 && v == 4 && (style & 1) == 1) {

            set(level, pos, x, ground, z, Blocks.BOOKSHELF.defaultBlockState());

            set(level, pos, x, ground + 1, z, Blocks.COBWEB.defaultBlockState());

        }

    }



    private void set(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z, BlockState state) {

        if (!level.isOutsideBuildHeight(y)) level.setBlock(pos.set(x, y, z), state, 2);

    }

}





