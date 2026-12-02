package com.mdk.cosmetic.gametest;

import com.mdk.cosmetic.MDKCosmetic;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** Real Minecraft/Fabric integration tests; this test mod is excluded from the release JAR. */
@net.neoforged.neoforge.gametest.GameTestHolder("mdkcosmetic_validation")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class NativePortGameTests {
    @GameTest(template="empty")
    public static void creativeTabsAreVisibleAndPopulated(GameTestHelper helper){
        net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(helper.getLevel().enabledFeatures(),true,helper.getLevel().registryAccess());
        var cosmetic=MDKCosmetic.COSMETIC_TAB.get();var decor=MDKCosmetic.MYSTERY_BLOCKS_TAB.get();
        var visible=net.minecraft.world.item.CreativeModeTabs.tabs();
        if(!visible.contains(cosmetic)||!visible.contains(decor)||cosmetic.getDisplayItems().size()<35||decor.getDisplayItems().size()<45)throw new AssertionError("Both MDK creative tabs must be visible and populated");
        helper.assertTrue(decor.getDisplayItems().size()==16*9 && decor.getDisplayItems().stream().allMatch(stack ->
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().contains("_mystery_")),
                "Each of the sixteen colors must expose all nine Mystery shapes");
        boolean hats = net.neoforged.fml.ModList.get().isLoaded("mdkanimalhats");
        helper.assertTrue(net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse("mdkcosmetic:tailoring_table")) == hats,
                "The existing tailoring table ID belongs only to Animal Hats");
        helper.assertTrue(net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse("mdkcosmetic:fox_fur_stairs_red")) == hats,
                "The existing colored fur block IDs belong only to Animal Hats");
        helper.succeed();
    }


    @GameTest(template="empty")
    public static void collectorOreRequiresMultitool(GameTestHelper helper){
        var player=helper.makeMockPlayer(GameType.SURVIVAL);
        var ore=MDKCosmetic.COLLECTOR_ORE_STONE.get().defaultBlockState();
        player.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.NETHERITE_PICKAXE));
        helper.assertTrue(player.getDestroySpeed(ore)==0,"Ordinary pickaxe must not mine Collector ore");
        helper.assertTrue(!mayBreak(helper.getLevel(),player,ore),"Fabric block break callback must reject ordinary tool");
        player.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(MDKCosmetic.COLLECTOR_PICKAXE.get()));
        helper.assertTrue(player.getDestroySpeed(ore)>0,"Collector multitool must mine Collector ore");
        helper.assertTrue(mayBreak(helper.getLevel(),player,ore),"Fabric block break callback must allow Collector tool");
        helper.succeed();
    }


    @GameTest(template="empty")
    public static void entitiesAndLootResourcesLoad(GameTestHelper helper){
        for(var type:java.util.List.of(MDKCosmetic.COLLECTOR_SOUL_ENTITY.get(),MDKCosmetic.UNO_ENTITY.get(),MDKCosmetic.COLLECTOR_HEART_ENTITY.get())){
            var entity=type.create(helper.getLevel());
            helper.assertTrue(entity!=null,"Registered custom entity must instantiate");
            helper.assertTrue(entity.getAttribute(Attributes.MAX_HEALTH)!=null,"Entity attributes must be registered on Fabric");
        }
        var registry=helper.getLevel().registryAccess().registryOrThrow(Registries.PLACED_FEATURE);
        for(String id:java.util.List.of("collector_ore_overworld","collector_ore_nether","collector_ore_end","collector_ore_end_surface")){
            helper.assertTrue(registry.containsKey(ResourceLocation.fromNamespaceAndPath("mdkcosmetic",id)),"Ore placement resource must load: "+id);
        }
        var key=ResourceKey.create(Registries.LOOT_TABLE,ResourceLocation.parse("mdkcosmetic:chests/collector_book"));
        var table=helper.getLevel().getServer().reloadableRegistries().getLootTable(key);
        helper.assertTrue(table!=net.minecraft.world.level.storage.loot.LootTable.EMPTY,"Collector chest loot table must load");
        helper.succeed();
    }
    @GameTest(template="empty")
    public static void allDataFilesLoad(GameTestHelper helper) throws java.io.IOException {
        boolean hats = net.neoforged.fml.ModList.get().isLoaded("mdkanimalhats");
        for (String module : hats ? java.util.List.of("mdkcosmetic", "mdkanimalhats") : java.util.List.of("mdkcosmetic")) {
            try(var in=NativePortGameTests.class.getResourceAsStream("/" + module + "-expected-content.json")){
                var expected=com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                var server=helper.getLevel().getServer();
                for(var value:expected.getAsJsonArray("recipe")){
                    var id=ResourceLocation.parse(value.getAsString());
                    if (hats && id.getPath().matches("unstable_wayfinder_[xyz]")) continue;
                    helper.assertTrue(server.getRecipeManager().byKey(id).isPresent(),"Recipe file must decode and register: "+id);
                }
                for(var value:expected.getAsJsonArray("advancement")){
                    var id=ResourceLocation.parse(value.getAsString());
                    helper.assertTrue(server.getAdvancements().get(id)!=null,"Advancement file must decode and register: "+id);
                }
                for(var value:expected.getAsJsonArray("loot_table")){
                    var id=ResourceLocation.parse(value.getAsString());
                    helper.assertTrue(server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,id))!=net.minecraft.world.level.storage.loot.LootTable.EMPTY,"Loot table file must decode and register: "+id);
                }
            }
        }
        helper.succeed();
    }
 private static InteractionResult interact(net.minecraft.world.entity.player.Player player,net.minecraft.world.entity.Entity target){var event=new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract(player,InteractionHand.MAIN_HAND,target);net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);return event.getCancellationResult();}
 private static boolean mayBreak(net.minecraft.world.level.Level level,net.minecraft.world.entity.player.Player player,net.minecraft.world.level.block.state.BlockState state){var event=new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(level,BlockPos.ZERO,state,player);net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);return !event.isCanceled();}
}
