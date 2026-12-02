package com.mdk.cosmetic.city;



import static net.minecraft.world.level.block.Blocks.*;



import java.util.List;

import net.minecraft.core.BlockPos;

import net.minecraft.core.Direction;

import net.minecraft.core.registries.Registries;

import net.minecraft.nbt.CompoundTag;

import net.minecraft.resources.ResourceKey;

import net.minecraft.resources.ResourceLocation;

import net.minecraft.util.RandomSource;

import net.minecraft.tags.BlockTags;

import net.minecraft.world.level.ChunkPos;

import net.minecraft.world.level.StructureManager;

import net.minecraft.world.level.WorldGenLevel;

import net.minecraft.world.level.block.ChestBlock;

import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

import net.minecraft.world.level.block.state.BlockState;

import net.minecraft.world.level.chunk.ChunkGenerator;

import net.minecraft.world.level.chunk.LevelChunk;

import net.minecraft.world.level.levelgen.Heightmap;

import net.minecraft.world.level.levelgen.structure.BoundingBox;

import net.minecraft.world.level.levelgen.structure.StructurePiece;

import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import net.minecraft.world.level.storage.loot.LootTable;



/** The layout is deterministic and every call writes only its own chunk. */

public final class ShardCityPiece extends StructurePiece {

    public static final int RADIUS = ShardCityLayout.EDGE;

    public static final int FOG_APPROACH = 40;

    static final int APRON = 7;

    private static final int WALL = RADIUS - 2;

    private static final int LAYOUT_VERSION = 1;

    static final int BLUEPRINT_VERSION = 2;

    private static final int FOUNDATION_DEPTH = 32;

