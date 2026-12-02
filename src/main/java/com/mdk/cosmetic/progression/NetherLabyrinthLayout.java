package com.mdk.cosmetic.progression;

import net.minecraft.util.RandomSource;

/** Connected 12×12 ward plan with deterministic extra passages and ten distinct supply huts. */
final class NetherLabyrinthLayout {
    static final int CELLS = 12;
    static final int CELL = 25;
    static final int SIZE = CELLS * CELL;
    static final int HALF = SIZE / 2;
    static final int NORTH = 0, EAST = 1, SOUTH = 2, WEST = 3;
    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DZ = {-1, 0, 1, 0};
    private final int[] exits = new int[CELLS * CELLS];
    private final boolean[] chests = new boolean[CELLS * CELLS];

    NetherLabyrinthLayout(long seed) {
        RandomSource random = RandomSource.create(seed);
        buildPassages(random);
        assignChests(random);
    }

    boolean exit(int x, int z, int direction) {
        return (exits[index(x, z)] & 1 << direction) != 0;
    }

    boolean chest(int x, int z) {
        return chests[index(x, z)];
    }

    static boolean arena(int x, int z) {
        return (x == 5 || x == 6) && (z == 5 || z == 6);
    }

    private static int index(int x, int z) {
        return z * CELLS + x;
    }

    private static boolean withinCells(int x, int z) {
        return x >= 0 && x < CELLS && z >= 0 && z < CELLS;
    }

    private void connect(int x, int z, int direction) {
        exits[index(x, z)] |= 1 << direction;
        int tx = x + DX[direction], tz = z + DZ[direction];
        if (withinCells(tx, tz)) exits[index(tx, tz)] |= 1 << (direction + 2 & 3);
    }

    private void buildPassages(RandomSource random) {
        boolean[] visited = new boolean[exits.length];
        int[] stack = new int[exits.length];
        int[] choices = new int[4];
        stack[0] = index(6, 6);
        visited[stack[0]] = true;
        int top = 0;
        while (top >= 0) {
            int x = stack[top] % CELLS, z = stack[top] / CELLS;
            int count = 0;
            for (int d = 0; d < DX.length; d++) {
                int tx = x + DX[d], tz = z + DZ[d];
                if (withinCells(tx, tz) && !visited[index(tx, tz)]) choices[count++] = d;
            }
            if (count == 0) {
                top--;
            } else {
                int d = choices[random.nextInt(count)];
                connect(x, z, d);
                int next = index(x + DX[d], z + DZ[d]);
                visited[next] = true;
                stack[++top] = next;
            }
        }
        for (int i = 0; i < 28; i++) {
            int x = random.nextInt(CELLS), z = random.nextInt(CELLS), direction = random.nextInt(4);
            if (withinCells(x + DX[direction], z + DZ[direction])) connect(x, z, direction);
        }
        connect(5, 5, EAST);
        connect(5, 5, SOUTH);
        connect(6, 5, SOUTH);
        connect(5, 6, EAST);
        connect(6, 0, NORTH);
        connect(CELLS - 1, 6, EAST);
        connect(6, CELLS - 1, SOUTH);
        connect(0, 6, WEST);
    }

    private void assignChests(RandomSource random) {
        int[] pool = new int[exits.length - 4];
        int count = 0;
        for (int i = 0; i < exits.length; i++) {
            if (!arena(i % CELLS, i / CELLS)) pool[count++] = i;
        }
        for (int i = 0; i < 10; i++) {
            int selected = i + random.nextInt(pool.length - i);
            chests[pool[selected]] = true;
            pool[selected] = pool[i];
        }
    }
}
