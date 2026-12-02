package com.mdk.cosmetic.progression;

import com.mdk.cosmetic.MDKCosmetic;
import com.mdk.cosmetic.platform.FabricLifecycle;
import com.mdk.cosmetic.platform.RegistryBatch;
import com.mdk.cosmetic.platform.RegistryEntry;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import com.mojang.serialization.MapCodec;




public final class NetherLabyrinthWorldgen {

    private static final String ID = "nether_labyrinth";

    private static final RegistryBatch<StructureType<?>> STRUCTURES =

            RegistryBatch.create(Registries.STRUCTURE_TYPE, MDKCosmetic.MOD_ID);

    private static final RegistryBatch<StructurePieceType> PIECES =

            RegistryBatch.create(Registries.STRUCTURE_PIECE, MDKCosmetic.MOD_ID);

    private static final RegistryBatch<MapCodec<? extends StructurePlacement>> PLACEMENTS =

            RegistryBatch.create(Registries.STRUCTURE_PLACEMENT, MDKCosmetic.MOD_ID);

    public static final ResourceKey<Structure> STRUCTURE_KEY = ResourceKey.create(Registries.STRUCTURE,

            Identifier.fromNamespaceAndPath(MDKCosmetic.MOD_ID, ID));

    static final RegistryEntry<StructureType<?>, StructureType<NetherLabyrinthStructure>> STRUCTURE =

            STRUCTURES.register(ID, () -> () -> NetherLabyrinthStructure.CODEC);

    static final RegistryEntry<StructurePieceType, StructurePieceType> PIECE =

            PIECES.register(ID, () -> (StructurePieceType.ContextlessType) NetherLabyrinthPiece::new);

    static final RegistryEntry<MapCodec<? extends StructurePlacement>, MapCodec<RandomSpreadStructurePlacement>> PLACEMENT =

            PLACEMENTS.register(ID, () -> NetherLabyrinthPlacement.SERIALIZATION);



    private NetherLabyrinthWorldgen() {}



    public static void register(FabricLifecycle bus) {

        STRUCTURES.register(bus);

        PIECES.register(bus);

        PLACEMENTS.register(bus);

    }



    @Nullable

    public static BlockPos center(ServerLevel level, BlockPos position) {

        if (level.dimension() != Level.NETHER || !level.hasChunkAt(position)) return null;

        Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(STRUCTURE_KEY.identifier());

        if (structure == null) return null;

        var start = level.structureManager().getStructureAt(position, structure);

        if (!start.isValid()) return null;

        for (var piece : start.getPieces()) {

            if (piece instanceof NetherLabyrinthPiece labyrinth && NetherLabyrinthPiece.contains(labyrinth.center(), position)) {

                return labyrinth.center();

            }

        }

        return null;

    }



    /** Queue one chunk at a time. The piece clips all writes to the supplied chunk. */

    public static NetherLabyrinthPiece pieceForAdmin(BlockPos center, long seed) {

        return new NetherLabyrinthPiece(center, seed);

    }

}

