package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.endcity.ArchonCityPiece;
import com.mdk.cosmetic.endcity.EndCityRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.LoggerFactory;

@EventBusSubscriber(modid = "mdkcosmetic_validation")
public final class EndCityNaturalValidation {
    @SubscribeEvent
    public static void verify(ServerStartedEvent event) {
        if (!Boolean.getBoolean("mdkcosmetic.archonCityNatural")) return;
        var server = event.getServer();
        var log = LoggerFactory.getLogger("mdkcosmetic-test");
        try {
            check(server.getWorldData().worldGenOptions().generateStructures(),"This server must generate structures");
            var level = server.getLevel(Level.END);
            check(level != null,"The End is available");
            var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
            var holder = registry.getHolderOrThrow(EndCityRegistry.STRUCTURE_KEY);
            boolean reproduce = level.getSeed() == -2224731394568258564L;
            var search = reproduce ? new BlockPos(30088,61,41528) : new BlockPos(2100,65,400);
            var located = level.getChunkSource().getGenerator().findNearestMapStructure(level,HolderSet.direct(holder),
                    search,10,false);
            check(located != null,"Vanilla structure search finds a natural City of Archons");
            var start = level.getChunkAt(located.getFirst()).getStartForStructure(holder.value());
            check(start != null && start.isValid(),"The located chunk records a real generated structure");
            var piece = (ArchonCityPiece) start.getPieces().getFirst();
            var center = piece.center();
            check(!reproduce || center.equals(search), "The original full-pack seed preserves the same start");
            check(piece.getBoundingBox().getXSpan() == 217 && piece.getBoundingBox().getZSpan() == 217,
                    "The city and its terrain apron span 217 by 217 blocks");
            check(level.getBlockState(center.below()).is(Blocks.AMETHYST_BLOCK) && center.equals(EndCityRegistry.center(level,center)),
                    "Natural generation and the fog registry resolve the same central arena");
            check(EndCityRegistry.center(level, center.offset(101,0,0)) == null,
                    "The terrain apron leaves the gameplay and fog boundary at the city wall");
            var elevatedBridge = center.offset(53,12,73);
            check(level.getBlockState(elevatedBridge).is(Blocks.PURPUR_BLOCK) ||
                    level.getBlockState(elevatedBridge).is(Blocks.END_STONE_BRICKS),"Outer district writes its elevated bridge");
            var cornerTower = center.offset(73, 0, 73);
            check(level.getBlockState(cornerTower.offset(0, 40, 1)).is(Blocks.LADDER)
                    && level.getBlockState(cornerTower.offset(0, 40, 0)).is(Blocks.PURPUR_PILLAR),
                    "The natural tower has an accessible crowned roof");
            check(level.getBlockState(center.offset(-29, 4, -28)).is(Blocks.PURPLE_WOOL),
                    "The natural market district generates its colored awnings");
            if (reproduce) {
                for (int x = 89; x <= 91; x++) {
                    for (int z = 17; z <= 31; z++) {
                        for (int y = 0; y <= 35; y++) {
                            check(!level.getBlockState(center.offset(x,y,z)).is(Blocks.END_STONE),
                                    "The known old overhang no longer hangs above the road at " + x + "," + y + "," + z);
                        }
                        check(level.getBlockState(center.offset(x,-1,z)).blocksMotion(),
                                "The repaired road remains traversable");
                    }
                }
                var bounds = piece.getBoundingBox();
                for (int cx = bounds.minX() >> 4; cx <= bounds.maxX() >> 4; cx++) {
                    for (int cz = bounds.minZ() >> 4; cz <= bounds.maxZ() >> 4; cz++) level.getChunk(cx,cz);
                }
                log.info("MDK_ARCHON_TERRACE_REPRO_OK center={} overhang_columns_checked=45", center);
            }
            log.info("MDK_ARCHON_CITY_WORLDGEN_OK center={} seed={}",center,level.getSeed());
        } catch (Throwable error) {
            log.error("MDK_ARCHON_CITY_WORLDGEN_FAILED",error);
        } finally {
            server.halt(false);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
