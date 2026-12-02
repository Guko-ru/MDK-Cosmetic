package com.mdk.cosmetic.progression;



import net.minecraft.world.level.block.Blocks;
import static net.minecraft.world.level.block.Blocks.*;



import net.minecraft.core.BlockPos;

import net.minecraft.core.Direction;

import net.minecraft.core.component.DataComponents;

import net.minecraft.core.registries.Registries;

import net.minecraft.world.item.DyeColor;

import net.minecraft.world.item.ItemStack;

import net.minecraft.world.item.Items;

import net.minecraft.world.level.block.entity.BannerBlockEntity;

import net.minecraft.world.level.block.entity.BannerPatternLayers;

import net.minecraft.world.level.block.entity.BannerPatterns;

import net.minecraft.world.level.WorldGenLevel;

import net.minecraft.world.level.block.Block;

import net.minecraft.world.level.block.state.BlockState;

import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import net.minecraft.world.level.block.state.properties.SlabType;



/** A walkable copper pavilion, navigator's instrument, cargo shelter and arrival pier. */

final class VoidTradingPost {

    private VoidTradingPost() {}



    static Block stratum(int x, int y, int z, int depth, int crest, long pattern) {

        if (y == crest - 1 && (pattern & 7) < 2) return END_STONE;

        int seam = Math.floorMod(x + z / 2 - y, 19);

        if (seam == 0 && y > -depth + 1 && (pattern & 3) != 0) return AMETHYST_BLOCK;

        if ((seam == 1 || seam == 18) && y > -10) return CALCITE;

        if (seam > 12 && y < -2) return BASALT;

        return y > -4 && seam < 7 ? TUFF : DEEPSLATE;

    }



    static Block paving(int x, int z, double radius, long pattern) {

        int a = Math.abs(x), b = Math.abs(z - 8);

        if (x == 0 && z == 0) return PURPUR_BLOCK;

        if (a + b <= 5 && (a * b <= 2 || a == 2 && b == 2)) {

            if (a == 0 && b == 0) return Blocks.CUT_COPPER.waxed().oxidized();

            return x == 0 || z == 8 ? PURPUR_PILLAR : CRYING_OBSIDIAN;

        }

        if (z > 13 && a <= 2) return SPRUCE_PLANKS;

        if (a < 9 && z >= -11 && z <= 14)

            return a == 8 || z == -11 || z == 14 ? PURPUR_PILLAR : SMOOTH_SANDSTONE;

        if ((x + 14) * (x + 14) + z * z < 30 || x >= 10 && x <= 17 && Math.abs(z) <= 5)

            return PURPUR_BLOCK;

        if (radius < .63) return (pattern & 7) < 2 ? SMOOTH_SANDSTONE : END_STONE_BRICKS;

        if (radius > .72 && radius < .9 && (pattern & 15) < 3) return GRASS_BLOCK;

        return (pattern & 7) == 0 ? CALCITE : END_STONE;

    }



    private record Column(WorldGenLevel world, BlockPos.MutableBlockPos cursor, int x, int y, int z) {

        void put(int height, Block block) { put(height, block.defaultBlockState()); }

        void put(int height, BlockState state) { world.setBlock(cursor.set(x, y + height, z), state, Block.UPDATE_CLIENTS); }

        void range(int start, int end, Block material) { for (int h = start; h <= end; h++) put(h, material); }

        void standard(int height, Direction facing) {

            put(height, Blocks.WALL_BANNER.pick(net.minecraft.world.item.DyeColor.PURPLE).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing));

            if (world.getBlockEntity(cursor) instanceof BannerBlockEntity banner) {

                var registry = world.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);

                var stack = new ItemStack(Items.BANNER.pick(net.minecraft.world.item.DyeColor.PURPLE));

                stack.set(DataComponents.BANNER_PATTERNS, new BannerPatternLayers.Builder()

                        .addIfRegistered(registry, BannerPatterns.BORDER, DyeColor.ORANGE)

                        .addIfRegistered(registry, BannerPatterns.RHOMBUS_MIDDLE, DyeColor.YELLOW)

                        .addIfRegistered(registry, BannerPatterns.CIRCLE_MIDDLE, DyeColor.PURPLE).build());