    private static final ResourceKey<LootTable> HOUSE_LOOT = ResourceKey.create(Registries.LOOT_TABLE,

            ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "chests/shard_city_house"));

    private final BlockPos center;

    private final long seed;

    private final int layoutVersion;

    private final LegacyShardCityPiece legacy;

    private ShardCityLayout layout;



    public static ShardCityPiece forNewCity(BlockPos center, long seed) {

        return new ShardCityPiece(center, seed, BLUEPRINT_VERSION);

    }



    public ShardCityPiece(BlockPos center, long seed) {

        this(center, seed, LAYOUT_VERSION);

    }



    ShardCityPiece(BlockPos center, long seed, int version) {

        super(CityRegistry.PIECE.get(), 0, bounds(center, version));

        this.center = center.immutable();

        this.seed = seed;

        this.layoutVersion = version;

        this.legacy = null;

    }



    private static BoundingBox bounds(BlockPos center, int version) {

        int horizontal = radius(version) + APRON;

        int bottom = version >= BLUEPRINT_VERSION ? FOUNDATION_DEPTH : 14;

        return new BoundingBox(center.getX() - horizontal, center.getY() - bottom, center.getZ() - horizontal,

                center.getX() + horizontal, center.getY() + 24, center.getZ() + horizontal);

    }



    public ShardCityPiece(CompoundTag tag) {

        super(CityRegistry.PIECE.get(), tag);

        center = BlockPos.of(tag.getLongOr("Center",0L));

        seed = tag.getLongOr("CitySeed",0L);

        layoutVersion = tag.getIntOr("CityLayoutVersion",0);

        legacy = layoutVersion == 0 ? new LegacyShardCityPiece(tag) : null;

    }



    public BlockPos center() { return center; }

    public int radius() { return radius(layoutVersion); }

    static int radius(int version) { return version >= BLUEPRINT_VERSION ? ShardCityBlueprints.RADIUS : RADIUS; }



    void clearNewLandscape(LevelChunk chunk) {

        if (layoutVersion < BLUEPRINT_VERSION) return;

        var region = chunk.getPos();

        int cityRadius = radius();

        int cx = center.getX(), cz = center.getZ(), base = center.getY();

        var plan = ShardCityBlueprints.get();

        var pos = new BlockPos.MutableBlockPos();

        for (int x = Math.max(region.getMinBlockX(), cx - cityRadius); x <= Math.min(region.getMaxBlockX(), cx + cityRadius); x++) {

            for (int z = Math.max(region.getMinBlockZ(), cz - cityRadius); z <= Math.min(region.getMaxBlockZ(), cz + cityRadius); z++) {

                var layer = plan.column(x - cx, z - cz);

                int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);

                for (int y = top; y >= base; y--) {

                    pos.set(x, y, z);

                    var actual = chunk.getBlockState(pos);

                    if (!actual.is(BlockTags.LEAVES) && !actual.is(BlockTags.LOGS)) continue;

                    int slot = 1 + y - base;

                    var expected = layer != null && slot < layer.states().length ? layer.states()[slot] : null;

                    if (expected == null || !actual.is(expected.getBlock())) {

                        GeneratedChunkBlocks.clear(chunk, pos, AIR.defaultBlockState());

                    }

                }

            }

        }

    }



    public List<BlockPos> houseEntrances() {

        return layoutVersion >= BLUEPRINT_VERSION ? ShardCityBlueprints.get().entrances(center) : layout().entrances(center);

    }



    public List<BlockPos> houseApproaches() {

        if (layoutVersion < BLUEPRINT_VERSION) return List.of();

        return ShardCityBlueprints.get().approaches().stream().map(center::offset).toList();

    }



    ShardCityLayout.Parcel oldHouseAt(int x, int z) {

        if (layoutVersion != LAYOUT_VERSION) return null;

        var parcel = layout().at(x - center.getX(), z - center.getZ());

        return parcel != null && parcel.site() == ShardCityLayout.Site.HOUSE ? parcel : null;

    }



    boolean usesOldHousePlan() { return layoutVersion == LAYOUT_VERSION; }



    public static List<BlockPos> patrolWaypoints(BlockPos center, int radius) {

        return radius == ShardCityBlueprints.RADIUS ? ShardCityBlueprints.get().patrol(center)

                : ShardCityLayout.patrolWaypoints(center);

    }



    private synchronized ShardCityLayout layout() {

        if (layout == null) layout = new ShardCityLayout(seed ^ center.asLong());

        return layout;

    }



    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {

        tag.putLong("Center", center.asLong());

        tag.putLong("CitySeed", seed);

        tag.putInt("CityLayoutVersion", layoutVersion);

    }



    @Override public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator,

            RandomSource random, BoundingBox chunk, ChunkPos chunkPos, BlockPos pivot) {

        if (legacy != null) {

            legacy.postProcess(level, structures, generator, random, chunk, chunkPos, pivot);

            return;

        }

        int base = center.getY();

        int radius = radius();

        int limit = radius + APRON;

        var plan = layoutVersion >= BLUEPRINT_VERSION ? ShardCityBlueprints.get() : null;

        var heights = plan != null || level instanceof net.minecraft.server.level.ServerLevel

                ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG;

        var columns = plan == null ? layout() : null;

        var output = new BlockColumn(level, base);

        for (int x = Math.max(chunk.minX(), center.getX() - limit); x <= Math.min(chunk.maxX(), center.getX() + limit); x++) {

            for (int z = Math.max(chunk.minZ(), center.getZ() - limit); z <= Math.min(chunk.maxZ(), center.getZ() + limit); z++) {

                int dx = x - center.getX(), dz = z - center.getZ();

                int edge = Math.max(Math.abs(dx), Math.abs(dz));

                int surface = level.getHeight(heights, x, z);

                output.moveTo(x, z);

                if (plan != null) {

                    buildBlueprintColumn(plan, output, dx, dz, edge, surface, radius);

                    continue;

                }

                int road = ShardCityLayout.road(dx, dz);

                if (edge > RADIUS) {

                    blendGrass(output, edge, surface, dz < -RADIUS && Math.abs(dx) <= 3);

                    continue;

                }

                prepareGround(output, surface, paving(dx, dz, road));

                if (buildWall(output, dx, dz)) continue;

                var parcel = columns.at(dx, dz);

                if (parcel != null) ShardCityArchitecture.build(parcel, dx, dz, output);

                else if (road == 0 && edge < WALL - 3 && pattern(dx, dz, 13) < 7) {

                    output.put(-1, pattern(dx, dz, 19) < 20 ? PODZOL : COARSE_DIRT);

                    if (pattern(dx, dz, 23) < 35) output.put(0, SHORT_GRASS);

                }

            }

        }

    }



    private void buildBlueprintColumn(ShardCityBlueprints plan, BlockColumn out, int x, int z, int edge, int surface, int radius) {

        boolean gateRoad = x >= -4 && x < 4;

        if (edge > radius) {

            blendGrass(out, edge, surface, gateRoad, radius);

            return;

        }

        var top = GRASS_BLOCK;

        if (plan.road(x, z)) {

            int worn = pattern(x, z, 18);

            top = worn < 12 ? MOSSY_STONE_BRICKS : worn < 35 ? STONE_BRICKS

                    : worn < 49 ? POLISHED_TUFF : TUFF_BRICKS;

        }

        prepareGround(out, surface, top.defaultBlockState(), FOUNDATION_DEPTH);

        var column = plan.column(x, z);

        if (column != null) {

            var states = column.states();

            for (int y = 0; y < states.length; y++) {

                if (states[y] == null) continue;

                out.put(y - 1, states[y]);

                if (states[y].is(CHEST) || states[y].is(TRAPPED_CHEST)) out.setLoot(seed ^ out.pos.asLong());

            }

        } else if (edge >= radius - 2) {

            if (gateRoad && Math.abs(z) >= radius - 2) {

                out.put(-1, COBBLED_DEEPSLATE);

                for (int y = 7; y < 9; y++) out.put(y, POLISHED_TUFF);

            } else {

                int height = Math.min(Math.abs(x), Math.abs(z)) >= radius - 4 ? 10 : 6;

                for (int y = 0; y < height; y++) out.put(y, wallStone(x, y, z));

                out.put(height, DEEPSLATE_BRICK_WALL);

            }

        }

    }



    private void prepareGround(BlockColumn out, int surface, BlockState top) {

        prepareGround(out, surface, top, 14);

    }



    private void prepareGround(BlockColumn out, int surface, BlockState top, int depth) {

        int clearance = Math.min(24, surface - center.getY());

        for (int y = 0; y < clearance; y++) {

            if (!out.state(y).isAir()) out.put(y, AIR);

        }

        for (int y = -2; y >= -depth && !out.solid(y); y--)

            out.put(y, y >= -4 ? DIRT : STONE);

        out.put(-1, top);

    }



    private void blendGrass(BlockColumn out, int edge, int surface, boolean entrance) {

        blendGrass(out, edge, surface, entrance, RADIUS);

    }



    private void blendGrass(BlockColumn out, int edge, int surface, boolean entrance, int radius) {

        int natural = surface - center.getY() - 1;

        int distance = edge - radius;

        int target = (int) Math.round(-1 + (natural + 1) * (distance / (double) APRON));

        if (entrance && distance <= 5) {

            target = Math.max(-1 - distance / 2, Math.min(-1 + distance / 2, target));

        }

        if (target == natural && (!entrance || distance > 5)) return;

        for (int y = target + 1; y <= natural; y++) out.put(y, AIR);

        for (int y = target - 1; y >= -14 && !out.solid(y); y--) out.put(y, DIRT);

        out.put(target, entrance && distance <= 5 ? (distance % 2 == 0 ? COBBLESTONE : GRAVEL) : GRASS_BLOCK);

    }



    private BlockState paving(int x, int z, int road) {

        if (road == 0) return GRASS_BLOCK.defaultBlockState();

        int stone = pattern(x, z, 7);

        if (road == 2 && stone >= 34) return (stone >= 66 ? ANDESITE : COBBLESTONE).defaultBlockState();

        if (stone < 10) return MOSSY_COBBLESTONE.defaultBlockState();

        if (stone < 23) return CRACKED_STONE_BRICKS.defaultBlockState();

        if (stone < 36) return GRAVEL.defaultBlockState();

        return (stone < 73 ? COBBLESTONE : TUFF).defaultBlockState();

    }



    private boolean buildWall(BlockColumn out, int x, int z) {

        int ax = Math.abs(x), az = Math.abs(z);

        int edge = Math.max(ax, az);

        boolean corner = Math.min(ax, az) >= WALL - 4;

        boolean gate = z <= -WALL && ax <= 7;

        if (gate) {

            buildGate(out, ax, z);

            return true;

        }

        int along = ax > az ? z : x;

        boolean pier = Math.floorMod(along + 4, 15) <= 2;

        if (edge < WALL && !(corner && edge >= WALL - 2)) return false;

        int height = corner ? 10 : pier ? 8 : 6;

        if (corner && edge < WALL && Math.min(ax, az) < WALL - 1) height = 2;

        for (int y = 0; y < height; y++) {

            boolean arrowSlit = pier && !corner && edge == WALL + 1 && Math.floorMod(along + 4, 15) == 1 && y == 4;

            if (arrowSlit) continue;

            if (y == 0) out.put(y, POLISHED_DEEPSLATE);

            else if (y == height - 1) out.put(y, POLISHED_TUFF);

            else if (y == 3 && edge == RADIUS) out.put(y, POLISHED_TUFF);

            else out.put(y, wallStone(x, y, z));

        }

        if (Math.floorMod(along, 4) < 2 && edge == RADIUS) {

            out.put(height, DEEPSLATE_BRICK_WALL);

        }

        return true;

    }



    private void buildGate(BlockColumn out, int across, int z) {

        // The central seven blocks are open from street level through the arch.

        int openHeight = across <= 2 ? 7 : across == 3 ? 6 : 0;

        int height = across >= 4 && across <= 6 ? 10 : 8;

        out.put(-1, COBBLED_DEEPSLATE);

        for (int y = openHeight; y < height; y++) {

            if (across == 5 && y == 5 && z == -RADIUS) continue;

            if (across <= 3 && y == openHeight) out.put(y, POLISHED_TUFF);

            else if (y == 0 || y == height - 1) out.put(y, POLISHED_DEEPSLATE);

            else if (across == 6) out.put(y, CHISELED_TUFF_BRICKS);

            else out.put(y, DEEPSLATE_BRICKS);

        }

        if ((across == 4 || across == 6) && z == -RADIUS) out.put(height, DEEPSLATE_BRICK_WALL);

        if (across == 0 && z == -RADIUS) out.put(height, CHISELED_TUFF);

    }



    private BlockState wallStone(int x, int y, int z) {

        int value = pattern(x * 2 + y, z * 2 - y, 11);

        if (y <= 2 && value < 24) return MOSSY_STONE_BRICKS.defaultBlockState();

        if (value < 12) return CRACKED_DEEPSLATE_BRICKS.defaultBlockState();

        if (value < 31) return TUFF_BRICKS.defaultBlockState();

        return DEEPSLATE_BRICKS.defaultBlockState();

    }



    private int pattern(int x, int z, int salt) {

        int hash = (x * 0x51d7348d + z * 0x197abb51) ^ (int) seed ^ salt * 0x369dea0f;

        hash ^= hash >>> 15;

        return Math.floorMod(hash, 100);

    }



    private static final class BlockColumn implements ShardCityArchitecture.Column {

        private final WorldGenLevel level;

        private final int ground;

        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        private int x, z;



        private BlockColumn(WorldGenLevel level, int ground) {

            this.level = level;

            this.ground = ground;

        }



        void moveTo(int x, int z) { this.x = x; this.z = z; }

        BlockState state(int y) { return level.getBlockState(pos.set(x, ground + y, z)); }

        boolean solid(int y) { return state(y).isSolidRender(); }



        @Override public void put(int y, BlockState state) {

            int absolute = ground + y;

            if (!level.isOutsideBuildHeight(absolute)) level.setBlock(pos.set(x, absolute, z), state, 2);

        }



        @Override public void chest(int y, Direction facing, long seed) {

            put(y, CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing));

            setLoot(seed);

        }



        void setLoot(long seed) {

            if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity chest) chest.setLootTable(HOUSE_LOOT, seed);

        }

    }

}



