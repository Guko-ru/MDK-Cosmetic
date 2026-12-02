package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorArmorTiers;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.slf4j.Logger;

/** Packaged separately for measurements in disposable, full-modpack client copies. */
@EventBusSubscriber(modid = "mdkcosmetic_validation", value = Dist.CLIENT)
public final class CreatePackVisualReview {
    private record Scene(String name, ResourceLocation dimension, double x, double y, double z,
                         float yaw, float pitch, int tier, int warmupSeconds, int sampleSeconds, String anchor) {
        static Scene parse(String line) {
            String[] s = line.trim().split("\\s+");
            if ((s.length < 10 || s.length > 11) || !s[0].matches("[a-z0-9_-]+")) throw new IllegalArgumentException(line);
            return new Scene(s[0], ResourceLocation.parse(s[1]), Double.parseDouble(s[2]), Double.parseDouble(s[3]),
                    Double.parseDouble(s[4]), Float.parseFloat(s[5]), Float.parseFloat(s[6]),
                    Integer.parseInt(s[7]), Integer.parseInt(s[8]), Integer.parseInt(s[9]), s.length > 10 ? s[10] : "world");
        }
    }
    private static final Logger LOG = LogUtils.getLogger();
    private static List<Scene> scenes;
    private static Scene scene;
    private static int index;
    private static long since, lastFrame, sampleStart;
    private static List<Long> frames = new ArrayList<>();
    private static CompletableFuture<net.minecraft.world.phys.Vec3> move;
    private static final java.util.Map<String, net.minecraft.core.BlockPos> anchors = new java.util.HashMap<>();
    private static net.minecraft.core.BlockPos resolveAnchor(net.minecraft.server.level.ServerLevel level, Scene scene) {
        if (scene.anchor.equals("world")) return net.minecraft.core.BlockPos.ZERO;
        String key = level.dimension().location() + "/" + scene.anchor;
        return anchors.computeIfAbsent(key, ignored -> {
            var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
            var holder = registry.getHolder(ResourceLocation.parse("mdkcosmetic:" + scene.anchor)).orElseThrow();
            var start = new net.minecraft.core.BlockPos(18012, 90, 27620);
            var hit = level.getChunkSource().getGenerator().findNearestMapStructure(level, net.minecraft.core.HolderSet.direct(holder), start, 100, false);
            if (hit == null) throw new IllegalStateException("Could not locate " + scene.anchor);
            var chunk = new net.minecraft.world.level.ChunkPos(hit.getFirst());
            var structure = level.getChunk(chunk.x, chunk.z, net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS)
                    .getStartForStructure(holder.value());
            if (structure == null || !structure.isValid()) throw new IllegalStateException("Invalid natural start for " + scene.anchor);
            var piece = structure.getPieces().getFirst();
            var bounds = piece.getBoundingBox();
            var center = piece instanceof com.mdk.cosmetic.city.ShardCityPiece city ? city.center()
                    : piece instanceof com.mdk.cosmetic.progression.NetherLabyrinthPiece labyrinth ? labyrinth.center()
                    : piece instanceof com.mdk.cosmetic.endcity.ArchonCityPiece city ? city.center()
                    : new net.minecraft.core.BlockPos(bounds.getCenter().getX(), bounds.minY()+20, bounds.getCenter().getZ());
            LOG.info("MDK_PACK_NATURAL_START {} {}", scene.anchor, center);
            return center;
        });
    }
    private static Path output;
    private static boolean done;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (done || client.player == null || client.getSingleplayerServer() == null
                || client.getOverlay() != null || client.screen != null) return;
        var server = client.getSingleplayerServer();
        try {
            if (scenes == null) {
                Path plan = client.gameDirectory.toPath().resolve(".qa-launch/scenes.txt");
                if (!Files.isRegularFile(plan)) { done = true; return; }
                scenes = Files.readAllLines(plan).stream().filter(l -> !l.isBlank() && !l.startsWith("#")).map(Scene::parse).toList();
                output = client.gameDirectory.toPath().resolve(".qa-launch/captures");
                Files.createDirectories(output);
                client.options.hideGui = true;
                LOG.info("MDK_PACK_REVIEW_START {} scenes, distance={}, resolution={}x{}", scenes.size(),
                        client.options.getEffectiveRenderDistance(), client.getWindow().getWidth(), client.getWindow().getHeight());
            }
            if (scene == null) {
                if (index == scenes.size()) {
                    done = true;
                    Files.writeString(output.resolve("finished.txt"), "Scenes captured: " + index);
                    LOG.info("MDK_PACK_REVIEW_FINISHED {}", index);
                    client.stop();
                    return;
                }
                Scene next = scenes.get(index++);
                scene = next;
                var playerId = client.player.getUUID();
                move = server.submit(() -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(playerId);
                    if (player == null) throw new IllegalStateException("Test player left the world");
                    var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, next.dimension));
                    if (level == null) throw new IllegalArgumentException("Missing dimension " + next.dimension);
                    level.setDayTime(next.name.contains("night") ? 15500L : 6000L);
                    level.setWeatherParameters(120000, 0, false, false);
                    player.setGameMode(GameType.CREATIVE);
                    for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                        player.setItemSlot(slot, next.tier == 0 ? ItemStack.EMPTY : new ItemStack(CollectorArmorTiers.piece(next.tier, slot)));
                    }
                    var anchor = resolveAnchor(level, next);
                    var position = new net.minecraft.world.phys.Vec3(next.x + anchor.getX(), next.y + anchor.getY(), next.z + anchor.getZ());
                    player.teleportTo(level, position.x, position.y, position.z, next.yaw, next.pitch);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    player.setDeltaMovement(0, 0, 0);
                    return position;
                });
                client.options.hideGui = !next.name.contains("hud");
                since = 0;
                sampleStart = 0;
                LOG.info("MDK_PACK_REVIEW_MOVING {}", next);
            }
            if (!move.isDone()) return;
            var position = move.join();
            long now = System.nanoTime();
            if (since == 0) {
                if (!client.level.dimension().location().equals(scene.dimension)
                        || client.player.distanceToSqr(position) > 4) return;
                since = now;
            }
            if (sampleStart == 0 && now - since >= scene.warmupSeconds * 1_000_000_000L) {
                frames = new ArrayList<>();
                lastFrame = 0;
                sampleStart = now;
            }
            if (sampleStart > 0 && now - sampleStart >= scene.sampleSeconds * 1_000_000_000L && !frames.isEmpty()) {
                var name = scene.name;
                sampleStart = 0;
                try (var shot = Screenshot.takeScreenshot(client.getMainRenderTarget())) {
                    shot.writeToFile(output.resolve(name + ".png"));
                }
                double[] ms = frames.stream().mapToDouble(n -> n / 1e6).sorted().toArray();
                double[] ticks = Arrays.stream(server.submit(() -> server.getTickTimesNanos().clone()).join())
                        .filter(n -> n > 0).mapToDouble(n -> n / 1e6).sorted().toArray();
                String result = String.format(Locale.ROOT,
                        "%s\nframes %d\nfps %.2f\nframe median_ms %.2f\nframe p95_ms %.2f\nframe p99_ms %.2f\nserver tick ring samples %d median_ms %.2f p95_ms %.2f max_ms %.2f\nchunks %s\n",
                        scene, ms.length, 1000 / Arrays.stream(ms).average().orElseThrow(), pct(ms,.5), pct(ms,.95), pct(ms,.99),
                        ticks.length, pct(ticks,.5), pct(ticks,.95), pct(ticks,1), client.levelRenderer.getSectionStatistics());
                Files.writeString(output.resolve(name + ".txt"), result + "Camera " + position + "\n");
                LOG.info("MDK_PACK_REVIEW_CAPTURE {}", result);
                scene = null;
            }
        } catch (Exception failure) {
            done = true;
            LOG.error("MDK_PACK_REVIEW_FAILED", failure);
            if (output != null) try { Files.writeString(output.resolve("failure.txt"), failure.toString()); } catch (IOException ignored) {}
            client.stop();
        }
    }
    private static double pct(double[] sorted, double q) {
        return sorted.length == 0 ? Double.NaN : sorted[Math.min(sorted.length - 1, (int) Math.ceil(sorted.length * q) - 1)];
    }
    @SubscribeEvent
    public static void frame(RenderFrameEvent.Post event) {
        if (sampleStart == 0) return;
        long now = System.nanoTime();
        if (lastFrame > 0) frames.add(now - lastFrame);
        lastFrame = now;
    }
}
