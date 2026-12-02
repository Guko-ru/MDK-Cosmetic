package com.mdk.cosmetic.city;

import net.minecraft.world.level.block.Blocks;
import static net.minecraft.world.level.block.Blocks.*;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Architectural details written one column at a time so parcel generation never crosses chunk bounds. */
final class ShardCityArchitecture {
    interface Column {
        void put(int y, BlockState state);
        void chest(int y, Direction facing, long seed);
        default void put(int y, Block block) { put(y, block.defaultBlockState()); }
    }

    private record Materials(Block base, Block wall, Block post, Block roof, StairBlock eaves,
            Block floor, Block door, Block glass, Block trim) {}

    private static final Materials[] MATERIALS = {
        new Materials(COBBLESTONE, SPRUCE_PLANKS, STRIPPED_DARK_OAK_LOG, DARK_OAK_PLANKS, (StairBlock) DARK_OAK_STAIRS, SPRUCE_PLANKS, SPRUCE_DOOR, Blocks.STAINED_GLASS_PANE.pick(net.minecraft.world.item.DyeColor.GRAY), POLISHED_ANDESITE),
        new Materials(MOSSY_COBBLESTONE, CALCITE, STRIPPED_SPRUCE_LOG, DEEPSLATE_TILES, (StairBlock) DEEPSLATE_TILE_STAIRS, DARK_OAK_PLANKS, DARK_OAK_DOOR, Blocks.STAINED_GLASS_PANE.pick(net.minecraft.world.item.DyeColor.LIGHT_GRAY), TUFF_BRICKS),
        new Materials(COBBLED_DEEPSLATE, TUFF_BRICKS, POLISHED_TUFF, DEEPSLATE_TILES, (StairBlock) DEEPSLATE_TILE_STAIRS, SPRUCE_PLANKS, DARK_OAK_DOOR, Blocks.STAINED_GLASS_PANE.pick(net.minecraft.world.item.DyeColor.BLACK), CRACKED_DEEPSLATE_BRICKS),
        new Materials(STONE_BRICKS, MUD_BRICKS, STRIPPED_SPRUCE_LOG, SPRUCE_PLANKS, (StairBlock) SPRUCE_STAIRS, OAK_PLANKS, SPRUCE_DOOR, Blocks.STAINED_GLASS_PANE.pick(net.minecraft.world.item.DyeColor.BROWN), POLISHED_TUFF),
        new Materials(COBBLESTONE, BRICKS, STRIPPED_DARK_OAK_LOG, DARK_PRISMARINE, (StairBlock) DARK_PRISMARINE_STAIRS, DARK_OAK_PLANKS, DARK_OAK_DOOR, Blocks.STAINED_GLASS_PANE.pick(net.minecraft.world.item.DyeColor.GRAY), POLISHED_ANDESITE),
        new Materials(ANDESITE, OAK_PLANKS, STRIPPED_SPRUCE_LOG, MUD_BRICKS, (StairBlock) MUD_BRICK_STAIRS, SPRUCE_PLANKS, OAK_DOOR, Blocks.STAINED_GLASS_PANE.pick(net.minecraft.world.item.DyeColor.BROWN), STONE_BRICKS),
        new Materials(TUFF, STONE_BRICKS, POLISHED_DEEPSLATE, DEEPSLATE_BRICKS, (StairBlock) DEEPSLATE_BRICK_STAIRS, SPRUCE_PLANKS, DARK_OAK_DOOR, Blocks.STAINED_GLASS_PANE.pick(net.minecraft.world.item.DyeColor.BLACK), CHISELED_TUFF_BRICKS),
        new Materials(MOSSY_STONE_BRICKS, MANGROVE_PLANKS, STRIPPED_DARK_OAK_LOG, BRICKS, (StairBlock) BRICK_STAIRS, DARK_OAK_PLANKS, DARK_OAK_DOOR, Blocks.STAINED_GLASS_PANE.pick(net.minecraft.world.item.DyeColor.BROWN), POLISHED_TUFF)
    };

    private ShardCityArchitecture() {}

    static void build(ShardCityLayout.Parcel parcel, int x, int z, Column out) {
        int u = parcel.u(x, z), v = parcel.v(x, z);
        if (parcel.site() == ShardCityLayout.Site.HOUSE) house(parcel, out, u, v);
        else landmark(parcel, out, u, v);
    }

