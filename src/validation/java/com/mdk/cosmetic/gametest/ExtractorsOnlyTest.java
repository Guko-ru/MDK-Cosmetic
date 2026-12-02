package com.mdk.cosmetic.gametest;
import com.mdk.cosmetic.gametest.legacy.LegacyClientContext;
public final class ExtractorsOnlyTest implements LegacyClientContext.Fixture {
    @Override public void runTest(LegacyClientContext c){try(var world=c.worldBuilder().create()){
        c.runOnClient(mc->{mc.options.languageCode="ru_ru";mc.getLanguageManager().setSelected("ru_ru");mc.reloadResourcePacks();});c.waitFor(mc->mc.getOverlay()==null);c.waitTicks(15);
        ExtractorClientChecks.run(c,world);
    }}
}
