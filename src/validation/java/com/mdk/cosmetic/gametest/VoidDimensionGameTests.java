package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorVoidPortalController;
import com.mdk.cosmetic.MDKCosmetic;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class VoidDimensionGameTests {
    @GameTest(template = "empty")
    public static void returnBeamRequiresActualLoadedContact(GameTestHelper helper) {
        var level = helper.getLevel();
        var beam = helper.absolutePos(new BlockPos(2,170,2));
        level.getChunkAt(beam);
        var previous = level.getBlockState(beam);
        var block = MDKCosmetic.COLLECTOR_VOID_RETURN.get();
        var state = MDKCosmetic.COLLECTOR_VOID_RETURN.get().defaultBlockState();
        level.setBlockAndUpdate(beam,state);
        try {
            var touching = CollectorVoidPortalController.class.getDeclaredMethod("touchingBlock", ServerLevel.class,AABB.class,Block.class);
            touching.setAccessible(true);
            var bounds = new AABB(beam).move(-1,0,0);
            check(touching.invoke(null,level,bounds,block) == null,"A hitbox touching only the block's outer face does not cross the beam");
            check(beam.equals(touching.invoke(null,level,bounds.move(.04,0,0),block)),
                    "The accepted hitbox overlapping the beam detects the exact registered block");
            check(touching.invoke(null,level,bounds.move(4,0,0),block) == null,"Air beside the beam never activates the return");
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        } finally {
            level.setBlockAndUpdate(beam,previous);
        }
        helper.succeed();
    }

    static void verify(ServerLevel overworld) {
        ServerLevel level = overworld.getServer().getLevel(CollectorVoidPortalController.VOID);
        check(level != null, "Collector VOID is registered");
        var type = level.dimensionType();
        check(type.natural() && type.bedWorks() && type.hasSkyLight() && !type.hasFixedTime()
                && type.effectsLocation().equals(ResourceLocation.withDefaultNamespace("overworld"))
                && !type.ultraWarm() && !type.respawnAnchorWorks(), "VOID uses Overworld rules for beds, light and water");
        check(type.minY() == 0 && type.height() == 256, "Existing VOID chunk and heightmap bounds remain valid");

        BlockPos head = new BlockPos(8192, 65, 8192);
        var foot = head.south();
        check(level.getBlockState(head.below(40)).isAir(), "The Overworld-style realm is still a void");
        for (var floor : BlockPos.betweenClosed(head.offset(-1, -1, -1), head.offset(1, -1, 2))) {
            level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        }
        var bed = Blocks.WHITE_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(head, bed.setValue(BedBlock.PART, BedPart.HEAD));
        level.setBlockAndUpdate(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));

        var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "mdk_void_bed"));
        player.setGameMode(GameType.CREATIVE);
        player.setPos(head.getX() + 0.5, head.getY(), head.getZ() + 1.5);
        long previousTime = overworld.getDayTime();
        try {
            long sunset = Math.floorDiv(previousTime, 24000) * 24000 + 14000;
            overworld.setDayTime(sunset);
            level.updateSkyBrightness();
            level.getBlockState(head).useWithoutItem(level, player,
                    new BlockHitResult(Vec3.atCenterOf(head), Direction.UP, head, false));
            check(player.isSleeping() && level.getBlockState(head).is(Blocks.WHITE_BED)
                    && player.getRespawnDimension().equals(level.dimension()) && head.equals(player.getRespawnPosition()),
                    "A real bed interaction starts sleeping and records the VOID respawn point");

            long dawn = Math.floorDiv(sunset + 24000, 24000) * 24000;
            NeoForge.EVENT_BUS.post(new SleepFinishedTimeEvent(level, dawn, sunset));
            check(level.getDayTime() == dawn && overworld.getDayTime() == dawn,
                    "Finishing sleep reaches dawn on the shared time line");
            player.stopSleepInBed(true, false);
            check(player.findRespawnPositionAndUseSpawnBlock(false, DimensionTransition.DO_NOTHING).newLevel() == level,
                    "Vanilla resolves the valid bed in VOID as the respawn destination");
            org.slf4j.LoggerFactory.getLogger("mdkcosmetic-test").info("MDK_VOID_BED_OK");
        } finally {
            overworld.setDayTime(previousTime);
        }
    }

    private static void check(boolean condition,String message) {
        if (!condition) throw new AssertionError(message);
    }
}
