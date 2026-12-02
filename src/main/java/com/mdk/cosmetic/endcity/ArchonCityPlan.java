package com.mdk.cosmetic.endcity;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/** City geometry and citizen routes share the same offsets. */
final class ArchonCityPlan {
    static final int RADIUS = 96;
    static final int ARENA = 20;
    static final int LOWER = -17;
    static final int UPPER = 48;

    enum Building { TOWER, HOUSE, FORGE, GARDEN, MARKET, OBSERVATORY }
    record Lot(int x, int z, Building style, int height) {}
    record Post(ArchonCitizen.Role role, List<BlockPos> route) {
        BlockPos home() { return route.getFirst(); }
    }

    static final List<Lot> LOTS = List.of(
            new Lot(-73, -73, Building.TOWER, 29), new Lot(-31, -73, Building.FORGE, 12),
            new Lot(31, -73, Building.GARDEN, 8), new Lot(73, -73, Building.TOWER, 24),
            new Lot(-73, -31, Building.HOUSE, 13), new Lot(-31, -31, Building.MARKET, 10),
            new Lot(31, -31, Building.MARKET, 10), new Lot(73, -31, Building.OBSERVATORY, 23),
            new Lot(-73, 31, Building.OBSERVATORY, 25), new Lot(-31, 31, Building.MARKET, 10),
            new Lot(31, 31, Building.GARDEN, 9), new Lot(73, 31, Building.HOUSE, 16),
            new Lot(-73, 73, Building.TOWER, 28), new Lot(-31, 73, Building.HOUSE, 14),
            new Lot(31, 73, Building.FORGE, 13), new Lot(73, 73, Building.TOWER, 31));

    static final List<Post> POSTS = posts();

    private ArchonCityPlan() {}

    static int streetDistance(int coordinate) {
        int absolute = Math.abs(coordinate);
        return Math.min(Math.min(absolute, Math.abs(absolute - 53)), Math.abs(absolute - 88));
    }

    static boolean street(int x, int z) {
        return streetDistance(x) <= 3 || streetDistance(z) <= 3;
    }

    static boolean plaza(int x, int z) { return x*x + z*z <= 27*27; }

    static Lot lot(int x, int z) {
        // A column can belong to only one lot and no visit requires scanning the entire city.
        var lot = LOTS.get(4 * district(z) + district(x));
        return Math.abs(x - lot.x()) <= 15 && Math.abs(z - lot.z()) <= 15 ? lot : null;
    }

    private static int district(int coordinate) {
        if (coordinate < 0) return coordinate <= -53 ? 0 : 1;
        return coordinate < 53 ? 2 : 3;
    }

    private static List<Post> posts() {
        var posts = new ArrayList<Post>();
        for (var lot : LOTS) {
            int x = lot.x(), z = lot.z();
            int entry = z + 10;
            int street = nearestStreetZ(entry);
            int crossing = x > 53 ? 53 : x < -53 ? -53 : 0;
            var role = switch (lot.style()) {
                case FORGE -> ArchonCitizen.Role.ARTISAN;
                case GARDEN -> ArchonCitizen.Role.GARDENER;
                case MARKET -> x > 0 ? ArchonCitizen.Role.OUTFITTER : z > 0
                        ? ArchonCitizen.Role.PROVISIONER : ArchonCitizen.Role.TRADER;
                default -> ArchonCitizen.Role.RESIDENT;
            };
            if (role.merchant()) posts.add(new Post(role, route(x, z + 6, x - 4, z + 6,
                    x, z + 6, x, z, x + 3, z, x, z, x, z + 6)));
            else if (role == ArchonCitizen.Role.ARTISAN)
                posts.add(new Post(role, route(x+5,z+2, x-5,z+2, x,z+6)));
            else if (role == ArchonCitizen.Role.GARDENER)
                posts.add(new Post(role, route(x+2,z+2, x+2,z-4, x-2,z+2)));
            else posts.add(new Post(role, route(x, entry, x, street, crossing, street, x, street)));
        }
        posts.add(new Post(ArchonCitizen.Role.GUARD, route(0,-92, 0,-86, 8,-88, -8,-88, 0,-88)));
        posts.add(new Post(ArchonCitizen.Role.GUARD, route(0,92, 0,86, -8,88, 8,88, 0,88)));
        posts.add(new Post(ArchonCitizen.Role.GUARD, route(-53,-51, -53,-31, -53,-18, -53,-31)));
        posts.add(new Post(ArchonCitizen.Role.GUARD, route(53,51, 53,31, 53,18, 53,31)));
        posts.add(new Post(ArchonCitizen.Role.RESIDENT, route(-31,-31, -38,-31, -43,-31, -38,-31)));
        posts.add(new Post(ArchonCitizen.Role.RESIDENT, route(31,-31, 38,-31, 43,-31, 38,-31)));
        posts.add(new Post(ArchonCitizen.Role.RESIDENT, route(-31,31, -38,31, -43,31, -38,31)));
        return List.copyOf(posts);
    }

    static int nearestStreetZ(int z) {
        if (Math.abs(z) < 26) return 0;
        return Integer.signum(z) * (Math.abs(z) < 70 ? 53 : 88);
    }

    private static List<BlockPos> route(int... points) {
        var result = new ArrayList<BlockPos>(points.length/2);
        for (int i=0; i<points.length; i+=2) result.add(new BlockPos(points[i],0,points[i+1]));
        return List.copyOf(result);
    }
}
