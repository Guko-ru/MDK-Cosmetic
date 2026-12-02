package com.mdk.cosmetic.gametest.legacy;


import org.slf4j.LoggerFactory;
public final class LegacyRegressionInitializer  {
 public static void initialize(){
  if(!Boolean.getBoolean("mdkcosmetic.clientRegressions")&&!Boolean.getBoolean("mdkcosmetic.shardGuardValidation")
     &&System.getProperty("mdkcosmetic.dedicatedLanExchange")==null)return;
  boolean[] started={false};
  net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event)->{var client=net.minecraft.client.Minecraft.getInstance();
   client.options.pauseOnLostFocus=false;
   LegacyClientContext.TICKS.incrementAndGet();
   if(started[0]||client.getOverlay()!=null||client.screen==null||LegacyClientContext.TICKS.get()<20)return;
   started[0]=true;
   new Thread(()->{try{if(System.getProperty("mdkcosmetic.dedicatedLanExchange")!=null)new com.mdk.cosmetic.gametest.DedicatedLanClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.eyesValidation"))new com.mdk.cosmetic.gametest.ExpressionsClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.workerValidation"))new com.mdk.cosmetic.gametest.WorkerClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.spawnerValidation"))new com.mdk.cosmetic.gametest.SpawnerClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.exchangeValidation"))new com.mdk.cosmetic.gametest.ExchangeClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.cityWorldgenValidation"))new com.mdk.cosmetic.gametest.CityWorldgenClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.cityMapValidation"))new com.mdk.cosmetic.gametest.CityMapsClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.cityValidation"))new com.mdk.cosmetic.gametest.CityClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.automationValidation"))new com.mdk.cosmetic.gametest.AutomationClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.industryValidation"))new com.mdk.cosmetic.gametest.IndustryClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.wikiJeiValidation"))new com.mdk.cosmetic.gametest.WikiJeiClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.cinderValidation"))new com.mdk.cosmetic.gametest.CinderClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.devicesValidation"))new com.mdk.cosmetic.gametest.DevicesClientChecks().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.machineValidation"))new com.mdk.cosmetic.gametest.MachineClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.extractorsOnly"))new com.mdk.cosmetic.gametest.ExtractorsOnlyTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.archonValidation"))new com.mdk.cosmetic.gametest.ArchonClientTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.resonancePreview"))new com.mdk.cosmetic.gametest.ResonancePreviewTest().runTest(new LegacyClientContext());
            else if(Boolean.getBoolean("mdkcosmetic.shardGuardValidation"))new com.mdk.cosmetic.gametest.ResonanceClientTest().runTest(new LegacyClientContext());
            else new com.mdk.cosmetic.gametest.CollectorClientRegressionTest().runTest(new LegacyClientContext());client.execute(client::stop);}catch(Throwable error){LoggerFactory.getLogger("mdkcosmetic-test").error("MDK_CLIENT_REGRESSIONS_FAILED",error);client.execute(()->{throw new AssertionError("Client regression failed",error);});}},"MDK legacy client tests").start();
  });
 }
}



