package com.mdk.cosmetic.progression;

import com.mdk.cosmetic.CollectorVoidInstances;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

final class VoidIslandStructure extends Structure {
    static final MapCodec<VoidIslandStructure> CODEC = simpleCodec(VoidIslandStructure::new);

    VoidIslandStructure(StructureSettings settings) {
        super(settings);
    }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x = context.chunkPos().getMiddleBlockX();
        int z = context.chunkPos().getMiddleBlockZ();
        // Each personal realm keeps a free 192×192 square for its landing and constructions.
        int spacing = CollectorVoidInstances.SPACING;
        int dx = Math.abs(Math.floorMod(x + spacing / 2, spacing) - spacing / 2);
        int dz = Math.abs(Math.floorMod(z + spacing / 2, spacing) - spacing / 2);
        if (dx < 128 && dz < 128) return Optional.empty();
        long seed = context.seed() ^ BlockPos.asLong(x, 0, z);
        int y = 77 + RandomSource.create(seed).nextInt(33);
        var center = new BlockPos(x, y, z);
        return Optional.of(new GenerationStub(center, builder -> builder.addPiece(new VoidIslandPiece(center, seed))));
    }

    @Override public StructureType<?> type() {
        return VoidIslands.STRUCTURE.get();
    }
}
