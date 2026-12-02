package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorBotany;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class BotanyWorldgenValidation {
    private static final Logger LOG = LoggerFactory.getLogger("mdkcosmetic-botany-test");
    private static final String NAMESPACE = "mdkcosmetic";
    private static final long KNOWN_SEED = 1959553999593141316L;
    private static final int[][] KNOWN_OVERWORLD_SAMPLES = {
            {1450, 402}, {1429, 449}, {1448, 457}, {1824, 1768}, {1851, 1735}, {1963, 2291},
            {35, 1290}, {1409, 450}, {1472, 451}, {-1229, -207}, {-1215, -165}, {-968, -971},
            {-517, -305}, {-538, -323}, {-606, -341}, {-603, -279}, {1278, 1273}, {98, 1202},
            {30, 1310}, {27, 1306}, {2018, 2288}, {1487, 433}, {1435, 482}, {1678, 1521},
            {1681, 1625}, {1797, 1809}, {1792, 1822}
    };

    static void verify(ServerStartedEvent event) {
        var server = event.getServer();
        ServerLevel overworld = server.overworld();
        LOG.info("MDK_BOTANY_START seed={}", overworld.getSeed());

        Map<Block, TagKey<Biome>> expected = new LinkedHashMap<>();
        for (String flower : CollectorBotany.FLOWER_IDS) {
            if (!flower.equals("fire_lily")) expect(expected, flower + "_flower", flower + "_flower");
        }
        for (String wood : CollectorBotany.WOOD_IDS) {
            String suffix = wood.equals("baobab") ? "_giant_tree" : "_tree";
            expect(expected, wood + "_log", wood + suffix);
        }
        var places = new LinkedHashMap<Block, BlockPos>();
        Set<Long> scanned = new LinkedHashSet<>();
        if (overworld.getSeed() == KNOWN_SEED) {
            for (int[] sample : KNOWN_OVERWORLD_SAMPLES) {
                scanChunk(overworld, sample[0] >> 4, sample[1] >> 4, scanned, expected.keySet(), places);
            }
        }
        for (var entry : expected.entrySet()) {
            if (places.containsKey(entry.getKey())) continue;
            boolean peak = entry.getKey() == block("edelweiss_flower");
            // A nearest biome may only be a narrow coastal strip or occur at the wrong
            // height for planting. Sample several independent landscapes at surface height.
            int[][] origins = {{0,0}, {3840,-2048}, {-4096,3584}, {-4352,-4608}, {6144,4096}};
            for (int[] origin : origins) {
                if (places.containsKey(entry.getKey())) break;
                var found = overworld.findClosestBiome3d(biome -> biome.is(entry.getValue())
                                && (!peak || !biome.is(Biomes.SNOWY_SLOPES)),
                        new BlockPos(origin[0], peak ? 180 : 80, origin[1]), 12_000, 32, 32);
                if (found == null) continue;
                var center = new ChunkPos(found.getFirst());
                LOG.info("MDK_BOTANY_SURVEY {} near {}", key(entry.getKey()), center);
                int samples=0;
                var source = overworld.getChunkSource();
                var generator = source.getGenerator();
                var random = source.randomState();
                for (int radius=0;radius<=20 && samples<100 && !places.containsKey(entry.getKey());radius++) {
                    for(int x=-radius;x<=radius && !places.containsKey(entry.getKey());x++)
                        for(int z=-radius;z<=radius && !places.containsKey(entry.getKey());z++) {
                            if (Math.max(Math.abs(x),Math.abs(z))!=radius) continue;
                            int chunkX=center.x+x,chunkZ=center.z+z;
                            if (scanned.contains(ChunkPos.asLong(chunkX,chunkZ))) continue;
                            int bx=chunkX*16+8,bz=chunkZ*16+8;
                            int y=generator.getBaseHeight(bx,bz,net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,overworld,random);
                            if(!generator.getBiomeSource().getNoiseBiome(bx>>2,y>>2,bz>>2,random.sampler()).is(entry.getValue())) continue;
                            samples++;
                            scanChunk(overworld,chunkX,chunkZ,scanned,expected.keySet(),places);
                        }
                }
            }
        }
        ServerLevel nether = server.getLevel(Level.NETHER);
        var registry = nether.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var bastion = registry.getHolderOrThrow(BuiltinStructures.BASTION_REMNANT);
        var nearest = nether.getChunkSource().getGenerator().findNearestMapStructure(nether,
                HolderSet.direct(bastion), new BlockPos(0, 64, 0), 50, false);
        if (nearest == null) throw new AssertionError("Could not locate a natural bastion");
        var bastionChunk = new ChunkPos(nearest.getFirst());
        var start = nether.getChunk(bastionChunk.x, bastionChunk.z, ChunkStatus.STRUCTURE_STARTS)
                .getStartForStructure(bastion.value());
        if (start == null || !start.isValid()) throw new AssertionError("Invalid bastion start");
        var lily = block("fire_lily_flower");
        var bounds = start.getBoundingBox();
        for (int x = bounds.minX() >> 4; x <= bounds.maxX() >> 4 && !places.containsKey(lily); x++) {
            for (int z = bounds.minZ() >> 4; z <= bounds.maxZ() >> 4 && !places.containsKey(lily); z++) {
                scan(nether.getChunk(x, z, ChunkStatus.FEATURES), Set.of(lily), places);
            }
        }
        BlockPos lilyPos = places.get(lily);
        if (lilyPos == null || start.getPieces().stream().noneMatch(piece -> piece.getBoundingBox().isInside(lilyPos))) {
            throw new AssertionError("Bastion did not generate a fire lily within its pieces");
        }
        var missing = new LinkedHashSet<>(expected.keySet());
        missing.removeAll(places.keySet());
        if (!missing.isEmpty()) {
            throw new AssertionError("World generation did not place " + missing.stream().map(BotanyWorldgenValidation::key).toList());
        }
        BlockPos high = places.get(block("edelweiss_flower"));
        if (high.getY() < 125) throw new AssertionError("Edelweiss appeared below its altitude floor at " + high);
        LOG.info("MDK_BOTANY_OK flowers=20 trees=10 overworldChunks={} bastion={} edelweiss={}", scanned.size(), lilyPos, high);
        server.halt(false);
    }

    private static void expect(Map<Block, TagKey<Biome>> expected, String block, String placedFeature) {
        expected.put(block(block), TagKey.create(Registries.BIOME, id("botany/" + placedFeature)));
    }

    private static void scanChunk(ServerLevel world, int x, int z, Set<Long> scanned,
                                  Set<Block> targets, Map<Block, BlockPos> found) {
        if (scanned.add(ChunkPos.asLong(x, z))) {
            scan(world.getChunk(x, z, ChunkStatus.FEATURES), targets, found);
        }
    }

    private static void scan(ChunkAccess chunk, Set<Block> targets, Map<Block, BlockPos> found) {
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            var section = sections[i];
            if (section.hasOnlyAir() || !section.maybeHas(state -> targets.contains(state.getBlock())
                    && !found.containsKey(state.getBlock()))) continue;
            int yBase = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                Block block = section.getBlockState(x, y, z).getBlock();
                if (!targets.contains(block) || found.containsKey(block)) continue;
                BlockPos pos = chunk.getPos().getBlockAt(x, yBase + y, z);
                found.put(block, pos);
                LOG.info("MDK_BOTANY_FOUND {} {}", key(block), pos.toShortString());
            }
        }
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path); }
    private static ResourceLocation key(Block block) { return BuiltInRegistries.BLOCK.getKey(block); }
    private static Block block(String path) { return BuiltInRegistries.BLOCK.getOptional(id(path)).orElseThrow(); }

    private BotanyWorldgenValidation() {}
}
