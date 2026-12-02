package com.mdk.cosmetic.endcity;

import java.util.Arrays;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import static net.minecraft.world.level.block.Blocks.*;




/** Graded cuts and tapered decks for the authored blocks of the City of Archons. */

final class ArchonCityTerrain {

    static final int RADIUS = ArchonCityPlan.RADIUS + 12;

    private static final int DIAMETER = 2 * RADIUS + 1;

    private static final int[] GRADE = {-1, 0, 1, 2, 3, 5, 7, 10, 13, 17, 23, 31};

    private static final byte[] FROM_CITY = distances(true);

    private static final byte[] FROM_VOID = distances(false);



    private ArchonCityTerrain() {}



    static void sculpt(ArchonCityPiece.Column column, int x, int z) {

        int distance = FROM_CITY[index(x,z)];

        if (distance >= GRADE.length) return;

        int cap = GRADE[distance];

        int surface = column.surface() - column.base;

        for (int y = surface - 1; y > cap; y--) {

            BlockState state = column.state(y);

            if (geology(state) || state.is(CHORUS_PLANT) || state.is(CHORUS_FLOWER)) column.put(y, AIR);

        }

    }



    static void foundation(ArchonCityPiece.Column column, int x, int z, Block floor) {

        column.put(-1, floor);

        if (column.state(-2).blocksMotion()) return;

        int edgeDistance = FROM_VOID[index(x,z)];

        int minimum = Math.max(ArchonCityPlan.LOWER, -2 - edgeDistance);

        // Hang a shallow stone deck over void. Meet nearby existing terrain inside wider courts and lots.

        int margin = Math.min(5, 1 + edgeDistance);

        int anchor = Math.max(ArchonCityPlan.LOWER, minimum - margin);

        for (int y = -3; y >= anchor; y--) {

            if (column.state(y).blocksMotion()) {

                minimum = y + 1;

                break;

            }

        }

        for (int y = -2; y >= minimum; y--) column.put(y, END_STONE);

    }



    static int bridgePier(ArchonCityPiece.Column column) {

        for (int y = 10; y >= ArchonCityPlan.LOWER; y--) {

            if (column.state(y).blocksMotion()) return y + 1;

        }

        return 8;

    }



    private static boolean geology(BlockState state) {

        if (state.isAir()) return false;

        Block block = state.getBlock();

        return block == END_STONE || block == Ores.COLLECTOR || block == Ores.OPAL;

    }



    private static final class Ores {

        private static final Block COLLECTOR = BuiltInRegistries.BLOCK.getValue(EndCityRegistry.id("collector_ore_end_stone"));

        private static final Block OPAL = BuiltInRegistries.BLOCK.getValue(EndCityRegistry.id("void_opal_ore"));

    }



    private static int index(int x, int z) {

        return (z + RADIUS) * DIAMETER + x + RADIUS;

    }



    private static byte[] distances(boolean fromGround) {

        var result = new byte[DIAMETER * DIAMETER];

        Arrays.fill(result, Byte.MAX_VALUE);

        var queue = new int[result.length];

        int tail = 0;

        for (int z = -RADIUS; z <= RADIUS; z++) {

            for (int x = -RADIUS; x <= RADIUS; x++) {

                if (ArchonCityPiece.ground(x,z,true) != fromGround) continue;

                int index = index(x,z);

                result[index] = 0;

                queue[tail++] = index;

            }

        }

        for (int head = 0; head < tail; head++) {

            int index = queue[head];

            byte next = (byte) (result[index] + 1);

            if (index % DIAMETER > 0) tail = offer(result, queue, tail, index - 1, next);

            if (index % DIAMETER < DIAMETER - 1) tail = offer(result, queue, tail, index + 1, next);

            if (index >= DIAMETER) tail = offer(result, queue, tail, index - DIAMETER, next);

            if (index < result.length - DIAMETER) tail = offer(result, queue, tail, index + DIAMETER, next);

        }

        return result;

    }



    private static int offer(byte[] result, int[] queue, int tail, int index, byte distance) {

        if (result[index] != Byte.MAX_VALUE) return tail;

        result[index] = distance;

        queue[tail] = index;

        return tail + 1;

    }

}

