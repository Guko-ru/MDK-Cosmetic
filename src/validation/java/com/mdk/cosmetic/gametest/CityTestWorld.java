package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.city.ShardCityPiece;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

final class CityTestWorld {
    private CityTestWorld() {}

    static ShardCityPiece createCity(ServerLevel level, BlockPos center) {
        Structure structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .get(ResourceLocation.parse("mdkcosmetic:shard_city"));
        if (structure == null) throw new AssertionError("City worldgen registration failed");
        var piece = new ShardCityPiece(center, 34923);
        var start = new StructureStart(structure, new ChunkPos(center), 0, new PiecesContainer(List.of(piece)));
        var chunk = level.getChunkAt(center);
        chunk.setStartForStructure(structure, start);
        chunk.addReferenceForStructure(structure, start.getChunkPos().toLong());
        return piece;
    }

    static void buildChunk(ServerLevel level, ShardCityPiece piece, ChunkPos chunk) {
        var bounds = new net.minecraft.world.level.levelgen.structure.BoundingBox(
                chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(),
                chunk.getMaxBlockX(), level.getMaxBuildHeight() - 1, chunk.getMaxBlockZ());
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(),
                level.random, bounds, chunk, piece.center());
    }
}
