package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorGeology;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static com.mdk.cosmetic.CollectorGeology.Ore.*;

/** Scans newly decorated chunks in a dedicated normal world, with no synthetic ore placement. */
final class GeologyNaturalValidation {
    private static final Logger LOG = LoggerFactory.getLogger("mdkcosmetic-geology-test");
    private static final Set<CollectorGeology.Ore> OVERWORLD = EnumSet.of(
            MALACHITE, SPHALERITE, CASSITERITE, CINNABAR, WOLFRAMITE, ASTRAL_BERYL);

    private GeologyNaturalValidation() {}

    static void verify(ServerStartedEvent event) {
        var server = event.getServer();
        var overworld = new Survey(server.overworld(), OVERWORLD);
        var nether = new Survey(server.getLevel(Level.NETHER), EnumSet.of(NETHER_PYRITE));
        var end = new Survey(server.getLevel(Level.END), EnumSet.of(VOID_OPAL));
        LOG.info("MDK_GEOLOGY_NATURAL_START seed={}", server.overworld().getSeed());
        try {
            overworld.search(new ChunkPos(32, 5), 5, EnumSet.of(MALACHITE, CASSITERITE, WOLFRAMITE, ASTRAL_BERYL));
            overworld.locate(SPHALERITE, new BlockPos(512, 72, 80), false);
            overworld.locate(CINNABAR, new BlockPos(512, 0, 80), true);
            nether.search(new ChunkPos(16, 1), 5, EnumSet.of(NETHER_PYRITE));
            end.search(new ChunkPos(0, 0), 5, EnumSet.of(VOID_OPAL));
            var missing = EnumSet.allOf(CollectorGeology.Ore.class);
            for (var survey : new Survey[]{overworld, nether, end}) missing.removeAll(survey.hits.keySet());
            if (!missing.isEmpty()) throw new AssertionError("Missing naturally generated ores: " + missing);
            LOG.info("MDK_GEOLOGY_NATURAL_OK ores=8 overworldChunks={} netherChunks={} mainEndIslandChunks={}",
                    overworld.chunks.size(), nether.chunks.size(), end.chunks.size());
        } finally {
            server.halt(false);
        }
    }

    private static final class Survey {
        private final ServerLevel world;
        private final Set<CollectorGeology.Ore> targets;
        private final Set<Long> chunks = new HashSet<>();
        private final Map<CollectorGeology.Ore, BlockPos> hits = new EnumMap<>(CollectorGeology.Ore.class);

        private Survey(ServerLevel world, Set<CollectorGeology.Ore> targets) {
            this.world = world;
            this.targets = targets;
        }

        private void locate(CollectorGeology.Ore ore, BlockPos start, boolean underground) {
            if (hits.containsKey(ore)) return;
            var tag = TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "geology/" + ore.id));
            var nearby = world.findClosestBiome3d(biome -> underground
                    ? biome.is(Biomes.DRIPSTONE_CAVES) || biome.is(Biomes.LUSH_CAVES) : biome.is(tag), start, 16_000, 32, 16);
            if (nearby != null) search(new ChunkPos(nearby.getFirst()), 7, EnumSet.of(ore));
            if (underground && !hits.containsKey(ore)) {
                var fallback = world.findClosestBiome3d(biome -> biome.is(tag), start, 16_000, 32, 16);
                if (fallback != null) search(new ChunkPos(fallback.getFirst()), 7, EnumSet.of(ore));
            }
        }

        private void search(ChunkPos center, int range, Set<CollectorGeology.Ore> needed) {
            for (int radius = 0; radius <= range && !hits.keySet().containsAll(needed); radius++) {
                for (int x = -radius; x <= radius && !hits.keySet().containsAll(needed); x++) {
                    for (int z = -radius; z <= radius && !hits.keySet().containsAll(needed); z++) {
                        if (Math.max(Math.abs(x), Math.abs(z)) == radius) scan(center.x + x, center.z + z);
                    }
                }
            }
        }

        private void scan(int x, int z) {
            if (!chunks.add(ChunkPos.asLong(x, z))) return;
            var chunk = world.getChunk(x, z, ChunkStatus.FEATURES);
            var sections = chunk.getSections();
            for (int i = 0; i < sections.length; i++) {
                var section = sections[i];
                int yBase = chunk.getSectionYFromSectionIndex(i) << 4;
                if (section.hasOnlyAir()) continue;
                for (var ore : targets) {
                    if (hits.containsKey(ore) || yBase > ore.maxY || yBase + 15 < ore.minY
                            || !section.maybeHas(state -> state.is(ore.block()))) continue;
                    for (int ly = 0; ly < 16 && !hits.containsKey(ore); ly++) {
                        int height = yBase + ly;
                        if (height < ore.minY || height > ore.maxY) continue;
                        for (int lz = 0; lz < 16 && !hits.containsKey(ore); lz++) for (int lx = 0; lx < 16; lx++) {
                            if (!section.getBlockState(lx, ly, lz).is(ore.block())) continue;
                            BlockPos pos = chunk.getPos().getBlockAt(lx, height, lz);
                            var biome = chunk.getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(height),
                                    QuartPos.fromBlock(pos.getZ()));
                            hits.put(ore, pos);
                            LOG.info("MDK_GEOLOGY_NATURAL_FOUND ore={} dimension={} biome={} pos={}", ore.id,
                                    world.dimension().location(), biome.unwrapKey().orElseThrow().location(), pos.toShortString());
                            break;
                        }
                    }
                }
            }
        }
    }

}
