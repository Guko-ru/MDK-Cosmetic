package com.mdk.cosmetic.progression;

import com.mdk.cosmetic.progression.NetherLabyrinthPiece.Column;
import java.io.IOException;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import static net.minecraft.world.level.block.Blocks.*;




/** Ward buildings leave the five-block ground lanes and the high patrol corridor continuous. */

final class NetherLabyrinthCamp {

    private static final String TEMPLATES = "/assets/mdkcosmetic/city/cinder_citadel/";

    private static final BlockState HANGING_LANTERN = SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);

    private static final BlockState CRIMSON_EAVE = CRIMSON_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST);

    private static final BlockState WARPED_EAVE = WARPED_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST);



    private NetherLabyrinthCamp() {}



    static boolean build(Column out, int cx, int cz, int u, int v, int detail, boolean supply) {

        if (command(cx, cz) && inside(u, v, 5, 5, 19, 19)) {

            commandHall(out, u, v);

            return true;

        }

        if (inside(u, v, 1, 1, 9, 9)) {

            if (supply) {

                supplyHall(out, u - 1, v - 1);

            } else if (watch(cx, cz)) {

                Templates.WATCH.place(out, u - 1, v - 1, -2);

            } else if (cx >= 8) {

                forge(out, u - 1, v - 1);

            } else if (cz <= 4 || cx >= 4 && cz >= 8) {

                barracks(out, u - 1, v - 1, cz <= 4);

            } else {

                drillingYard(out, u - 1, v - 1);

            }

            return true;

        }

        if (inside(u, v, 15, 15, 22, 22)) {

            if (cx < 7 && cz >= 5) tent(out, u - 15, v - 15, detail < 16);

            else quartermaster(out, u - 15, v - 15, cz <= 4);

            return true;

        }

        return false;

    }



    private static boolean command(int x, int z) {

        return x == 6 && (z == 3 || z == 8) || z == 6 && (x == 3 || x == 8);

    }



    private static boolean watch(int x, int z) {

        return x == 6 && z == 1 || z <= 1 && (x == 1 || x == 4 || x == 9)

                || x == 1 && (z == 5 || z == 9) || x == 10 && (z == 3 || z == 7 || z == 10);

    }



    private static boolean inside(int x, int z, int x0, int z0, int x1, int z1) {

        return x >= x0 && x <= x1 && z >= z0 && z <= z1;

    }



    private static void commandHall(Column out, int u, int v) {

        Templates.COMMAND.place(out, u - 5, v - 5, 7);

        if ((u == 7 || u == 17) && (v == 7 || v == 17)) {

            out.put(-1, CHISELED_POLISHED_BLACKSTONE);

            for (int y = 0; y < 8; y++) {

                out.put(y, y % 3 == 0 ? CHISELED_POLISHED_BLACKSTONE : POLISHED_BLACKSTONE_BRICKS);

            }

        } else if ((u == 9 || u == 15) && (v == 9 || v == 15)) {

            out.put(5, IRON_CHAIN);

            out.put(4, HANGING_LANTERN);

        }

        if (u >= 10 && u <= 14 || v >= 10 && v <= 14) out.put(-1, POLISHED_BLACKSTONE);

    }



    private static void supplyHall(Column out, int x, int z) {

        out.put(-1, POLISHED_BLACKSTONE);

        boolean edge = x == 0 || x == 8 || z == 0 || z == 8;

        boolean entry = (x == 8 && z >= 3 && z <= 5) || (z == 8 && x >= 3 && x <= 5);

        if (edge && !entry) {

            for (int y = 0; y <= 2; y++) out.put(y, y == 0 ? CHISELED_POLISHED_BLACKSTONE : CRIMSON_PLANKS);

        }

        int roof = 3 + Math.min(z, 8 - z) / 2;

        out.put(roof, z % 3 == 1 ? POLISHED_BLACKSTONE_BRICKS : RED_NETHER_BRICKS);

        if (edge && z > 0 && z < 8) for (int y = 3; y < roof; y++) out.put(y, CRIMSON_PLANKS);

        if (inside(x, z, 1, 1, 2, 6) && z % 2 == 0) out.put(0, BARREL);

        if (x == 2 && z == 3) out.put(0, CRAFTING_TABLE);

        if (x == 5 && z == 3) out.put(roof - 1, HANGING_LANTERN);

    }



    private static void barracks(Column out, int x, int z, boolean northern) {

        if (!inside(x, z, 0, 1, 8, 7)) return;

        out.put(-1, northern ? DARK_OAK_PLANKS : CRIMSON_PLANKS);

        boolean shortSide = z == 1 || z == 7;

        boolean longSide = x == 0 || x == 8;

        boolean doorway = x == 8 && z >= 3 && z <= 5;

        if ((shortSide || longSide) && !doorway) {

            out.put(0, POLISHED_BLACKSTONE_BRICKS);

            out.put(1, longSide && z % 3 == 2 ? IRON_BARS : BLACKSTONE);

            out.put(2, STRIPPED_CRIMSON_HYPHAE);

        }

        int height = 3 + Math.min(z - 1, 7 - z);

        out.put(height, northern ? DEEPSLATE_TILES : NETHER_BRICKS);

        if (z == 1 || z == 7) out.put(height, CRIMSON_EAVE.setValue(StairBlock.FACING, z == 1 ? Direction.SOUTH : Direction.NORTH));

        if (shortSide || longSide) for (int y = 3; y < height; y++) out.put(y, CRIMSON_PLANKS);

        if (x == 4 && z == 4) out.put(height - 1, HANGING_LANTERN);

        if ((x == 2 || x == 6) && z == 2) out.put(0, Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.GRAY));

        if (x == 4 && z == 2) out.put(0, SMITHING_TABLE);

    }



    private static void forge(Column out, int x, int z) {

        if (!inside(x, z, 0, 1, 8, 7)) return;

        out.put(-1, POLISHED_BLACKSTONE_BRICKS);

        if (x == 0 || z == 1) {

            for (int y = 0; y < 4; y++) out.put(y, y % 2 == 0 ? POLISHED_BASALT : BLACKSTONE);

        }

        int canopy = x <= 3 ? 6 : 5;

        if (z <= 5) out.put(canopy, x == 8 || z == 5 ? CHISELED_POLISHED_BLACKSTONE : RED_NETHER_BRICKS);

        if (x == 7 && z == 1) {

            for (int y = 0; y <= 5; y++) out.put(y, POLISHED_BASALT);

        }

        if (x == 2 && z == 3) {

            out.put(0, BLAST_FURNACE);

            for (int y = 1; y <= 8; y++) out.put(y, y == 8 ? POLISHED_BLACKSTONE_BRICK_WALL : POLISHED_BASALT);

        }

        if (x == 5 && z == 4) out.put(0, CHIPPED_ANVIL);

        if (x == 3 && z == 2) out.put(0, SMITHING_TABLE);

        if (x == 7 && z == 4) out.put(canopy - 1, HANGING_LANTERN);

    }



    private static void drillingYard(Column out, int x, int z) {

        if (!inside(x, z, 1, 1, 7, 7)) return;

        out.put(-1, x == 1 || x == 7 ? CHISELED_POLISHED_BLACKSTONE : SOUL_SOIL);

        if ((x == 2 || x == 4 || x == 6) && z == 2) {

            out.put(0, POLISHED_BLACKSTONE_BRICK_WALL);

            out.put(1, TARGET);

            out.put(2, RED_NETHER_BRICK_SLAB);

        }

        if (x == 1 && (z == 1 || z == 7)) {

            out.put(0, CHISELED_POLISHED_BLACKSTONE);

            out.put(1, SOUL_LANTERN);

        }

    }



    private static void tent(Column out, int x, int z, boolean crimson) {

        if (!inside(x, z, 0, 0, 7, 6)) return;

        out.put(-1, crimson ? CRIMSON_PLANKS : WARPED_PLANKS);

        int roof = 2 + Math.min(x, 7 - x);

        var canvas = crimson ? Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED) : WARPED_WART_BLOCK;

        out.put(roof, z == 0 || z == 6 ? Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.BLACK) : canvas);

        if ((x == 1 || x == 6) && (z == 1 || z == 5)) {

            out.put(0, POLISHED_BASALT);

            out.put(1, crimson ? CRIMSON_FENCE : WARPED_FENCE);

            out.put(2, crimson ? CRIMSON_FENCE : WARPED_FENCE);

        }

        if ((x == 3 || x == 4) && z == 3) out.put(roof - 1, HANGING_LANTERN);

        if (x == 5 && z >= 2 && z <= 4) out.put(0, crimson ? Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.RED) : Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.CYAN));

        if (x == 1 && z == 4) out.put(0, BARREL);

    }



    private static void quartermaster(Column out, int x, int z, boolean north) {

        if (!inside(x, z, 1, 0, 7, 5)) return;

        out.put(-1, POLISHED_BLACKSTONE);

        if ((x == 1 || x == 7) && (z == 1 || z == 5)) {

            out.put(0, POLISHED_BASALT);

            out.put(1, north ? CRIMSON_FENCE : WARPED_FENCE);

            out.put(2, north ? CRIMSON_FENCE : WARPED_FENCE);

        }

        out.put(3, north ? Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED) : Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.CYAN));

        if (x == 7) out.put(3, north ? CRIMSON_EAVE : WARPED_EAVE);

        if (z == 1 && x > 1 && x < 7 && x % 2 == 0) out.put(0, BARREL);

        if (x == 4 && z == 4) out.put(2, HANGING_LANTERN);

    }



    private static final class Templates {

        static final Template WATCH = Template.load("watch_redoubt");

        static final Template COMMAND = Template.load("command_crown");

    }



    private record Template(int width, int height, int length, BlockState[] blocks) {

        static Template load(String name) {

            try (var input = NetherLabyrinthCamp.class.getResourceAsStream(TEMPLATES + name + ".nbt")) {

                if (input == null) throw new IOException("Missing citadel template");

                var source = NbtIo.readCompressed(input, NbtAccounter.create(128 * 1024));

                var size = source.getListOrEmpty("size");

                int width = size.getIntOr(0, 0), height = size.getIntOr(1, 0), length = size.getIntOr(2, 0);

                var result = new Template(width, height, length, new BlockState[width * height * length]);

                var definition = source.getListOrEmpty("palette");

                var palette = new BlockState[definition.size()];

                for (int i = 0; i < palette.length; i++) {

                    palette[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, definition.getCompoundOrEmpty(i));

                    if (palette[i].isAir()) throw new IOException("Missing block in citadel template " + name);

                }

                var entries = source.getListOrEmpty("blocks");

                for (int i = 0; i < entries.size(); i++) {

                    var entry = entries.getCompoundOrEmpty(i);

                    var pos = entry.getListOrEmpty("pos");

                    result.blocks[result.index(pos.getIntOr(0, 0), pos.getIntOr(1, 0), pos.getIntOr(2, 0))] = palette[entry.getIntOr("state",0)];

                }

                return result;

            } catch (IOException ex) {

                throw new IllegalStateException("Could not read the built-in citadel template " + name, ex);

            }

        }



        private int index(int x, int y, int z) { return (x * length + z) * height + y; }



        void place(Column out, int x, int z, int base) {

            if (x < 0 || x >= width || z < 0 || z >= length) return;

            for (int y = 0; y < height; y++) {

                var state = blocks[index(x, y, z)];

                if (state != null) out.put(base + y, state);

            }

        }

    }

}

