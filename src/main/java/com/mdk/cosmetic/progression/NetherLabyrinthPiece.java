package com.mdk.cosmetic.progression;

import com.mdk.cosmetic.city.GeneratedChunkBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.block.Blocks;
import static net.minecraft.world.level.block.Blocks.*;




/** Chunk-clipped worldgen shared by the four natural sectors and the queued admin placement. */

public final class NetherLabyrinthPiece extends StructurePiece {

    public static final int SIZE = NetherLabyrinthLayout.SIZE;

    public static final int HALF_SIZE = NetherLabyrinthLayout.HALF;

    public static final int HIGHEST = 19;

    private static final int FOUNDATION = 3;

    private static final ResourceKey<LootTable> SUPPLIES = ResourceKey.create(Registries.LOOT_TABLE,

            Identifier.fromNamespaceAndPath("mdkcosmetic", "chests/nether_labyrinth_supply"));

    private static final Identifier PYRITE = Identifier.fromNamespaceAndPath("mdkcosmetic", "nether_pyrite_ore");

    private static final Identifier GLORIOSA = Identifier.fromNamespaceAndPath("mdkcosmetic", "fire_lily_flower");

    private final BlockPos center;

    private final long seed;

    private final NetherLabyrinthLayout layout;

    private final boolean redesignedCamp;



    NetherLabyrinthPiece(BlockPos center, long seed, boolean east, boolean south) {

        this(center, seed, bounds(center, east ? 0 : -HALF_SIZE, south ? 0 : -HALF_SIZE,

                east ? HALF_SIZE - 1 : -1, south ? HALF_SIZE - 1 : -1));

    }



    NetherLabyrinthPiece(BlockPos center, long seed) {

        this(center, seed, bounds(center, -HALF_SIZE, -HALF_SIZE, HALF_SIZE - 1, HALF_SIZE - 1));

    }



    private NetherLabyrinthPiece(BlockPos center, long seed, BoundingBox box) {

        super(NetherLabyrinthWorldgen.PIECE.get(), 0, box);

        this.center = center.immutable();

        this.seed = seed;

        this.layout = new NetherLabyrinthLayout(seed ^ center.asLong());

        this.redesignedCamp = true;

    }



    public NetherLabyrinthPiece(CompoundTag tag) {

        super(NetherLabyrinthWorldgen.PIECE.get(), tag);

        center = BlockPos.of(tag.getLongOr("Center",0L));

        seed = tag.getLongOr("Seed",0L);

        layout = new NetherLabyrinthLayout(seed ^ center.asLong());

        redesignedCamp = tag.getBooleanOr("RedesignedCamp",false);

    }



    private static BoundingBox bounds(BlockPos center, int minX, int minZ, int maxX, int maxZ) {

        return new BoundingBox(center.getX() + minX, center.getY() - FOUNDATION, center.getZ() + minZ,

                center.getX() + maxX, center.getY() + HIGHEST, center.getZ() + maxZ);

    }



    public BlockPos center() {

        return center;

    }



    public void clearNewLanes(LevelChunk chunk) {

        if (!redesignedCamp) return;

        var area = getBoundingBox();

        var region = chunk.getPos();

        var at = new BlockPos.MutableBlockPos();

        for (int x = Math.max(region.getMinBlockX(), area.minX()); x <= Math.min(region.getMaxBlockX(), area.maxX()); x++) {

            for (int z = Math.max(region.getMinBlockZ(), area.minZ()); z <= Math.min(region.getMaxBlockZ(), area.maxZ()); z++) {

                int dx = x - center.getX() + HALF_SIZE, dz = z - center.getZ() + HALF_SIZE;

                int u = dx % NetherLabyrinthLayout.CELL, v = dz % NetherLabyrinthLayout.CELL;

                if (!(u >= 10 && u <= 14 && v > 0 && v < 24) && !(v >= 10 && v <= 14 && u > 0 && u < 24)) continue;

                for (int y = 0; y < 2; y++) {

                    at.set(x, center.getY() + y, z);

                    var state = chunk.getBlockState(at);

                    if (state.is(BASALT) || state.is(NETHERRACK) || state.is(MAGMA_BLOCK)) {

                        GeneratedChunkBlocks.clear(chunk, at, CAVE_AIR);

                    }

                }

            }

        }

    }



    public static boolean contains(BlockPos center, BlockPos position) {

        int x = position.getX() - center.getX(), z = position.getZ() - center.getZ();

        int y = position.getY() - center.getY();

        return x >= -HALF_SIZE && x < HALF_SIZE && z >= -HALF_SIZE && z < HALF_SIZE && y >= -FOUNDATION && y <= HIGHEST;

    }



