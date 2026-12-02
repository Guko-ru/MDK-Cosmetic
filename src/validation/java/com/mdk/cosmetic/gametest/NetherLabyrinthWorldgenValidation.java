package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.progression.NetherLabyrinthPiece;
import com.mdk.cosmetic.progression.NetherLabyrinthStructure;
import com.mdk.cosmetic.progression.NetherLabyrinthWorldgen;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

@EventBusSubscriber(modid = "mdkcosmetic_validation")
public final class NetherLabyrinthWorldgenValidation {
    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DZ = {-1, 0, 1, 0};
    private static final int CELLS = 12;
    private static final int CELL = 25;
    private static final ResourceLocation SUPPLIES = ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "chests/nether_labyrinth_supply");

    private NetherLabyrinthWorldgenValidation() {}

    @SubscribeEvent
    public static void validate(ServerStartedEvent event) {
        if (!Boolean.getBoolean("mdkcosmetic.netherLabyrinthValidation")) return;
        var server = event.getServer();
        try {
            for (int seed = -64; seed < 64; seed++) validateMaze(layout(seed));
            ServerLevel nether = server.getLevel(Level.NETHER);
            var logger = LoggerFactory.getLogger("mdkcosmetic-nether-labyrinth-check");
            logger.info("MDK_NETHER_LABYRINTH_LOCATE seed={}", nether.getSeed());
            var registry = nether.registryAccess().registryOrThrow(Registries.STRUCTURE);
            var holder = registry.getHolderOrThrow(NetherLabyrinthWorldgen.STRUCTURE_KEY);
            var result = nether.getChunkSource().getGenerator().findNearestMapStructure(nether, HolderSet.direct(holder),
                    new BlockPos(0, NetherLabyrinthStructure.FLOOR_Y, 0), 24, false);
            require(result != null, "Vanilla /locate could not find the Citadel");
            BlockPos start = result.getFirst().atY(NetherLabyrinthStructure.FLOOR_Y);
            nether.getChunkAt(start);
            BlockPos center = NetherLabyrinthWorldgen.center(nether, start);
            require(center != null, "Sector start has no canonical center at " + start);
            logger.info("MDK_NETHER_LABYRINTH_SITE center={} start={}", center, start);
            verifyEdges(nether, center);
            require(nether.getBlockState(center.offset(-5, -1, -22)).is(Blocks.RED_NETHER_BRICKS)
                    || nether.getBlockState(center.offset(-5, -1, -22)).is(Blocks.SHROOMLIGHT),
                    "Missing schematic-derived arena inlay");
            verifyChests(nether, center);
            verifyCamp(nether, center);
            for (var pos : NetherLabyrinthPiece.patrolWaypoints(center)) {
                nether.getChunkAt(pos);
                require(nether.getBlockState(pos).isAir() && nether.getBlockState(pos.above()).isAir()
                        && nether.getBlockState(pos.atY(center.getY() + 9)).isAir(), "Blocked patrol point " + pos);
            }
            verifyGarden(nether, center);
            verifyLoot(nether, center);
            require(NetherLabyrinthWorldgen.center(server.overworld(), center) == null
                    && NetherLabyrinthWorldgen.center(server.getLevel(Level.END), center) == null,
                    "The Citadel leaked into another dimension");
            logger.info("MDK_NETHER_LABYRINTH_WORLDGEN_OK 4 referenced edges, canonical center, 300x300, ten chests, deterministic loot and 128 connected mazes");
        } finally {
            server.halt(false);
        }
    }

    private static void verifyEdges(ServerLevel level, BlockPos center) {
        for (int dx : new int[]{-150, 149}) {
            for (int dz : new int[]{-150, 149}) {
                BlockPos corner = center.offset(dx, 4, dz);
                level.getChunkAt(corner);
                require(center.equals(NetherLabyrinthWorldgen.center(level, corner)),
                        "A natural outer corner was not decorated or referenced: " + corner);
                require(level.getBlockState(corner).is(Blocks.POLISHED_BLACKSTONE_BRICKS),
                        "Missing wall at " + corner);
                BlockPos outside = corner.offset(dx < 0 ? -1 : 1, 0, 0);
                level.getChunkAt(outside);
                require(NetherLabyrinthWorldgen.center(level, outside) == null, "Bounds extend beyond 300 blocks");
            }
        }
        for (int dx : new int[]{-2, 2}) {
            for (int dz : new int[]{-2, 2}) {
                BlockPos seam = center.offset(dx, 0, dz);
                level.getChunkAt(seam);
                require(center.equals(NetherLabyrinthWorldgen.center(level, seam)), "A sector seam has no center");
                require(level.getBlockState(seam).isAir() && !level.getBlockState(seam.below()).isAir(),
                        "The arena is not walkable across a sector seam");
            }
        }
    }

    private static void verifyChests(ServerLevel level, BlockPos center) {
        var positions = supplyPositions(level, center);
        require(positions.size() == 10, "Expected exactly 10 supply chests, got " + positions.size());
        for (var chest : positions) {
            level.getChunkAt(chest);
            require(level.getBlockEntity(chest) instanceof RandomizableContainerBlockEntity tile
                    && tile.getLootTable() != null && SUPPLIES.equals(tile.getLootTable().location()),
                    "Missing natural supply chest at " + chest);
            require(level.getBlockState(chest.above()).isAir(), "Supply chest is obstructed at " + chest);
        }
    }

    private static void verifyCamp(ServerLevel level, BlockPos center) {
        var maze = layout(level.getSeed() ^ center.asLong());
        var watch = java.util.stream.Stream.of(new int[]{6, 1}, new int[]{1, 0}, new int[]{4, 0}, new int[]{9, 0})
                .filter(cell -> !maze.chest(cell[0], cell[1])).findFirst().orElseThrow();
        var forge = maze.chest(8, 2) ? new int[]{9, 2} : new int[]{8, 2};
        var drill = maze.chest(2, 7) ? new int[]{3, 7} : new int[]{2, 7};
        require(at(level, center, 6, 3, 7, 15, 7).is(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS), "Missing command hall crown");
        require(at(level, center, watch[0], watch[1], 1, 7, 1).is(Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS), "Missing watch redoubt roof");
        require(at(level, center, forge[0], forge[1], 3, 8, 4).is(Blocks.POLISHED_BLACKSTONE_BRICK_WALL), "Missing forge chimney");
        require(at(level, center, drill[0], drill[1], 3, 1, 3).is(Blocks.TARGET), "Missing drilling targets");
        var tentRoof = at(level, center, 2, 8, 18, 5, 17);
        require(tentRoof.is(Blocks.RED_WOOL) || tentRoof.is(Blocks.WARPED_WART_BLOCK), "Missing tent roof");
        for (var cell : List.of(new int[]{6, 3}, watch, forge, drill, new int[]{2, 8})) {
            for (int p = 2; p < CELL - 2; p++) {
                for (int lane = 10; lane <= 14; lane++) {
                    for (int y = 0; y < 2; y++) {
                        require(at(level, center, cell[0], cell[1], p, y, lane).isAir()
                                && at(level, center, cell[0], cell[1], lane, y, p).isAir(),
                                "An occupied camp lane in ward " + cell[0] + "," + cell[1]);
                    }
                }
            }
        }
        LoggerFactory.getLogger("mdkcosmetic-nether-labyrinth-check").info(
                "MDK_CITADEL_ARCHITECTURE_OK command crown, watch roof, forge, drills and tents with open ground lanes");
    }

    private static net.minecraft.world.level.block.state.BlockState at(ServerLevel level, BlockPos center,
            int cellX, int cellZ, int x, int y, int z) {
        return level.getBlockState(center.offset(cellX * CELL + x - NetherLabyrinthPiece.HALF_SIZE,
                y, cellZ * CELL + z - NetherLabyrinthPiece.HALF_SIZE));
    }

    static List<BlockPos> supplyPositions(ServerLevel level, BlockPos center) {
        var layout = layout(level.getSeed() ^ center.asLong());
        var positions = new ArrayList<BlockPos>();
        for (int x = 0; x < CELLS; x++) {
            for (int z = 0; z < CELLS; z++) {
                if (!layout.chest(x, z)) continue;
                positions.add(center.offset(x * CELL + 6 - NetherLabyrinthPiece.HALF_SIZE,
                        0, z * CELL + 6 - NetherLabyrinthPiece.HALF_SIZE));
            }
        }
        return positions;
    }

    private static void verifyLoot(ServerLevel level, BlockPos center) {
        var loot = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, SUPPLIES));
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(center))
                .create(LootContextParamSets.CHEST);
        int coins = 0, shards = 0, vanilla = 0;
        for (int seed = 1; seed <= 10_000; seed++) {
            for (var stack : loot.getRandomItems(params, seed * 98_765_431L)) {
                if (stack.is(MDKCosmetic.CHARGED_POWER_ESSENCE.get())) coins += stack.getCount();
                else if (stack.is(MDKCosmetic.POWER_ESSENCE.get())) shards += stack.getCount();
                else vanilla += stack.getCount();
            }
        }
        require(coins > 70 && coins < 140, "Unexpected coin chance: " + coins);
        require(shards > 2_750 && shards < 3_250, "Unexpected shard chance: " + shards);
        require(vanilla > 10_000, "Vanilla supplies missing");
        LoggerFactory.getLogger("mdkcosmetic-nether-labyrinth-check").info(
                "MDK_NETHER_LABYRINTH_LOOT_OK trials=10000 coins={} shards={} vanilla={}", coins, shards, vanilla);
    }

    private static void verifyGarden(ServerLevel level, BlockPos center) {
        var lily = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "fire_lily_flower"));
        var pyrite = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "nether_pyrite_ore"));
        int flowers = 0, minerals = 0;
        for (int ward : new int[]{1, 3, 8, 10}) {
            int offset = ward * CELL - NetherLabyrinthPiece.HALF_SIZE;
            for (int x = 3; x <= 7; x++) {
                for (int z = 17; z <= 21; z++) {
                    if (level.getBlockState(center.offset(offset + x, 0, offset + z)).is(pyrite)) minerals++;
                    BlockPos flower = center.offset(offset + z, 0, offset + x);
                    var state = level.getBlockState(flower);
                    if (state.is(lily) && state.canSurvive(level, flower)) flowers++;
                }
            }
        }
        require(flowers > 0 && minerals > 0, "Missing natural gloriosa or pyrite yards: " + flowers + "/" + minerals);
        LoggerFactory.getLogger("mdkcosmetic-nether-labyrinth-check").info(
                "MDK_NETHER_LABYRINTH_GARDENS_OK wards=4 livingFlowers={} exposedPyrite={}", flowers, minerals);
    }

    private static void validateMaze(Layout maze) {
        final int side = CELLS;
        var visited = new HashSet<Integer>();
        var queue = new ArrayDeque<Integer>();
        queue.add(0);
        visited.add(0);
        while (!queue.isEmpty()) {
            int index = queue.removeFirst(), x = index % side, z = index / side;
            for (int d = 0; d < 4; d++) {
                if (!maze.exit(x, z, d)) continue;
                int tx = x + DX[d], tz = z + DZ[d];
                if (tx < 0 || tx >= side || tz < 0 || tz >= side) continue;
                require(maze.exit(tx, tz, (d + 2) & 3), "Asymmetrical wall opening");
                int next = tx + tz * side;
                if (visited.add(next)) queue.addLast(next);
            }
        }
        require(visited.size() == side * side, "An unreachable ward remains");
        Set<Integer> supplies = new HashSet<>();
        for (int x = 0; x < side; x++) {
            for (int z = 0; z < side; z++) {
                if (!maze.chest(x, z)) continue;
                require(!((x == 5 || x == 6) && (z == 5 || z == 6)), "Chest in the arena");
                supplies.add(x + z * side);
            }
        }
        require(supplies.size() == 10, "Invalid supply cap");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private record Layout(Object instance, Method exits, Method chests) {
        boolean exit(int x, int z, int direction) { return invoke(exits, x, z, direction); }
        boolean chest(int x, int z) { return invoke(chests, x, z); }

        private boolean invoke(Method method, Object... args) {
            try {
                return (boolean) method.invoke(instance, args);
            } catch (ReflectiveOperationException error) {
                throw new AssertionError(error);
            }
        }
    }

    private static Layout layout(long seed) {
        try {
            var type = Class.forName("com.mdk.cosmetic.progression.NetherLabyrinthLayout");
            var constructor = type.getDeclaredConstructor(long.class);
            var exits = type.getDeclaredMethod("exit", int.class, int.class, int.class);
            var chests = type.getDeclaredMethod("chest", int.class, int.class);
            constructor.setAccessible(true);
            exits.setAccessible(true);
            chests.setAccessible(true);
            return new Layout(constructor.newInstance(seed), exits, chests);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }
}
