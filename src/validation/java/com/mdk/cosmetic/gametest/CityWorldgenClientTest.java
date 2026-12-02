package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.city.ShardCityPiece;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

public final class CityWorldgenClientTest implements LegacyClientContext.Fixture {
    private static final Logger LOGGER = org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test");
    private static final ResourceLocation CITY = ResourceLocation.parse("mdkcosmetic:shard_city");
    private static final Pattern COORDINATES = Pattern.compile("\\[(-?\\d+),\\s*~,\\s*(-?\\d+)\\]");
    private static final Vec3 SEARCH_FROM = new Vec3(126.71, 63, -699.045);

    @Override public void runTest(LegacyClientContext context) {
        long[] seeds = Long.getLong("mdkcosmetic.cityWorldgenSeed") == null
                ? new long[]{1959553999593141316L, 4071940006668819660L, 6391688941488405605L}
                : new long[]{Long.getLong("mdkcosmetic.cityWorldgenSeed")};
        for (int index = 0; index < seeds.length; index++) {
            long seed = seeds[index];
            boolean visit = index == 0;
            LOGGER.info("MDK_NATURAL_CITY_START seed={}", seed);
            String copiedSave = visit ? System.getProperty("mdkcosmetic.cityWorldgenSave") : null;
            try (var world = copiedSave == null ? context.worldBuilder().createNormal(seed)
                    : context.worldBuilder().openExisting(copiedSave)) {
                var city = new ShardCityPiece[1];
                world.getServer().runOnServer(server -> {
                    var result = locate(server, seed);
                    if (!visit) return;
                    if (!result.equals(locate(server, seed))) throw new AssertionError("Repeated locate changed its result");
                    var level = server.overworld();
                    var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
                    var structure = registry.get(CITY);
                    var startChunk = new ChunkPos(result);
                    var start = level.getChunk(startChunk.x, startChunk.z, ChunkStatus.STRUCTURE_STARTS)
                            .getStartForStructure(structure);
                    if (start == null || !start.isValid()) throw new AssertionError("Locate returned a missing structure start");
                    city[0] = start.getPieces().stream().filter(ShardCityPiece.class::isInstance)
                            .map(ShardCityPiece.class::cast).findFirst().orElseThrow();
                    var player = server.getPlayerList().getPlayers().getFirst();
                    var center = city[0].center();
                    player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD,
                            net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS,
                            net.minecraft.world.entity.EquipmentSlot.FEET}) {
                        player.setItemSlot(slot, new net.minecraft.world.item.ItemStack(com.mdk.cosmetic.CollectorArmorTiers.piece(2, slot)));
                    }
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    player.connection.teleport(center.getX() + 0.5, center.getY() + 58,
                            center.getZ() - 31.5, 0, 51);
                });
                if (!visit) continue;
                verifyGeneratedCity(context, city[0]);
                var found = city[0].center();
                world.getServer().runOnServer(server -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                    server.overworld().setDayTime(6000L);
                    server.overworld().setWeatherParameters(120000, 0, false, false);
                    player.connection.teleport(found.getX() - 72.5, found.getY() + 85,
                            found.getZ() + 47.5, -122, 38);
                });
                context.waitFor(client -> client.player.distanceToSqr(found.getX() - 72.5,
                        found.getY() + 85, found.getZ() + 47.5) < 4);
                context.runOnClient(client -> {
                    client.getToasts().clear();
                    client.gui.getChat().clearMessages(true);
                    client.options.hideGui = true;
                });
                context.waitTicks(16);
                context.takeScreenshot("shard-city-natural-overworld");
                if (city[0].radius() > ShardCityPiece.RADIUS) {
                    for (int street : new int[]{-79, -40, -8}) {
                        double x = found.getX() - 29.5;
                        double y = found.getY() + .15;
                        double z = found.getZ() + street + .5;
                        world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().connection
                                .teleport(x, y, z, -64, -3));
                        context.waitFor(client -> client.player.distanceToSqr(x, y, z) < 4);
                        context.waitTicks(18);
                        context.takeScreenshot("shard-city-street-" + (street + 100));
                    }
                }
                context.runOnClient(client -> client.options.hideGui = false);
            }
        }
        LOGGER.info("MDK_NATURAL_CITY_OK native /locate and generated Overworld city validated");
    }

    private static BlockPos locate(MinecraftServer server, long seed) {
        var feedback = new Feedback();
        var source = server.createCommandSourceStack().withSource(feedback).withLevel(server.overworld())
                .withPosition(SEARCH_FROM).withPermission(4);
        long start = System.nanoTime();
        server.getCommands().performPrefixedCommand(source, "/locate structure " + CITY);
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        var coordinates = COORDINATES.matcher(feedback.result);
        LOGGER.info("MDK_NATURAL_CITY_LOCATE seed={} elapsedMs={} result={}", seed, elapsed, feedback.result);
        if (!coordinates.find()) throw new AssertionError("Native locate did not find a city: " + feedback.result);
        if (elapsed > 5_000) throw new AssertionError("Native locate blocked the server for " + elapsed + " ms");
        return new BlockPos(Integer.parseInt(coordinates.group(1)), 0, Integer.parseInt(coordinates.group(2)));
    }

    private static void verifyGeneratedCity(LegacyClientContext context, ShardCityPiece piece) {
        var entrances = piece.houseEntrances();
        if (entrances.size() != 100) throw new AssertionError("Expected 100 houses in the generated structure");
        var gate = piece.center().offset(0, 0, -piece.radius());
        var approaches = piece.houseApproaches();
        var chunks = java.util.stream.Stream.concat(java.util.stream.Stream.concat(entrances.stream(), approaches.stream()),
                        java.util.stream.Stream.of(gate))
                .map(ChunkPos::new).distinct().toList();
        long start = System.nanoTime();
        context.waitFor(client -> client.player.distanceToSqr(piece.center().getX() + 0.5,
                piece.center().getY() + 58, piece.center().getZ() - 31.5) < 16);
        context.waitFor(client -> chunks.stream().allMatch(chunk ->
                client.level.getChunkSource().getChunk(chunk.x, chunk.z, ChunkStatus.FULL, false) != null));
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        int doors = context.computeOnClient(client -> (int) entrances.stream()
                .filter(door -> client.level.getBlockState(door).is(BlockTags.DOORS)).count());
        LOGGER.info("MDK_NATURAL_CITY_VISIT center={} houseChunks={} loadMs={} doors={}",
                piece.center(), chunks.size(), elapsed, doors);
        if (doors != 100) throw new AssertionError("Natural Overworld generation yielded " + doors + " house doors");
        int supported = context.computeOnClient(client -> (int) entrances.stream().filter(door -> {
            var floor = door.below();
            return !client.level.getBlockState(floor).getCollisionShape(client.level, floor).isEmpty();
        }).count());
        if (supported != entrances.size()) throw new AssertionError("House entrances without support: " + (entrances.size() - supported));
        LOGGER.info("MDK_NATURAL_CITY_FLOORS supported={}/{} radius={}", supported, entrances.size(), piece.radius());
        int accessible = context.computeOnClient(client -> (int) approaches.stream().filter(foot ->
                    client.level.getBlockState(foot).getCollisionShape(client.level, foot).isEmpty()
                    && client.level.getBlockState(foot.above()).getCollisionShape(client.level, foot.above()).isEmpty()
                    && !client.level.getBlockState(foot.below()).getCollisionShape(client.level, foot.below()).isEmpty()).count());
        if (accessible != approaches.size()) throw new AssertionError("Blocked approaches: " + (approaches.size() - accessible));
        LOGGER.info("MDK_NATURAL_CITY_APPROACHES accessible={}/{}", accessible, approaches.size());
        var center = piece.center();
        if (!context.computeOnClient(client -> {
            for (int dx = -3; dx <= 3; dx++) for (int dy = 0; dy < 5; dy++) {
                var pos = center.offset(dx, dy, -piece.radius());
                if (!client.level.getBlockState(pos).getCollisionShape(client.level, pos).isEmpty()) return false;
            }
            return true;
        })) throw new AssertionError("Natural Overworld city should have an open arch");
    }

    private static final class Feedback implements CommandSource {
        private String result = "";
        @Override public void sendSystemMessage(Component message) { result = message.getString(); }
        @Override public boolean acceptsSuccess() { return true; }
        @Override public boolean acceptsFailure() { return true; }
        @Override public boolean shouldInformAdmins() { return false; }
    }
}