                banner.applyComponentsFromItemStack(stack);

                banner.setChanged();

            }

        }

        void hangingLamp(int beam) {

            put(beam - 1, IRON_CHAIN);

            put(beam - 2, LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));

        }

    }



    static void buildColumn(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int ground, int z, int dx, int dz) {

        var col = new Column(level, pos, x, ground, z);

        int a = Math.abs(dx), b = Math.abs(dz + 3);

        if (a <= 9 && b <= 9) pavilion(col, dx, dz + 3);

        if (a == 6 && (dz == 9 || dz == 14)) {

            col.put(1, Blocks.CUT_COPPER.waxed().weathered());

            col.put(2, LANTERN);

        }

        if (dx >= -19 && dx <= -9 && dz >= -5 && dz <= 5) observatory(col, dx + 14, dz);

        if (dx >= 10 && dx <= 18 && dz >= -5 && dz <= 5) cargo(col, dx - 14, dz);

        if (dz >= 14 && a <= 2) pier(level, pos, x, ground, z, dx, dz);

    }



    private static void pavilion(Column c, int x, int z) {

        int a = Math.abs(x), b = Math.abs(z), r = Math.max(a,b);

        if (a == 6 && b == 6) {

            c.put(1, PURPUR_BLOCK);

            c.put(2, POLISHED_BLACKSTONE_BRICKS);

            c.range(3, 6, STRIPPED_DARK_OAK_LOG);

        }

        if ((a == 6 && b <= 6) || (b == 6 && a <= 6)) {

            c.put(6, DARK_OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS,

                    a == 6 ? Direction.Axis.Z : Direction.Axis.X));

            if (Math.min(a,b) == 4) c.hangingLamp(6);

            if (Math.min(a,b) == 5)

                c.put(5, DARK_OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,

                        a == 5 ? (x < 0 ? Direction.WEST : Direction.EAST) : (z < 0 ? Direction.NORTH : Direction.SOUTH))

                        .setValue(BlockStateProperties.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));

        }

        if (a == 6 && z == 7) c.standard(5, Direction.SOUTH);

        if (a == 6 && z == -7) c.standard(5, Direction.NORTH);

        if (z == -5 && a <= 3) {

            c.put(1, a == 3 ? BARREL : DARK_OAK_PLANKS);

            c.put(2, a == 3 ? LANTERN : a == 1 ? BOOKSHELF : DARK_OAK_SLAB);

        }

        if (z == -6 && a < 6) {

            c.put(1, POLISHED_BLACKSTONE_BRICKS);

            if (a >= 3 && a < 5) c.range(2, 3, BOOKSHELF);

            if (a == 5) c.range(2,5, STRIPPED_SPRUCE_LOG);

            if (a <= 4) c.put(4, DARK_OAK_SLAB);

            if (a == 0) c.put(5, Blocks.CHISELED_COPPER.weathering().unaffected());

        }

        if (z == 1 && x >= 2 && x <= 4) {

            c.put(1, x == 3 ? CARTOGRAPHY_TABLE : BARREL);

            c.put(2, x == 2 ? POTTED_BLUE_ORCHID : x == 3 ? Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.WHITE) : LANTERN);

        }

        if (r > 8) {

            if (a == 9 && b == 9) c.put(8, Blocks.CUT_COPPER_SLAB.waxed().unaffected());

            else if (r == 9 && Math.min(a,b) >= 7) c.put(7, Blocks.CUT_COPPER.waxed().unaffected());

            return;

        }

        boolean ridge = a == b;

        int y = 7 + (8-r)/2;

        if (r == 8 && !ridge) c.put(6, DARK_OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));

        var slab = ridge || r == 8 ? Blocks.CUT_COPPER_SLAB.waxed().unaffected() : Blocks.CUT_COPPER_SLAB.waxed().oxidized();

        var block = ridge || r == 8 ? Blocks.CUT_COPPER.waxed().unaffected() : Blocks.CUT_COPPER.waxed().oxidized();

        if ((r & 1) == 1) c.put(y, block); else c.put(y, slab);

        if (r <= 2) {

            c.put(10, Blocks.CUT_COPPER.waxed().weathered());

            c.put(11, a == b ? Blocks.CUT_COPPER.waxed().exposed() : r == 2 ? TINTED_GLASS : SEA_LANTERN);

            c.put(12, r == 2 ? Blocks.CUT_COPPER_SLAB.waxed().unaffected() : Blocks.CUT_COPPER.waxed().oxidized());

            if (r == 0) {

                c.put(13, GOLD_BLOCK);

                c.put(14, Blocks.LIGHTNING_ROD.weathering().unaffected());

            }

        }

    }



    private static void observatory(Column c, int x, int z) {

        int a = Math.abs(x);

        if (z == 0) {

            if (a <= 2) c.put(1, POLISHED_BLACKSTONE_BRICKS);

            if (a == 0) c.put(2, Blocks.CUT_COPPER.waxed().unaffected());

            for (int h = 2; h <= 8; h++) {

                int b = Math.abs(h-5);

                if ((a == 3 && b<=1) || (b == 3 && a <= 1) || (a == 2 && b == 2)) c.put(h, Blocks.CUT_COPPER.waxed().unaffected());

                else if (a == 2 && b == 3) c.put(h, Blocks.CUT_COPPER_SLAB.waxed().unaffected().defaultBlockState().setValue(

                        BlockStateProperties.SLAB_TYPE, h > 5 ? SlabType.BOTTOM : SlabType.TOP));

                else if (a == 0 && b == 0) c.put(h, SEA_LANTERN);

                else if (a <= 2 && b == 0) c.put(h, Blocks.LIGHTNING_ROD.weathering().unaffected().defaultBlockState()

                        .setValue(BlockStateProperties.FACING, x < 0 ? Direction.EAST : Direction.WEST));

                else if (a == 0 && b < 3) c.put(h, IRON_CHAIN);

            }

        } else if (z == 3) {

            if (x == -1) c.put(1, CARTOGRAPHY_TABLE);

            if (x == 0) c.put(1, LECTERN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));

            if (x == 1) { c.put(1, BARREL); c.put(2, LANTERN); }

        }

    }



    private static void cargo(Column c, int x, int z) {

        int a = Math.abs(x), b = Math.abs(z);

        if (a == 3 && b == 3) {

            c.range(1,3, STRIPPED_SPRUCE_LOG);

            c.put(4, DARK_OAK_PLANKS);

        }

        if (a <= 4 && b <= 4) {

            int roof = a >= 3 ? 4 : 5;

            c.put(roof, (Math.abs(z) & 2) == 0 ? Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.PURPLE) : Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.MAGENTA));

            if (z == 4 && (x & 1) == 0) c.put(roof - 1, CRIMSON_TRAPDOOR.defaultBlockState()

                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)

                    .setValue(BlockStateProperties.OPEN, true)

                    .setValue(BlockStateProperties.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));

            if (b == 0 && a == 0) c.put(roof + 1, SPRUCE_SLAB);

        }

        if (b < 3 && (a == 2 || z == -2 && a < 2)) {

            c.put(1, BARREL);

            if (z <= 0 && x != 0) c.put(2, z == -2 ? BARREL : SPRUCE_SLAB);

        }

        if (x == 0 && z == 2) c.hangingLamp(5);

    }



    static void pier(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int ground, int z, int dx, int dz) {

        var c = new Column(level, pos, x, ground, z);

        c.put(0, SPRUCE_PLANKS);

        if (Math.abs(dx) != 2) return;

        if (dz == 14 || dz == 19) {

            c.range(-3, 1, STRIPPED_SPRUCE_LOG);

            c.put(2, LANTERN);

        } else c.put(1, SPRUCE_SLAB);

    }

}

