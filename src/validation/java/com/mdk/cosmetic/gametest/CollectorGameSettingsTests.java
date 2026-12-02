package com.mdk.cosmetic.gametest;

import com.google.gson.*;
import com.mdk.cosmetic.*;
import java.lang.reflect.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mdkcosmetic_combat_validation")
@PrefixGameTestTemplate(false)
public final class CollectorGameSettingsTests {
    @GameTest(template="automation_empty")
    public static void importedWorldRulesChangeActualPurchasesAndSurviveSave(GameTestHelper helper)throws Exception {
        var level=helper.getLevel();var settings=settings(level.getServer());var before=values(settings);
        try{
            var json=JsonParser.parseString(CollectorGameSettings.defaultJson()).getAsJsonObject();
            json.addProperty("ship.maximum_blocks",4000);json.addProperty("economy.autocraft_task_price",11);
            json.addProperty("economy.autocraft_standard_purchases",1);json.addProperty("economy.smelter_furnace_coin_price",9);
            var price=new JsonObject();price.addProperty("amount",7);price.addProperty("currency","coin");json.getAsJsonObject("shop_prices").add("diamond",price);
            set(settings,parse(json.toString()));
            int diamond=CollectorOffers.indexOfId("diamond");
            check(CollectorGameSettings.shipMax(level)==4000,"Imported maximum applies to this actual server world");
            check(CollectorOffers.cost(diamond)==7 && CollectorOffers.currency(diamond)==MDKCosmetic.CHARGED_POWER_ESSENCE.get(),"The actual trading price uses the configured units, not a UI-only value");
            check(CollectorAutocraft.taskPrice()==11 && CollectorAutocraft.taskCurrency(1)==MDKCosmetic.PURIFIED_COLLECTOR_COIN.get(),"Task price and currency threshold both use the saved settings");
            check(CollectorMemorySmelter.furnacePrice(1).count()==9,"Actual furnace purchases use the imported price");
            var saved=settings.save(new CompoundTag(),level.registryAccess());
            var load=CollectorGameSettings.class.getDeclaredMethod("load",CompoundTag.class,HolderLookup.Provider.class);load.setAccessible(true);
            var reloaded=(CollectorGameSettings)load.invoke(null,saved,level.registryAccess());
            check(reloaded.save(new CompoundTag(),level.registryAccess()).getString("Json").equals(saved.getString("Json")),"World save/load preserves the canonical config and all per-item overrides");
        }finally{set(settings,before);}
        helper.succeed();
    }
    @GameTest(template="automation_empty")
    public static void importedOddsDrawTheConfiguredPrizeAndRejectInvalidDocuments(GameTestHelper helper)throws Exception {
        var settings=settings(helper.getLevel().getServer());var before=values(settings);
        try{
            var json=JsonParser.parseString(CollectorGameSettings.defaultJson()).getAsJsonObject();
            json.getAsJsonObject("roulette_percent").addProperty("diamond",100);
            set(settings,parse(json.toString()));int diamond=CollectorOffers.indexOfId("diamond");
            for(boolean boosted:new boolean[]{false,true}){
                double sum=0;for(int i=0;i<CollectorRoulette.prizeCount();i++){double chance=CollectorRoulette.chance(CollectorRoulette.offerAt(i),boosted);check(chance>=0&&chance<=100,"All displayed odds remain valid");sum+=chance;}
                check(Math.abs(sum-100)<1E-8,"Actual displayed probabilities sum to exactly 100 percent");
                for(int i=0;i<100;i++)check(CollectorRoulette.rollOffer(RandomSource.create(i),boosted)==diamond,"The real draw uses the same imported distribution as the display");
            }
            Object accepted=values(settings);
            json.getAsJsonObject("roulette_percent").addProperty("coal",1);reject(json.toString());
            reject(CollectorGameSettings.defaultJson().replaceFirst("600", "NaN"));
            var backwards=JsonParser.parseString(CollectorGameSettings.defaultJson()).getAsJsonObject();backwards.addProperty("ship.medium_blocks",149);reject(backwards.toString());
            check(values(settings)==accepted && CollectorRoulette.chance(diamond,false)==100,"Rejected imports cannot partially alter the live config");
        }finally{set(settings,before);}
        helper.succeed();
    }
    @GameTest(template="automation_empty")
    public static void nonOperatorCannotApplyAnImportedConfig(GameTestHelper helper)throws Exception {
        var player=AutomationGameTests.player(helper,helper.absolutePos(new BlockPos(5,3,5)));player.setGameMode(GameType.CREATIVE);
        var menu=new CollectorEquipmentMenu(21,player.getInventory());player.containerMenu=menu;
        var settings=settings(helper.getLevel().getServer());Object original=values(settings);
        check(!CollectorAdmin.available(player),"Creative alone is insufficient on a server");
        var json=JsonParser.parseString(CollectorGameSettings.defaultJson()).getAsJsonObject();json.addProperty("ship.maximum_blocks",5000);
        var handle=CollectorGameSettings.class.getDeclaredMethod("handle",ServerPlayer.class,CollectorGameSettings.Request.class);handle.setAccessible(true);
        handle.invoke(null,player,new CollectorGameSettings.Request(21,true,json.toString()));
        check(values(settings)==original,"A forged config packet from a non-operator leaves world settings unchanged");
        helper.succeed();
    }
    private static CollectorGameSettings settings(MinecraftServer server)throws Exception {var get=CollectorGameSettings.class.getDeclaredMethod("get",MinecraftServer.class);get.setAccessible(true);return (CollectorGameSettings)get.invoke(null,server);}
    private static Object parse(String json)throws Exception {var method=CollectorGameSettings.class.getDeclaredMethod("parse",String.class);method.setAccessible(true);return method.invoke(null,json);}
    private static Field field()throws Exception {var field=CollectorGameSettings.class.getDeclaredField("values");field.setAccessible(true);return field;}
    private static Object values(CollectorGameSettings settings)throws Exception {return field().get(settings);}
    private static void set(CollectorGameSettings settings,Object value)throws Exception {field().set(settings,value);}
    private static void reject(String json)throws Exception {try{parse(json);throw new AssertionError("Invalid config was accepted");}catch(InvocationTargetException expected){check(expected.getCause() instanceof RuntimeException,"Import rejects with a validation error");}}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
