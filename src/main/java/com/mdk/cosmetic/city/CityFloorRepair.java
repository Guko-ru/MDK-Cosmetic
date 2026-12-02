package com.mdk.cosmetic.city;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import org.joml.Vector3f;




/** Operator opt-in repair for exact air holes in a recognizable procedural Shard City house. */

@EventBusSubscriber(modid = "mdkcosmetic")

public final class CityFloorRepair {

    private static final int RANGE = 16;

    private static final int PREVIEW_DURATION = 600;

    private static final Map<ServerPlayer, Preview> PREVIEWS = new WeakHashMap<>();

    private static final Identifier CITY = Identifier.fromNamespaceAndPath("mdkcosmetic", "shard_city");

    private static final DustParticleOptions OUTLINE = new DustParticleOptions(net.minecraft.util.ARGB.colorFromFloat(1, .93f, .62f, .22f), 1.2f);



    private CityFloorRepair() {}



    @SubscribeEvent

    public static void register(RegisterCommandsEvent event) {

        event.getDispatcher().register(Commands.literal("mdkcity_floor").requires(source -> source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))

                .then(Commands.literal("preview").executes(context -> preview(context.getSource())))

                .then(Commands.literal("apply").executes(context -> apply(context.getSource()))));

    }



    private static int preview(CommandSourceStack source) throws CommandSyntaxException {

        ServerPlayer player = source.getPlayerOrException();

        PREVIEWS.remove(player);

        ServerLevel level = player.level();

        Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(CITY);

        BlockPos origin = player.blockPosition();

        var city = findOldCity(level, origin, structure);

        if (city == null) {

            source.sendFailure(Component.translatable("commands.mdkcosmetic.city_floor.not_old_city"));

            return 0;

        }

        var candidates = new ArrayList<Change>();

        var foreignByChunk = new HashMap<Long, ForeignPieces>();

        int skipped = 0;

        for (int dx = -RANGE; dx <= RANGE; dx++) {

            for (int dz = -RANGE; dz <= RANGE; dz++) {

                var floor = new BlockPos(origin.getX() + dx, city.center().getY() - 1, origin.getZ() + dz);

                var expected = confirmedFloor(level, city, floor);

                if (expected == null) continue;

                if (!safeFromOtherStructures(level, structure, floor, foreignByChunk)) {

                    skipped++;

                    continue;

                }

                candidates.add(new Change(floor, expected));

            }

        }

        for (var entry : candidates) {

            var floor = entry.position;

            level.sendParticles(player, OUTLINE, true, false, floor.getX() + .5, floor.getY() + 1.12, floor.getZ() + .5,

                    8, .22, .03, .22, .012);

        }

        if (!candidates.isEmpty()) {

            PREVIEWS.put(player, new Preview(level, city, structure, origin, level.getGameTime() + PREVIEW_DURATION,

                    List.copyOf(candidates)));

        }

        int excluded = skipped;

        source.sendSuccess(() -> candidates.isEmpty()

                ? Component.translatable("commands.mdkcosmetic.city_floor.preview_empty", excluded)

                : Component.translatable("commands.mdkcosmetic.city_floor.preview", candidates.size(), excluded), false);

        return candidates.size();

    }



    private static int apply(CommandSourceStack source) throws CommandSyntaxException {

        var player = source.getPlayerOrException();

        var preview = PREVIEWS.remove(player);

        var level = player.level();

        if (preview == null || preview.level != level || level.getGameTime() > preview.expires

                || player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(preview.origin)) > 16 * 16) {

            source.sendFailure(Component.translatable("commands.mdkcosmetic.city_floor.expired"));

            return 0;

        }

        int placed = 0;

        var foreignByChunk = new HashMap<Long, ForeignPieces>();

        for (var change : preview.changes) {

            if (confirmedFloor(level, preview.city, change.position) != change.block

                    || !safeFromOtherStructures(level, preview.structure, change.position, foreignByChunk)) continue;

            if (level.setBlock(change.position, change.block, Block.UPDATE_ALL)) placed++;

        }

        int restored = placed;

        source.sendSuccess(() -> Component.translatable("commands.mdkcosmetic.city_floor.applied", restored,

                preview.changes.size() - restored), true);

        return placed > 0 ? Command.SINGLE_SUCCESS : 0;

    }



    private static ShardCityPiece findOldCity(ServerLevel level, BlockPos origin, Structure structure) {

        if (level.dimension() != Level.OVERWORLD || structure == null) return null;

        var chunk = level.getChunkSource().getChunkNow(origin.getX() >> 4, origin.getZ() >> 4);

        if (chunk == null) return null;

        for (long ref : chunk.getReferencesForStructure(structure)) {

            var start = LoadedStructureStarts.get(level, chunk, structure, ref);

            if (start == null || !start.isValid()) continue;

            for (var piece : start.getPieces()) {

                if (piece instanceof ShardCityPiece city && city.usesOldHousePlan()

                        && city.getBoundingBox().isInside(origin)) return city;

            }

        }

        return null;

    }



    static BlockState confirmedFloor(ServerLevel level, ShardCityPiece city, BlockPos floor) {

        if (floor.getY() != city.center().getY() - 1 || !level.hasChunkAt(floor) || !level.getBlockState(floor).isAir()) return null;

        var house = city.oldHouseAt(floor.getX(), floor.getZ());

        if (house == null) return null;

        var entrance = house.entrance(city.center());

        if (!level.hasChunkAt(entrance)) return null;

        var door = expectedColumn(city, house, entrance);

        if (!matchesDoor(level.getBlockState(entrance), door.blocks[1])

                || !matchesDoor(level.getBlockState(entrance.above()), door.blocks[2])) return null;

        var expected = expectedColumn(city, house, floor);

        for (int y = expected.blocks.length - 1; y >= 5; y--) {

            var block = expected.blocks[y];

            if (block == null) continue;

            // Require the actual roof above this hole and the paired entrance of this same authored lot.

            return level.getBlockState(floor.above(y)).is(block.getBlock()) ? expected.blocks[0] : null;

        }

        return null;

    }



    private static boolean matchesDoor(BlockState actual, BlockState expected) {

        return expected != null && expected.getBlock() instanceof DoorBlock && actual.is(expected.getBlock())

                && actual.getValue(DoorBlock.HALF) == expected.getValue(DoorBlock.HALF)

                && actual.getValue(DoorBlock.FACING) == expected.getValue(DoorBlock.FACING);

    }



    private static ExpectedColumn expectedColumn(ShardCityPiece city, ShardCityLayout.Parcel house, BlockPos column) {

        var result = new ExpectedColumn();

        ShardCityArchitecture.build(house, column.getX() - city.center().getX(), column.getZ() - city.center().getZ(), result);

        return result;

    }



    private static boolean safeFromOtherStructures(ServerLevel level, Structure city, BlockPos floor, Map<Long, ForeignPieces> byChunk) {

        var region = net.minecraft.world.level.ChunkPos.containing(floor);

        var foreign = byChunk.computeIfAbsent(region.pack(), ignored -> foreignPieces(level, city, region));

        return !foreign.unresolved && foreign.boxes.stream().noneMatch(box -> box.isInside(floor));

    }



    private static ForeignPieces foreignPieces(ServerLevel level, Structure city, ChunkPos region) {

        var chunk = level.getChunkSource().getChunkNow(region.x(), region.z());

        if (chunk == null) return new ForeignPieces(true, List.of());

        var boxes = new ArrayList<BoundingBox>();

        for (var other : chunk.getAllReferences().entrySet()) {

            if (other.getKey() == city) continue;

            for (long ref : other.getValue()) {

                var start = LoadedStructureStarts.get(level, chunk, other.getKey(), ref);

                if (start == null) return new ForeignPieces(true, List.of());

                if (!start.isValid()) continue;

                for (var piece : start.getPieces()) boxes.add(piece.getBoundingBox());

            }

        }

        return new ForeignPieces(false, boxes);

    }



    private static final class ExpectedColumn implements ShardCityArchitecture.Column {

        final BlockState[] blocks = new BlockState[18];



        @Override public void put(int y, BlockState block) {

            if (y >= -1 && y < blocks.length - 1) blocks[y + 1] = block;

        }



        @Override public void chest(int y, net.minecraft.core.Direction facing, long seed) {}

    }



    private record Change(BlockPos position, BlockState block) {}

    private record ForeignPieces(boolean unresolved, List<BoundingBox> boxes) {}

    private record Preview(ServerLevel level, ShardCityPiece city, Structure structure, BlockPos origin,

                           long expires, List<Change> changes) {}

}

