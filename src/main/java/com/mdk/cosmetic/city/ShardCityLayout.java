package com.mdk.cosmetic.city;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

/** City parcels fit inside a continuous network of five-block roads. */
final class ShardCityLayout {
    static final int EDGE = 77;
    private static final int DIAMETER = EDGE * 2 + 1;
    private static final int COLUMNS = 11;
    private static final int ROWS = 10;
    private static final int PITCH = 13;
    private static final int WEST = -71;
    private static final int NORTH = -65;
    private static final int HALF_ROAD = 2;
    // Includes the apron and the extra cells considered when fitting a parcel.
    private static final int BEND_LIMIT = EDGE + 16;
    private static final int[] X_BENDS = new int[2 * BEND_LIMIT + 1];
    private static final int[] Z_BENDS = new int[2 * BEND_LIMIT + 1];
    static {
        for (int i = -BEND_LIMIT; i <= BEND_LIMIT; i++) {
            X_BENDS[i + BEND_LIMIT] = (int) Math.round(2.5 * Math.sin(i * .082) + 1.0 * Math.sin(i * .15));
            Z_BENDS[i + BEND_LIMIT] = (int) Math.round(3.4 * Math.sin(i * .081) + .8 * Math.sin(i * .133));
        }
    }
    private final Parcel[] land = new Parcel[DIAMETER * DIAMETER];
    private final List<Parcel> houses = new ArrayList<>();

    enum Site { HOUSE, PARK, MINE, WELL, MARKET, FORGE, GRAVES }

    record Parcel(int left, int top, int width, int depth, Direction door, Site site, int style, long seed) {
        int right() { return left + width - 1; }
        int bottom() { return top + depth - 1; }
        int localWidth() { return door.getAxis() == Direction.Axis.X ? depth : width; }
        int localDepth() { return door.getAxis() == Direction.Axis.X ? width : depth; }

        int u(int x, int z) {
            return switch (door) {
                case EAST -> z - top;
                case WEST -> bottom() - z;
                case SOUTH -> right() - x;
                default -> x - left;
            };
        }

        int v(int x, int z) {
            return switch (door) {
                case EAST -> right() - x;
                case WEST -> x - left;
                case SOUTH -> bottom() - z;
                default -> z - top;
            };
        }

        Direction rotate(Direction localDirection) {
            return Direction.from2DDataValue(localDirection.get2DDataValue() + door.get2DDataValue() - Direction.NORTH.get2DDataValue());
        }

        BlockPos entrance(BlockPos center) {
            int across = localWidth() / 2;
            return switch (door) {
                case EAST -> center.offset(right(), 0, top + across);
                case WEST -> center.offset(left, 0, bottom() - across);
                case SOUTH -> center.offset(right() - across, 0, bottom());
                default -> center.offset(left + across, 0, top);
            };
        }
    }

