package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.CollectorMonitorBlock;
import com.mdk.cosmetic.CollectorMonitorBlockEntity;
import com.mdk.cosmetic.CollectorMonitorRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_validation")
@PrefixGameTestTemplate(false)
public final class CollectorMonitorGameTests {
    @GameTest(template="automation_empty",timeoutTicks=100)
    public static void monitorPageSurvivesExpansionAndSplitsIndependently(GameTestHelper helper) {
        var level = helper.getLevel();
        var oldAnchor = helper.absolutePos(new BlockPos(5,3,4));
        var newAnchor = oldAnchor.east();
        for (int x=0;x<2;x++) for (int y=0;y<2;y++) place(level,oldAnchor.west(x).above(y));
        var old = tile(level,oldAnchor);
        var first = old.layout();
        helper.assertTrue(first.width() == 2 && first.height() == 2 && first.anchor().equals(oldAnchor)
                && first.equals(tile(level,oldAnchor.west().above()).layout()),"A filled 2×2 panel has exactly one anchor");
        var page = new CompoundTag();
        page.putString("ValidationMarker","Saved page");
        old.setPage(page);

        place(level,newAnchor);
        place(level,newAnchor.above());
        var enlarged = tile(level,newAnchor).layout();
        helper.assertTrue(enlarged.width()==3 && enlarged.height()==2 && enlarged.anchor().equals(newAnchor)
                && tile(level,newAnchor.above()).resolvedAnchor().page().equals(page),"Expansion migrates saved content to the new anchor");
        var update = tile(level,newAnchor).getUpdateTag(level.registryAccess());
        helper.assertTrue(!update.contains("Page") && !update.contains("Owner"),"Tracking packets contain no editor state");

        for (int y=0;y<2;y++) level.removeBlock(oldAnchor.above(y),false);
        var right = tile(level,oldAnchor.west());
        var left = tile(level,newAnchor);
        helper.assertTrue(left.layout().width()==1 && right.layout().width()==1
                && left.page().equals(page) && right.page().equals(page),"Splitting keeps the previous content on both panels");
        var edited = new CompoundTag();
        edited.putString("ValidationMarker","Edited page");
        left.setPage(edited);
        for (int y=0;y<2;y++) place(level,oldAnchor.above(y));
        helper.assertTrue(!left.layout().equals(right.layout()) && right.page().equals(page) && left.page().equals(edited),
                "Placing blocks between two saved pages cannot overwrite either page");
        helper.succeed();
    }

    private static void place(ServerLevel level,BlockPos pos) {
        level.setBlockAndUpdate(pos,CollectorMonitorRegistry.BLOCK.get().defaultBlockState()
                .setValue(CollectorMonitorBlock.FACING,Direction.NORTH));
    }

    private static CollectorMonitorBlockEntity tile(ServerLevel level,BlockPos pos) {
        return (CollectorMonitorBlockEntity)level.getBlockEntity(pos);
    }
}
