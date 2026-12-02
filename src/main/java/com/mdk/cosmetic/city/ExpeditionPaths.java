package com.mdk.cosmetic.city;

import com.mdk.cosmetic.progression.NetherLabyrinthPiece;
import com.mdk.cosmetic.progression.NetherLabyrinthStructure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.level.ChunkEvent;

/** Nearby features can add plants or rock after the architecture stage has completed in this chunk. */
@EventBusSubscriber(modid = "mdkcosmetic")
public final class ExpeditionPaths {
    private ExpeditionPaths() {}

    @SubscribeEvent
    public static void finishNewChunk(ChunkEvent.Load event) {
        if (!event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getChunk() instanceof LevelChunk chunk)) return;
        chunk.getAllReferences().forEach((structure, references) -> {
            if (!(structure instanceof ShardCityStructure) && !(structure instanceof NetherLabyrinthStructure)) return;
            for (long key : references) {
                var start = LoadedStructureStarts.get(level, chunk, structure, key);
                if (start == null || !start.isValid()) continue;
                for (var piece : start.getPieces()) {
                    if (piece instanceof ShardCityPiece city) city.clearNewLandscape(chunk);
                    if (piece instanceof NetherLabyrinthPiece camp) camp.clearNewLanes(chunk);
                }
            }
        });
    }
}