    ShardCityLayout(long seed) {
        var random = RandomSource.create(seed);
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                Parcel parcel = place(col, row, random.nextLong());
                if (parcel.site == Site.HOUSE) houses.add(parcel);
                for (int x = parcel.left; x <= parcel.right(); x++) {
                    for (int z = parcel.top; z <= parcel.bottom(); z++) land[index(x, z)] = parcel;
                }
            }
        }
    }

    Parcel at(int x, int z) {
        return Math.abs(x) > EDGE || Math.abs(z) > EDGE ? null : land[index(x, z)];
    }

    List<BlockPos> entrances(BlockPos center) {
        return houses.stream().map(parcel -> parcel.entrance(center)).toList();
    }

    private static int index(int x, int z) { return (x + EDGE) * DIAMETER + z + EDGE; }

    private static Parcel place(int col, int row, long seed) {
        var random = RandomSource.create(seed);
        Site site = site(col, row);
        int targetWidth = site == Site.HOUSE ? 6 + random.nextInt(3) : 9;
        int targetDepth = site == Site.HOUSE ? 6 + random.nextInt(3) : 9;
        Direction face = Direction.from2DDataValue(random.nextInt(4));
        int nominalX = WEST + PITCH * col + PITCH / 2;
        int nominalZ = NORTH + PITCH * row + PITCH / 2;
        int targetX = nominalX + bendX(nominalZ) + random.nextIntBetweenInclusive(-2, 2);
        int targetZ = nominalZ + bendZ(nominalX) + random.nextIntBetweenInclusive(-2, 2);
        int style = random.nextInt(8);
        Parcel best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int width = targetWidth; width >= 4; width--) {
            for (int depth = targetDepth; depth >= 4; depth--) {
                int areaScore = width * depth * 7;
                if (areaScore <= bestScore) continue;
                for (int x = nominalX - 7; x <= nominalX + 7; x++) {
                    for (int z = nominalZ - 7; z <= nominalZ + 7; z++) {
                        int score = areaScore - (Math.abs(x - targetX) + Math.abs(z - targetZ)) * 4;
                        if (score <= bestScore) continue;
                        int left = x - width / 2;
                        int top = z - depth / 2;
                        if (!fits(col, row, left, top, width, depth)) continue;
                        best = new Parcel(left, top, width, depth, face, site, style, seed);
                        bestScore = score;
                    }
                }
            }
        }
        if (best == null) throw new IllegalStateException("No space in Shard City parcel " + col + ", " + row);
        return best;
    }

    private static boolean fits(int col, int row, int left, int top, int width, int depth) {
        int right = left + width - 1;
        int bottom = top + depth - 1;
        for (int z = top; z <= bottom; z++) {
            if (left <= vertical(col, z) + HALF_ROAD || right >= vertical(col + 1, z) - HALF_ROAD) return false;
        }
        for (int x = left; x <= right; x++) {
            if (top <= horizontal(row, x) + HALF_ROAD || bottom >= horizontal(row + 1, x) - HALF_ROAD) return false;
        }
        return true;
    }

    private static Site site(int col, int row) {
        return switch (row * COLUMNS + col) {
            case 0, 1, 11 -> Site.PARK;
            case 96, 97, 107 -> Site.MINE;
            case 38 -> Site.WELL;
            case 62 -> Site.MARKET;
            case 68 -> Site.GRAVES;
            case 31 -> Site.FORGE;
            default -> Site.HOUSE;
        };
    }

    private static int bendX(int z) {
        return X_BENDS[z + BEND_LIMIT];
    }

    private static int bendZ(int x) {
        return Z_BENDS[x + BEND_LIMIT];
    }

    private static int vertical(int column, int z) {
        return WEST + column * PITCH + (column == 0 || column == COLUMNS ? 0 : bendX(z));
    }

    private static int horizontal(int row, int x) {
        return NORTH + row * PITCH + bendZ(x);
    }

    /** Zero is soft ground, one is a narrow lane, two is a wider paved approach. */
    static int road(int x, int z) {
        if (z <= horizontal(0, x) + HALF_ROAD && z >= -EDGE - 7 && Math.abs(x) <= 3) return 2;
        for (int col = 0; col <= COLUMNS; col++) {
            if (Math.abs(x - vertical(col, z)) <= HALF_ROAD) return col % 4 == 2 ? 2 : 1;
        }
        for (int row = 0; row <= ROWS; row++) {
            if (Math.abs(z - horizontal(row, x)) <= HALF_ROAD) return row % 3 == 0 ? 2 : 1;
        }
        return 0;
    }

    static List<BlockPos> patrolWaypoints(BlockPos center) {
        List<BlockPos> path = new ArrayList<>();
        for (int row = 0; row <= ROWS; row++) {
            for (int n = 0; n <= COLUMNS; n++) {
                int col = row % 2 == 0 ? n : COLUMNS - n;
                int x = WEST + col * PITCH;
                int z = NORTH + row * PITCH;
                for (int step = 0; step < 5; step++) {
                    x = vertical(col, z);
                    z = horizontal(row, x);
                }
                path.add(center.offset(x, 0, z));
            }
        }
        // Return on the west perimeter, retaining short legs at the end of each circuit.
        path.add(center.offset(WEST + COLUMNS * PITCH, 0, 70));
        for (int x = WEST + (COLUMNS - 1) * PITCH; x >= WEST; x -= PITCH)
            path.add(center.offset(x, 0, 70));
        for (int row = ROWS; row >= 0; row--)
            path.add(center.offset(WEST, 0, horizontal(row, WEST)));
        return List.copyOf(path);
    }
}