    private static void house(ShardCityLayout.Parcel p, Column out, int u, int v) {
        int style = p.style();
        var m = MATERIALS[style];
        int width = p.localWidth(), depth = p.localDepth();
        boolean upperFloor = width >= 5 && depth >= 7 && (style >= 4 || (p.seed() & 3) == 0);
        int roofline = upperFloor ? 8 : 4;
        boolean side = u == 0 || u == width - 1;
        boolean end = v == 0 || v == depth - 1;
        boolean corner = side && end;
        int door = width / 2;
        out.put(-1, side || end ? m.base : m.floor);

        if (side || end) {
            for (int y = 0; y < roofline; y++) {
                if (v == 0 && u == door && y < 2) {
                    out.put(y, m.door.defaultBlockState()
                            .setValue(DoorBlock.FACING, p.door())
                            .setValue(DoorBlock.HALF, y == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER));
                    continue;
                }
                int floorY = y % 4;
                boolean window = floorY == 2 && !corner && (side ? v % 3 == 1 : u % 3 == 1) && (u != door || y >= 4 || v != 0);
                Block block;
                if (corner || floorY == 3) block = m.post;
                else if (floorY == 0) block = y == 0 ? m.base : m.trim;
                else if (window) block = m.glass;
                else block = m.wall;
                out.put(y, block);
            }
        } else {
            if (upperFloor) upperFloor(p, out, m, u, v, width, depth);
            furnish(p, out, u, v, width, depth);
        }
        roof(p, out, m, u, v, width, depth, roofline);
    }