    public static List<BlockPos> patrolWaypoints(BlockPos center) {

        return List.of(center.offset(-110, 11, -110), center.offset(0, 12, -110), center.offset(110, 11, -110),

                center.offset(110, 12, 0), center.offset(110, 11, 110), center.offset(0, 12, 110),

                center.offset(-110, 11, 110), center.offset(-110, 12, 0));

    }



    @Override

    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {

        tag.putLong("Center", center.asLong());

        tag.putLong("Seed", seed);

        tag.putBoolean("RedesignedCamp", redesignedCamp);

    }



    @Override

    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,

                            BoundingBox chunk, ChunkPos chunkPos, BlockPos pivot) {

        BoundingBox footprint = getBoundingBox();

        if (center.getY() - FOUNDATION < level.getMinY() || center.getY() + HIGHEST >= level.getMaxY()) return;

        var column = new Column(level, center.getY());

        Block pyrite = BuiltInRegistries.BLOCK.getValue(PYRITE);

        Block gloriosa = BuiltInRegistries.BLOCK.getValue(GLORIOSA);

        for (int x = Math.max(chunk.minX(), footprint.minX()); x <= Math.min(chunk.maxX(), footprint.maxX()); x++) {

            for (int z = Math.max(chunk.minZ(), footprint.minZ()); z <= Math.min(chunk.maxZ(), footprint.maxZ()); z++) {

                int dx = x - center.getX(), dz = z - center.getZ();

                column.move(x, z);

                buildColumn(column, dx, dz, pyrite, gloriosa);

            }

        }

    }



    private void buildColumn(Column out, int dx, int dz, Block pyrite, Block gloriosa) {

        int x = dx + HALF_SIZE, z = dz + HALF_SIZE;

        int cellX = x / NetherLabyrinthLayout.CELL, cellZ = z / NetherLabyrinthLayout.CELL;

        int u = x % NetherLabyrinthLayout.CELL, v = z % NetherLabyrinthLayout.CELL;

        boolean arena = NetherLabyrinthLayout.arena(cellX, cellZ);

        int ceiling = arena ? HIGHEST : 16;

        for (int y = 0; y < ceiling; y++) out.clear(y);

        out.capLava(ceiling);

        int paving = variation(dx, dz, 0);

        out.put(-1, floor(arena, dx, dz, u, v, paving));

        if (!out.solid(-2)) out.put(-2, BASALT);

        if (!out.solid(-3)) out.put(-3, BLACKSTONE);



        if (buildWall(out, x, z, cellX, cellZ, u, v, arena, paving)) return;

        if (arena) return;

        if (redesignedCamp && NetherLabyrinthCamp.build(out, cellX, cellZ, u, v, paving, layout.chest(cellX, cellZ))) {

            if (layout.chest(cellX, cellZ) && u == 6 && v == 6) out.chest(seed ^ out.at(0).asLong());

            return;

        }

        if (layout.chest(cellX, cellZ) && u == 6 && v == 6) {

            out.chest(seed ^ out.at(0).asLong());

            return;

        }

        int ward = variation(cellX, cellZ, 17) % 5;

        if (!redesignedCamp && u >= 3 && u <= 9 && v >= 3 && v <= 9) barrack(out, u - 3, v - 3, ward);

        else if (!redesignedCamp && u >= 15 && u <= 21 && v >= 15 && v <= 21) {

            if (ward == 4) pavilion(out, u - 15, v - 15);

            else tent(out, u - 15, v - 15, ward);

        }

        else if ((u >= 3 && u <= 7 && v >= 17 && v <= 21) || (u >= 17 && u <= 21 && v >= 3 && v <= 7)) {

            yard(out, u, v, paving, pyrite, gloriosa);

        } else if ((u == 4 || u == 20) && (v == (redesignedCamp ? 8 : 12) || v == 22)) {

            out.put(0, POLISHED_BLACKSTONE_BRICK_WALL);

            out.put(1, SOUL_LANTERN);

        }

    }



    private static Block floor(boolean arena, int dx, int dz, int u, int v, int variant) {

        if (!arena) {

            if (Math.abs(u - 12) <= 2 || Math.abs(v - 12) <= 2) return variant < 4 ? CRACKED_POLISHED_BLACKSTONE_BRICKS : POLISHED_BLACKSTONE_BRICKS;

            return variant < 4 ? NETHERRACK : variant < 12 ? CRACKED_NETHER_BRICKS : NETHER_BRICKS;

        }

        int ring = Math.max(Math.abs(dx), Math.abs(dz));

        if (NetherArenaEmblem.marked(dx, dz)) return variant < 4 ? SHROOMLIGHT : RED_NETHER_BRICKS;

        if (ring == 9 || ring == 18) return variant < 9 ? SHROOMLIGHT : CHISELED_POLISHED_BLACKSTONE;

        if (Math.abs(dx) == Math.abs(dz)) return RED_NETHER_BRICKS;

        return variant < 6 ? CRACKED_POLISHED_BLACKSTONE_BRICKS : POLISHED_BLACKSTONE_BRICKS;

    }



    private boolean buildWall(Column out, int x, int z, int cx, int cz, int u, int v, boolean arena, int variant) {

        int direction = v == 0 ? NetherLabyrinthLayout.NORTH : v == 24 ? NetherLabyrinthLayout.SOUTH

                : u == 0 ? NetherLabyrinthLayout.WEST : u == 24 ? NetherLabyrinthLayout.EAST : -1;

        if (direction < 0) return false;

        boolean outer = x == 0 || x == SIZE - 1 || z == 0 || z == SIZE - 1;

        int wallAxis = v == 0 || v == 24 ? u : v;

        if (arena && !outer && innerArenaEdge(cx, cz, direction) && wallAxis > 0 && wallAxis < 24) return false;

        if (arena && x >= HALF_SIZE - 1 && x <= HALF_SIZE && z >= HALF_SIZE - 1 && z <= HALF_SIZE) return false;

        boolean gate = Math.abs(wallAxis - 12) <= 2 && layout.exit(cx, cz, direction);

        int height = outer ? 9 : arena ? 7 : 5;

        int lintel = outer ? 6 : 4;

        Block base = outer ? POLISHED_BLACKSTONE_BRICKS : NETHER_BRICKS;

        for (int y = gate ? lintel : 0; y < height; y++) {

            if (y == 0 || y == height - 1 || gate && y == lintel) out.put(y, CHISELED_POLISHED_BLACKSTONE);

            else out.put(y, variant < 4 && y == 2 ? CRACKED_NETHER_BRICKS : base);

        }

        if (outer && (wallAxis % 4 <= 1 || gate)) out.put(height, RED_NETHER_BRICKS);

        if (gate && wallAxis == 12) out.put(lintel, SHROOMLIGHT);

        if (outer && !gate && wallAxis == 12) out.put(height, SOUL_LANTERN);

        return true;

    }



    private static boolean innerArenaEdge(int x, int z, int direction) {

        return switch (direction) {

            case NetherLabyrinthLayout.NORTH -> z == 6;

            case NetherLabyrinthLayout.SOUTH -> z == 5;

            case NetherLabyrinthLayout.WEST -> x == 6;

            case NetherLabyrinthLayout.EAST -> x == 5;

            default -> false;

        };

    }



    private static void barrack(Column out, int x, int z, int ward) {

        boolean edge = x == 0 || x == 6 || z == 0 || z == 6;

        boolean doorway = x == 3 && z == 6;

        out.put(-1, POLISHED_BLACKSTONE);

        if (edge && !doorway) {

            for (int y = 0; y <= 2; y++) {

                Block block = y == 1 && (x == 0 || x == 6) && z % 2 == 1 ? IRON_BARS

                        : ward % 2 == 0 ? POLISHED_BLACKSTONE_BRICKS : RED_NETHER_BRICKS;

                out.put(y, block);

            }

        }

        int roof = 3 + Math.min(x, 6 - x);

        out.put(roof, ward == 2 ? BLACKSTONE : NETHER_BRICKS);

        if (edge) for (int y = 3; y < roof; y++) out.put(y, CRIMSON_PLANKS);

        if (ward == 2 && x == 5 && z == 2) {

            out.put(roof + 1, CHISELED_POLISHED_BLACKSTONE);

            out.put(roof + 2, POLISHED_BLACKSTONE_BRICK_WALL);

        }

        if (doorway) {

            out.put(3, CHISELED_POLISHED_BLACKSTONE);

            out.put(4, SOUL_LANTERN);

        } else if (x == 3 && z == 3) {

            out.put(roof - 1, SOUL_LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));

        } else if (x == 1 && z == 2) out.put(0, SMITHING_TABLE);

        else if (x == 5 && z == 2) out.put(0, BLAST_FURNACE);

        else if (x == 1 && z == 4) out.put(0, GRINDSTONE.defaultBlockState().setValue(net.minecraft.world.level.block.GrindstoneBlock.FACE,

                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));

        else if (x == 5 && z == 4) out.put(0, IRON_CHAIN);

    }



    private static void tent(Column out, int x, int z, int ward) {

        boolean pole = (x == 0 || x == 6) && (z == 0 || z == 6);

        if (pole) {

            out.put(0, POLISHED_BASALT);

            out.put(1, CRIMSON_FENCE);

        }

        out.put(-1, ward % 2 == 0 ? CRIMSON_PLANKS : WARPED_PLANKS);

        int height = 2 + Math.min(x, 6 - x);

        Block canvas = ward % 2 == 0 ? Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED) : Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.CYAN);

        out.put(height, z == 0 || z == 6 ? Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.BLACK) : canvas);

        if ((z == 0 || z == 6) && x == 3)

            out.put(height - 1, SOUL_LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));

        if (x == 1 && z > 1 && z < 5) out.put(0, ward % 2 == 0 ? Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.RED) : Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.CYAN));

        if (x == 5 && z == 4) out.put(0, COMPOSTER);

    }



    /** An open command pavilion with stepped roof tiers and four independent supports. */

    private static void pavilion(Column out, int x, int z) {

        out.put(-1, POLISHED_BLACKSTONE);

        if ((x == 1 || x == 5) && (z == 1 || z == 5)) {

            out.put(0, CHISELED_POLISHED_BLACKSTONE);

            out.put(1, POLISHED_BASALT);

            out.put(2, POLISHED_BASALT);

            out.put(3, POLISHED_BASALT);

        }

        int inset = Math.min(Math.min(x, 6 - x), Math.min(z, 6 - z));

        if (inset == 0) out.put(4, POLISHED_BLACKSTONE_BRICKS);

        else if (inset == 1) {

            out.put(4, RED_NETHER_BRICKS);

            out.put(5, NETHER_BRICKS);

        } else if (inset == 2) {

            out.put(5, RED_NETHER_BRICKS);

            out.put(6, NETHER_BRICKS);

        } else {

            out.put(0, POLISHED_BLACKSTONE_SLAB);

            out.put(6, SHROOMLIGHT);

            out.put(7, CHISELED_POLISHED_BLACKSTONE);

        }

    }



    private static void yard(Column out, int u, int v, int variant, Block pyrite, Block gloriosa) {

        if (u >= 17) {

            out.put(-1, SOUL_SOIL);

            if (variant < 6 && gloriosa != AIR) {

                out.put(-1, BLACKSTONE);

                if (gloriosa.defaultBlockState().canSurvive(out.level, out.at(0))) out.put(0, gloriosa);

            } else if (variant < 17) {

                out.put(-1, SOUL_SAND);

                out.put(0, NETHER_WART);

            }

        } else if (u == 5 && v == 19) {

            out.put(-1, CRIMSON_NYLIUM);

            for (int y = 0; y <= 5; y++) out.put(y, CRIMSON_STEM);

        } else {

            if (variant < 3 && pyrite != AIR) out.put(0, pyrite);

            if (variant < 23) {

                out.put(3, NETHER_WART_BLOCK);

                out.put(4, variant % 6 == 0 ? SHROOMLIGHT : NETHER_WART_BLOCK);

            }

        }

    }



    private int variation(int x, int z, int salt) {

        long bits = seed ^ (long) x * 341_873_128_712L ^ (long) z * 132_897_987_541L ^ salt;

        bits ^= bits >>> 33;

        return (int) ((bits * 0xff51afd7ed558ccdL >>> 59) & 31);

    }



    static final class Column {

        final WorldGenLevel level;

        private final int base;

        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        private int x, z;



        Column(WorldGenLevel level, int base) {

            this.level = level;

            this.base = base;

        }



        void move(int x, int z) { this.x = x; this.z = z; }

        BlockPos at(int y) { return pos.set(x, base + y, z); }

        boolean solid(int y) { return level.getBlockState(at(y)).isCollisionShapeFullBlock(level, pos); }

        void put(int y, Block block) { put(y, block.defaultBlockState()); }

        void put(int y, BlockState state) { level.setBlock(at(y), state, Block.UPDATE_CLIENTS); }

        void clear(int y) { if (!level.getBlockState(at(y)).isAir()) put(y, CAVE_AIR); }

        void capLava(int y) { if (!level.getFluidState(at(y)).isEmpty()) put(y, BASALT); }



        void chest(long seed) {

            if (level.getBlockState(at(0)).is(CHEST)) return;

            put(0, CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH));

            if (level.getBlockEntity(at(0)) instanceof RandomizableContainerBlockEntity chest) {

                chest.setLootTable(SUPPLIES, seed);

            }

        }

    }

}

