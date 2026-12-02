package com.mdk.cosmetic.gametest;
@net.neoforged.fml.common.Mod("mdkcosmetic_validation")
public final class ValidationMod {
 public ValidationMod(){if(net.neoforged.fml.loading.FMLEnvironment.dist.isClient()){
  com.mdk.cosmetic.gametest.legacy.LegacyRegressionInitializer.initialize();
  ClientStartupSmoke.initialize();
  WikiNativeValidation.initialize();
 }
 if(Boolean.getBoolean("mdkcosmetic.botanyWorldgenValidation")) {
  net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(BotanyWorldgenValidation::verify);
 }
 if(Boolean.getBoolean("mdkcosmetic.geologyNaturalValidation")) {
  net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(GeologyNaturalValidation::verify);
 }
 if(System.getProperty("mdkcosmetic.industrySoakMinutes")!=null) IndustrySoakValidation.register();
 if(Boolean.getBoolean("mdkcosmetic.expeditionWorldgen")) {
  net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ProgressionWorldValidation::verify);
 }
 if(System.getProperty("mdkcosmetic.wikiExportFile")!=null) {
  net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(WikiCatalogExport::run);
 }}
}
