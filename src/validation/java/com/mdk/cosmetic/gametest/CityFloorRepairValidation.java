package com.mdk.cosmetic.gametest;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

@EventBusSubscriber(modid = "mdkcosmetic_validation")
public final class CityFloorRepairValidation {
    private CityFloorRepairValidation() {}

    @SubscribeEvent
    public static void validate(ServerStartedEvent event) {
        if (!Boolean.getBoolean("mdkcosmetic.cityFloorValidation")) return;
        var server = event.getServer();
        try {
            var level = server.overworld();
            var city = CityTestWorld.createCity(level, new BlockPos(560, 0, 560));
            BlockPos door = city.houseEntrances().stream()
                    .min(java.util.Comparator.comparingDouble(pos -> pos.distSqr(city.center()))).orElseThrow();
            var ref = new ChunkPos(city.center()).toLong();
            var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
            var type = registry.get(ResourceLocation.fromNamespaceAndPath("mdkcosmetic", "shard_city"));
            var chunks = new HashSet<ChunkPos>();
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                chunks.add(new ChunkPos(door.offset(x * 16, 0, z * 16)));
            }
            for (var pos : chunks) {
                level.getChunk(pos.x, pos.z).addReferenceForStructure(type, ref);
                CityTestWorld.buildChunk(level, city, pos);
            }
            var facing = level.getBlockState(door).getValue(DoorBlock.FACING);
            var first = door.relative(facing.getOpposite()).below();
            var second = first.relative(facing.getOpposite());
            var original = level.getBlockState(first);
            require(!original.isAir() && !level.getBlockState(second).isAir(), "Fixture needs two indoor floors");
            level.setBlock(first, Blocks.AIR.defaultBlockState(), 2);
            level.setBlock(second, Blocks.AIR.defaultBlockState(), 2);
            var player = CombatPlayerFactory.create(level);
            player.setPos(door.getX() + .5, door.getY(), door.getZ() + .5);
            var withoutPrivilege = player.createCommandSourceStack().withPermission(0);
            var operator = player.createCommandSourceStack().withPermission(2);
            server.getCommands().performPrefixedCommand(withoutPrivilege, "mdkcity_floor preview");
            server.getCommands().performPrefixedCommand(operator, "mdkcity_floor apply");
            require(level.getBlockState(first).isAir(), "Unprivileged preview or unconfirmed apply restored a floor");
            server.getCommands().performPrefixedCommand(operator, "mdkcity_floor preview");
            require(level.getBlockState(first).isAir() && level.getBlockState(second).isAir(), "Preview wrote to the world");
            level.setBlock(second, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
            server.getCommands().performPrefixedCommand(operator, "mdkcity_floor apply");
            require(level.getBlockState(first) == original && level.getBlockState(second).is(Blocks.DIAMOND_BLOCK),
                    "Apply should restore the exact original floor and preserve intervening changes");
            level.setBlock(first, Blocks.AIR.defaultBlockState(), 2);
            var foreign = registry.get(ResourceLocation.withDefaultNamespace("village_plains"));
            require(foreign != null, "Missing vanilla village registry entry");
            var protectedChunk = level.getChunkAt(first);
            var stage = new StructureStart(foreign, protectedChunk.getPos(), 0, new PiecesContainer(List.of(city)));
            protectedChunk.setStartForStructure(foreign, stage);
            protectedChunk.addReferenceForStructure(foreign, protectedChunk.getPos().toLong());
            server.getCommands().performPrefixedCommand(operator, "mdkcity_floor preview");
            server.getCommands().performPrefixedCommand(operator, "mdkcity_floor apply");
            require(level.getBlockState(first).isAir(), "Repaired inside a foreign structure");
            LoggerFactory.getLogger("mdkcosmetic-city-floor").info(
                    "MDK_CITY_FLOOR_OK operator-only preview, exact replacement, state-change guard and foreign-piece protection");
        } finally {
            server.halt(false);
        }
    }

    private static void require(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
}
