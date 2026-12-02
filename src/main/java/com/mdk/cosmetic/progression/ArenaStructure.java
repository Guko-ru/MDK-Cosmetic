package com.mdk.cosmetic.progression;

import com.mdk.cosmetic.CollectorVoidInstances;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

final class ArenaStructure extends Structure {
    static final MapCodec<ArenaStructure> CODEC = simpleCodec(ArenaStructure::new);
    ArenaStructure(StructureSettings settings) { super(settings); }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        int x = ctx.chunkPos().getMiddleBlockX(), z = ctx.chunkPos().getMiddleBlockZ();
        int period = CollectorVoidInstances.SPACING;
        int dx = Math.abs(Math.floorMod(x + period/2,period)-period/2);
        int dz = Math.abs(Math.floorMod(z + period/2,period)-period/2);
        if (dx < 160 && dz < 160) return Optional.empty();
        var origin = new BlockPos(x,158,z);
        return Optional.of(new GenerationStub(origin,b -> b.addPiece(new ArenaPiece(origin))));
    }
    @Override public StructureType<?> type() { return VoidIslands.ARENA.get(); }
}
