package com.mdk.cosmetic.endcity;

import com.mojang.serialization.MapCodec;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/** Chooses an outer End island, then lifts the city above local terrain on terraces and piers. */
public final class ArchonCityStructure extends Structure {
    public static final MapCodec<ArchonCityStructure> CODEC = simpleCodec(ArchonCityStructure::new);

    public ArchonCityStructure(StructureSettings settings) { super(settings); }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x = context.chunkPos().getMiddleBlockX();
        int z = context.chunkPos().getMiddleBlockZ();
        if ((long) x * x + (long) z * z < 1400L * 1400L) return Optional.empty();
        var heights = new int[]{height(context, x, z), height(context, x + 48, z),
                height(context, x - 48, z), height(context, x, z + 48), height(context, x, z - 48)};
        if (heights[0] < 51 || heights[0] > 82) return Optional.empty();
        Arrays.sort(heights);
        if (heights[2] < 51 || heights[4] - heights[2] > 19) return Optional.empty();
        var center = new BlockPos(x, Math.max(heights[2] + 2, heights[4] - 4), z);
        return Optional.of(new GenerationStub(center, builder -> builder.addPiece(new ArchonCityPiece(center))));
    }

    private static int height(GenerationContext context, int x, int z) {
        return context.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG,
                context.heightAccessor(), context.randomState());
    }

    @Override public StructureType<?> type() { return EndCityRegistry.STRUCTURE.get(); }
}
