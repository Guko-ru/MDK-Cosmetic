package com.mdk.cosmetic.endcity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import static com.mdk.cosmetic.endcity.ArchonCityPlan.*;
import net.minecraft.world.level.block.Blocks;
import static net.minecraft.world.level.block.Blocks.*;




/** Chunk-bounded End architecture with two walkable street levels and a shared arena. */

public final class ArchonCityPiece extends StructurePiece {

    private static final int CIVIC_ARCHITECTURE = 1;

    private static final int TERRACED_ARCHITECTURE = 2;

    private static final BlockState LIGHT = END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP);

    private final BlockPos center;

    private final int architecture;



    public ArchonCityPiece(BlockPos center) {

        super(EndCityRegistry.PIECE.get(), 0, box(center, ArchonCityTerrain.RADIUS));

        this.center = center.immutable();

        architecture = TERRACED_ARCHITECTURE;

    }



    public ArchonCityPiece(CompoundTag tag) {

        super(EndCityRegistry.PIECE.get(), tag);

        center = BlockPos.of(tag.getLongOr("CityCenter",0L));

        architecture = tag.getIntOr("CityArchitecture",0);

    }



    static BoundingBox box(BlockPos center) {

        return box(center, RADIUS);

    }



    private static BoundingBox box(BlockPos center, int radius) {

        return new BoundingBox(center.getX()-radius, center.getY()+LOWER, center.getZ()-radius,

                center.getX()+radius, center.getY()+UPPER, center.getZ()+radius);

    }



    public BlockPos center() { return center; }



    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {

        tag.putLong("CityCenter", center.asLong());

        tag.putInt("CityArchitecture", architecture);

    }



    @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,

                                     RandomSource random, BoundingBox chunk, ChunkPos chunkPos, BlockPos pivot) {

        var out = new Column(level, center.getY());

        int cx = center.getX(), cz = center.getZ();

        // The offline wiki flat-buffer exporter has no server template manager.

        boolean civic = architecture >= CIVIC_ARCHITECTURE && manager != null;

        boolean terraced = architecture >= TERRACED_ARCHITECTURE && civic;

        int radius = terraced ? ArchonCityTerrain.RADIUS : RADIUS;

        for (int x = Math.max(cx-radius, chunk.minX()); x <= Math.min(cx+radius, chunk.maxX()); x++) {

            for (int z = Math.max(cz-radius, chunk.minZ()); z <= Math.min(cz+radius, chunk.maxZ()); z++) {

                out.x = x;

                out.z = z;

                build(out, x-cx, z-cz, civic, terraced);

            }

        }

        if (!civic) return;

        ArchonCityArchitecture.placeTemplates(level, center, chunk, random);

        for (int x = Math.max(cx-RADIUS, chunk.minX()); x <= Math.min(cx+RADIUS, chunk.maxX()); x++) {

            for (int z = Math.max(cz-RADIUS, chunk.minZ()); z <= Math.min(cz+RADIUS, chunk.maxZ()); z++) {

                out.x = x;

                out.z = z;

                ArchonCityArchitecture.decorate(out, x-cx, z-cz);

            }

        }

    }



    static boolean ground(int x, int z, boolean civic) {

        int ax = Math.abs(x), az = Math.abs(z);

        if (ax > RADIUS || az > RADIUS) return false;

        return Math.min(streetDistance(x), streetDistance(z)) <= 3 || plaza(x,z)

                || lot(x,z) != null || perimeter(ax,az) || accessPath(ax,az)

                || civic && ArchonCityArchitecture.westEastApproach(x,z);

    }



    private static boolean perimeter(int ax, int az) {

        int edge = Math.max(ax, az);

        return edge >= 94 && edge <= 95 && ax > 5 && az > 5;

    }



    private static boolean accessPath(int ax, int az) {

        return Math.min(Math.abs(ax-31), Math.abs(ax-73)) <= 1 && az <= 90;

    }



    private static void build(Column out, int x, int z, boolean civic, boolean terraced) {

        if (terraced) ArchonCityTerrain.sculpt(out, x, z);

        if (Math.abs(x) > RADIUS || Math.abs(z) > RADIUS) return;

        int ax = Math.abs(x), az = Math.abs(z);

        int sd = Math.min(streetDistance(x), streetDistance(z));

        var lot = lot(x,z);

        boolean plaza = plaza(x,z);

        boolean court = lot != null && (lot.style() == Building.MARKET || lot.style() == Building.GARDEN);

        boolean path = accessPath(ax,az)

                || lot != null && Math.abs(z-(lot.z()+10)) <= 1;

        boolean wall = perimeter(ax,az);

        boolean eastWest = Math.abs(az-73) <= 2 && ax >= (civic ? 38 : 31) && ax <= (civic ? 68 : 65);

        boolean northSouth = Math.abs(ax-73) <= 2 && az >= (civic ? 36 : 38) && az <= (civic ? 68 : 65);

        path |= civic && ArchonCityArchitecture.westEastApproach(x, z);

        boolean ground = sd <= 3 || plaza || lot != null || wall || path;

        if (!ground && !eastWest && !northSouth) return;

        if (!terraced) {

            int clear = plaza ? 14 : lot == null ? 6 : Math.min(UPPER, lot.height() + (civic ? 10 : 3));

            int surface = out.surface() - out.base;

            for (int py = 0; py < Math.min(clear, surface); py++) if (!out.state(py).isAir()) out.put(py, AIR);

        }



        int color = Math.floorMod(x * 19 + z * 29 + (x ^ z) * 7, 31);

        boolean patterned = (x + z & 3) == 0;

        Block floor = sd <= 3 || path || plaza ? (patterned ? PURPUR_BLOCK : END_STONE_BRICKS) : END_STONE;

        if (terraced) {

            if (ground) ArchonCityTerrain.foundation(out, x, z, floor);

        } else {

            int depth = sd <= 1 && (ax % 11 <= 1 || az % 11 <= 1) ? 12 : plaza || lot != null ? 3 + color % 5 : 2;

            for (int y = -1; y >= -depth; y--) {

                if (y < -1 && out.state(y).isSolid()) break;

                out.put(y, y == -1 ? floor : END_STONE);

            }

        }

        if (lot != null && color == 3 && (ax + az) % 4 == 0 && out.state(-3).is(END_STONE)) {

            Block ore = modBlock("void_opal_ore");

            if (ore != AIR) out.put(-3, ore);

        }

        if (plaza) arena(out, x, z);

        else if (wall) perimeter(out, ax, az);

        else if (sd <= 3) roads(out, x, z, sd);

        else if (lot != null) {

            if (court && (!civic || lot.style() == Building.GARDEN)) courtyards(out, lot, x-lot.x(), z-lot.z(), color);

            else if (!civic) building(out, lot, x-lot.x(), z-lot.z());

        }

        if (eastWest || northSouth) bridge(out, x,z,eastWest, terraced);

    }



    private static void arena(Column out, int x, int z) {

        int r2 = x*x+z*z, ax = Math.abs(x), az = Math.abs(z);

        if (r2 < 16*16) {

            out.put(-1, r2 > 14*14 || (ax == az && ax < 9) ? CHISELED_POLISHED_BLACKSTONE

                    : (ax + az & 1) == 0 ? PURPUR_BLOCK : END_STONE_BRICKS);

        }

        if (r2 >= ARENA*ARENA && r2 <= 21*21 && ax > 4 && az > 4) {

            out.put(-1, PURPUR_PILLAR);

            out.put(0, END_STONE_BRICK_WALL);

        }

        if ((ax == 16 && az == 16) || (ax == 8 && az == 23) || (ax == 23 && az == 8)) {

            for (int y=0; y<8; y++) out.put(y, y == 0 || y == 7 ? PURPUR_BLOCK : PURPUR_PILLAR);

            out.put(8, LIGHT);

        }

        if (r2 < 9) out.put(-1, r2 == 0 ? AMETHYST_BLOCK : CRYING_OBSIDIAN);

    }



    private static void perimeter(Column out, int x, int z) {

        for (int y=0; y<4; y++) out.put(y, y == 0 || y == 3 ? PURPUR_BLOCK : END_STONE_BRICKS);

        if ((x + z & 3) == 0) out.put(4, END_STONE_BRICK_WALL);

    }



    private static void roads(Column out, int x, int z, int width) {

        int ax = Math.abs(x), az = Math.abs(z);

        if (width == 3 && streetDistance(x) + streetDistance(z) > 8 && (ax+az)%11 == 0) {

            out.put(0, PURPUR_PILLAR);

            out.put(1, LIGHT);

        }

    }



    private static void bridge(Column out, int x, int z, boolean eastWest, boolean terraced) {

        int cross = eastWest ? Math.abs(z) : Math.abs(x);

        int length = eastWest ? Math.abs(x) : Math.abs(z);

        for (int y=11; y<=12; y++) out.put(y, (length+y)%4 == 0 ? END_STONE_BRICKS : PURPUR_BLOCK);

        if (Math.abs(cross-73) == 2) out.put(13, END_STONE_BRICK_WALL);

        if (cross == 73 && length % 13 == 1) {

            int base = terraced ? ArchonCityTerrain.bridgePier(out) : 0;

            for (int y=base; y<11; y++) out.put(y, y%4 == 0 ? PURPUR_BLOCK : PURPUR_PILLAR);

        }

    }



    private static void courtyards(Column out, Lot lot, int x, int z, int color) {

        int ax = Math.abs(x), az = Math.abs(z);

        if (lot.style() == Building.GARDEN) {

            if (ax <= 10 && az <= 7 && (ax%4 == 2 || az%5 == 2) && ax > 2) {

                out.put(-1, END_STONE);

                if (color % 4 == 0) out.put(0, CHORUS_FLOWER);

                else if (color % 6 == 0) {

                    out.put(0, CHORUS_PLANT);

                    out.put(1, CHORUS_FLOWER);

                }

            }

            if (ax <= 10 && az <= 7 && color % 5 == 2 && (ax == 4 || ax == 9)) {

                out.put(-1, DIRT);

                Block flower = modBlock(color % 2 == 0 ? "ghost_orchid_flower" : "jade_vine_flower");

                if (flower != AIR) out.put(0, flower);

            }

            gardenTree(out,x,z,lot.z() < 0 ? "paperbark" : "jacaranda");

            if (ax == 11 && az <= 8 || az == 8 && ax > 2 && ax <= 11) out.put(0, END_STONE_BRICK_WALL);

            return;

        }

        if (ax == 9 && az == 4) for (int y=0; y<6; y++) out.put(y, PURPUR_PILLAR);

        if (ax <= 10 && az <= 5) {

            out.put(6 + (az <= 2 ? 1 : 0), (x & 1) == 0 ? PURPUR_BLOCK : END_STONE_BRICKS);

            if (z == 3 && ax <= 7 && ax != 0) out.put(0, CUT_SANDSTONE);

            if (ax == 8 && az == 2) out.put(3, LIGHT);

        }

    }



    private static void gardenTree(Column out, int x, int z, String species) {

        int dx = Math.abs(x-7), dz = Math.abs(z+4);

        if (dx > 2 || dz > 2) return;

        if (dx == 0 && dz == 0) {

            var log = modBlock(species + "_log");

            if (log == AIR) return;

            out.put(-1, DIRT);

            for (int y=0; y<=5; y++) out.put(y,log);

        }

        var leaves = modBlock(species + "_leaves").defaultBlockState();

        if (!leaves.hasProperty(BlockStateProperties.PERSISTENT)) return;

        leaves = leaves.setValue(BlockStateProperties.PERSISTENT,true);

        if (dx+dz > 0 && dx+dz <= 3) out.put(4,leaves);

        if (dx+dz > 0 && dx+dz <= 2) out.put(5,leaves);

        if (dx+dz <= 1) out.put(6,leaves);

    }



    private static Block modBlock(String path) { return BuiltInRegistries.BLOCK.getValue(EndCityRegistry.id(path)); }



    private static void building(Column out, Lot lot, int x, int z) {

        int ax = Math.abs(x), az = Math.abs(z);

        boolean tower = lot.style() == Building.TOWER || lot.style() == Building.OBSERVATORY;

        int width = tower ? 7 : 8;

        if (tower && (x == 0 && az >= width + 1 && az <= 15 || z == 0 && ax >= width + 1 && ax <= 15)) {

            boolean e = z == 0;

            for (int y=11; y<=12; y++) out.put(y, PURPUR_BLOCK);

            if ((e ? ax : az)%5 == 0) out.put(13, LIGHT);

        }

        if (Math.max(ax,az) <= width) {

            int h = lot.height();

            boolean frame = ax == width || az == width;

            boolean corner = ax >= width - 1 && az >= width - 1;

            boolean opening = z == width && ax <= 2;

            boolean bridgeDoor = ax == 0 || az == 0;

            for (int y = 0; y <= h; y++) {

                if (y == h || frame && (y%7 == 0 || corner)) out.put(y, PURPUR_PILLAR);

                else if (frame && !(opening && y <= 3) && !(tower && bridgeDoor && y >= 13 && y <= 16)) {

                    if ((ax == 2 || az == 2) && (y%7 == 3 || y%7 == 4)) out.put(y, Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.MAGENTA));

                    else out.put(y, y%7 == 1 ? PURPUR_BLOCK : END_STONE_BRICKS);

                } else if (tower && (y == 6 || y == 12 || y == 18 || y == 24) && ax <= width-1 && az <= width-1

                        && (ax >= 5 || az >= 5)) out.put(y, END_STONE_BRICKS);

            }

            if ((ax == width && az == width-1) || (az == width && ax == width-1)) {

                int cap = lot.height()+2;

                out.put(cap-1, PURPUR_BLOCK);

                out.put(cap, LIGHT);

            }

            if (tower) {

                int tread = towerTread(x, z);

                if (tread >= 0) for (int y=tread; y<lot.height(); y+=24) out.put(y, PURPUR_BLOCK);

            } else if (az == 2 && ax == 7 && lot.style() == Building.FORGE) {

                out.put(0, x < 0 ? SMITHING_TABLE : BLAST_FURNACE);

                out.put(1, x < 0 ? END_ROD : AIR);

            }

        } else if (Math.max(ax,az) <= width+2 && (ax + az & 1) == 0) {

            out.put(lot.height()-1, PURPUR_BLOCK);

        }

    }



    private static int towerTread(int x, int z) {

        if (z == -3 && x >= -3 && x <= 3) return x+3;

        if (x == 3 && z >= -2 && z <= 3) return z+9;

        if (z == 3 && x >= -3 && x <= 2) return 14-x;

        if (x == -3 && z >= -2 && z <= 2) return 20-z;

        return -1;

    }



    static final class Column {

        final WorldGenLevel level;

        final int base;

        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        int x, z;



        Column(WorldGenLevel level, int base) { this.level = level; this.base = base; }

        int surface() {

            return level.getHeight(level instanceof net.minecraft.server.level.ServerLevel

                    ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG, x, z);

        }

        BlockState state(int y) { return level.getBlockState(pos.set(x,base+y,z)); }

        void put(int y, Block block) { put(y,block.defaultBlockState()); }

        void put(int y, BlockState state) { level.setBlock(pos.set(x,base+y,z),state,2); }

    }

}

