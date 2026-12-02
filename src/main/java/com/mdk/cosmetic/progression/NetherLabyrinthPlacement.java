package com.mdk.cosmetic.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

/** Four translated starts share a site but each stays inside the vanilla reference radius. */
public final class NetherLabyrinthPlacement extends RandomSpreadStructurePlacement {
    static final int SECTOR_OFFSET = 5;
    static final int SPACING = 112;
    static final MapCodec<NetherLabyrinthPlacement> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.BOOL.fieldOf("east").forGetter(placement -> placement.east),
            Codec.BOOL.fieldOf("south").forGetter(placement -> placement.south)
    ).apply(instance, NetherLabyrinthPlacement::new));

    static final MapCodec<RandomSpreadStructurePlacement> SERIALIZATION =
            CODEC.xmap(placement -> placement, NetherLabyrinthPlacement.class::cast);

    private final boolean east;
    private final boolean south;

    NetherLabyrinthPlacement(boolean east, boolean south) {
        super(SPACING, 68, RandomSpreadType.LINEAR, 182_563_827);
        this.east = east;
        this.south = south;
    }

    int offsetX() { return east ? SECTOR_OFFSET : -SECTOR_OFFSET; }
    int offsetZ() { return south ? SECTOR_OFFSET : -SECTOR_OFFSET; }
    boolean east() { return east; }
    boolean south() { return south; }

    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
        ChunkPos center = super.getPotentialStructureChunk(seed, x - offsetX(), z - offsetZ());
        return new ChunkPos(center.x() + offsetX(), center.z() + offsetZ());
    }

    @Override
    public MapCodec<RandomSpreadStructurePlacement> codec() {
        return SERIALIZATION;
    }
}