    private static void upperFloor(ShardCityLayout.Parcel p, Column out, Materials m, int u, int v, int width, int depth) {
        if (u == 1 && v <= 4) {
            out.put(v - 1, SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, p.rotate(Direction.SOUTH)));
            if (v > 1) out.put(v - 2, m.floor);
            return;
        }
        out.put(3, m.floor);
        if (u == width - 2 && v == depth - 2) out.put(4, BOOKSHELF);
        if (u == width - 2 && v == 1) out.put(4, BARREL);
        if (u == 2 && v == depth - 2) out.put(4, Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.GRAY));
    }

    private static void furnish(ShardCityLayout.Parcel p, Column out, int u, int v, int width, int depth) {
        int back = depth - 2;
        int right = width - 2;
        if (u == right && v == back && randomPercent(p.seed()) < 30) {
            out.chest(0, p.door(), p.seed() ^ 0x83CF4A3L);
            return;
        }
        if (u == 1 && v <= 4) return; // staircase aisle and circulation
        if (v == back) {
            Block block = switch (p.style()) {
                case 0 -> u % 2 == 0 ? CRAFTING_TABLE : BARREL;
                case 1 -> u % 2 == 0 ? FURNACE : SMOKER;
                case 2 -> u % 2 == 0 ? SMITHING_TABLE : BLAST_FURNACE;
                case 3 -> u % 2 == 0 ? LOOM : Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE);
                case 4 -> u % 2 == 0 ? BOOKSHELF : CHISELED_BOOKSHELF;
                case 5 -> u % 2 == 0 ? FLETCHING_TABLE : BARREL;
                case 6 -> u % 2 == 0 ? CHIPPED_ANVIL : SMITHING_TABLE;
                default -> u % 2 == 0 ? BREWING_STAND : CRAFTING_TABLE;
            };
            BlockState state = block.defaultBlockState();
            if (state.hasProperty(FurnaceBlock.FACING)) state = state.setValue(FurnaceBlock.FACING, p.door());
            out.put(0, state);
            if (p.style() == 4) out.put(1, BOOKSHELF);
        }
        if (u == right && v == 2) {
            if (p.style() == 2 || p.style() == 6) out.put(0, DAMAGED_ANVIL);
            else if (p.style() % 3 == 0) out.put(0, FLOWER_POT);
            else out.put(0, COBWEB);
        }
        if (u == 2 && v == 1 && (p.seed() & 1) == 0) out.put(0, Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.BROWN));
    }

    private static void roof(ShardCityLayout.Parcel p, Column out, Materials m, int u, int v, int width, int depth, int roofline) {
        int style = p.style();
        boolean alongDepth = style % 2 == 0;
        int cross = alongDepth ? u : v;
        int span = alongDepth ? width : depth;
        boolean gable = alongDepth ? v == 0 || v == depth - 1 : u == 0 || u == width - 1;
        int height = switch (style) {
            case 2, 6 -> 0;
            case 3 -> (span - 1 - cross) / 2;
            case 5 -> Math.min(cross, span - 1 - cross) / 2;
            default -> Math.min(cross, span - 1 - cross);
        };
        if (gable) for (int y = 0; y < height; y++) out.put(roofline + y, m.wall);
        boolean flat = style == 2 || style == 6;
        Direction uphill = alongDepth
                ? cross < span / 2 ? Direction.EAST : Direction.WEST
                : cross < span / 2 ? Direction.SOUTH : Direction.NORTH;
        if (flat || style == 3 || (span % 2 == 1 && cross == span / 2)) out.put(roofline + height, m.roof);
        else out.put(roofline + height, m.eaves.defaultBlockState().setValue(StairBlock.FACING, p.rotate(uphill)));
        if (flat && (u == 0 || u == width - 1 || v == 0 || v == depth - 1) && (u + v) % 3 != 0)
            out.put(roofline + 1, style == 6 ? DEEPSLATE_BRICK_WALL : TUFF_BRICK_WALL);
        if ((style == 1 || style == 4) && u == width - 2 && v == depth - 2) {
            out.put(roofline + height, BRICKS);
            out.put(roofline + height + 1, BRICKS);
            out.put(roofline + height + 2, BRICK_SLAB);
        }
    }

    private static int randomPercent(long seed) { return (int) Math.floorMod(seed, 100L); }

    private static void landmark(ShardCityLayout.Parcel p, Column out, int u, int v) {
        int w = p.localWidth(), d = p.localDepth();
        int x = u - w / 2, z = v - d / 2;
        boolean edge = u == 0 || v == 0 || u == w - 1 || v == d - 1;
        switch (p.site()) {
            case PARK -> {
                if (Math.abs(x) + Math.abs(z) <= 2) out.put(-1, COARSE_DIRT);
                if (x == 0 && z == 0) for (int y = 0; y < 5; y++) out.put(y, OAK_LOG);
                if (Math.abs(x) + Math.abs(z) <= 3) {
                    out.put(4, OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
                    if (Math.abs(x) + Math.abs(z) <= 1) out.put(5, OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
                }
                if (z == -2 && Math.abs(x) <= 1) out.put(0, SPRUCE_SLAB);
                if (edge && (u + v) % 5 == 2) out.put(0, MOSS_CARPET);
            }
            case MINE -> mine(p, out, u, v, w, d);
            case WELL -> {
                if (Math.abs(x) <= 2 && Math.abs(z) <= 2) out.put(-1, MOSSY_STONE_BRICKS);
                if (Math.max(Math.abs(x), Math.abs(z)) == 1) out.put(0, MOSSY_COBBLESTONE_WALL);
                if (x == 0 && z == 0) {
                    out.put(-1, COBWEB);
                    out.put(-2, CAULDRON);
                }
            }
            case MARKET -> {
                if ((u + v) % 3 == 0) out.put(-1, MUD_BRICKS);
                if (Math.abs(x) <= 1 && z == 1) out.put(0, SPRUCE_SLAB);
                if (Math.abs(x) == 1 && z == 1) {
                    out.put(1, DARK_OAK_FENCE);
                    out.put(2, Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.BROWN));
                }
                if (x == 0 && z == 1) out.put(2, Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.GRAY));
                if (edge && (u + v) % 4 == 3) out.put(0, BARREL);
            }
            case FORGE -> {
                out.put(-1, POLISHED_TUFF);
                if (x == 0 && z == 0) out.put(0, CHIPPED_ANVIL);
                if (z == 1 && Math.abs(x) <= 1) out.put(0, x == 0 ? BLAST_FURNACE : SMITHING_TABLE);
                if (z == 2) out.put(0, COBBLESTONE_WALL);
            }
            case GRAVES -> {
                if ((u + v) % 4 == 0 && !edge) {
                    out.put(-1, PODZOL);
                    out.put(0, MOSSY_STONE_BRICK_SLAB);
                }
                if (edge && (u + v) % 3 == 0) out.put(0, MOSSY_COBBLESTONE_WALL);
                if (x == 0 && z == 0) out.put(0, POLISHED_TUFF_SLAB);
            }
            default -> {}
        }
    }

    private static void mine(ShardCityLayout.Parcel p, Column out, int u, int v, int width, int depth) {
        int center = width / 2;
        if (Math.abs(u - center) <= 2) out.put(-1, COARSE_DIRT);
        if (Math.abs(u - center) <= 1 && v >= 1 && v < depth - 1) {
            int step = Math.min(5, v);
            for (int y = -step; y < 0; y++) out.put(y, AIR);
            out.put(-step - 1, COBBLESTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, p.door()));
            if (v == depth - 2) out.put(-step, COBWEB);
        }
        if (v == 1 && Math.abs(u - center) == 2) {
            out.put(0, STRIPPED_DARK_OAK_LOG);
            out.put(1, STRIPPED_DARK_OAK_LOG);
        }
        if (v == 1 && Math.abs(u - center) <= 2) out.put(2, DARK_OAK_PLANKS);
        if (v == depth - 1 && u == center) {
            out.put(0, BARREL);
            out.put(1, COBWEB);
        }
    }
}

