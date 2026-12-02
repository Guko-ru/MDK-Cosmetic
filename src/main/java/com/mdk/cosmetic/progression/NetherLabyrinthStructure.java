package com.mdk.cosmetic.progression;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;




public final class NetherLabyrinthStructure extends Structure {

    public static final MapCodec<NetherLabyrinthStructure> CODEC = simpleCodec(NetherLabyrinthStructure::new);

    public static final int FLOOR_Y = 91;

    private static final int NETHER_COMPLEX_BUFFER = 9;

    private static final List<Identifier> SECTORS = List.of("nw", "ne", "sw", "se").stream()

            .map(name -> Identifier.fromNamespaceAndPath("mdkcosmetic", "nether_labyrinth_" + name)).toList();



    public NetherLabyrinthStructure(StructureSettings settings) {

        super(settings);

    }



    @Override

    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {

        ChunkPos start = context.chunkPos();

        var sets = context.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);

        for (var key : SECTORS) {

            var set = sets.getValue(key);

            if (set == null || !(set.placement() instanceof NetherLabyrinthPlacement placement)) continue;

            if (!start.equals(placement.getPotentialStructureChunk(context.seed(), start.x(), start.z()))) continue;

            ChunkPos site = new ChunkPos(start.x() - placement.offsetX(), start.z() - placement.offsetZ());

            var center = new BlockPos(site.getMiddleBlockX(), FLOOR_Y, site.getMiddleBlockZ());

            if (!context.validBiome().test(context.biomeSource().getNoiseBiome(QuartPos.fromBlock(center.getX()),

                    QuartPos.fromBlock(center.getY()), QuartPos.fromBlock(center.getZ()), context.randomState().sampler()))

                    || nearNetherComplex(context, site)) return Optional.empty();

            var anchor = new BlockPos(start.getMiddleBlockX(), FLOOR_Y, start.getMiddleBlockZ());

            return Optional.of(new GenerationStub(anchor, builder -> builder.addPiece(new NetherLabyrinthPiece(

                    center, context.seed(), placement.east(), placement.south()))));

        }

        return Optional.empty();

    }



    private static boolean nearNetherComplex(GenerationContext context, ChunkPos site) {

        var set = context.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).getValue(BuiltinStructureSets.NETHER_COMPLEXES.identifier());

        if (set == null || !(set.placement() instanceof RandomSpreadStructurePlacement placement)) return false;

        int spacing = placement.spacing();

        int minX = Math.floorDiv(site.x() - NETHER_COMPLEX_BUFFER, spacing);

        int maxX = Math.floorDiv(site.x() + NETHER_COMPLEX_BUFFER, spacing);

        int minZ = Math.floorDiv(site.z() - NETHER_COMPLEX_BUFFER, spacing);

        int maxZ = Math.floorDiv(site.z() + NETHER_COMPLEX_BUFFER, spacing);

        for (int gridX = minX; gridX <= maxX; gridX++) {

            for (int gridZ = minZ; gridZ <= maxZ; gridZ++) {

                var potential = placement.getPotentialStructureChunk(context.seed(), gridX * spacing, gridZ * spacing);

                if (Math.abs(potential.x() - site.x()) <= NETHER_COMPLEX_BUFFER

                        && Math.abs(potential.z() - site.z()) <= NETHER_COMPLEX_BUFFER) return true;

            }

        }

        return false;

    }



    @Override

    public StructureType<?> type() {

        return NetherLabyrinthWorldgen.STRUCTURE.get();

    }

}

